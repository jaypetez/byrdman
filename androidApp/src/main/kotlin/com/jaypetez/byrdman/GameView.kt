package com.jaypetez.byrdman

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewConfiguration
import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.audio.AudioPlayer
import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.feel.HapticMap
import com.jaypetez.byrdman.feel.Haptics
import com.jaypetez.byrdman.ui.DailyRecord
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.SafeArea
import com.jaypetez.byrdman.ui.Move
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.ResumeRules
import com.jaypetez.byrdman.ui.Tutorial

/**
 * Runs a [Game] at a fixed 60 ticks per second on its own thread and draws it.
 *
 * The simulation never sees wall-clock time: an accumulator turns elapsed time into whole
 * ticks, so the phone plays exactly the same game the JVM tests play. Touches go through
 * [TouchInput], which turns taps, holds and swipes into one input per tick.
 */
class GameView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    SurfaceView(context, attrs), SurfaceHolder.Callback {

    private val lock = Any()
    private var game = Game.endless(1)
    private val autopilot = Autopilot()
    private val renderer = GameRenderer(context.assets)
    private val baseSlop = ViewConfiguration.get(context).scaledTouchSlop * 2.5f
    private val touch = TouchInput(slop = baseSlop)

    @Volatile var autopilotEnabled = false

    /**
     * Tests: when true the clock no longer moves the game; only [step] does. The screen still
     * draws and touches still go through [TouchInput], so a test can play with real gestures
     * one tick at a time without racing the clock. Set under the lock a frame's ticks are played
     * under, so a frame being played is finished first and none of its ticks come after (#119).
     */
    @Volatile var manualTicks = false
        set(value) = synchronized(lock) { field = value }

    /**
     * Tests: the seed for Endless and Zen games started from the menus, in place of the clock's.
     * Null (always, outside tests) keeps the clock's seed, so every run in play is a new level.
     */
    @Volatile internal var seedForTests: Long? = null

    /** How many touch events this view has finished handling (tests wait on it to know a gesture landed). */
    @Volatile var touchEvents = 0
        private set

    /** The input the game took on its last tick, and how many ticks it has taken (tests check gestures with these). */
    @Volatile var lastInput: Input = Input.NONE
        private set
    @Volatile var inputsTaken = 0
        private set

    /** Advances the game [ticks] ticks, exactly as the clock would. For tests with [manualTicks]. */
    fun step(ticks: Int = 1) = synchronized(lock) { repeat(ticks) { tick() } }
    /** Called on the game thread when a run ends or a stage is finished, with the best score so far. */
    @Volatile var onRunEnded: ((game: Game) -> Unit)? = null

    /**
     * The menus. Null means no menus: the view just plays [game] (tests and adb launches).
     * Otherwise screens are drawn and tapped, and the game only runs while a stage is on and unpaused.
     */
    var menu: Menu? = null
        set(value) = synchronized(lock) {
            field = value
            if (value != null) {
                value.safe = safe
                value.hudMinUnit = renderer.hudMinUnit
                // Every button's touch target is at least 48 dp each way (#147).
                value.minTouchPx = com.jaypetez.byrdman.ui.TouchTargets.MIN_DP * resources.displayMetrics.density
                applySettings(value.settings)
            }
        }

    /**
     * The screen's safe area (#135): the display cutout and the system bars (counted while hidden),
     * from the window's insets. Buttons, the HUD and prompts stay inside it; the world is full-bleed.
     */
    @Volatile var safe: SafeArea = SafeArea.NONE
        private set

    /** Puts [s] into effect for the menus and the renderer (UI thread, from the insets listener; tests too). */
    fun applySafeArea(s: SafeArea) = synchronized(lock) {
        safe = s
        renderer.safe = s
        menu?.safe = s
    }

    /**
     * #134: called (UI thread) when the game starts or stops needing the back button: true on every
     * screen but the title, so on the title the system handles back (its back-to-home preview).
     */
    @Volatile var onBackWanted: ((Boolean) -> Unit)? = null

    /** What [onBackWanted] was last told (game thread). Null: nothing yet. */
    private var backWanted: Boolean? = null

    /** True when back has somewhere to go: a menu screen other than the title. */
    fun wantsBack(): Boolean = synchronized(lock) { menu?.let { it.screen != Screen.Title } ?: false }

    /** Called (UI thread) when a setting changed and should be saved. */
    @Volatile var onSettings: ((Settings) -> Unit)? = null

    /**
     * Called (UI thread, after the tap) for Full Flight: "buy", "set:restore" (once the grown-up
     * check is passed for it, or the paywall's RESTORE), a debug row ("set:debug..."), or "paywall"
     * when the paywall just opened (only ever past the check, #32).
     */
    @Volatile var onBilling: ((String) -> Unit)? = null

    /** Called (UI thread, after the tap) with a web address the grown-up check opened: the privacy policy (#138). */
    @Volatile var onLink: ((String) -> Unit)? = null

    /** Called (UI thread) after the player erased their progress from Settings. */
    @Volatile var onProgressReset: (() -> Unit)? = null

    /** Buzzes the phone on big moments (set by the activity). */
    @Volatile var haptics: Haptics? = null

    /** Percent of full game speed (the game-speed assist): the clock ticks the game this much slower. */
    @Volatile var gameSpeed = 100
        private set

    /**
     * Where best-run ghosts are saved (null: no ghosts, e.g. some tests). Set by the activity.
     * Its reads and writes run on its own background thread, never under [lock].
     */
    @Volatile var ghosts: com.jaypetez.byrdman.ui.GhostKeeper? = null

    /** Which run is on: bumped by every new run and by reset, so a ghost loaded late for an old run is dropped. */
    private var runToken = 0

    /** The player's [Game.steps] right after his first tap this run, or -1 before it (for a ghost that arrives late). */
    private var runStartedAt = -1L

    /** Records the stage or daily being played, to save as its ghost if it turns out the best. */
    private var recorder: com.jaypetez.byrdman.core.Recorder? = null

    /** The key the run being played saves its ghost under (null: Endless, no ghost). */
    private var runKey: String? = null

    /** The ghost running alongside this run, or null (none saved, or it finished). */
    private var ghostRun: com.jaypetez.byrdman.ui.GhostRun? = null

    /** Ghosts saved since the view was made (tests wait on it). */
    val ghostsSaved: Int get() = ghosts?.saved ?: 0

    /** Reads the ghost running now, if any (tests), under the game's lock. */
    fun <T> withGhost(block: (com.jaypetez.byrdman.ui.GhostRun?) -> T): T = synchronized(lock) { block(ghostRun) }

    /** True when the last frame drawn showed a ghost (tests). */
    val ghostDrawn: Boolean get() = renderer.ghostDrawn

    /** Tests (#183): the last game frame drew a phase banner (the start card, a clear, GAME OVER). */
    val bannerDrawn: Boolean get() = renderer.bannerDrawn

    /** The licences page the last frame drew (-1: none), and how many of its lines (tests, #137). */
    val licencePageDrawn: Int get() = renderer.licencePageDrawn
    val licenceLinesDrawn: Int get() = renderer.licenceLinesDrawn

    /** The feathers the last game frame drew: not yet found, and found (faint) (tests, batch 27). */
    val feathersDrawn: Int get() = renderer.feathersDrawn
    val foundFeathersDrawn: Int get() = renderer.foundFeathersDrawn

    /** Stage [id]'s card in the last map frame: the feather tier shown (4: every tier done) and its pips lit, or null (tests). */
    fun cardFeathers(id: String): Pair<Int, Int>? = renderer.cardFeathers[id]

    /** World [world]'s bonus card in the last map frame: its title and second line, or null (tests, batch 28). */
    fun bonusCard(world: Int): List<String>? = renderer.bonusCards[world]
    /** How many power-up timer rings the last frame drawn showed (tests). */
    val ringsDrawn: Int get() = renderer.ringsDrawn

    /** The last resume countdown number drawn (#165; tests). */
    val resumeCountdownDrawn: Int get() = renderer.resumeCountdownDrawn

    /** [game] just replaced the last one: start recording it and load its ghost. Call under [lock]. */
    private fun startRun() {
        val g = game
        // No ghost in Endless, Iron or practice (see GhostStore.keyFor).
        runKey = com.jaypetez.byrdman.ui.GhostStore.keyFor(g, menu?.dailyDate ?: com.jaypetez.byrdman.ui.Dates.today())
        recorder = if (runKey != null) com.jaypetez.byrdman.core.Recorder(g) else null
        ghostRun = null
        runStartedAt = -1
        val token = ++runToken
        val key = runKey ?: return
        // GHOST: OFF builds and steps no ghost at all.
        if (!lastSettings.ghost) return
        // A remix ghost only runs on the best's own course: a new course of that length skips the load (and its replay).
        val course = g.course
        if (course != null && menu?.progress?.remix?.ghostWorthLoading(course) == false) return
        // Read (and checked by replaying it) in the background; attached when it arrives.
        ghosts?.load(key) { ghost ->
            if (ghost != null) synchronized(lock) { attachGhost(token, g, ghost) }
        }
    }

    /**
     * A ghost loaded in the background for run [token] arrived. Dropped if that run is over (or
     * progress was reset). If the player has already tapped to start, the ghost is caught up to
     * where lockstep puts it, so it is never out of step: at most a second or so of catching up,
     * since loading takes milliseconds. Call under [lock].
     */
    private fun attachGhost(token: Int, g: Game, ghost: com.jaypetez.byrdman.ui.Ghost) {
        if (token != runToken || game !== g || !lastSettings.ghost) return
        // A remix ghost runs only on its own course (a new course of that length has none).
        if (!com.jaypetez.byrdman.ui.GhostStore.showsOn(ghost, g)) return
        val run = com.jaypetez.byrdman.ui.GhostRun(ghost)
        if (runStartedAt >= 0) {
            // Started long ago (a slow disk): skip this run's ghost rather than freeze to catch up.
            if (g.steps - runStartedAt > MAX_CATCH_UP) return
            run.catchUp(g, runStartedAt)
        }
        if (!run.gone) ghostRun = run
    }

    /** The assist a new game starts with, from the settings. */
    private var assist = Assist.NONE

    /**
     * Sound and music (null: silent). Its methods only post to its own thread, so calling them
     * under [lock] never blocks the game.
     */
    @Volatile var audio: AudioPlayer? = null
        set(value) {
            field = value
            value?.applySettings(lastSettings)
        }

    @Volatile private var lastSettings = Settings()

    /** The phone's Remove animations is on (#208): motion is reduced whatever REDUCED MOTION says. Set by the activity. */
    @Volatile var phoneNoAnimations = false

    /** Puts the last settings into effect again, after [phoneNoAnimations] changed. */
    fun reapplySettings() = applySettings(lastSettings)

    /**
     * Puts [s] into effect: touch, feel, assist and sound. Extra hearts apply from the next game
     * started (Settings says so when opened from a paused run, #192). A slower game speed makes the
     * run on assisted only once it really ticks slowed ([tickGame], #217), not on the setting's tap.
     */
    fun applySettings(s: Settings) = synchronized(lock) {
        touch.slop = baseSlop * s.sensitivity.slopFactor
        touch.mirrored = s.leftHanded
        renderer.screenShake = s.screenShake
        renderer.reducedMotion = s.motionReduced(phoneNoAnimations)
        renderer.textScale = s.textSize.scale
        renderer.leftHanded = s.leftHanded
        renderer.eventDecor = s.eventDecor
        haptics?.enabled = s.haptics
        gameSpeed = s.gameSpeed
        assist = Assist(extraHearts = s.extraHearts, slowed = s.gameSpeed < 100)
        lastSettings = s
        // GHOST: OFF stops the ghost at once (no more stepping); turned on, it shows from the next run.
        if (!s.ghost) ghostRun = null
        audio?.applySettings(s)
    }

    /** Picks the music for what is on screen now (the player ignores a repeat). Call under [lock]. */
    private fun updateMusic() {
        audio?.music(SoundMap.musicFor(menu?.screen, game))
    }

    /**
     * A new stage, daily or Endless game, with the assist from the settings. The daily is the one
     * for the menu's daily date (today without menus), and shows that day's best. [iron] plays a
     * stage's Iron version and [zen] makes Endless a Zen run. Iron ignores the extra-hearts assist
     * (it is always one heart), so only a slower game speed makes an Iron run assisted. A remix
     * ([com.jaypetez.byrdman.core.Remix.STAGE_ID]) plays [remix], its course.
     *
     *
     * Power-ups ([PowerUps]) are on, at the levels bought in the shop, in stages, practice,
     * Endless and Zen; the core turns them off in Iron, the daily and remixes and keeps Endless at standard
     * strength. Without menus (tests and adb straight into a game) a run plays as before them.
     */
    fun newGame(
        stageId: String?,
        seed: Long = seedForTests ?: System.nanoTime(),
        iron: Boolean = false,
        zen: Boolean = false,
        practice: Boolean = false,
        start: Int = 0,
        remix: com.jaypetez.byrdman.core.Remix.Course? = null,
    ): Game {
        val powerUps = menu?.progress?.upgrades?.powerUps() ?: PowerUps.NONE
        // The bird chosen in the shop (batch 32). Endless, the daily, Iron and remixes are ranked:
        // they take none (the core plays the standard bird there whatever it is given).
        val bird = menu?.chosenBird ?: com.jaypetez.byrdman.core.Bird.STANDARD
        return when (stageId) {
            null -> if (zen) Game.zen(seed, assist = assist, powerUps = powerUps, bird = bird) else Game.endless(seed, assist = assist, powerUps = powerUps)
            // A remix has no power-ups (like the daily: its bests are compared per length).
            com.jaypetez.byrdman.core.Remix.STAGE_ID -> Game.remix(requireNotNull(remix) { "a remix needs its course" }, assist = assist)
            Daily.STAGE_ID -> {
                menu?.dailyGame(assist) ?: Game.daily(DailyRecord.seedFor(com.jaypetez.byrdman.ui.Dates.today()), assist = assist)
            }
            else -> when {
                practice -> Game.practice(stageId, start, assist = if (iron) assist.copy(extraHearts = 0) else assist, iron = iron, powerUps = powerUps, bird = bird)
                iron -> Game.stage(stageId, assist = assist.copy(extraHearts = 0), iron = true)
                else -> {
                    // The feather tier this stage is on (batch 27), and the ones of it already found.
                    val (tier, had) = menu?.featherRun(stageId) ?: (0 to 0)
                    Game.stage(stageId, assist = assist, powerUps = powerUps, featherTier = tier, feathersHad = had, bird = bird)
                }
            }
        }
    }

    /**
     * The practice session while a practice run is on (null otherwise): where retries go back to.
     * A death in practice swaps [game] for a fresh copy of its flag at once (see [tickGame]).
     */
    private var practice: com.jaypetez.byrdman.core.Practice? = null

    /** Reads the practice session, if any (tests), under the game's lock. */
    fun <T> withPractice(block: (com.jaypetez.byrdman.core.Practice?) -> T): T = synchronized(lock) { block(practice) }

    /** Practice: play on from [next], a fresh copy of the flag (no respawn delay). Call under [lock]. */
    private fun playFromFlag(next: Game) {
        game = next
        // The flag may have been frozen at full speed: a slowed game still counts (as it would anyway).
        if (lastSettings.gameSpeed < 100) game.markSlowed()
        renderer.reset()
        resetTouch()
    }

    /** Practice: a short note on screen ("Flag set") and the ticks it has left (tests read it). */
    @Volatile var practiceNote: String? = null
        private set
    private var practiceNoteTicks = 0

    private fun notePractice(note: String?) {
        if (note == null) return
        practiceNote = note
        practiceNoteTicks = com.jaypetez.byrdman.ui.PracticeControl.NOTE_TICKS
    }

    /** Keeps the menu's practice state up to date: whether a flag could be dropped now. Call under [lock]. */
    private fun syncPractice() {
        val m = menu ?: return
        // Only the practice pause menu shows the flag button: the look-ahead (#268) plays a copy of
        // the run, so it runs there, not on every tick of play.
        val s = m.screen
        val why = if (s is Screen.Playing && s.paused) practice?.refusal(game) else null
        m.flagAllowed = practice == null || (s is Screen.Playing && s.paused && why == null)
        m.flagNotSafe = why == com.jaypetez.byrdman.core.Practice.NoFlag.NOT_SAFE
        // A finished run (#183): its pause menu has no RESUME.
        m.runOver = game.phase == com.jaypetez.byrdman.core.Phase.GAME_OVER
    }

    /**
     * The guided tutorial, while it runs (0-1 from the menus until the tutorial is done). While it
     * waits on a prompt the game takes no ticks at all; the simulation never knows.
     */
    private var tutorial: Tutorial? = null

    /** The move the tutorial is waiting for right now, or null (tests). */
    val tutorialPrompt: Move? get() = synchronized(lock) { activeTutorial()?.current?.move }

    /** The tutorial's next stop while it runs, or null when there is none (tests). */
    val tutorialNext: Move? get() = synchronized(lock) { activeTutorial()?.let { t -> t.steps.getOrNull(t.index)?.move } }

    /** The prompts shown so far in the running (or last) tutorial, in order (tests). */
    val tutorialShown: List<Move> get() = synchronized(lock) { lastTutorial?.shown?.toList() ?: emptyList() }
    private var lastTutorial: Tutorial? = null

    /** Ticks spent waiting on tutorial prompts, the game held still (tests). */
    @Volatile var tutorialWaitTicks = 0
        private set

    /**
     * The tutorial counts unless the autopilot is playing (demo mode). It stays on after its last
     * stop until the stage ends, so a death can still bring unanswered stops back. Call under [lock].
     */
    private fun activeTutorial(): Tutorial? = tutorial?.takeIf { !autopilotEnabled && !it.skipped }

    /** The skip button shows only while a prompt is waiting (never in demo mode, never after). Call under [lock]. */
    private fun syncSkip() {
        menu?.tutorialOn = activeTutorial()?.waiting == true
        syncPractice()
    }

    /** A new game just started from the menus: runs the tutorial if this is its stage and it isn't done. Call under [lock]. */
    private fun startTutorial(m: Menu) {
        // Never in practice: its prompts are for a first run, and practice records nothing (not even the tutorial's end).
        tutorial = if (game.mode == Mode.STAGE && game.stageId == Tutorial.STAGE && !game.practice && !m.settings.tutorialDone && !autopilotEnabled) {
            Tutorial(game.level.chunkStarts).also { lastTutorial = it }
        } else {
            null
        }
        syncSkip()
    }

    /** The tutorial is over (0-1 finished, or skipped): it won't run again until replayed from Settings. Call under [lock]. */
    private fun endTutorial(m: Menu) {
        tutorial?.let { if (!it.done) it.skip() }
        tutorial = null
        m.tutorialOn = false
        if (!m.settings.tutorialDone) {
            m.updateSettings { it.copy(tutorialDone = true) }
            lastSettings = m.settings
            onSettings?.invoke(m.settings)
        }
    }

    /** Called (game thread) when progress changed and should be saved. */
    @Volatile var onProgress: (() -> Unit)? = null

    private var loop: LoopThread? = null
    /** The finger [touch] follows for swipes (UI thread, and the game thread when a countdown hands one over). */
    @Volatile private var trackedPointer = MotionEvent.INVALID_POINTER_ID

    /**
     * A finger put down on the play area during the resume countdown (#165), and where it is now.
     * If it is still down when the countdown ends, [tickGame] hands it to [touch] as a fresh press,
     * so the ready thumb jumps. A finger held from before the pause is never one of these (#203):
     * pausing forgets this one too ([resetTouch]). Under [lock].
     */
    private var countdownFinger = MotionEvent.INVALID_POINTER_ID
    private var countdownX = 0f
    private var countdownY = 0f

    /** Play stopped or a new game starts: no finger is held any more, the countdown's either. Call under [lock]. */
    private fun resetTouch() {
        touch.reset()
        countdownFinger = MotionEvent.INVALID_POINTER_ID
    }

    /** Follows the first finger put down on the play area (not a button) during the resume countdown. */
    private fun followCountdownFinger(event: MotionEvent): Unit = synchronized(lock) {
        val m = menu ?: return
        val i = event.actionIndex
        when (event.actionMasked) {
            // Only a finger alone on the screen (ACTION_DOWN): one that joins a finger already down,
            // perhaps held since before the pause, is never handed over, so that older finger can't
            // take the jump over when it lifts (#203; review, PR #248).
            MotionEvent.ACTION_DOWN -> {
                countdownFinger = MotionEvent.INVALID_POINTER_ID
                val x = event.getX(i)
                val y = event.getY(i)
                val inCountdown = (m.screen as? Screen.Playing)?.paused == false && m.resumeTicks > 0
                if (inCountdown &&
                    m.buttons(width.toFloat(), height.toFloat()).none { (x to y) in it }
                ) {
                    countdownFinger = event.getPointerId(i)
                    countdownX = x
                    countdownY = y
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val j = if (countdownFinger == MotionEvent.INVALID_POINTER_ID) -1 else event.findPointerIndex(countdownFinger)
                if (j >= 0) {
                    countdownX = event.getX(j)
                    countdownY = event.getY(j)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(i) == countdownFinger) countdownFinger = MotionEvent.INVALID_POINTER_ID
            MotionEvent.ACTION_CANCEL -> countdownFinger = MotionEvent.INVALID_POINTER_ID
        }
    }

    /** One game loop. Each has its own stop flag, so an old loop can never be restarted. */
    private inner class LoopThread : Thread("byrdman-game") {
        @Volatile var running = true
        override fun run() = loop(this)
    }

    init {
        holder.addCallback(this)
        isFocusable = true
        renderer.hudMinUnit = com.jaypetez.byrdman.ui.HudLayout.minUnit(resources.displayMetrics.density)
        setOnApplyWindowInsetsListener { _, insets ->
            applySafeArea(SafeInsets.from(insets))
            insets
        }
    }

    /** Switches to [newGame]. */
    fun setGame(newGame: Game) = synchronized(lock) {
        game = newGame
        practice = if (newGame.practice) com.jaypetez.byrdman.core.Practice(newGame) else null
        autopilot.reset()
        renderer.reset()
        startRun()
    }

    /** Tests (batch 40): the ending panel the last frame drew (-1: none yet). */
    val endingPanelDrawn: Int get() = renderer.ending.lastPanel

    /** Tests (batch 40): the last results drawn said THE END (the credits flight's). */
    val finaleDrawn: Boolean get() = renderer.finaleDrawn

    /** Tests (batch 40): the credits flight's section the last game frame drew (-1: not the credits). */
    val creditsSectionDrawn: Int get() = renderer.creditsSectionDrawn

    /** Reads or pokes the menu safely from another thread (tests use this). */
    fun <T> withMenu(block: (Menu?) -> T): T = synchronized(lock) { block(menu) }

    /** The Android back button. Returns false when there's nowhere to go back to (leave the app). */
    fun back(): Boolean = synchronized(lock) {
        val m = menu ?: return false
        if (m.screen == Screen.Title) return false
        val before = m.screen
        m.back()
        // Back never opens the paywall (#32: only the grown-up check does), but ask the same question as a tap would.
        if (Menu.asksForPrice(before, m.screen)) onBilling?.let { cb -> post { cb("paywall") } }
        // Back on the first ending's panels skips to the credits flight (batch 40): it starts here.
        val s = m.screen
        if (before is Screen.Ending && s is Screen.Playing) startScreenGame(m, s)
        // Paused or unpaused (#203): no finger stays held across it. A finger held through the pause
        // lifts on the pause menu, where the game never sees it, so the next press must be new.
        resetTouch()
        syncPractice()
        true
    }

    /**
     * A key from a keyboard or gamepad (#171; the activity hands every key over, UI thread). Returns
     * true when the game used it. [KeyRouter] decides; this view only says where play is.
     */
    fun gameKey(keyCode: Int, down: Boolean, repeatCount: Int = 0): Boolean = keys.key(AndroidKeys.keyFor(keyCode), down, repeatCount, id = keyCode)

    private val keys = KeyRouter(touch, host = object : KeyRouter.Host {
        override fun where(): KeyRouter.Where = synchronized(lock) {
            val m = menu ?: return KeyRouter.Where.PLAYING
            val s = m.screen
            when {
                s !is Screen.Playing -> KeyRouter.Where.MENUS
                s.paused -> KeyRouter.Where.PAUSED
                m.running -> KeyRouter.Where.PLAYING
                else -> KeyRouter.Where.COUNTDOWN
            }
        }

        override fun wantsBack() = this@GameView.wantsBack()

        override fun back() {
            this@GameView.back()
        }
    })

    /** True while the game itself takes touches (no menu, or a stage on, unpaused and past the resume countdown). */
    private fun playing(): Boolean = synchronized(lock) {
        menu?.running ?: true
    }

    /** The menu screen each finger went down on; a tap counts only if it lifts on the same one (#211). */
    private val menuTaps = MenuTaps()

    /** The app went to the background: pause a running stage, forget half-done confirms, and let go of every finger. */
    fun pauseIfPlaying() = synchronized(lock) {
        val s = menu?.screen
        if (s is Screen.Playing && !s.paused) menu?.press("pause")
        // Coming back must not find a BUY or reset one tap from going through.
        menu?.cancelConfirms()
        resetTouch()
    }

    /**
     * The app is out of sight (the activity stopped: another app, the lock screen): a Full Flight or
     * Support panel the grown-up check opened closes too (#32), so the phone handed back to a child
     * shows no live BUY. Not on pause: Play's purchase sheet pauses the activity without stopping it.
     */
    fun leftApp() = synchronized(lock) {
        menu?.leftApp()
        resetTouch()
    }

    /**
     * The window lost focus (#174): the notification shade, the power menu or an assistant overlay
     * is over the game while the activity stays resumed. A run waits on its pause menu. Unlike
     * [pauseIfPlaying] a half-done confirm stays: the app is still in front.
     */
    fun pauseOnFocusLoss() = synchronized(lock) {
        val s = menu?.screen
        if (s is Screen.Playing && !s.paused) menu?.press("pause")
        resetTouch()
    }

    /**
     * The app went to the background (#163): an Endless run on hold banks its coins so far, so they
     * survive the process being killed there. The run's end pays only the rest. Demo runs earn nothing.
     * Returns true if coins were paid (the caller saves).
     */
    fun bankRunSoFar(): Boolean = synchronized(lock) {
        val m = menu ?: return false
        !autopilotEnabled && m.progress.goals.bankSoFar(game)
    }

    /**
     * The app went to the background (#246): the stage run on hold now (paused, or Settings opened
     * from its pause menu) is kept in the progress saved next, so if Android kills the app the next
     * start plays it on from its last checkpoint; anything else clears what was kept ([ResumeRules.keep]).
     */
    fun keepRunOnHold(): Unit = synchronized(lock) {
        val m = menu ?: return
        m.progress.resume = ResumeRules.keep(
            game, inRun = m.inRun(m.screen), demo = autopilotEnabled, void = m.progress.goals.isVoid(game),
            tutorialFirstRun = ResumeRules.tutorialFirstRun(game.stageId, coaching = tutorial != null, tutorialDone = m.settings.tutorialDone),
        )
    }

    /**
     * A cold start (#246): the stage run kept when the app last went to the background (Android
     * killed it there) is played on from its last checkpoint, on its pause menu, as it was left.
     * What was kept is used up (saved at once), so it is offered once. Nothing happens when the stage
     * can't be played now (Full Flight lapsed) or the run doesn't fit the stage any more (an update
     * changed it). Returns true when the run is back.
     */
    fun resumeHeldRun(): Boolean = synchronized(lock) {
        val m = menu ?: return false
        val point = m.progress.resume ?: return false
        m.progress.resume = null
        onProgress?.invoke()
        val (tier, had) = m.featherRun(point.stageId)
        val g = Game.resume(
            point, assist = assist, powerUps = m.progress.upgrades.powerUps(), featherTier = tier, feathersHad = had, bird = m.chosenBird,
        ) ?: return false
        if (!m.resumeHeldRun(g)) return false
        game = g
        practice = null
        practiceNote = null
        tutorial = null
        renderer.event = m.eventNow()?.event
        autopilot.reset()
        renderer.reset()
        renderer.theme = themeFor(g.stageId)
        resetTouch()
        startRun()
        syncPractice()
        true
    }

    /** A tap on a menu screen (or the pause button). Starts a game when a screen asks for one. */
    private fun menuTap(x: Float, y: Float): Unit = synchronized(lock) {
        val m = menu ?: return
        val before = m.screen
        val id = m.tap(x, y, width.toFloat(), height.toFloat()) ?: return
        // A greyed mode or stage told how to open it (a toast, issue #230): a click says the tap was heard.
        if (id.startsWith(Menu.HINT)) {
            com.jaypetez.byrdman.ui.ButtonText.tapSound(id)?.let { audio?.play(it) }
            return
        }
        val s = m.screen
        // Leaving an Endless run from the pause menu still counts its score.
        if (before is Screen.Playing && before.endless && (id == "quit" || id == "restart")) {
            m.progress.recordEndless(game.recordScore)
            onProgress?.invoke()
        }
        // Leaving any run: an Endless run banks its coins (a stage left part way keeps none); save the stats.
        if (before is Screen.Playing && (id == "quit" || id == "restart")) {
            // A stage run kept on a pause (#246) is gone with it.
            m.progress.resume = null
            // Demo mode (the autopilot) earns nothing.
            if (!autopilotEnabled) m.progress.goals.leftRun(game)
            onProgress?.invoke()
        }
        // Bought or put on something in the shop, chose a bird (#205) or swapped a mission (#156): save it at once.
        if (Menu.savesAtOnce(id)) onProgress?.invoke()
        // Full Flight and the Supporter Pack: buy, restore, the debug switches, and a paywall or
        // the Support screen just opened (it asks for the price again). Handed to the activity
        // after this tap, outside the game's lock.
        val billing = when {
            // BUY on a panel only the grown-up check opens (#32): the purchase starts.
            m.takeBuyRequest() -> "buy"
            m.takeBuyRequest(com.jaypetez.byrdman.billing.SupporterPack.PRODUCT_ID) -> "supporterBuy"
            // Settings' RESTORE PURCHASE, once the grown-up check is passed for it (#32).
            m.takeRestoreRequest() -> "set:restore"
            id.startsWith("set:debug") -> id
            // The paywall's RESTORE (#218): the same as Settings' RESTORE PURCHASE (the paywall is past the check).
            id == "restore" && before is Screen.Paywall -> "set:restore"
            Menu.asksForPrice(before, s) -> "paywall"
            // Support Byrdman just opened (past the grown-up check): it asks for the Supporter Pack's price again.
            s is Screen.Support && before !is Screen.Support -> "support"
            else -> null
        }
        if (billing != null) onBilling?.let { cb -> post { cb(billing) } }
        // The grown-up check was passed for the privacy policy (#138): the activity opens it in a browser.
        m.takeLinkRequest()?.let { url -> onLink?.let { cb -> post { cb(url) } } }
        // Only a waiting prompt has a skip button; anything else reaching here (demo mode) does nothing.
        if (id == "skip" && activeTutorial()?.waiting == true) endTutorial(m)
        // The remix screen's GHOST switch is the same setting as Settings' (saved the same way).
        if (id.startsWith("set:") || id == "remixGhost") {
            applySettings(m.settings)
            onSettings?.invoke(m.settings)
        }
        // The grown-up check erased the progress (#180), and re-armed the tutorial (#201).
        if (m.takeErased()) {
            applySettings(m.settings)
            onSettings?.invoke(m.settings)
            // The game in memory (a paused or finished Endless run) still holds the old best and its
            // score: void its record (#290), or quitting, restarting, dying or leaving the app would
            // write the old best straight back (recordScore is max(best, score)).
            game.voidRecord()
            // Ghosts go with the progress; the run on hold (paused) can't save one any more.
            ghosts?.clear()
            ghostRun = null
            recorder = null
            runToken++
            onProgressReset?.invoke()
        }
        // After any new settings, so turning effects off is silent and turning them on clicks.
        audio?.play(SoundMap.CLICK)
        // Play stopped or a new game starts: no finger is held any more.
        resetTouch()
        // Practice: drop a flag where the run is now, go back to the flag (RETRY, or RETRY on its
        // results), or back to the chosen start.
        val session = practice
        val practiceOutcome = if (session != null && s is Screen.Playing && s.practice && game.practice &&
            game.stageId == s.stageId && game.iron == s.iron && (id != "flag" || (before as? Screen.Playing)?.practice == true)
        ) {
            com.jaypetez.byrdman.ui.PracticeControl.press(id, session, game)
        } else {
            null
        }
        val retried = practiceOutcome != null
        if (practiceOutcome != null) {
            if (practiceOutcome.game !== game) playFromFlag(practiceOutcome.game)
            notePractice(practiceOutcome.note)
        }
        // A RESTART the menu refused (a locked stage) leaves the screen as it was: no new game.
        if (!retried && s is Screen.Playing && !(id == "restart" && s == before) &&
            (id in GAME_STARTS || id.startsWith("stage:") || id.startsWith("bonus:") || id.startsWith("iron:") || id.startsWith("pstart:"))
        ) {
            startScreenGame(m, s)
        }
        // Left the stage: the tutorial stops (it runs again next time, unless it was finished).
        // A screen the menu counts as the same run on hold (Settings from the pause menu, its
        // grown-up checks and its licences) keeps it: the same rule as the menu's (Menu.inRun).
        if (!m.inRun(s)) {
            tutorial = null
            m.tutorialOn = false
        }
        syncPractice()
    }

    /** The taps that start a new game when they land on a run ([Screen.Playing]); the credits flight's (batch 40) too. */
    private val GAME_STARTS = setOf(
        "endless", "zen", "daily", "restart", "again", "remixNew", "remixBest",
        Menu.ENDING_NEXT, Menu.ENDING_SKIP, Menu.MAP_CREDITS,
    )

    /** A new game for the run [s] the menus just opened. Call under [lock]. */
    private fun startScreenGame(m: Menu, s: Screen.Playing) {
        // A new run: whatever was kept from an earlier one on a pause (#246) is over.
        m.progress.resume = null
        run {
            game = when {
                s.stageId != null -> newGame(s.stageId, iron = s.iron, practice = s.practice, start = s.start, remix = s.remix)
                s.zen -> newGame(null, zen = true) // no best: Zen keeps no score
                // Endless plays against the power-up best (the classic one is from other rules).
                else -> newGame(null).also { it.best = if (it.powerUps.on) m.progress.endlessPowerBest else m.progress.endlessBest }
            }
            practice = if (game.practice) com.jaypetez.byrdman.core.Practice(game) else null
            practiceNote = null
            // The run is decorated for the event on as it starts (looks only; the setting can hide it).
            renderer.event = m.eventNow()?.event
            autopilot.reset()
            renderer.reset()
            renderer.theme = if (Mode.ENDLESS == game.mode) com.jaypetez.byrdman.art.TileArt.MEADOW else themeFor(game.stageId)
            startTutorial(m)
            startRun()
        }
    }

    /** The tiles of [stageId]'s world: each world has its own, the Meadow's for any it doesn't name (see [com.jaypetez.byrdman.art.TileArt.forWorld]). */
    private fun themeFor(stageId: String) =
        com.jaypetez.byrdman.art.TileArt.forWorld(com.jaypetez.byrdman.ui.Progress.worldOf(stageId))

    /** This tick's sound effects ([SoundMap.sfxInto]), refilled every tick. */
    private val tickSounds = ArrayList<String>()

    /** The outfit was read on a frame of the run on now (see [drawFrame]), from [outfitMenu]. */
    private var outfitKept = false
    private var outfitMenu: Menu? = null

    /** The outfit the player was last drawn in during a game, or null before any (tests). */
    val drawnOutfit: com.jaypetez.byrdman.ui.Outfit? get() = renderer.lastDrawnOutfit

    /** The bird the player was last drawn as in a game (tests: the birds page's pick reached the game). */
    val drawnBird: com.jaypetez.byrdman.core.Bird? get() = renderer.lastDrawnBird

    /** Stage [id]'s target time as its map card last drew it, or null (tests, #153). */
    fun cardTarget(id: String): String? = renderer.cardTargets[id]

    /** The start card's note in the last game frame, or null (tests: #153's Iron line, #246's resumed line). */
    val readyNoteDrawn: String? get() = renderer.readyNoteDrawn

    /** Reads or pokes the game safely from another thread (tests use this). */
    fun <T> withGame(block: (Game) -> T): T = synchronized(lock) { block(game) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean =
        try {
            handleTouch(event)
        } finally {
            touchEvents++ // only once the event has reached TouchInput
        }

    private fun handleTouch(event: MotionEvent): Boolean {
        val i = event.actionIndex
        // One locked section: the countdown can't end (and hand a finger over) between deciding
        // this event is the menu's and noting it for the countdown (review, PR #248).
        val menuSide = synchronized(lock) {
            val off = !playing()
            if (off) followCountdownFinger(event)
            off
        }
        if (menuSide) {
            // Each finger on its own (#211): a tap is a finger that went down and lifted on this
            // same screen, so a resting thumb doesn't swallow it, and the lift of a finger from
            // the game (the stage just ended under it) is not a tap.
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> menuTaps.firstDown(event.getPointerId(i), synchronized(lock) { MenuTaps.key(menu?.screen) })
                MotionEvent.ACTION_POINTER_DOWN -> menuTaps.down(event.getPointerId(i), synchronized(lock) { MenuTaps.key(menu?.screen) })
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    if (menuTaps.up(event.getPointerId(i), synchronized(lock) { MenuTaps.key(menu?.screen) })) menuTap(event.getX(i), event.getY(i))
                    if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                }
                MotionEvent.ACTION_CANCEL -> menuTaps.clear()
            }
            return true
        }
        menuTaps.clear()
        val masked = event.actionMasked
        if ((masked == MotionEvent.ACTION_DOWN || masked == MotionEvent.ACTION_POINTER_DOWN) && menu != null) {
            // The pause button (and the tutorial's skip) sit on top of the game, for any finger:
            // a second finger on PAUSE pauses, it isn't a jump (#211).
            val x = event.getX(i)
            val y = event.getY(i)
            val button = synchronized(lock) { menu?.buttons(width.toFloat(), height.toFloat())?.firstOrNull { (x to y) in it } }
            if (button != null) {
                menuTap(x, y)
                return true
            }
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                trackedPointer = event.getPointerId(0)
                touch.onDown(event.x, event.y, event.eventTime)
            }
            MotionEvent.ACTION_POINTER_DOWN -> touch.onSecondDown(event.getPointerId(event.actionIndex).toLong())
            MotionEvent.ACTION_MOVE -> {
                val i = event.findPointerIndex(trackedPointer)
                if (i >= 0) touch.onMove(event.getX(i), event.getY(i), event.eventTime)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // The followed finger lifted while another stays down: follow the other one.
                if (event.getPointerId(event.actionIndex) == trackedPointer) {
                    val next = if (event.actionIndex == 0) 1 else 0
                    trackedPointer = event.getPointerId(next)
                    touch.onSwitchFinger(trackedPointer.toLong(), event.getX(next), event.getY(next))
                } else {
                    touch.onSecondUp(event.getPointerId(event.actionIndex).toLong())
                }
            }
            MotionEvent.ACTION_UP -> {
                touch.onUp()
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> touch.onCancel()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        loop = LoopThread().also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceHeight = height
        // The game is landscape only (#136). Should the surface ever come out taller than wide (a
        // large screen that ignored the orientation), a run waits on its pause menu.
        if (height > width) post { pauseIfPlaying() }
    }

    /** The surface's height, for building the backdrop ahead of the frame that needs it. */
    @Volatile private var surfaceHeight = 0

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // The surface must not be drawn on after this returns, so wait for the loop to end.
        val old = loop ?: return
        loop = null
        old.running = false
        var interrupted = false
        while (old.isAlive) {
            try {
                old.join()
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
    }

    /**
     * True when the game stepped on the last tick the loop ran (#170): only then is there motion
     * between two ticks to draw part way. Paused, on a tutorial prompt or in the menus it is false,
     * and the frame shows the last tick as it is. Under [lock].
     */
    private var steppedLastTick = false

    /** Where the last frame drew the bird, blended between ticks (#170; tests). */
    val drawnPlayerX: Float get() = renderer.drawnPlayerX

    /** How far between ticks the last frame was drawn (#170; tests). */
    @Volatile var lastFraction = 1f
        private set

    /**
     * Tests (FeelE2ETest): the wall time the loop has run, and the part of it lost to hitches (each
     * gap between frames past [FrameClock.MAX_STEP_NANOS], which the clock drops on purpose). Ticks
     * over (run - lost) is the game's speed whatever the host's load: a busy emulator hitches, but a
     * game that really runs slow ticks too few times in the time it does count.
     */
    @Volatile var loopNanos = 0L
        private set
    @Volatile var hitchNanos = 0L
        private set

    private fun loop(self: LoopThread) {
        var last = System.nanoTime()
        val clock = FrameClock()
        while (self.running) {
            val now = System.nanoTime()
            val gap = now - last
            clock.add(gap) // after a hitch, don't fast-forward the game
            last = now
            // The game-speed assist stretches each tick: at 70% a tick lasts 1/0.7 as long.
            val tickNanos = FrameClock.tickNanos(Config.TICKS_PER_SECOND, gameSpeed)
            val fraction = synchronized(lock) {
                // Read under the lock, so no clock tick can slip in once a test has taken over.
                if (manualTicks) clock.clear()
                while (clock.takeTick(tickNanos)) tick()
                // Counted with the ticks it made, under the same lock (tests read both together).
                loopNanos += gap
                if (gap > FrameClock.MAX_STEP_NANOS) hitchNanos += gap - FrameClock.MAX_STEP_NANOS
                updateMusic()
                val wants = menu?.let { it.screen != Screen.Title } ?: false
                if (wants != backWanted) {
                    backWanted = wants
                    onBackWanted?.let { cb -> post { cb(wants) } }
                }
                // Build the game's backdrop now if it's new (a new stage, seed or screen height),
                // not inside its first frame. A no-op once it's built.
                if (surfaceHeight > 0) renderer.warm(game, surfaceHeight)
                // Between ticks (#170): how far the time banked is into the next one. Tests stepping
                // by hand, and a game that isn't moving, draw the last tick as it is.
                clock.drawFraction(manualTicks, steppedLastTick, tickNanos)
            }
            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (_: IllegalStateException) {
                null
            }
            if (canvas == null) {
                Thread.sleep(8)
                continue
            }
            try {
                drawFrame(canvas, fraction)
            } finally {
                holder.unlockCanvasAndPost(canvas) // waits for the display: this paces the loop
            }
        }
    }

    /**
     * Draws what is on screen now onto [canvas]: the game, a tutorial prompt, the menus. The loop
     * draws every frame with it; tests draw into a bitmap with it, since a screenshot can't see
     * into a SurfaceView.
     */
    fun drawFrame(canvas: android.graphics.Canvas, fraction: Float = 1f) = synchronized(lock) {
        lastFraction = fraction
        val m = menu
        // Looks only: what the shop says he wears (the classic bird without menus). The outfit only
        // changes on a menu, so in a run the one read as it started stands: reading it walks the shop's
        // lists, which allocates, and the frame must not (#61, as GameHost does since #56).
        val playing = m?.screen is Screen.Playing
        if (!playing || !outfitKept || outfitMenu !== m) renderer.outfit = m?.progress?.wardrobe?.outfit ?: CLASSIC_OUTFIT
        outfitKept = playing
        outfitMenu = m
        val ghost = ghostRun?.takeIf { !it.gone }?.game
        // Practice: the dropped flag is drawn where it stands.
        // Plain floats, not a new Pair each frame (#293).
        val pr = practice
        if (pr != null && pr.flagged && game.practice) renderer.showPracticeFlag(pr.pointX, pr.pointY) else renderer.hidePracticeFlag()
        renderer.practiceNote = if (game.practice) practiceNote else null
        renderer.paused = (m?.screen as? Screen.Playing)?.paused == true
        // One draw list a frame (#30): the game, a tutorial prompt and the menus are recorded, then replayed onto the canvas.
        renderer.onAndroid(canvas) { c ->
            if (m == null || m.screen is Screen.Playing) renderer.draw(c, game, autopilotEnabled, ghost, fraction)
            val prompt = activeTutorial()?.current
            if (prompt != null && (m?.screen as? Screen.Playing)?.paused == false) renderer.drawTutorial(c, prompt, lastSettings.leftHanded)
            if (m != null) renderer.drawMenu(c, m)
        }
    }

    /**
     * The run just finished: keep it as the ghost if it is the best (see [com.jaypetez.byrdman.ui.Ghost]).
     * Demo runs (the autopilot) and assisted runs never become ghosts. Call under [lock].
     */
    private fun saveGhost() {
        val rec = recorder?.takeIf { it.game === game } ?: return
        recorder = null
        ghostRun = null
        val key = runKey ?: return
        val r = game.result ?: return
        if (autopilotEnabled) return
        // A run finished after progress was reset part way is void: it saves no ghost either.
        if (menu?.progress?.goals?.isVoid(game) == true) return
        // Checked, compared and written on the ghost thread, not here.
        ghosts?.save(key, r, rec.replay())
    }

    private companion object {
        /** The most ticks a late-loaded ghost may be caught up by (2 s); later than that it skips this run. */
        const val MAX_CATCH_UP = 120

        /** The classic bird's looks, worn without menus (tests). */
        val CLASSIC_OUTFIT = com.jaypetez.byrdman.ui.Outfit()
    }

    private fun tick() {
        try {
            tickGame()
        } finally {
            syncSkip()
        }
    }

    private fun tickGame() {
        steppedLastTick = false
        val fromTouch = touch.poll(SystemClock.uptimeMillis(), game.lastHeld)
        renderer.onMenuTick()
        // The menus count ticks too: the shop's confirm guard and the grown-up check's wait (no wall clock).
        menu?.tick()
        menu?.let { it.progress.goals.tickToasts(com.jaypetez.byrdman.ui.GoalsLayout.toastShown(it.screen, it.tutorialOn)) }
        if (countdownFinger != MotionEvent.INVALID_POINTER_ID && playing()) {
            // The countdown just ended under a finger put down during it (#165): a fresh press,
            // read from the next tick, so the game sees a new press edge.
            trackedPointer = countdownFinger
            countdownFinger = MotionEvent.INVALID_POINTER_ID
            touch.onDown(countdownX, countdownY, SystemClock.uptimeMillis())
        }
        // The same for a jump key put down during the countdown and still down (#171).
        if (playing()) touch.onCountdownEnded()
        if (!playing()) return
        if (practiceNoteTicks > 0 && --practiceNoteTicks == 0) practiceNote = null
        val tut = activeTutorial()
        // Waiting on a prompt: no tick until the asked-for gesture arrives, which is then this tick's input.
        if (tut != null && !tut.accept(fromTouch, touch.heldAtPoll)) {
            tutorialWaitTicks++
            return
        }
        val input = if (autopilotEnabled) autopilot.decide(game) else fromTouch
        // A tick run slowed makes the run assisted (#217): only this, never a tap on GAME SPEED while paused.
        if (gameSpeed < 100) game.markSlowed()
        val rec = recorder
        if (rec != null && rec.game === game) rec.step(input) else game.step(input)
        if (runStartedAt < 0 && GameEvent.STARTED in game.events) runStartedAt = game.steps
        // The ghost keeps its own timeline (it doesn't wait while the player respawns); it only
        // vanishes once it finishes or runs out of inputs. It never touches the player's game.
        ghostRun?.let { gr ->
            gr.follow(game)
            if (gr.gone) ghostRun = null
        }
        tut?.check(game)
        lastInput = input
        inputsTaken++
        // Into a list kept for it, by index: every tick, so nothing is made (#61).
        audio?.let { a ->
            SoundMap.sfxInto(game.events, game.phase, tickSounds)
            for (i in 0 until tickSounds.size) a.play(tickSounds[i])
        }
        renderer.onTick(game, ghostRun?.takeIf { !it.gone }?.game)
        steppedLastTick = true
        HapticMap.buzzFor(game.events)?.let { haptics?.play(it) }
        if (GameEvent.DIED in game.events || GameEvent.FINISHED in game.events) onRunEnded?.invoke(game)
        // Practice: a death goes straight back to the flag. It records nothing, so nothing else is left to do.
        val session = practice
        if (session != null && game.practice && session.died(game)) {
            playFromFlag(session.retry(afterDeath = true))
            return
        }
        if (GameEvent.FINISHED in game.events) saveGhost()
        val m = menu ?: return
        val r = game.result
        if (GameEvent.FINISHED in game.events && r != null) {
            resetTouch()
            // Finishing 0-1 completes the tutorial (not when the autopilot played it).
            if (tutorial != null && !autopilotEnabled) endTutorial(m)
            tutorial = null
            m.tutorialOn = false
            m.finishedRun(game, demo = autopilotEnabled, practiceDeaths = practice?.takeIf { game.practice }?.deaths ?: 0)
            // Finished: nothing is left to play on (#246).
            m.progress.resume = null
            onProgress?.invoke()
        }
        if (game.mode == Mode.ENDLESS && game.phase == Phase.GAME_OVER && GameEvent.DIED in game.events) {
            m.progress.recordEndless(game.best)
            onProgress?.invoke()
        }
        // Stats, missions, coins and achievements (after the stars above, which badges read).
        // Demo mode (the autopilot) records nothing, like the tutorial.
        if (!autopilotEnabled && m.progress.goals.record(game.events, game, m.progress)) onProgress?.invoke()
    }
}
