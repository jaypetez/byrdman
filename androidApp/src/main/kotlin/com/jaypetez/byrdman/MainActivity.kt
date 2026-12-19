package com.jaypetez.byrdman

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import com.jaypetez.byrdman.audio.AudioPlayer
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.PrefsKeyValue
import com.jaypetez.byrdman.billing.Store
import com.jaypetez.byrdman.billing.StoreRouter
import com.jaypetez.byrdman.billing.Stores
import com.jaypetez.byrdman.billing.SupporterPack
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.feel.Haptics
import com.jaypetez.byrdman.text.English
import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.EndlessBests
import com.jaypetez.byrdman.ui.FullFlightRules
import com.jaypetez.byrdman.ui.GateClock
import com.jaypetez.byrdman.ui.Licences
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings

/**
 * One screen: the game, full screen and landscape. Endless unless a stage is asked for (the
 * menus arrive in the screens batch).
 *
 * Launch extras (debug builds only, read by `DevLaunch`; release builds ignore them, #157). They
 * are read when the game starts, so use a cold start (`-S` stops a running game first):
 *   adb shell am start -S -n com.jaypetez.byrdman/.MainActivity --es stage 0-1 --ez autopilot true
 *   adb shell am start -S -n com.jaypetez.byrdman/.MainActivity --el seed 42
 *
 * One game per task (#227): a copy created in a task that already holds a game finishes at once
 * (see [liveGames]), so a launcher start after an adb or installer start shows the running game
 * instead of a second one on top. Two copies would each hold their own [Progress], and the older
 * one's next save would undo the newer's. The launch mode stays the default, so a launcher start
 * never clears what is above the game (Play Billing's purchase sheet).
 */
class MainActivity : Activity() {
    lateinit var gameView: GameView
        private set
    private lateinit var audio: AudioPlayer

    /** Where Full Flight is bought: Google Play in release builds, the fake in debug builds. */
    lateinit var store: Store
        private set

    /** The Full Flight unlock, kept in its own preferences file outside backup (see [FullFlight]). */
    lateinit var fullFlight: FullFlight
        private set

    /** The Supporter Pack (looks only), in its own preferences file outside backup (see [SupporterPack]). */
    lateinit var supporter: SupporterPack
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ((liveGames[taskId] ?: 0) > 0) {
            // A second copy on top of the running game (#227): show that one instead.
            duplicate = true
            finish()
            return
        }
        liveGames[taskId] = (liveGames[taskId] ?: 0) + 1
        gameTask = taskId
        // A debug build speaks the en-XA pseudo-locale when it is first in the phone's languages (#17): every
        // word accented, a third longer and in brackets, to see a layout that only fits English. Read from the
        // phone's own list: the app's resources put a language they have first, and they have no en-XA. Chosen
        // at launch (locale is in configChanges), so start the game afresh after changing the language.
        val tag = android.content.res.Resources.getSystem().configuration.locales[0].toLanguageTag()
        Text.strings = if (BuildConfig.DEBUG && PseudoLocale.wants(tag)) PseudoLocale else English
        val prefs = getSharedPreferences("byrdman", Context.MODE_PRIVATE)

        gameView = GameView(this)
        gameView.haptics = Haptics(this)
        audio = AudioPlayer(this)
        gameView.audio = audio
        // Headphones unplugged: pause the stage rather than carry on out loud.
        audio.onNoisy = { gameView.pauseIfPlaying() }
        // The volume keys change the game's sound, not the ringer.
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        // Progress first: a player who has played before (stars) already knows the moves.
        val progress = Progress.decode(prefs.getString(KEY_PROGRESS, null))
        // The phone's Remove animations and font size: a first launch's defaults (#146, #208).
        gameView.phoneNoAnimations = phoneRemovesAnimations()
        val phone = com.jaypetez.byrdman.ui.PhoneAccess(gameView.phoneNoAnimations, resources.configuration.fontScale)
        val settings = Settings.decode(prefs.getString(KEY_SETTINGS, null), hasProgress = progress.totalStars() > 0, phone = phone)
        gameView.applySettings(settings)
        // Full Flight: its own file (full_flight.xml, excluded from backup), checked with the store on every resume.
        val unlockPrefs = getSharedPreferences(FullFlight.INFO.prefs, Context.MODE_PRIVATE)
        store = Stores.create(this, { this.takeIf { !isFinishing && !isDestroyed } })
        // Both products share the store through a router (it has one listener); each sees only its own purchases.
        val router = StoreRouter(store)
        fullFlight = FullFlight(router.forProduct(FullFlight.PRODUCT_ID), PrefsKeyValue(unlockPrefs)) { ff ->
            gameView.withMenu { m -> m?.setFullFlight(ff.unlocked, ff.state, ff.price, ff.note, checked = ff.verified, lapsed = ff.lapsed) }
        }
        // The Supporter Pack: its own file too (supporter_pack.xml, excluded from backup).
        val supporterPrefs = getSharedPreferences(SupporterPack.INFO.prefs, Context.MODE_PRIVATE)
        supporter = SupporterPack(router.forProduct(SupporterPack.PRODUCT_ID), PrefsKeyValue(supporterPrefs)) { sp ->
            gameView.withMenu { m -> m?.setSupporter(sp.state, sp.price, sp.note) }
        }
        // Best-run ghosts: small files of their own, kept out of the one-line progress save.
        // Read and written on one background thread of their own, never on the game or UI thread.
        gameView.ghosts = com.jaypetez.byrdman.ui.GhostKeeper(
            com.jaypetez.byrdman.ui.GhostStore(java.io.File(filesDir, GHOST_DIR)),
            { job -> ghostThread.execute(job) },
        )
        // Debug builds only (release builds' DevLaunch answers NONE). Even then a stage that needs
        // Full Flight is only started straight away when it is unlocked; otherwise the menus open
        // as usual (where its card is locked).
        val launch = DevLaunch.read(intent)
        val asked = launch.stage
        // A bonus stage (batch 28) starts straight away only once its feathers have opened it.
        val stage = FullFlightRules.launchStage(asked, fullFlight.unlocked)
            ?.takeIf { com.jaypetez.byrdman.ui.BonusRules.startable(it, Content.default, progress, fullFlight.unlocked) }
        val seed = launch.seed.takeIf { asked == null }
        if (stage != null || seed != null) {
            // Straight into a game, no menus (tests and adb).
            gameView.setGame(
                if (stage != null) gameView.newGame(stage)
                else gameView.newGame(null, seed!!).also { it.best = prefs.getInt(KEY_BEST, 0) },
            )
        } else {
            // The old separate key holds a classic best (no power-ups): it joins that one only.
            // Once: a save where power-up runs leaked into it (issue #82) is put right first.
            var classicKey = prefs.getInt(KEY_BEST, 0)
            if (!prefs.getBoolean(KEY_CLASSIC_REPAIRED, false)) {
                classicKey = EndlessBests.repairClassic(progress, classicKey)
                prefs.edit().putInt(KEY_BEST, classicKey).putString(KEY_PROGRESS, progress.encode())
                    .putBoolean(KEY_CLASSIC_REPAIRED, true).apply()
            }
            progress.keepClassicBest(classicKey)
            val menu = Menu(Content.default, progress, settings, clock = { clock?.invoke() ?: com.jaypetez.byrdman.ui.Dates.today() }, nanoTime = System::nanoTime)
            // Until the store answers, the stored unlock is trusted (offline play keeps it).
            // Its note too: a lapsed unlock says so from the start of the session (#218).
            menu.setFullFlight(fullFlight.unlocked, fullFlight.state, fullFlight.price, fullFlight.note, checked = false, lapsed = fullFlight.lapsed)
            menu.setSupporter(supporter.state, supporter.price, supporter.note)
            // In byrdman.xml (backed up with the stars): a restored phone doesn't show it again.
            menu.bossPaywallShown = prefs.getBoolean(KEY_BOSS_PAYWALL, false)
            menu.onBossPaywallShown = { prefs.edit().putBoolean(KEY_BOSS_PAYWALL, true).apply() }
            // The grown-up check's misses and wait outlive the app being closed (#235).
            val gatePrefs = getSharedPreferences(GATE_PREFS, Context.MODE_PRIVATE)
            menu.restoreGate(gatePrefs.getInt(KEY_GATE_MISSES, 0), GateClock.ticksLeft(gatePrefs.getLong(KEY_GATE_WAKE_AT, 0L), SystemClock.elapsedRealtime()))
            menu.onGateChanged = { misses, waitTicks ->
                gatePrefs.edit().putInt(KEY_GATE_MISSES, misses)
                    .putLong(KEY_GATE_WAKE_AT, GateClock.wakeAt(waitTicks, SystemClock.elapsedRealtime())).apply()
            }
            // Kept again as restored: a wait that ran out while the app was closed is forgotten now.
            menu.onGateChanged(menu.gateMisses, menu.gateWaitTicksLeft)
            // So is the question asked and not answered yet (#263): killing the app doesn't reroll it.
            menu.restoreGateQuestion(ParentGate.decode(gatePrefs.getString(KEY_GATE_QUESTION, null)))
            menu.onGateQuestion = { q ->
                gatePrefs.edit().apply { if (q == null) remove(KEY_GATE_QUESTION) else putString(KEY_GATE_QUESTION, ParentGate.encode(q)) }.apply()
            }
            // Debug builds only: the fake store's switches (release builds have none).
            val debug = Stores.debug(store)
            if (debug != null) {
                menu.debugRows = debug.rows
                menu.rowLabel = { id -> debug.label(id) }
            }
            // The open-source licences (#137): plain text from the assets, read and paged the first
            // time the page is opened (not at every start).
            menu.licenceSource = {
                try {
                    assets.open(Licences.ASSET).bufferedReader().use { it.readText() }
                } catch (e: java.io.IOException) {
                    ""
                }
            }
            // The Audio tab says when the phone's silent mode is quieting the game (#212).
            menu.phoneSilent = { audio.phoneSilent }
            // REDUCED MOTION says when the phone's Remove animations is reducing motion anyway (#208).
            menu.phoneNoAnimations = { gameView.phoneNoAnimations }
            gameView.menu = menu
            // The privacy policy (#138), once the grown-up check is passed: the phone's browser opens
            // it. No browser: the row says so, with the address to type.
            gameView.onLink = { url ->
                try {
                    // BROWSABLE: only an app whose link filter is browsable (a browser) may open it.
                    startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                            .addCategory(android.content.Intent.CATEGORY_BROWSABLE),
                    )
                } catch (e: android.content.ActivityNotFoundException) {
                    gameView.withMenu { it?.linkFailed() }
                }
            }
            gameView.onBilling = { id ->
                when (id) {
                    "buy" -> fullFlight.buy()
                    "supporterBuy" -> supporter.buy()
                    "set:restore" -> {
                        fullFlight.restore()
                        supporter.restore()
                    }
                    "paywall" -> fullFlight.loadPrice()
                    "support" -> supporter.loadPrice()
                    else -> debug?.press(id, listOf(fullFlight, supporter))
                }
            }
            gameView.onProgress = { prefs.edit().putString(KEY_PROGRESS, progress.encode()).apply() }
            gameView.onSettings = { s -> prefs.edit().putString(KEY_SETTINGS, s.encode()).apply() }
            // The Endless best is also kept on its own key: erase both.
            gameView.onProgressReset = { prefs.edit().putString(KEY_PROGRESS, progress.encode()).remove(KEY_BEST).apply() }
            // Android killed the app on a stage run on hold (#246): back on its pause menu, at its last checkpoint.
            gameView.resumeHeldRun()
        }
        // Android 13+ (#134): the back callback is registered only while back has somewhere to go
        // (any screen but the title). On the title none is, so the system handles back itself: the
        // predictive back-to-home preview, and the task kept rather than finished.
        gameView.onBackWanted = { wanted -> setBackCallback(wanted) }
        // Edge-to-edge (#135): draw into the cutout too; the safe area keeps buttons and the HUD out of it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
            // API 30-34 (edge-to-edge is only enforced from 35): the decor must not consume the insets,
            // or the game view would never see the cutout and the bars.
            window.setDecorFitsSystemWindows(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        gameView.autopilotEnabled = launch.autopilot
        // Only a classic run (no power-ups) writes the old key, which joins the classic best on launch.
        gameView.onRunEnded = { g -> EndlessBests.classicScore(g)?.let(::saveBest) }
        setContentView(gameView)
        fullFlight.start()
        supporter.start()
    }

    /** Saves an Endless record set mid-run too, in case the app is closed before the run ends. */
    override fun onPause() {
        super.onPause()
        if (duplicate) return
        // The keep-awake timer keeps running: the game can be paused yet still on screen (under
        // Play Billing's purchase sheet), and the flag must still drop after the idle spell.
        audio.pause()
        gameView.pauseIfPlaying()
        // An Endless run on hold banks its coins so far (#163): saved just below, they survive the
        // process being killed in the background.
        gameView.bankRunSoFar()
        // A stage run on hold is kept to play on from its last checkpoint (#246), saved just below.
        gameView.keepRunOnHold()
        // A run on hold (not one left behind on a menu; Settings from its pause menu counts, #152): a power-up
        // record goes into the progress saved just below, a classic one to the old key.
        gameView.withGame { g -> EndlessBests.onLeave(gameView.menu, g) }?.let(::saveBest)
        // The Endless record, lifetime stats and mission progress made since the last save (under the game's lock).
        gameView.withGame { gameView.onProgress?.invoke() }
    }

    /**
     * Out of sight: the grown-up check's one visit is over (#32), so an open Full Flight or Support
     * panel closes onto the screen it came from ([GameView.leftApp]). A child handed the phone back
     * never finds a live BUY.
     *
     * Why onStop and not onPause: Play's purchase sheet covers the activity without hiding it, so
     * the activity is paused but not stopped. Closing the panel on pause would close it under the
     * sheet every time: a cancel, or a "Purchase cancelled" or payment-pending note, would land on
     * the screen before the panel, not on the panel the grown-up was buying from.
     *
     * The trade-off: if the sheet does stop the activity (a bank app or browser for a payment
     * step, a 3-D Secure check), the panel is closed when the player comes back. Nothing is lost.
     * The purchase is still found (`onPurchasesUpdated`, or the check on resume) and unlocks with
     * the thank-you toast where the player is. A note about that one try (cancelled, unavailable)
     * is lost with the panel it belonged to: acceptable, as the player is simply back where they
     * were, and buying again needs the check again.
     */
    override fun onStop() {
        super.onStop()
        if (duplicate) return
        gameView.leftApp()
    }

    override fun onResume() {
        super.onResume()
        if (duplicate) return
        keepScreenAwake()
        audio.resume()
        // Remove animations may have changed while away (#208): motion follows it from now on.
        val noAnimations = phoneRemovesAnimations()
        if (noAnimations != gameView.phoneNoAnimations) {
            gameView.phoneNoAnimations = noAnimations
            gameView.reapplySettings()
        }
        // Every resume: ask the store what the player owns (refunds and revokes clear the unlock;
        // no answer keeps it).
        fullFlight.refresh()
        supporter.refresh()
    }

    /** Accessibility > Remove animations is on: the animator duration scale is 0 (#208). */
    private fun phoneRemovesAnimations(): Boolean =
        android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    override fun onDestroy() {
        if (duplicate) {
            super.onDestroy()
            return
        }
        awake.removeCallbacks(letScreenSleep)
        liveGames[gameTask] = (liveGames[gameTask] ?: 1) - 1
        if (liveGames[gameTask] == 0) liveGames.remove(gameTask)
        store.end()
        gameView.audio = null
        audio.release()
        gameView.haptics?.release()
        gameView.haptics = null
        super.onDestroy()
    }

    /** Keyboard and gamepad keys for play (#171): the game takes its keys; the rest (back too) go on as before. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (!duplicate && gameView.gameKey(keyCode, down = true, repeatCount = event.repeatCount)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (!duplicate && gameView.gameKey(keyCode, down = false)) return true
        return super.onKeyUp(keyCode, event)
    }

    /** Any touch or key (gamepad and keyboard too) restarts the keep-awake time. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        if (duplicate) return
        keepScreenAwake()
    }

    /**
     * Keeps the screen on while the game is in front (#223): tutorial prompts that wait for a move,
     * the ending panels, the hands-free credits flight, results and the paywall all go untouched for
     * longer than a phone's screen timeout. After [keepAwakeIdleMs] with no input at all the flag is
     * dropped and the phone's own timeout takes over, so a game left on the title doesn't keep the
     * screen lit until the battery runs out. The window flag only counts while the activity is shown.
     */
    private fun keepScreenAwake() {
        // Only when it isn't set already: changing a window flag relays the window out, and this
        // runs on every touch.
        if (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        awake.removeCallbacks(letScreenSleep)
        awake.postDelayed(letScreenSleep, keepAwakeIdleMs)
    }

    /** The platform back callback (Android 13+), made once; registered only while [backCallbackRegistered]. */
    private val backCallback: Any? by lazy {
        if (Build.VERSION.SDK_INT >= 33) android.window.OnBackInvokedCallback { if (!gameView.back()) finish() } else null
    }

    /** True while the back callback is registered (#134; tests read it). Never on the title. */
    @Volatile var backCallbackRegistered = false
        private set

    /** Registers the back callback when [wanted], unregisters it when not (UI thread; Android 13+ only). */
    private fun setBackCallback(wanted: Boolean) {
        if (Build.VERSION.SDK_INT < 33 || wanted == backCallbackRegistered || isDestroyed) return
        val cb = backCallback as android.window.OnBackInvokedCallback
        if (wanted) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        } else {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb)
        }
        backCallbackRegistered = wanted
    }

    /** This copy found a game already in its task and finished in onCreate (#227): it has nothing to tear down. */
    private var duplicate = false

    /** The task this game counted itself in ([liveGames]). */
    private var gameTask = 0

    private val awake = Handler(Looper.getMainLooper())
    private val letScreenSleep = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    private fun saveBest(score: Int) {
        val prefs = getSharedPreferences("byrdman", Context.MODE_PRIVATE)
        if (score > prefs.getInt(KEY_BEST, 0)) prefs.edit().putInt(KEY_BEST, score).apply()
    }

    /**
     * Back on Android 8 to 12 (API 26-32; minSdk is 26). Android 13+ goes through the
     * OnBackInvokedDispatcher callback ([setBackCallback]), registered only off the title (#134).
     */
    @Deprecated("Back on Android 12 and older; 13+ uses the OnBackInvokedDispatcher callback.")
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        if (duplicate) return super.onBackPressed()
        if (!gameView.back()) super.onBackPressed()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (duplicate) return
        if (hasFocus) hideSystemBars() else gameView.pauseOnFocusLoss() // shade, power menu, assistant (#174)
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        }
    }

    companion object {
        /**
         * Tests only: the date the daily challenge sees instead of the phone's. Set it before the
         * activity starts (same process); null means the real calendar date.
         */
        @Volatile var clock: (() -> kotlinx.datetime.LocalDate)? = null

        /**
         * How long the screen is kept on with no touch or key (#223): longer than every hands-free
         * moment (the credits flight is about 67 s), short enough to let an abandoned phone sleep.
         * Tests may shorten it before the activity starts.
         */
        @Volatile var keepAwakeIdleMs: Long = com.jaypetez.byrdman.host.GameHost.KEEP_AWAKE_IDLE_MS

        /** Games alive (created, not yet destroyed) per task id. Main thread only (#227). */
        private val liveGames = HashMap<Int, Int>()

        /** The folder in filesDir that holds the ghosts (backed up with the save; see res/xml). */
        const val GHOST_DIR = "ghosts"

        /** The one thread ghost files are read and written on (shared by every activity; jobs run in order). */
        private val ghostThread: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "byrdman-ghosts").apply { isDaemon = true }
        }
        const val EXTRA_SEED = "seed"
        const val EXTRA_STAGE = "stage"
        const val EXTRA_AUTOPILOT = "autopilot"
        private const val KEY_BEST = "best"
        private const val KEY_PROGRESS = "progress"
        private const val KEY_SETTINGS = "settings"

        /**
         * The grown-up check's misses and wait (#235): its own file, in neither backup list, so a
         * restored phone starts with no wait. The wake-up time is in [SystemClock.elapsedRealtime].
         */
        const val GATE_PREFS = "grown_up_check"
        const val KEY_GATE_MISSES = "misses"
        const val KEY_GATE_WAKE_AT = "wakeAt"
        const val KEY_GATE_QUESTION = "question"

        /** In byrdman.xml: the one-time repair of the classic Endless best (issue #82) has run. */
        private const val KEY_CLASSIC_REPAIRED = "classicBestRepaired"

        /**
         * In byrdman.xml (backed up): the paywall after the last free world's boss has been shown (it
         * shows once). Named when that was World 1's boss; it follows World 2's now (#130). The game
         * was unreleased then, so the key kept its name.
         */
        const val KEY_BOSS_PAYWALL = "bossPaywallShown"
    }
}
