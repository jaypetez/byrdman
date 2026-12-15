package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.draw.ImageLoader
import com.jaypetez.byrdman.ui.Dates
import com.jaypetez.byrdman.ui.GateClock
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.PhoneAccess
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate

/**
 * Where a shell keeps what the game saves (#33), as Android keeps it (MainActivity):
 * - [main]: progress, settings and the boss paywall's flag (Android's `byrdman.xml`; iOS: NSUserDefaults,
 *   backed up with the device).
 * - [gate]: the grown-up check's misses, wait and unanswered question (#235, #263), never backed up, so a
 *   restored device starts with no wait (iOS: a file marked isExcludedFromBackup).
 * - [unlock]: Full Flight's stored unlock, never backed up (iOS: a file marked isExcludedFromBackup), kept
 *   honest by the store's check on every launch and resume ([HostBilling], #35).
 * - [bootMs]: a clock in milliseconds since the device started, counting sleep (Android's
 *   `elapsedRealtime`; iOS: `mach_continuous_time`): the gate's wait can't be skipped by changing the date.
 */
class HostSaves(
    val main: KeyValue,
    val gate: KeyValue,
    val unlock: KeyValue,
    val bootMs: () -> Long,
)

/**
 * Builds a [GameHost] from what was saved and wires every save back, as Android's MainActivity does.
 * [phone] is what the phone's accessibility settings say at launch: a first launch's defaults (#99).
 * [gateQuestions] is the grown-up check's question set: the iOS shell passes [ParentGate.IOS_QUESTIONS] (#102).
 */
object HostSetup {
    const val KEY_PROGRESS = "progress"
    const val KEY_SETTINGS = "settings"
    const val KEY_BOSS_PAYWALL = "bossPaywallShown"
    const val KEY_GATE_MISSES = "misses"
    const val KEY_GATE_WAKE_AT = "wakeAt"
    const val KEY_GATE_QUESTION = "question"

    fun create(
        images: ImageLoader,
        saves: HostSaves,
        phone: PhoneAccess = PhoneAccess.DEFAULT,
        nanoTime: () -> Long,
        today: () -> LocalDate = { Dates.today() },
        licences: (() -> String)? = null,
        gateQuestions: ParentGate.Questions = ParentGate.Questions.STANDARD,
    ): GameHost {
        val prefs = saves.main
        val progress = Progress.decode(prefs.getString(KEY_PROGRESS))
        val settings = Settings.decode(prefs.getString(KEY_SETTINGS), hasProgress = progress.totalStars() > 0, phone = phone)
        val menu = Menu(Content.default, progress, settings, nanoTime = nanoTime, clock = today)
        val owned = saves.unlock.getBoolean(FullFlight.KEY_OWNED, false)
        menu.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE, null, null, checked = false)
        menu.bossPaywallShown = prefs.getBoolean(KEY_BOSS_PAYWALL, false)
        menu.onBossPaywallShown = { prefs.putBoolean(KEY_BOSS_PAYWALL, true) }
        val gate = saves.gate
        val misses = gate.getString(KEY_GATE_MISSES)?.toIntOrNull() ?: 0
        val wakeAt = gate.getString(KEY_GATE_WAKE_AT)?.toLongOrNull() ?: 0L
        menu.restoreGate(misses, GateClock.ticksLeft(wakeAt, saves.bootMs()))
        menu.onGateChanged = { m, waitTicks ->
            gate.putString(KEY_GATE_MISSES, m.toString())
            gate.putString(KEY_GATE_WAKE_AT, GateClock.wakeAt(waitTicks, saves.bootMs()).toString())
        }
        // Kept again as restored: a wait that ran out while the app was closed is forgotten now.
        menu.onGateChanged(menu.gateMisses, menu.gateWaitTicksLeft)
        menu.restoreGateQuestion(ParentGate.decode(gate.getString(KEY_GATE_QUESTION)))
        menu.onGateQuestion = { q -> gate.putString(KEY_GATE_QUESTION, q?.let { ParentGate.encode(it) }) }
        menu.licenceSource = licences
        menu.gateQuestions = gateQuestions
        val host = GameHost(images, menu)
        host.phoneNoAnimations = phone.noAnimations
        host.applySettings(settings)
        host.onProgress = { prefs.putString(KEY_PROGRESS, progress.encode()) }
        host.onSettings = { s -> prefs.putString(KEY_SETTINGS, s.encode()) }
        host.onProgressReset = { prefs.putString(KEY_PROGRESS, progress.encode()) }
        host.resumeHeldRun()
        return host
    }
}
