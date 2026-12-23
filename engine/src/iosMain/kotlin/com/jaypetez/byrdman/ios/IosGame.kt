@file:OptIn(ExperimentalForeignApi::class)

package com.jaypetez.byrdman.ios

import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import com.jaypetez.byrdman.GameKey
import com.jaypetez.byrdman.HidKeys
import com.jaypetez.byrdman.KeyboardPaths
import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.billing.Store
import com.jaypetez.byrdman.billing.StoreBrand
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.GoldenScenes
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.gpu.GoldenDiff
import com.jaypetez.byrdman.draw.gpu.GpuAtlas
import com.jaypetez.byrdman.draw.gpu.GpuBuilder
import com.jaypetez.byrdman.host.GameHost
import com.jaypetez.byrdman.host.HostBilling
import com.jaypetez.byrdman.host.HostSaves
import com.jaypetez.byrdman.host.HostSetup
import com.jaypetez.byrdman.host.KeyValueText
import com.jaypetez.byrdman.ui.Button
import com.jaypetez.byrdman.ui.Licences
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Viewport
import com.jaypetez.byrdman.ui.WindowControls
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.posix.memcpy

/**
 * One frame's GPU work for the Swift Metal backend (#33): the triangles, commands and parameter blocks
 * [GpuBuilder] made, and the atlas's uploads, copied into the app's Metal buffers through pointers in one
 * call each (no per-command bridging). The layout of each is in [com.jaypetez.byrdman.draw.gpu.GpuFrame].
 */
class IosFrame internal constructor(internal val builder: GpuBuilder) {
    private val f get() = builder.frame
    private val atlas get() = builder.atlas
    private var scratch = IntArray(0)

    val width: Int get() = f.width
    val height: Int get() = f.height
    val vertexFloats: Int get() = f.vertFloats
    val commandInts: Int get() = f.cmdCount
    val paramFloats: Int get() = f.paramFloats

    fun fillVertices(dst: CPointer<FloatVar>) {
        val n = f.vertFloats
        if (n > 0) f.verts.usePinned { memcpy(dst, it.addressOf(0), (n * 4).convert()) }
    }

    fun fillCommands(dst: CPointer<IntVar>) {
        val n = f.cmdCount
        if (n > 0) f.cmds.usePinned { memcpy(dst, it.addressOf(0), (n * 4).convert()) }
    }

    fun fillParams(dst: CPointer<FloatVar>) {
        val n = f.paramFloats
        if (n > 0) f.params.usePinned { memcpy(dst, it.addressOf(0), (n * 4).convert()) }
    }

    val uploadCount: Int get() = atlas.uploadCount
    fun uploadPage(i: Int): Int = atlas.uploadPage(i)
    fun uploadX(i: Int): Int = atlas.uploadX(i)
    fun uploadY(i: Int): Int = atlas.uploadY(i)
    fun uploadWidth(i: Int): Int = atlas.uploadWidth(i)
    fun uploadHeight(i: Int): Int = atlas.uploadHeight(i)
    fun pageWidth(page: Int): Int = atlas.pageWidth(page)
    fun pageHeight(page: Int): Int = atlas.pageHeight(page)

    /** Whether the uploads may overwrite texels frames still on the GPU sample ([GpuAtlas.uploadsReuseRoom]). */
    val uploadsReuseRoom: Boolean get() = atlas.uploadsReuseRoom

    /** Every upload is in the page textures: they stop being queued ([GpuAtlas.acknowledgeUploads]). */
    fun acknowledgeUploads() = atlas.acknowledgeUploads()

    /** Upload [i]'s pixels (premultiplied RGBA bytes, row by row, [uploadWidth] a row) into [dst]. */
    fun fillUpload(i: Int, dst: CPointer<IntVar>) {
        val n = atlas.uploadWidth(i) * atlas.uploadHeight(i)
        if (scratch.size < n) scratch = IntArray(n)
        atlas.writeUpload(i, scratch)
        scratch.usePinned { memcpy(dst, it.addressOf(0), (n * 4).convert()) }
    }
}

/**
 * The game for the iOS app (#33): a [GameHost] with the app's saves, pictures and clock, and the frame
 * it draws turned into GPU work ([gpu], by [step]). Called from the main thread only.
 *
 * [store] is the app's StoreKit 2 store (#35, the Swift `StoreKitStore`): Full Flight is bought, restored
 * and re-checked through it ([HostBilling]), on launch and every time the app comes back
 * ([enteredForeground]). Null (the unit tests' host app, whose tests run stores of their own) leaves the
 * stored unlock as it is, unchecked.
 */
class IosGame(private val clock: BootClock, store: Store?) {
    private val atlas = GpuAtlas()
    private val builder = GpuBuilder(atlas)
    val gpu = IosFrame(builder)
    private val host: GameHost
    private val billing: HostBilling?
    private val releasePicture: (Any) -> Unit = { atlas.release(it) }

    init {
        DrawPlatform.release = releasePicture
        // Every line about buying names the App Store and the Apple Account, never Google Play (#35).
        StoreBrand.current = StoreBrand.APP_STORE
        if (Testing.resetRequested) Testing.resetSaves()
        val unlock = BackupExcludedFiles.open(UNLOCK_FILE)
        host = HostSetup.create(
            IosImages,
            HostSaves(DefaultsKeyValue(), BackupExcludedFiles.open(GATE_FILE), unlock) { clock.nanos() / 1_000_000L },
            phone = IosAccess.phone(),
            nanoTime = { clock.nanos() },
            licences = { IosImages.text(Licences.ASSET) },
            gateQuestions = ParentGate.IOS_QUESTIONS,
        )
        host.ghosts = IosGhosts.forHost()
        // Nothing opened it (Screen Time blocks Safari, #100): the row shows the address to type, as on
        // Android. UIKit calls the completion handler on the main queue, the game's thread.
        // (One line: IosNoNetworkTest allows this link out by its text.)
        host.onLink = { url -> NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, options = emptyMap<Any?, Any>()) { opened: Boolean -> if (!opened) host.menu.linkFailed() } } ?: host.menu.linkFailed() }
        billing = store?.let { HostBilling(it, unlock, host) }
        billing?.start()
    }

    /** The app came back to the foreground: Full Flight is checked with the App Store again (#35). */
    fun enteredForeground() {
        billing?.resumed()
    }

    /** iOS's Reduce Motion (#99): read at launch, and set by the app when it changes or the app comes back. */
    var phoneNoAnimations: Boolean
        get() = host.phoneNoAnimations
        set(v) { host.phoneNoAnimations = v }

    /** The scene is in front again: the screen is kept on from now ([GameHost.becameActive]). */
    fun becameActive() = host.becameActive()

    /** A key or button the game has no use for: it only keeps the screen on ([GameHost.noteInput]). */
    fun noteInput() = host.noteInput()

    /** A stick the game has no use for, the same ([GameHost.noteStick]). */
    fun noteStick(x: Float, y: Float) = host.noteStick(x, y)

    /** Whether the app should keep the screen on ([GameHost.keepAwake]); read after each [step]. */
    val keepAwake: Boolean get() = host.keepAwake

    /** The smallest window the app allows, in points (the scene's sizeRestrictions). */
    val minWidthPoints: Float get() = Viewport.MIN_WIDTH_PT
    val minHeightPoints: Float get() = Viewport.MIN_HEIGHT_PT

    private var controls = WindowControls.NONE

    /**
     * Where iPadOS 26 puts the window's close, minimise and full-screen buttons (#157), in drawable pixels
     * from its top left: an empty rectangle when there are none. Set before each [step]; the game's
     * buttons keep clear of it ([WindowControls.clear]).
     */
    fun windowControls(left: Float, top: Float, right: Float, bottom: Float) {
        val c = controls
        if (c.left == left && c.top == top && c.right == right && c.bottom == bottom) return
        controls = WindowControls(left, top, right, bottom)
    }

    /**
     * One display refresh at [nanos] (monotonic) in a [width] × [height] pixel drawable at [scale] pixels
     * a point, with the safe insets in pixels: plays the frame's ticks, records it, and builds [gpu].
     */
    fun step(nanos: Long, width: Int, height: Int, scale: Float, safeLeft: Float, safeTop: Float, safeRight: Float, safeBottom: Float) {
        host.layout(width, height, scale, safeLeft, safeTop, safeRight, safeBottom, controls)
        host.frame(nanos)
        builder.build(host.canvas.list, host.bandOriginX, host.bandOriginY, width, height, host.bandScale)
    }

    // Touches, in drawable pixels; ids are the app's for each UITouch.
    fun touchDown(id: Long, x: Float, y: Float, timeMs: Long) {
        touchDowns++
        host.touchDown(id, x, y, timeMs)
    }

    fun touchMove(id: Long, x: Float, y: Float, timeMs: Long) = host.touchMove(id, x, y, timeMs)

    fun touchUp(id: Long, x: Float, y: Float) {
        touchUps++
        host.touchUp(id, x, y)
    }

    fun touchCancel(id: Long) {
        touchCancels++
        host.touchCancel(id)
    }

    // Counted for [status] (#150): when a UI test's tap does nothing, they say whether UIKit passed it on.
    private var touchDowns = 0
    private var touchUps = 0
    private var touchCancels = 0

    /** The scene lost focus: the run waits on its pause menu and everything is saved and flushed ([GameHost.resignedActive]). */
    fun resignedActive() {
        host.resignedActive()
        DefaultsKeyValue().flush()
    }

    /** The scene went to the background: pause, close the grown-up check's panel, keep the run on hold, save. */
    fun enteredBackground() {
        host.enteredBackground()
        DefaultsKeyValue().flush()
    }

    /** The scene is going away (the system discarded it, or the user closed its window): save once more. */
    fun disconnected() = save()

    /** Whether [DrawPlatform.release] is this game's: the newest game's, until its [tearDown]. */
    val holdsDrawPlatform: Boolean get() = DrawPlatform.release === releasePicture

    /**
     * The app is done with this game (#92): [DrawPlatform.release] is a global that would keep all of it alive.
     * A newer game's is left alone.
     */
    fun tearDown() {
        if (holdsDrawPlatform) DrawPlatform.release = {}
    }

    /** Coins so far, the run on hold and a record set mid-run, saved and flushed ([GameHost.savedOnLeave]). Safe to repeat. */
    private fun save() {
        host.savedOnLeave()
        DefaultsKeyValue().flush()
    }

    // ------------------------------------------------------------------ sound and haptics (#36)
    // After each step the app plays what is waiting, then calls clearCues. Plain numbers and SoundMap's own
    // strings: nothing here allocates a frame.

    /** Effects waiting to be played, oldest first; read each with [sound]. */
    val soundCount: Int get() = host.cues.soundCount

    /** Effect [i]'s id: its file is `audio/sfx/<id>.caf` in the app bundle ([IosSounds]). */
    fun sound(i: Int): String = host.cues.sound(i)

    /** The buzz waiting: 0 none, 1 light, 2 medium, 3 heavy. Only while the haptics setting is on. */
    val buzz: Int get() = host.cues.buzz?.let { it.ordinal + 1 } ?: 0

    /** Everything waiting was played. */
    fun clearCues() = host.cues.clear()

    /** The music for now: an index into [IosSounds.tracks], or -1 for none. */
    val musicTrack: Int get() = host.music()?.ordinal ?: -1

    /** Music and effects volumes now, 0..1 (the settings' switches and sliders). */
    val musicVolume: Float get() = host.musicVolume
    val sfxVolume: Float get() = host.sfxVolume

    /** A run is being played (not paused, not a menu): the haptics are kept ready. */
    val playing: Boolean get() = (host.menu.screen as? Screen.Playing)?.paused == false

    /** Back, as a keyboard's Escape or a controller's unused B is. False on the title. */
    fun back(): Boolean = host.back()

    // Keyboards and controllers (#37). Which key does what is shared with Android (GameKeys, KeyRouter).

    /** Which keyboard path reaches the game: UIKit's until GCKeyboard reports a key ([KeyboardPaths]). */
    private val paths = KeyboardPaths { clock.nanos() / 1_000_000L }

    /** A GCKeyboard is connected (the app sets it on GCKeyboard's connect and disconnect). */
    var gcKeyboard: Boolean
        get() = paths.gcConnected
        set(v) { paths.gcConnected = v }

    private val gcDelivered: Boolean get() = paths.gcDelivered

    private var gcKeys = 0
    private var uiKeys = 0
    private var escPresses = 0
    private var escCommands = 0

    // Pad events that reached the game (the status counts them, so a test can wait for GameController's
    // main-queue handlers to have run instead of guessing how long they take).
    private var padKeys = 0
    private var padSticks = 0
    private var padLost = 0

    /** UIKit reported Esc, through its presses or ([byCommand]) the app's Esc key command (the status counts them). */
    fun noteEscape(byCommand: Boolean) {
        if (byCommand) escCommands++ else escPresses++
    }

    /**
     * A hardware keyboard key, by its HID usage (GCKeyCode's and UIKey.keyCode's raw value), went down or
     * up, from GCKeyboard or ([fromUIKit]) UIKit's presses. True when the game used it.
     */
    fun keyboardKey(usage: Int, down: Boolean, fromUIKit: Boolean): Boolean {
        host.noteInput() // any key keeps the screen on, the game's or not
        val key = HidKeys.keyFor(usage) ?: return false
        if (down) if (fromUIKit) uiKeys++ else gcKeys++
        // An event the other path has (or had) is only kept from UIKit's chain.
        if (!paths.take(usage, down, fromUIKit)) return true
        return host.keyboardKey(key, down)
    }

    /** Whether the keyboard key with HID usage [usage] is one of the game's (the app keeps those from UIKit). */
    fun isGameKey(usage: Int): Boolean = HidKeys.keyFor(usage) != null

    /** Controller [slot]'s button or D-pad direction went down or up. */
    fun controllerKey(slot: Int, key: GameKey, down: Boolean): Boolean {
        padKeys++
        return host.controllerKey(slot, key, down)
    }

    /** Controller [slot]'s left stick moved to ([x], [y]), y up. */
    fun controllerStick(slot: Int, x: Float, y: Float) {
        padSticks++
        host.controllerStick(slot, x, y)
    }

    /** Controller [slot] was disconnected: a run being played pauses. */
    fun controllerLost(slot: Int) {
        padLost++
        host.controllerLost(slot)
    }

    /** The hardware keyboard was disconnected: a run being played pauses. */
    fun keyboardLost() = host.keyboardLost()

    /** How many controllers the game tells apart at once (slots 0 until this). */
    val controllerSlots: Int get() = GameHost.CONTROLLER_SLOTS

    /** Monotonic nanoseconds since boot (the frame clock's time base). */
    fun nowNanos(): Long = clock.nanos()

    // ------------------------------------------------------------------ tests (the app's TEST_HOOKS builds use these)

    var autopilot: Boolean
        get() = host.autopilotEnabled
        set(v) { host.autopilotEnabled = v }

    var speed: Int
        get() = host.speed
        set(v) { host.speed = v.coerceIn(1, 8) }

    fun startStage(id: String, toBoss: Boolean) = host.startStage(id, toBoss)

    /**
     * The stage with the autopilot's inputs worked out first and played back ([GameHost.startStageReplayed]).
     * The working out leaves the autopilot's look-ahead garbage behind; it is collected here, before the
     * measured frames, so their collections are the run's own.
     */
    @OptIn(kotlin.native.runtime.NativeRuntimeApi::class)
    fun startStageReplayed(id: String, toBoss: Boolean, ticks: Int) {
        host.startStageReplayed(id, toBoss, ticks)
        kotlin.native.runtime.GC.collect()
    }

    /** How many collections Kotlin/Native's GC has made (its last one's epoch; -1 before any, and with the noop GC). */
    @OptIn(kotlin.native.runtime.NativeRuntimeApi::class, ExperimentalStdlibApi::class)
    val gcEpoch: Long get() = kotlin.native.runtime.GC.lastGCInfo?.epoch ?: -1L

    fun press(id: String) = host.pressId(id)

    /** "screen=… runs=… ticks=… paused=… band=l,t,w,h … controls=l,t,r,b": what the UI tests read. */
    fun status(): String {
        val s = host.menu.screen
        val name = s::class.simpleName ?: "?"
        val paused = (s as? Screen.Playing)?.paused == true
        val stage = (s as? Screen.Playing)?.stageId ?: (s as? Screen.Results)?.result?.stageId ?: "-"
        return "screen=$name stage=$stage paused=${if (paused) 1 else 0} runs=${host.runsStarted} ticks=${host.ticks} " +
            "window=${host.windowWidth}x${host.windowHeight} band=${host.bandLeft.toInt()},${host.bandTop.toInt()},${host.bandWidth.toInt()},${host.bandHeight.toInt()} scale=${host.bandScale} " +
            "jumps=${host.jumpsSeen} slides=${host.slidesSeen} throws=${host.throwsSeen} hidden=${if (host.touchButtonsHidden) 1 else 0} " +
            "drawn=${host.renderer.buttonsDrawn} distance=${host.game.distance.toInt()} kb=${if (gcDelivered) "gc" else if (gcKeyboard) "gc-silent" else "ui"} gcKeys=$gcKeys uiKeys=$uiKeys escPresses=$escPresses escCommands=$escCommands " +
            "padKeys=$padKeys padSticks=$padSticks padLost=$padLost " +
            "touchDowns=$touchDowns touchUps=$touchUps touchCancels=$touchCancels " +
            "controls=${controls.left.toInt()},${controls.top.toInt()},${controls.right.toInt()},${controls.bottom.toInt()}"
    }

    private var buttons: List<Button> = emptyList()

    /** The buttons on screen now (in window pixels); read them with [buttonId] and the rest. */
    fun buttonCount(): Int {
        buttons = host.menu.buttons(host.bandWidth, host.bandHeight)
        return buttons.size
    }

    fun buttonId(i: Int): String = buttons[i].id
    fun buttonLeft(i: Int): Float = (buttons[i].left + host.bandLeft) * host.bandScale
    fun buttonTop(i: Int): Float = (buttons[i].top + host.bandTop) * host.bandScale
    fun buttonRight(i: Int): Float = (buttons[i].right + host.bandLeft) * host.bandScale
    fun buttonBottom(i: Int): Float = (buttons[i].bottom + host.bandTop) * host.bandScale

    companion object {
        const val GATE_FILE = "grown_up_check"
        const val UNLOCK_FILE = "full_flight"
    }
}

/**
 * What the iOS app's sound files are called (#36). Android plays `audio/.../<name>.ogg` from its assets;
 * iOS can't decode Ogg Vorbis, so `iosApp/scripts/convert-audio.sh` makes `audio/sfx/<id>.caf` and
 * `audio/music/<name>.caf` from the same files at build time, and the app bundle carries those.
 */
object IosSounds {
    /** Every effect [SoundMap] can play: the app preloads them all. */
    val effects: List<String> = SoundMap.ALL_SFX.sorted()

    /** Every track's file name, indexed as [IosGame.musicTrack] is. */
    val tracks: List<String> = Track.entries.map { it.stem }

    const val EFFECTS_DIR = "audio/sfx"
    const val MUSIC_DIR = "audio/music"
    const val EXTENSION = "caf"
}

/** Test switches read from the launch arguments (the app's TEST_HOOKS builds pass them on). */
object Testing {
    var resetRequested = false

    internal fun resetSaves() {
        val d = platform.Foundation.NSUserDefaults.standardUserDefaults
        for (k in listOf(HostSetup.KEY_PROGRESS, HostSetup.KEY_SETTINGS, HostSetup.KEY_BOSS_PAYWALL)) d.removeObjectForKey(k)
        BackupExcludedFiles.delete(IosGame.GATE_FILE)
        BackupExcludedFiles.delete(IosGame.UNLOCK_FILE)
        BackupExcludedFiles.delete(IosFiles.STORE_PENDING)
        IosGhosts.clear()
    }
}

/**
 * Small key-value files for the Swift side (#35): the StoreKit store keeps its Ask to Buy marks in one,
 * left out of backup like the unlock itself; tests get one in memory.
 */
object IosFiles {
    /** The StoreKit store's file: which purchases wait for a grown-up's approval, since when. */
    const val STORE_PENDING = "storekit_pending"

    /** File [name] in Application Support, marked isExcludedFromBackup. */
    fun open(name: String): KeyValue = BackupExcludedFiles.open(name)

    /** One in memory only (tests: a fresh install's empty file, kept across a pretend relaunch). */
    fun memory(): KeyValue = KeyValueText(null) { true }
}

/**
 * The golden frames on iOS (#33): each of [GoldenScenes] recorded and built into GPU work for the app's
 * Metal renderer to draw offscreen; the pixels it read back are compared with the reference backend's PNG
 * by [GoldenDiff], the tolerance the JVM's software check uses too.
 */
class IosGoldens {
    private val atlas = GpuAtlas()
    private val builder = GpuBuilder(atlas)
    val gpu = IosFrame(builder)
    private var last = ""
    val count: Int get() = GoldenScenes.all.size
    fun name(i: Int): String = GoldenScenes.all[i].name
    fun width(i: Int): Int = GoldenScenes.all[i].width
    fun height(i: Int): Int = GoldenScenes.all[i].height

    /**
     * Builds scene [i]; with [extraRect], one 10 × 10 magenta square more (the comparison must catch it).
     * Recorded with Google Play's lines, as the JVM's goldens were ([StoreBrand], #35): the comparison is
     * of the renderers, not of the store's name.
     */
    fun build(i: Int, extraRect: Boolean) {
        val s = GoldenScenes.all[i]
        val brand = StoreBrand.current
        StoreBrand.current = StoreBrand.PLAY
        val canvas: Canvas = try {
            GoldenScenes.record(s, IosImages)
        } finally {
            StoreBrand.current = brand
        }
        if (extraRect) canvas.drawRect(100f, 100f, 110f, 110f, Paint().apply { color = Color.MAGENTA })
        builder.build(canvas.list)
    }

    /**
     * Compares [pixels] (premultiplied BGRA bytes as read back, [width] × [height]) with the golden PNG at
     * [goldenFile]. True when it is within tolerance; [lastResult] says how it went.
     */
    fun compare(pixels: CPointer<IntVar>, width: Int, height: Int, goldenFile: String): Boolean {
        val got = IntArray(width * height)
        got.usePinned { memcpy(it.addressOf(0), pixels, (width * height * 4).convert()) }
        for (k in got.indices) got[k] = IosImages.unpremultiply(got[k])
        val want = IosImages.readPng(goldenFile)
        if (want == null || want.second != width || want.third != height) {
            last = "no golden at $goldenFile of ${width}x$height"
            lastDiff = null
            return false
        }
        val r = GoldenDiff.compare(want.first, got, width, height)
        last = r.toString()
        lastDiff = r
        return r.passes
    }

    val lastResult: String get() = last
    private var lastDiff: GoldenDiff.Result? = null

    /** Whether the last comparison found solid patches, all inside [left], [top] to [right], [bottom]. */
    fun lastSolidWithin(left: Int, top: Int, right: Int, bottom: Int): Boolean {
        val r = lastDiff ?: return false
        return r.solid > 0 && r.solidLeft >= left && r.solidTop >= top && r.solidRight <= right && r.solidBottom <= bottom
    }
}
