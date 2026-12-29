package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.FrameClock
import com.jaypetez.byrdman.GameKey
import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.KeyInput
import com.jaypetez.byrdman.KeyRouter
import com.jaypetez.byrdman.MenuTaps
import com.jaypetez.byrdman.TouchInput
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Practice
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.ImageLoader
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.ui.ButtonText
import com.jaypetez.byrdman.ui.Dates
import com.jaypetez.byrdman.ui.EndlessBests
import com.jaypetez.byrdman.ui.GhostStore
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.PracticeControl
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.ResumeRules
import com.jaypetez.byrdman.ui.SafeArea
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.TouchTargets
import com.jaypetez.byrdman.ui.Tutorial
import com.jaypetez.byrdman.ui.Viewport
import com.jaypetez.byrdman.ui.WindowControls
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The game as a platform shell runs it, minus the platform (#33): the menus, the run being played,
 * touches, the fixed-step clock and the frame's layout in the window (decision 14 of #25). The iOS app
 * holds one and calls it from its main thread only: [frame] once per display refresh, the touch
 * calls as touches arrive, the lifecycle calls as the scene changes. It is single-threaded (no locks).
 *
 * It follows Android's `GameView` rule for rule (the same menu taps, run starts, tutorial, practice
 * flags, results, saves on the same events), so both phones play the same game. The store is
 * [HostBilling]'s (#35), and the best-run ghosts [HostGhosts]' (#110). Sound and haptics (#36) are chosen
 * here as Android's GameView chooses them ([cues], [music]); the app only plays them.
 *
 * The frame is laid out from the window's size every frame: 4:3 to 21:9 fills the window; a taller
 * window shows the game in a 4:3 band with bars above and below, a wider one in a 21:9 band with bars
 * at the sides ([Viewport]). Touches and the safe area are moved into the band.
 */
class GameHost(images: ImageLoader, val menu: Menu) {
    val renderer = GameRenderer(images)
    var game: Game = Game.endless(1)
        private set
    private val autopilot = Autopilot()
    private val touch = TouchInput(slop = 24f)
    private val menuTaps = MenuTaps()
    private val clock = FrameClock()

    /** The frame's draw list: the game laid out in its band, then the bars. */
    val canvas = Canvas()

    /** The effects and the buzz asked for since the shell last took them (#36). */
    val cues = HostCues().also { it.hapticsOn = menu.settings.haptics }

    /** The autopilot plays (tests and the frame-time runs; the menus still work). */
    var autopilotEnabled = false

    /**
     * Ticks per game tick of the clock: 1 normally. Tests and CI speed a run up with more (the sim
     * still steps whole ticks, deterministically).
     */
    var speed = 1

    /** Called when progress changed and should be saved. */
    var onProgress: () -> Unit = {}

    /** Called when the settings changed and should be saved. */
    var onSettings: (Settings) -> Unit = {}

    /** Called with a web address the grown-up check opened (the privacy policy). */
    var onLink: (String) -> Unit = {}

    /** Called with Full Flight's requests: "buy", "set:restore", "paywall" ([HostBilling] takes them, #35). */
    var onBilling: (String) -> Unit = {}

    /** Called after the player erased their progress from Settings. */
    var onProgressReset: () -> Unit = {}

    /** Best-run ghosts (#110), or null for none. Set before the first run. */
    var ghosts: HostGhosts? = null

    private var lastSettings = menu.settings

    /**
     * The phone asks for less motion (iOS's Reduce Motion, #99; Android's Remove animations, #208): motion is
     * reduced whatever REDUCED MOTION says, and the Settings row says why. It can change while the game runs;
     * it is never saved. (A first launch also turns the player's own switch on from it, and that is saved: #146.)
     */
    var phoneNoAnimations = false
        set(v) {
            if (field == v) return
            field = v
            applySettings(lastSettings)
        }
    private var assist = Assist.NONE
    private var gameSpeed = 100
    private var baseSlop = 24f
    private var practice: Practice? = null
    private var practiceNote: String? = null
    private var practiceNoteTicks = 0
    private var tutorial: Tutorial? = null
    private var steppedLastTick = false
    private var lastNanos = -1L

    /** Ticks the game has taken (tests). */
    var ticks = 0L
        private set

    /** Runs started since this host was made: a resize or a pause never starts one (tests). */
    var runsStarted = 0
        private set

    // The window and the game's band in it, in pixels.
    var windowWidth = 0
        private set
    var windowHeight = 0
        private set
    var bandLeft = 0f
        private set
    var bandTop = 0f
        private set
    var bandWidth = 0f
        private set
    var bandHeight = 0f
        private set
    /**
     * How much the band is shrunk to fit the window (1 unless the window is smaller than the game's
     * minimum, [Viewport.MIN_WIDTH_PT] x [Viewport.MIN_HEIGHT_PT]). The band and its bars are laid out in
     * a window 1/[bandScale] times this one's size, then drawn [bandScale] times their size, so a narrow
     * window shows the whole minimum layout smaller instead of overlapping HUD columns. [bandLeft],
     * [bandTop], [bandWidth] and [bandHeight] are in those laid-out pixels.
     */
    var bandScale = 1f
        private set
    private var windowSafe = SafeArea.NONE
    private var windowControls = WindowControls.NONE
    private var density = 2f

    init {
        menu.hudMinUnit = renderer.hudMinUnit
        menu.phoneNoAnimations = { phoneNoAnimations }
        applySettings(menu.settings)
    }

    // ------------------------------------------------------------------ layout

    /**
     * The window is [w] × [h] pixels at [scale] pixels a point, with the system's safe insets in pixels
     * and the window's own [controls] (iPadOS 26's close, minimise and full-screen buttons, #157), if any.
     * Call before each frame (it is cheap when nothing changed): the layout follows the window.
     */
    fun layout(
        w: Int, h: Int, scale: Float, safeLeft: Float = 0f, safeTop: Float = 0f, safeRight: Float = 0f, safeBottom: Float = 0f,
        controls: WindowControls = WindowControls.NONE,
    ) {
        val newSafe = if (safeLeft == windowSafe.left && safeTop == windowSafe.top && safeRight == windowSafe.right && safeBottom == windowSafe.bottom) windowSafe
        else SafeArea(safeLeft, safeTop, safeRight, safeBottom)
        if (w == windowWidth && h == windowHeight && scale == density && newSafe === windowSafe && controls == windowControls) return
        windowWidth = w
        windowHeight = h
        density = scale
        windowSafe = newSafe
        windowControls = controls
        bandScale = minOf(1f, w / (Viewport.MIN_WIDTH_PT * scale), h / (Viewport.MIN_HEIGHT_PT * scale))
        val fw = w / bandScale
        val fh = h / bandScale
        val safeLeft = safeLeft / bandScale
        val safeTop = safeTop / bandScale
        val safeRight = safeRight / bandScale
        val safeBottom = safeBottom / bandScale
        bandWidth = Viewport.gameWidth(fw, fh)
        bandHeight = Viewport.gameHeight(fw, fh)
        bandLeft = ((fw - bandWidth) / 2f)
        bandTop = ((fh - bandHeight) / 2f)
        // The safe insets that reach into the band, measured from its edges.
        val safe = SafeArea(
            left = maxOf(0f, safeLeft - bandLeft),
            top = maxOf(0f, safeTop - bandTop),
            right = maxOf(0f, safeRight - (fw - bandLeft - bandWidth)),
            bottom = maxOf(0f, safeBottom - (fh - bandTop - bandHeight)),
        ).let { controls.clear(it, bandLeft, bandTop, bandWidth, bandHeight, bandScale) }
        renderer.safe = safe
        menu.safe = safe
        val unit = HudLayout.minUnit(scale)
        renderer.hudMinUnit = unit
        menu.hudMinUnit = unit
        menu.minTouchPx = TouchTargets.MIN_DP * scale
        baseSlop = 10f * scale
        touch.slop = baseSlop * lastSettings.sensitivity.slopFactor
    }

    // ------------------------------------------------------------------ the frame

    /**
     * One display refresh at [nanos] (a monotonic clock): the clock's whole ticks are played, then the
     * frame is recorded into [canvas]. Returns how far between ticks it was drawn.
     */
    fun frame(nanos: Long): Float {
        val gap = if (lastNanos < 0) 0L else nanos - lastNanos
        lastNanos = nanos
        if (inputSeen) {
            inputSeen = false
            idleFromNanos = nanos
        }
        keepAwake = nanos - idleFromNanos < KEEP_AWAKE_IDLE_MS * 1_000_000L
        clock.add(gap)
        val tickNanos = FrameClock.tickNanos(Config.TICKS_PER_SECOND, gameSpeed)
        val nowMs = nanos / 1_000_000L
        while (clock.takeTick(tickNanos)) for (k in 0 until speed) tick(nowMs)
        if (bandHeight > 0f) renderer.warm(game, canvasPixels(bandHeight))
        val fraction = clock.drawFraction(false, steppedLastTick, tickNanos)
        draw(fraction)
        return fraction
    }

    /** Plays [n] ticks at once, as the clock would (tests). */
    fun step(n: Int, nowMs: Long = 0L) {
        for (k in 0 until n) tick(nowMs)
    }

    // The first frame counts as input: the player just opened the game.
    private var inputSeen = true
    private var idleFromNanos = 0L

    /**
     * Whether the screen should be kept on (#98, Android's rule from #223): tutorial prompts, the ending
     * panels, the hands-free credits flight, results and the paywall all go untouched for longer than a
     * phone's screen timeout. After [KEEP_AWAKE_IDLE_MS] with no input at all it is false, and the phone's
     * own timeout takes over. Set by [frame]; the app copies it to the system after each one.
     */
    var keepAwake = true
        private set

    /** Any touch or key, one the game has no use for too: the keep-awake time starts again at the next frame. */
    fun noteInput() {
        inputSeen = true
    }

    /**
     * A stick at ([x], [y]), one the game has no use for too: input once it is past the press point. A worn
     * stick reports small moves for ever with nobody there.
     */
    fun noteStick(x: Float, y: Float) {
        if (abs(x) > KeyInput.STICK_PRESS || abs(y) > KeyInput.STICK_PRESS) noteInput()
    }

    private var outfitKept = false
    private val barPaint = Paint()
    private val edgePaint = Paint()

    /**
     * The whole pixels that cover a band [size] long: rounded up, or a shrunk band ([bandScale]) stops short of
     * the window's last pixel (every iPhone's right edge, #187). What reaches past the band is under the bars,
     * or off the window. The hundredth is float error, not a part of a pixel.
     */
    private fun canvasPixels(size: Float): Int = maxOf(1, ceil(size - 0.01f).toInt())

    /** Records the frame: the game, a tutorial prompt and the menus in the band, then the bars. */
    fun draw(fraction: Float = 1f) {
        canvas.begin(canvasPixels(bandWidth), canvasPixels(bandHeight))
        val m = menu
        // The outfit only changes on a menu: in a run the one read as it started stands (reading it walks
        // the shop's lists, which allocates, and the frame must not).
        val playing = m.screen is Screen.Playing
        if (!playing || !outfitKept) renderer.outfit = m.progress.wardrobe.outfit
        outfitKept = playing
        val pr = practice
        if (pr != null && pr.flagged && game.practice) renderer.showPracticeFlag(pr.pointX, pr.pointY) else renderer.hidePracticeFlag()
        renderer.practiceNote = if (game.practice) practiceNote else null
        renderer.paused = (m.screen as? Screen.Playing)?.paused == true
        renderer.touchButtonsHidden = touchButtonsHidden
        if (m.screen is Screen.Playing) renderer.draw(canvas, game, autopilotEnabled, ghosts?.game, fraction)
        val prompt = activeTutorial()?.current
        if (prompt != null && (m.screen as? Screen.Playing)?.paused == false) renderer.drawTutorial(canvas, prompt, lastSettings.leftHanded)
        renderer.drawMenu(canvas, m)
        drawBars()
    }

    /** The bars round the band (none when the window's shape is between 4:3 and 21:9), in the run's colours. */
    private fun drawBars() {
        if (bandLeft <= 0f && bandTop <= 0f) return
        val sky = if (menu.screen is Screen.Playing) renderer.look.let { com.jaypetez.byrdman.art.StageLooks.sky(it.time).top } else TITLE_BAR
        barPaint.color = Color.rgb(Color.red(sky) / 3, Color.green(sky) / 3, Color.blue(sky) / 3)
        edgePaint.color = Color.rgb(Color.red(sky) / 2 + 40, Color.green(sky) / 2 + 40, Color.blue(sky) / 2 + 40)
        val w = bandWidth
        val h = bandHeight
        val edge = maxOf(2f, density)
        if (bandTop > 0f) {
            canvas.drawRect(-bandLeft, -bandTop, w + bandLeft, 0f, barPaint)
            canvas.drawRect(-bandLeft, h, w + bandLeft, h + bandTop + 1f, barPaint)
            canvas.drawRect(0f, -edge, w, 0f, edgePaint)
            canvas.drawRect(0f, h, w, h + edge, edgePaint)
        }
        if (bandLeft > 0f) {
            canvas.drawRect(-bandLeft, -bandTop, 0f, h + bandTop, barPaint)
            canvas.drawRect(w, -bandTop, w + bandLeft + 1f, h + bandTop, barPaint)
            canvas.drawRect(-edge, 0f, 0f, h, edgePaint)
            canvas.drawRect(w, 0f, w + edge, h, edgePaint)
        }
    }

    // ------------------------------------------------------------------ settings

    /** Puts [s] into effect: touch, assist, looks. */
    fun applySettings(s: Settings) {
        touch.slop = baseSlop * s.sensitivity.slopFactor
        touch.mirrored = s.leftHanded
        renderer.screenShake = s.screenShake
        renderer.reducedMotion = s.motionReduced(phoneNoAnimations)
        renderer.textScale = s.textSize.scale
        renderer.leftHanded = s.leftHanded
        renderer.eventDecor = s.eventDecor
        gameSpeed = s.gameSpeed
        assist = Assist(extraHearts = s.extraHearts, slowed = s.gameSpeed < 100)
        cues.hapticsOn = s.haptics
        lastSettings = s
        if (!s.ghost) ghosts?.hide()
    }

    // ------------------------------------------------------------------ runs

    /** A new game for a stage, the daily, Endless or Zen, with the settings' assist (GameView.newGame). */
    fun newGame(
        stageId: String?,
        seed: Long,
        iron: Boolean = false,
        zen: Boolean = false,
        practice: Boolean = false,
        start: Int = 0,
        remix: Remix.Course? = null,
    ): Game {
        val powerUps = menu.progress.upgrades.powerUps()
        val bird = menu.chosenBird
        return when (stageId) {
            null -> if (zen) Game.zen(seed, assist = assist, powerUps = powerUps, bird = bird) else Game.endless(seed, assist = assist, powerUps = powerUps)
            Remix.STAGE_ID -> Game.remix(requireNotNull(remix) { "a remix needs its course" }, assist = assist)
            Daily.STAGE_ID -> menu.dailyGame(assist)
            else -> when {
                practice -> Game.practice(stageId, start, assist = if (iron) assist.copy(extraHearts = 0) else assist, iron = iron, powerUps = powerUps, bird = bird)
                iron -> Game.stage(stageId, assist = assist.copy(extraHearts = 0), iron = true)
                else -> {
                    val (tier, had) = menu.featherRun(stageId)
                    Game.stage(stageId, assist = assist, powerUps = powerUps, featherTier = tier, feathersHad = had, bird = bird)
                }
            }
        }
    }

    /** The seed for Endless and Zen runs: the clock's, as on Android (tests may fix it). */
    var seedSource: () -> Long = { lastNanos }

    private fun startScreenGame(m: Menu, s: Screen.Playing) {
        m.progress.resume = null
        replay = null
        game = when {
            s.stageId != null -> newGame(s.stageId, seedSource(), iron = s.iron, practice = s.practice, start = s.start, remix = s.remix)
            s.zen -> newGame(null, seedSource(), zen = true)
            else -> newGame(null, seedSource()).also { it.best = if (it.powerUps.on) m.progress.endlessPowerBest else m.progress.endlessBest }
        }
        practice = if (game.practice) Practice(game) else null
        practiceNote = null
        renderer.event = m.eventNow()?.event
        autopilot.reset()
        renderer.reset()
        renderer.theme = if (Mode.ENDLESS == game.mode) TileArt.MEADOW else themeFor(game.stageId)
        startTutorial(m)
        beginGhosts(m)
        runsStarted++
    }

    /** [game] is a new run: it is recorded, and its ghost loaded (GameView.startRun). */
    private fun beginGhosts(m: Menu) {
        val g = ghosts ?: return
        // A remix ghost only runs on its best's own course: a new course of that length skips the load.
        val show = lastSettings.ghost && game.course?.let { m.progress.remix.ghostWorthLoading(it) } != false
        g.begin(game, GhostStore.keyFor(game, m.dailyDate), show)
    }

    private fun themeFor(stageId: String) = TileArt.forWorld(Progress.worldOf(stageId))

    /**
     * Tests and the frame-time runs only (the iOS app's TEST_HOOKS builds, as Android's DevLaunch): stage
     * [id] starts straight away, past the menus and any lock; with [toBoss] the autopilot plays it (no
     * drawing) until its boss is fighting, so the timing starts on the busiest frames.
     */
    fun startStage(id: String, toBoss: Boolean = false) {
        val m = menu
        m.playForTest(id)
        val s = m.screen as Screen.Playing
        startScreenGame(m, s)
        if (toBoss) {
            ghosts?.forget() // the bot's ticks below aren't recorded
            val bot = Autopilot()
            var n = 0
            while (!(game.boss != null && game.enemyShots.isNotEmpty()) && n++ < 60 * 300 && game.phase != Phase.FINISHED) game.step(bot.decide(game))
            renderer.reset()
        }
    }

    /**
     * The frame-time runs' stage, its inputs worked out first (#33): plays [ticks] ticks of [id] with the
     * autopilot, off screen, noting each input, then starts the same stage again and plays those inputs
     * back. The sim is deterministic, so the run is the autopilot's, but the frames measured run only the
     * host, the sim and the renderer: the autopilot's look-ahead (its own allocation) is out of them, as a
     * player's touches would be.
     */
    fun startStageReplayed(id: String, toBoss: Boolean, ticks: Int) {
        startStage(id, toBoss)
        val bot = Autopilot()
        val codes = ByteArray(ticks)
        for (i in 0 until ticks) {
            if (game.phase == Phase.FINISHED) break
            val input = bot.decide(game)
            codes[i] = input.code.toByte()
            game.step(input)
        }
        startStage(id, toBoss)
        ghosts?.forget() // not a person's run
        replay = codes
        replayAt = 0
    }

    private var replay: ByteArray? = null
    private var replayAt = 0
    private val inputsByCode = Array(8) { Input.fromCode(it) }

    /** The next replayed input, or null when no replay is running. */
    private fun replayed(): Input? {
        val r = replay ?: return null
        return if (replayAt < r.size) inputsByCode[r[replayAt++].toInt()] else Input.NONE
    }

    private fun playFromFlag(next: Game) {
        game = next
        if (lastSettings.gameSpeed < 100) game.markSlowed()
        renderer.reset()
        touch.reset()
    }

    private fun notePractice(note: String?) {
        if (note == null) return
        practiceNote = note
        practiceNoteTicks = PracticeControl.NOTE_TICKS
    }

    private fun syncPractice() {
        val m = menu
        val s = m.screen
        val why = if (s is Screen.Playing && s.paused) practice?.refusal(game) else null
        m.flagAllowed = practice == null || (s is Screen.Playing && s.paused && why == null)
        m.flagNotSafe = why == Practice.NoFlag.NOT_SAFE
        m.runOver = game.phase == Phase.GAME_OVER
    }

    private fun activeTutorial(): Tutorial? = tutorial?.takeIf { !autopilotEnabled && !it.skipped }

    private fun syncSkip() {
        menu.tutorialOn = activeTutorial()?.waiting == true
        syncPractice()
    }

    private fun startTutorial(m: Menu) {
        tutorial = if (game.mode == Mode.STAGE && game.stageId == Tutorial.STAGE && !game.practice && !m.settings.tutorialDone && !autopilotEnabled) {
            Tutorial(game.level.chunkStarts)
        } else {
            null
        }
        syncSkip()
    }

    private fun endTutorial(m: Menu) {
        tutorial?.let { if (!it.done) it.skip() }
        tutorial = null
        m.tutorialOn = false
        if (!m.settings.tutorialDone) {
            m.updateSettings { it.copy(tutorialDone = true) }
            lastSettings = m.settings
            onSettings(m.settings)
        }
    }

    // ------------------------------------------------------------------ taps and touches

    private val GAME_STARTS = setOf(
        "endless", "zen", "daily", "restart", "again", "remixNew", "remixBest",
        Menu.ENDING_NEXT, Menu.ENDING_SKIP, Menu.MAP_CREDITS,
    )

    /** A tap at ([x], [y]) in band pixels on a menu screen or the pause button (GameView.menuTap). */
    fun menuTap(x: Float, y: Float) {
        val m = menu
        val before = m.screen
        val id = m.tap(x, y, bandWidth, bandHeight) ?: return
        press(m, before, id)
    }

    /** What a tap on button [id] does (tests press buttons by id through this too). */
    fun pressId(id: String) {
        val before = menu.screen
        menu.press(id)
        press(menu, before, id)
    }

    private fun press(m: Menu, before: Screen, id: String) {
        if (id.startsWith(Menu.HINT)) {
            ButtonText.tapSound(id)?.let(cues::addSound)
            return
        }
        val s = m.screen
        if (before is Screen.Playing && before.endless && (id == "quit" || id == "restart")) {
            m.progress.recordEndless(game.recordScore)
            onProgress()
        }
        if (before is Screen.Playing && (id == "quit" || id == "restart")) {
            m.progress.resume = null
            if (!autopilotEnabled) m.progress.goals.leftRun(game)
            onProgress()
        }
        if (Menu.savesAtOnce(id)) onProgress()
        val billing = when {
            m.takeBuyRequest() -> "buy"
            m.takeBuyRequest(com.jaypetez.byrdman.billing.SupporterPack.PRODUCT_ID) -> "supporterBuy"
            m.takeRestoreRequest() -> "set:restore"
            id == "restore" && before is Screen.Paywall -> "set:restore"
            Menu.asksForPrice(before, s) -> "paywall"
            else -> null
        }
        if (billing != null) onBilling(billing)
        m.takeLinkRequest()?.let { onLink(it) }
        if (id == "skip" && activeTutorial()?.waiting == true) endTutorial(m)
        if (id.startsWith("set:") || id == "remixGhost") {
            applySettings(m.settings)
            onSettings(m.settings)
        }
        if (m.takeErased()) {
            applySettings(m.settings)
            onSettings(m.settings)
            game.voidRecord()
            ghosts?.clear()
            onProgressReset()
        }
        // After any new settings, so turning effects off is silent and turning them on clicks (as on Android).
        cues.addSound(SoundMap.CLICK)
        touch.reset()
        val session = practice
        val practiceOutcome = if (session != null && s is Screen.Playing && s.practice && game.practice &&
            game.stageId == s.stageId && game.iron == s.iron && (id != "flag" || (before as? Screen.Playing)?.practice == true)
        ) {
            PracticeControl.press(id, session, game)
        } else {
            null
        }
        val retried = practiceOutcome != null
        if (practiceOutcome != null) {
            if (practiceOutcome.game !== game) playFromFlag(practiceOutcome.game)
            notePractice(practiceOutcome.note)
        }
        if (!retried && s is Screen.Playing && !(id == "restart" && s == before) &&
            (id in GAME_STARTS || id.startsWith("stage:") || id.startsWith("bonus:") || id.startsWith("iron:") || id.startsWith("pstart:"))
        ) {
            startScreenGame(m, s)
        }
        if (!m.inRun(s)) {
            tutorial = null
            m.tutorialOn = false
        }
        syncPractice()
    }

    /** Fingers down now, by the platform's id for each (UITouch's). */
    private var fingers = LongArray(8)

    /** Where each of [fingers] is, in the band. */
    private var fingerX = FloatArray(8)
    private var fingerY = FloatArray(8)
    private var fingerCount = 0
    private var tracked = NO_FINGER
    private var countdownFinger = NO_FINGER
    private var countdownX = 0f
    private var countdownY = 0f

    private fun fingerIndex(id: Long): Int {
        for (i in 0 until fingerCount) if (fingers[i] == id) return i
        return -1
    }

    private fun forgetFinger(id: Long) {
        val i = fingerIndex(id)
        if (i < 0) return
        val end = --fingerCount
        fingers[i] = fingers[end]
        fingerX[i] = fingerX[end]
        fingerY[i] = fingerY[end]
    }

    /** Finger [id] lifted (or was cancelled) while another stays down: if it was the followed one, follow the other from where that is (#197). */
    private fun oneFingerGone(id: Long, lifted: Boolean) {
        if (id == tracked) {
            tracked = fingers[0]
            touch.onSwitchFinger(tracked, fingerX[0], fingerY[0], lifted)
        } else {
            touch.onSecondUp(id)
        }
    }

    private fun bandX(x: Float) = x / bandScale - bandLeft
    private fun bandY(y: Float) = y / bandScale - bandTop

    /** Where the band's pixel (0, 0) is in the window, in window pixels. */
    val bandOriginX: Float get() = bandLeft * bandScale
    val bandOriginY: Float get() = bandTop * bandScale

    /** A finger [id] touched down at window pixel ([wx], [wy]) at [timeMs] (monotonic). */
    fun touchDown(id: Long, wx: Float, wy: Float, timeMs: Long) {
        val x = bandX(wx)
        val y = bandY(wy)
        val first = fingerCount == 0
        noteInput()
        touchButtonsHidden = false
        if (fingerIndex(id) < 0) {
            if (fingerCount == fingers.size) {
                fingers = fingers.copyOf(fingerCount * 2)
                fingerX = fingerX.copyOf(fingerCount * 2)
                fingerY = fingerY.copyOf(fingerCount * 2)
            }
            fingers[fingerCount++] = id
        }
        fingerIndex(id).let { fingerX[it] = x; fingerY[it] = y }
        val m = menu
        if (!m.running) {
            if (first) {
                countdownFinger = NO_FINGER
                val inCountdown = (m.screen as? Screen.Playing)?.paused == false && m.resumeTicks > 0
                if (inCountdown && m.buttons(bandWidth, bandHeight).none { (x to y) in it }) {
                    countdownFinger = id
                    countdownX = x
                    countdownY = y
                }
                menuTaps.firstDown(id.toInt(), MenuTaps.key(m.screen))
            } else {
                menuTaps.down(id.toInt(), MenuTaps.key(m.screen))
            }
            return
        }
        menuTaps.clear()
        val button = m.buttons(bandWidth, bandHeight).firstOrNull { (x to y) in it }
        if (button != null) {
            menuTap(x, y)
            return
        }
        if (first) {
            tracked = id
            touch.onDown(x, y, timeMs)
        } else {
            touch.onSecondDown(id)
        }
    }

    fun touchMove(id: Long, wx: Float, wy: Float, timeMs: Long) {
        noteInput()
        val x = bandX(wx)
        val y = bandY(wy)
        fingerIndex(id).let { if (it >= 0) { fingerX[it] = x; fingerY[it] = y } }
        if (!menu.running) {
            if (id == countdownFinger) {
                countdownX = x
                countdownY = y
            }
            return
        }
        if (id == tracked) touch.onMove(x, y, timeMs)
    }

    fun touchUp(id: Long, wx: Float, wy: Float) {
        noteInput()
        val x = bandX(wx)
        val y = bandY(wy)
        forgetFinger(id)
        val last = fingerCount == 0
        if (!menu.running) {
            if (id == countdownFinger) countdownFinger = NO_FINGER
            if (menuTaps.up(id.toInt(), MenuTaps.key(menu.screen))) menuTap(x, y)
            return
        }
        if (last) {
            touch.onUp()
            tracked = NO_FINGER
        } else {
            oneFingerGone(id, lifted = true)
        }
    }

    fun touchCancel(id: Long) {
        forgetFinger(id)
        menuTaps.clear()
        countdownFinger = NO_FINGER
        if (fingerCount == 0) {
            touch.onCancel()
            tracked = NO_FINGER
        } else if (menu.running) {
            oneFingerGone(id, lifted = false)
        }
    }

    private fun resetTouch() {
        touch.reset()
        countdownFinger = NO_FINGER
    }

    // ------------------------------------------------------------------ keyboards and controllers (#37)

    private val keyRouter = KeyRouter(touch, object : KeyRouter.Host {
        override fun where(): KeyRouter.Where {
            val m = menu
            val s = m.screen
            return when {
                s !is Screen.Playing -> KeyRouter.Where.MENUS
                s.paused -> KeyRouter.Where.PAUSED
                m.running -> KeyRouter.Where.PLAYING
                else -> KeyRouter.Where.COUNTDOWN
            }
        }

        override fun wantsBack() = menu.screen != Screen.Title

        override fun back() {
            this@GameHost.back()
        }
    })

    /** Keys from the keyboard and every controller, merged as Android's system would ([KeyInput]). */
    val keys = KeyInput(keyRouter) { back() }

    /**
     * A keyboard or controller is in use: an unpaused run's touch buttons are hidden until the next touch
     * (issue #37; a trackpad or mouse click is a touch too).
     */
    var touchButtonsHidden = false
        private set

    /** A hardware keyboard's key [key] went down or up (GCKeyboard or UIKit's presses: both may report one key). */
    fun keyboardKey(key: GameKey, down: Boolean): Boolean {
        noteInput()
        if (down) touchButtonsHidden = true
        return keys.key(key, KEYBOARD, down)
    }

    /** Controller [slot]'s button or D-pad [key] went down or up. */
    fun controllerKey(slot: Int, key: GameKey, down: Boolean): Boolean {
        noteInput()
        if (down) touchButtonsHidden = true
        return keys.key(key, buttonsSource(slot), down)
    }

    /** Controller [slot]'s left stick is at ([x], [y]), y up. */
    fun controllerStick(slot: Int, x: Float, y: Float) {
        noteStick(x, y)
        if (x > KeyInput.STICK_PRESS || y > KeyInput.STICK_PRESS || -y > KeyInput.STICK_PRESS) touchButtonsHidden = true
        keys.stick(stickSource(slot), x, y)
    }

    /** Controller [slot] was disconnected: its keys let go, and a run being played waits on its pause menu. */
    fun controllerLost(slot: Int) {
        keys.releaseSource(buttonsSource(slot))
        keys.releaseSource(stickSource(slot))
        deviceLost()
    }

    /** The hardware keyboard was disconnected: as a controller (its keys let go, a run pauses). */
    fun keyboardLost() {
        keys.releaseSource(KEYBOARD)
        deviceLost()
    }

    private fun deviceLost() {
        touchButtonsHidden = false
        val s = menu.screen
        if (s is Screen.Playing && !s.paused) {
            menu.press("pause")
            resetTouch()
            syncPractice()
        }
    }

    /** Runs' jumps, slides and throws the sim made since this host was made (tests: keys reached the game). */
    var jumpsSeen = 0
        private set
    var slidesSeen = 0
        private set
    var throwsSeen = 0
        private set

    // ------------------------------------------------------------------ lifecycle

    /** Back (a controller's B, a keyboard's Escape; iOS has no back button). False on the title. */
    fun back(): Boolean {
        val m = menu
        if (m.screen == Screen.Title) return false
        val before = m.screen
        m.back()
        if (Menu.asksForPrice(before, m.screen)) onBilling("paywall")
        val s = m.screen
        if (before is Screen.Ending && s is Screen.Playing) startScreenGame(m, s)
        resetTouch()
        syncPractice()
        return true
    }

    /** The app went to the background: a running stage pauses, half-done confirms are forgotten, fingers let go. */
    fun pauseIfPlaying() {
        val s = menu.screen
        if (s is Screen.Playing && !s.paused) menu.press("pause")
        menu.cancelConfirms()
        resetTouch()
        keys.releaseAll()
        fingerCount = 0
    }

    /** The scene lost focus (a system sheet, Control Centre, another window on iPad): a run waits on its pause menu. */
    fun pauseOnFocusLoss() {
        val s = menu.screen
        if (s is Screen.Playing && !s.paused) menu.press("pause")
        resetTouch()
        keys.releaseAll()
        fingerCount = 0
    }

    /** In front again (iOS's sceneDidBecomeActive): the keep-awake time starts again, as on Android's onResume. */
    fun becameActive() = noteInput()

    /** Out of sight: a panel the grown-up check opened closes (#32). */
    fun leftApp() {
        menu.leftApp()
        resetTouch()
    }

    /** In the background: an Endless run on hold banks its coins so far. True when coins were paid. */
    fun bankRunSoFar(): Boolean = !autopilotEnabled && menu.progress.goals.bankSoFar(game)

    /** In the background: the stage run on hold is kept, to play on from its checkpoint after the app is killed (#246). */
    fun keepRunOnHold() {
        val m = menu
        m.progress.resume = ResumeRules.keep(
            game, inRun = m.inRun(m.screen), demo = autopilotEnabled, void = m.progress.goals.isVoid(game),
            tutorialFirstRun = ResumeRules.tutorialFirstRun(game.stageId, coaching = tutorial != null, tutorialDone = m.settings.tutorialDone),
        )
    }

    /**
     * The app went to the background (iOS's sceneDidEnterBackground): the run pauses, half-done confirms
     * are forgotten, a panel the grown-up check opened closes ([leftApp]), then everything is saved
     * ([savedOnLeave]). Android runs the same steps from onPause and onStop.
     */
    fun enteredBackground(): Int? {
        pauseIfPlaying()
        leftApp()
        return savedOnLeave()
    }

    /**
     * The scene lost focus (iOS's sceneWillResignActive: a system sheet, Control Centre, the app switcher,
     * another window): the run waits on its pause menu ([pauseOnFocusLoss]) and everything is saved
     * ([savedOnLeave]), as Apple asks there: a swipe away from the app switcher may end the app without
     * the background callback (#91). Unlike [enteredBackground], a grown-up panel stays open.
     */
    fun resignedActive(): Int? {
        pauseOnFocusLoss()
        return savedOnLeave()
    }

    /**
     * The app may be killed before it comes back (iOS: focus loss, the background, a scene disconnect;
     * Android: onPause), so what the run has earned so far is saved now, in Android's order: an Endless
     * run banks its coins so far, a stage run is kept on hold, a record set mid-run is banked
     * ([EndlessBests.onPause]: a power-up one into the progress), then [onProgress] saves. Safe to run
     * more than once: a second run banks no coin twice and records nothing new.
     *
     * Returns a classic (no power-up) Endless record, or null. iOS has no separate key for it, so it
     * also joins the progress's classic best here ([Progress.keepClassicBest]) before the save. (Android's
     * onPause, which runs these steps under its game lock, writes it to its old separate key instead.)
     */
    fun savedOnLeave(): Int? {
        bankRunSoFar()
        keepRunOnHold()
        val m = menu
        val classic = if (autopilotEnabled) null else EndlessBests.onLeave(m, game)
        classic?.let { m.progress.keepClassicBest(it) }
        onProgress()
        return classic
    }

    /** A cold start: the run kept on hold plays on from its checkpoint, on its pause menu. True when it is back. */
    fun resumeHeldRun(): Boolean {
        val m = menu
        val point = m.progress.resume ?: return false
        m.progress.resume = null
        replay = null
        onProgress()
        val (tier, had) = m.featherRun(point.stageId)
        val g = Game.resume(point, assist = assist, powerUps = m.progress.upgrades.powerUps(), featherTier = tier, feathersHad = had, bird = m.chosenBird)
            ?: return false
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
        beginGhosts(m)
        syncPractice()
        return true
    }

    // ------------------------------------------------------------------ ticks

    private fun tick(nowMs: Long) {
        try {
            tickGame(nowMs)
        } finally {
            syncSkip()
        }
    }

    private fun tickGame(nowMs: Long) {
        steppedLastTick = false
        val fromTouch = touch.poll(nowMs, game.lastHeld)
        renderer.onMenuTick()
        val m = menu
        m.tick()
        m.progress.goals.tickToasts(GoalsLayout.toastShown(m.screen, m.tutorialOn))
        if (countdownFinger != NO_FINGER && m.running) {
            tracked = countdownFinger
            countdownFinger = NO_FINGER
            touch.onDown(countdownX, countdownY, nowMs)
        }
        if (m.running) touch.onCountdownEnded()
        if (!m.running) return
        if (practiceNoteTicks > 0 && --practiceNoteTicks == 0) practiceNote = null
        val tut = activeTutorial()
        if (tut != null && !tut.accept(fromTouch, touch.heldAtPoll)) return
        val input = replayed() ?: if (autopilotEnabled) autopilot.decide(game) else fromTouch
        if (gameSpeed < 100) game.markSlowed()
        val gh = ghosts
        if (gh != null) gh.step(game, input) else game.step(input)
        ticks++
        cues.addTick(game.events, game.phase)
        val ev = game.events
        if (GameEvent.JUMP in ev || GameEvent.DOUBLE_JUMP in ev) jumpsSeen++
        if (GameEvent.SLIDE in ev) slidesSeen++
        if (GameEvent.THROW in ev) throwsSeen++
        tut?.check(game)
        renderer.onTick(game, gh?.game)
        steppedLastTick = true
        val session = practice
        if (session != null && game.practice && session.died(game)) {
            playFromFlag(session.retry(afterDeath = true))
            return
        }
        // The autopilot's runs, and one finished after the progress was erased, never become ghosts.
        if (GameEvent.FINISHED in game.events) gh?.finished(game, keep = !autopilotEnabled && !m.progress.goals.isVoid(game))
        val r = game.result
        if (GameEvent.FINISHED in game.events && r != null) {
            resetTouch()
            if (tutorial != null && !autopilotEnabled) endTutorial(m)
            tutorial = null
            m.tutorialOn = false
            m.finishedRun(game, demo = autopilotEnabled, practiceDeaths = practice?.takeIf { game.practice }?.deaths ?: 0)
            m.progress.resume = null
            onProgress()
        }
        if (game.mode == Mode.ENDLESS && game.phase == Phase.GAME_OVER && GameEvent.DIED in game.events) {
            m.progress.recordEndless(game.best)
            onProgress()
        }
        if (!autopilotEnabled && m.progress.goals.record(game.events, game, m.progress)) onProgress()
    }

    // ------------------------------------------------------------------ sound (#36)

    private var musicScreen: Screen? = null
    private var musicGame: Game? = null
    private var musicBoss = false
    private var musicPhase: Phase? = null
    private var musicFinal = false
    private var musicTrack: Track? = null

    /**
     * The music for what is on screen now ([SoundMap.musicFor], as Android's GameView asks each frame).
     * Worked out again only when what it depends on changed, so asking every frame allocates nothing.
     */
    fun music(): Track? {
        val s = menu.screen
        val g = game
        val boss = g.boss != null
        val phase = g.phase
        val final = SoundMap.finalPhase(g)
        if (s !== musicScreen || g !== musicGame || boss != musicBoss || phase != musicPhase || final != musicFinal) {
            musicScreen = s
            musicGame = g
            musicBoss = boss
            musicPhase = phase
            musicFinal = final
            musicTrack = SoundMap.musicFor(s, g.mode, g.stageId, boss, phase, final)
        }
        return musicTrack
    }

    /** Music volume now, 0..1 ([SoundMap.musicVolume]). */
    val musicVolume: Float get() = SoundMap.musicVolume(lastSettings, menu.phoneSilent())

    /** Effects volume now, 0..1 ([SoundMap.sfxVolume]). */
    val sfxVolume: Float get() = SoundMap.sfxVolume(lastSettings, menu.phoneSilent())

    /** Whether the bird was held on the last tick (tests). */
    val lastHeld: Boolean get() = game.lastHeld

    companion object {
        private const val NO_FINGER = Long.MIN_VALUE

        /**
         * How long the screen is kept on with no touch or key, on both phones (#223): longer than every
         * hands-free moment (the credits flight is about 67 s), short enough to let an abandoned phone sleep.
         */
        const val KEEP_AWAKE_IDLE_MS = 5 * 60 * 1000L

        /** [KeyInput]'s source for the hardware keyboard (GCKeyboard and UIKit's presses alike). */
        const val KEYBOARD = 0

        /** Controllers the host tells apart (slots 0 until this; the app gives each connected pad one). */
        const val CONTROLLER_SLOTS = (KeyInput.MAX_SOURCES - 1) / 2

        /** Controller [slot]'s buttons and D-pad as one source; its left stick is [stickSource]. */
        fun buttonsSource(slot: Int): Int = 1 + 2 * slot.coerceIn(0, CONTROLLER_SLOTS - 1)

        fun stickSource(slot: Int): Int = 2 + 2 * slot.coerceIn(0, CONTROLLER_SLOTS - 1)

        /** The bars' colour on the menus (the title's dusk). */
        private val TITLE_BAR = Color.rgb(60, 52, 90)

        /** A menu for a fresh install with [progressText] and [settingsText] as saved (null: none yet). */
        fun menuFrom(progressText: String?, settingsText: String?, today: () -> kotlinx.datetime.LocalDate = { Dates.today() }, nanoTime: () -> Long = { 0L }): Menu {
            val progress = Progress.decode(progressText)
            val settings = Settings.decode(settingsText, hasProgress = progress.totalStars() > 0)
            return Menu(com.jaypetez.byrdman.core.Content.default, progress, settings, clock = today, nanoTime = nanoTime)
        }

    }
}
