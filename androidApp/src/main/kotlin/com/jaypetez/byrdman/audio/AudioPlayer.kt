package com.jaypetez.byrdman.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.jaypetez.byrdman.ui.Settings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Plays what [SoundMap] decides: effects through a [SoundPool] (all preloaded) and music
 * through [MediaPlayer]s that crossfade when the track changes. Each track loops with no gap
 * (#158): two players take turns, the next one handed over with [MediaPlayer.setNextMediaPlayer]
 * so the platform starts it the moment the other ends (see [Voice]).
 *
 * Effects and music each have their own thread, so opening a track (a blocking prepare) never
 * holds up an effect. Every public method only sets a field, posts, or asks for or gives up audio
 * focus (a quick system call under [FocusKeeper]'s own lock, which never waits on the game's), so
 * the game thread can call it while holding its lock.
 *
 * Plays nicely with the phone: it asks for audio focus only while the app is in front and can be
 * heard ([FocusKeeper] has the rules), goes quiet when another app takes focus (and softer when
 * asked to duck), can stay quiet when the phone is on silent (QUIET ON SILENT, off by default:
 * sound follows the media volume), and reports headphones being unplugged ([onNoisy]).
 */
class AudioPlayer(context: Context) {
    private val app = context.applicationContext
    private val sfxThread = HandlerThread("byrdman-sfx").apply { start() }
    private val sfx = Handler(sfxThread.looper)
    private val musicThread = HandlerThread("byrdman-music").apply { start() }
    private val music = Handler(musicThread.looper)
    private val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile private var released = false
    @Volatile private var settings = Settings()
    /** The ringer is on silent or vibrate (Do Not Disturb reports one of those too). Only QUIET ON SILENT makes it matter. */
    @Volatile var phoneSilent = false
        private set
    @Volatile private var wanted: Track? = null
    @Volatile private var paused = false
    @Volatile private var sfxVolume = 0f

    /** Called (main thread) when headphones are unplugged, so the game can pause. */
    @Volatile var onNoisy: (() -> Unit)? = null

    /** Effects actually started (device tests check it). */
    @Volatile var sfxPlayed = 0
        private set

    // Effects thread only.
    private var pool: SoundPool? = null
    private val soundIds = HashMap<String, Int>()
    private val loaded = HashSet<Int>()

    // Music thread only.
    private var musicVolume = 0f
    private val voices = ArrayList<Voice>()
    private var fading = false
    private val fadeStep = Runnable { fade() }

    /**
     * One playing track. [level] fades toward [target] (0..1); the heard volume is level x music volume.
     *
     * Gapless (#158): [player] plays the track once (not looping), and [next], a second player
     * prepared on the same file, is chained behind it with [MediaPlayer.setNextMediaPlayer], so the
     * platform starts it at the end with no stop, seek or restart in between. When it has, the
     * finished player is released, [next] becomes [player], and a fresh one is chained behind it
     * ([chain]). Pausing pauses [player] and leaves the chain as it is; starting again carries on.
     * If no second player can be made, [player] falls back to looping by itself.
     */
    private class Voice(val track: Track, var player: MediaPlayer) {
        var level = 0f
        var target = 1f
        var next: MediaPlayer? = null
        /** Times the track has gone round to its start through the chain (device tests read it). */
        var loops = 0
    }

    /** Whether the receivers are registered and focus is held (main thread). */
    private var active = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> onNoisy?.invoke()
                else -> readRinger()
            }
        }
    }

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        // Asked during a call (#178): the request waits, and the gain comes when the call ends.
        .setAcceptsDelayedFocusGain(true)
        .setOnAudioFocusChangeListener({ change ->
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> FocusKeeper.Change.GAIN
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> FocusKeeper.Change.LOSS_TRANSIENT_CAN_DUCK
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> FocusKeeper.Change.LOSS_TRANSIENT
                AudioManager.AUDIOFOCUS_LOSS -> FocusKeeper.Change.LOSS
                else -> null
            }?.let(focus::onChange)
            refresh()
        }, music)
        .build()

    private val focus: FocusKeeper = FocusKeeper(object : FocusKeeper.Api {
        override fun request() = when (audioManager.requestAudioFocus(focusRequest)) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> FocusKeeper.Request.GRANTED
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> FocusKeeper.Request.DELAYED
            else -> FocusKeeper.Request.FAILED
        }

        override fun abandon() {
            audioManager.abandonAudioFocusRequest(focusRequest)
        }
    })

    init {
        sfx.post {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val p = SoundPool.Builder().setMaxStreams(MAX_STREAMS).setAudioAttributes(attrs).build()
            p.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded += id }
            for (id in SoundMap.ALL_SFX) {
                try {
                    app.assets.openFd(SoundMap.sfxFile(id)).use { soundIds[id] = p.load(it, 1) }
                } catch (e: Exception) {
                    Log.w(TAG, "can't load $id", e)
                }
            }
            pool = p
        }
        readRinger()
    }

    /** New settings (on/off, volumes, quiet on silent) take effect at once. */
    fun applySettings(s: Settings) {
        settings = s
        refresh()
    }

    /** Whether the settings and the ringer let the game make any sound at all. */
    private fun audible() = SoundMap.musicVolume(settings, phoneSilent) > 0f || SoundMap.sfxVolume(settings, phoneSilent) > 0f

    /** Plays effect [id] once (a no-op while effects are silent, the app is paused or focus is lost). */
    fun play(id: String) {
        if (released) return
        sfx.post {
            val p = pool ?: return@post
            val sound = soundIds[id] ?: return@post
            val v = sfxVolume
            if (paused || v <= 0f || sound !in loaded) return@post
            if (p.play(sound, v, v, 1, 0, 1f) != 0) sfxPlayed++
        }
    }

    /** The music that should play now (null: none). Cheap to call every frame: only a change does work. */
    fun music(track: Track?) {
        if (track == wanted || released) return
        wanted = track
        // A new screen: ask again if a request was refused (not after another app took focus for good, #186).
        focus.retry()
        refresh()
        music.post { switchTo(track) }
    }

    /** The app went to the background: pause the music, give up focus, stop listening. */
    fun pause() {
        if (active) {
            active = false
            app.unregisterReceiver(receiver)
        }
        focus.pause()
        paused = true
        sfx.post { pool?.autoPause() }
        music.post {
            // Fading-out tracks would only finish their fade later: drop them now.
            voices.filter { it.target == 0f }.forEach { drop(it) }
            updateVolumes()
        }
    }

    /** The app is back: take focus (if the game can be heard), watch the ringer and the headphones again, and carry on. */
    fun resume() {
        if (released) return
        if (!active) {
            active = true
            val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply { addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY) }
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else app.registerReceiver(receiver, filter)
        }
        paused = false
        phoneSilent = audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL
        focus.setAudible(audible())
        focus.resume()
        refresh()
        sfx.post { pool?.autoResume() }
    }

    /**
     * What is loaded and what music is playing right now (device tests use it). For the newest
     * track: [chained] when its next player is set up behind the one playing (#158), and [loops],
     * how often it has gone round through the chain.
     */
    data class Snapshot(
        val soundsLoaded: Int,
        val soundsTotal: Int,
        val playing: Track?,
        val chained: Boolean = false,
        val loops: Int = 0,
        /** Where the newest track's player is and how long it is, in ms (-1: no track), so a stalled loop shows where it stalled (#79). */
        val positionMs: Int = -1,
        val durationMs: Int = -1,
    )

    /** Waits up to [timeoutMs] for both audio threads to report a [Snapshot]; null if they don't. */
    fun snapshot(timeoutMs: Long = 2_000): Snapshot? {
        if (released) return null
        val latch = CountDownLatch(2)
        var sounds = 0 to 0
        var playing: Track? = null
        var chained = false
        var loops = 0
        var position = -1
        var duration = -1
        sfx.post { sounds = loaded.size to soundIds.size; latch.countDown() }
        music.post {
            playing = voices.lastOrNull { it.target > 0f && safe(it) { it.player.isPlaying } == true }?.track
            voices.lastOrNull { it.target > 0f }?.let {
                chained = it.next != null
                loops = it.loops
                safe(it) {
                    position = it.player.currentPosition
                    duration = it.player.duration
                }
            }
            latch.countDown()
        }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) return null
        return Snapshot(sounds.first, sounds.second, playing, chained, loops, position, duration)
    }

    /**
     * Device tests (#158): moves the newest track's player to [msBeforeEnd] before its end, so its
     * loop point comes in a moment instead of up to 46 s from now. Returns false if no track is on.
     * Call it only once [Snapshot.positionMs] is seen moving (#79): a seek on a player that the chain
     * (or a restart) has only just started can leave it stuck at the seek point for good.
     */
    fun seekNearLoopEnd(msBeforeEnd: Int = 400, timeoutMs: Long = 2_000): Boolean {
        if (released) return false
        val latch = CountDownLatch(1)
        var done = false
        music.post {
            voices.lastOrNull { it.target > 0f }?.let { v ->
                safe(v) {
                    val to = maxOf(0, v.player.duration - msBeforeEnd)
                    v.player.seekTo(to)
                    Log.i(TAG, "seek ${v.track} to $to of ${v.player.duration}: at ${v.player.currentPosition}, playing=${v.player.isPlaying}, chained=${v.next != null}, loops=${v.loops}")
                    done = true
                }
            }
            latch.countDown()
        }
        return latch.await(timeoutMs, TimeUnit.MILLISECONDS) && done
    }

    /** Frees everything. The player can't be used afterwards. */
    fun release() {
        if (released) return
        pause()
        released = true
        // These run after everything already posted; nothing can be posted after them.
        sfx.post {
            pool?.release()
            pool = null
            sfxThread.quitSafely()
        }
        music.post {
            music.removeCallbacksAndMessages(null)
            voices.toList().forEach { drop(it) }
            musicThread.quitSafely()
        }
    }

    private fun readRinger() {
        phoneSilent = audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL
        refresh()
    }

    /** Works out the volumes again, and takes or gives up focus as the game becomes heard or silent (any thread). */
    private fun refresh() {
        if (!released) focus.setAudible(audible())
        val quiet = paused || focus.quiet
        sfxVolume = if (quiet) 0f else SoundMap.sfxVolume(settings, phoneSilent)
        if (!released) music.post { updateVolumes() }
    }

    // ---- music thread ----

    /** Runs [block] on a player, dropping the voice if the player has gone into its error state. */
    private fun <T> safe(v: Voice, block: () -> T): T? = try {
        block()
    } catch (e: IllegalStateException) {
        Log.w(TAG, "music player for ${v.track} failed", e)
        drop(v)
        retryLater(v.track)
        null
    }

    private fun updateVolumes() {
        val quiet = paused || focus.quiet
        musicVolume = if (quiet) 0f else SoundMap.musicVolume(settings, phoneSilent) * (if (focus.ducked) DUCK else 1f)
        // Silent music costs nothing: pause it, and start it again when it can be heard.
        for (v in voices.toList()) {
            if (musicVolume > 0f) {
                safe(v) {
                    setVolume(v, v.level * musicVolume)
                    if (!v.player.isPlaying) v.player.start()
                }
            } else {
                safe(v) { if (v.player.isPlaying) v.player.pause() }
            }
        }
        if (musicVolume <= 0f) voices.filter { it.target == 0f }.forEach { drop(it) }
        scheduleFade()
    }

    private fun switchTo(track: Track?) {
        if (released) return
        val current = voices.lastOrNull { it.target > 0f }
        if (current?.track == track) return
        current?.target = 0f
        // Coming back to a track that is still fading out: fade it back in.
        val back = voices.lastOrNull { it.track == track && it.target == 0f }
        if (track != null) {
            if (back != null) {
                back.target = 1f
                voices.remove(back)
                voices.add(back)
            } else {
                val player = open(track)
                if (player != null) voices.add(Voice(track, player).also(::chain)) else retryLater(track)
            }
        }
        // Nothing to hear: no fade needed, just let go of what was fading.
        if (musicVolume <= 0f) voices.filter { it.target == 0f }.forEach { drop(it) }
        updateVolumes()
    }

    /** [track] couldn't play: forget that it was asked for, so a later request tries again. */
    private fun retryLater(track: Track) {
        music.postDelayed({ if (wanted == track) wanted = null }, RETRY_MS)
    }

    private fun open(track: Track): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            app.assets.openFd(track.file).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            // Not looping by itself: the next player in the chain carries on at the end (#158, [chain]).
            player.isLooping = false
            player.setVolume(0f, 0f)
            player.prepare()
            // A player that fails later (the media server restarted, a decode error): let it go and try again.
            player.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "music error $what/$extra on ${track.file}")
                voices.firstOrNull { it.player === player || it.next === player }?.let { drop(it) }
                retryLater(track)
                true
            }
            // Its turn is over: the next one is already playing (callbacks come on the music thread, which made it).
            player.setOnCompletionListener { done -> voices.firstOrNull { it.player === done }?.let { turnOver(it) } }
            player
        } catch (e: Exception) {
            Log.w(TAG, "can't open ${track.file}", e)
            try {
                player.release()
            } catch (_: Exception) {
            }
            null
        }
    }

    /**
     * Sets up [v]'s next player behind the one playing, at its volume (#158). With none to be had
     * (opening failed), the one playing loops by itself, so the music never stops.
     */
    private fun chain(v: Voice) {
        if (v.next != null) return
        val n = open(v.track)
        if (n == null) {
            safe(v) { v.player.isLooping = true }
            return
        }
        try {
            n.setVolume(v.level * musicVolume, v.level * musicVolume)
            v.player.setNextMediaPlayer(n)
            v.next = n
        } catch (e: IllegalStateException) {
            Log.w(TAG, "can't chain ${v.track}", e)
            release(n)
            safe(v) { v.player.isLooping = true }
        }
    }

    /** [v]'s player reached the end and the platform started the next one: it takes over, and a fresh one is chained behind it. */
    private fun turnOver(v: Voice) {
        val n = v.next
        val done = v.player
        if (n == null) {
            // Nothing was chained (it should have looped by itself): start the track again.
            safe(v) { done.seekTo(0); done.start() }
            return
        }
        v.player = n
        v.next = null
        v.loops++
        release(done)
        // Paused or quiet at the very moment of the hand-over: the new one waits too.
        if (musicVolume <= 0f || paused) safe(v) { if (v.player.isPlaying) v.player.pause() }
        chain(v)
    }

    /** Both of [v]'s players at volume [vol], so the next one starts as loud as the one it follows. */
    private fun setVolume(v: Voice, vol: Float) {
        v.player.setVolume(vol, vol)
        v.next?.setVolume(vol, vol)
    }

    private fun release(p: MediaPlayer) {
        try {
            p.release()
        } catch (_: Exception) {
        }
    }

    private fun drop(v: Voice) {
        voices.remove(v)
        release(v.player)
        v.next?.let(::release)
        v.next = null
    }

    private fun scheduleFade() {
        if (!fading && voices.any { it.level != it.target }) {
            fading = true
            music.postDelayed(fadeStep, FADE_TICK_MS)
        }
    }

    private fun fade() {
        fading = false
        if (released || musicVolume <= 0f) return
        val step = FADE_TICK_MS.toFloat() / FADE_MS
        for (v in voices.toList()) {
            v.level = if (v.level < v.target) minOf(v.target, v.level + step) else maxOf(v.target, v.level - step)
            if (v.target == 0f && v.level == 0f) drop(v) else safe(v) { setVolume(v, v.level * musicVolume) }
        }
        scheduleFade()
    }

    private companion object {
        const val TAG = "byrdman-audio"
        const val MAX_STREAMS = 8
        const val FADE_MS = 600L
        const val FADE_TICK_MS = 30L
        /** How long to wait before trying a track that failed to play again. */
        const val RETRY_MS = 2_000L
        /** Music volume while another app has asked us to duck. */
        const val DUCK = 0.25f
    }
}
