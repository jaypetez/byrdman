package com.jaypetez.byrdman.audio

import com.jaypetez.byrdman.JvmSynchronized

/**
 * When the game holds audio focus, as pure Kotlin so the rules are tested on the JVM.
 * [AudioPlayer] wires it to the real AudioManager through [Api].
 *
 * - Focus is asked for only while the app is in front ([resume] .. [pause]) **and** the game can
 *   be heard ([setAudible]): a muted game never stops the player's own music or podcast (#186).
 * - A refused or delayed request (a call is ringing or going on) is not the end: the delayed gain
 *   arrives through [onChange], and a refused one is asked again on the next [retry] (#178).
 * - After another app takes focus for good ([Change.LOSS]) the game stays quiet: a new screen
 *   ([retry]) doesn't take it back; only the next [resume], or a sound being turned on, does (#186).
 *
 * Thread-safe: the game thread, the main thread and the focus listener all call in.
 */
class FocusKeeper(private val api: Api) {
    /** The platform's focus calls. */
    interface Api {
        fun request(): Request
        fun abandon()
    }

    enum class Request { GRANTED, DELAYED, FAILED }

    /** What the focus listener heard. */
    enum class Change { GAIN, LOSS, LOSS_TRANSIENT, LOSS_TRANSIENT_CAN_DUCK }

    private var active = false
    private var audible = false
    /** Focus is ours (granted, or the delayed gain came). */
    private var held = false
    /** A delayed request is waiting for its gain. */
    private var waiting = false
    /** Another app took focus for good: don't ask again until the player does something that wants sound. */
    private var gone = false
    /** Another app has it for a while (it gives it back with a gain). */
    private var transient = false
    private var duckedNow = false

    /** Whether the game should be quiet: it can't be heard over focus it doesn't hold. */
    val quiet: Boolean @JvmSynchronized get() = !held || transient

    /** Another app asked us to duck (music softer). */
    val ducked: Boolean @JvmSynchronized get() = duckedNow

    /** The app came to the front: ask for focus if the game can be heard. */
    @JvmSynchronized fun resume() {
        active = true
        gone = false
        sync()
    }

    /** The app went to the background: give focus up. */
    @JvmSynchronized fun pause() {
        active = false
        sync()
    }

    /** Whether the settings (and the ringer) let the game make any sound. Turning a sound on asks again even after a loss. */
    @JvmSynchronized fun setAudible(a: Boolean) {
        if (a && !audible) gone = false
        audible = a
        sync()
    }

    /** Something new is happening (a new screen's music): ask again if a request was refused, not after a loss for good. */
    @JvmSynchronized fun retry() = sync()

    @JvmSynchronized fun onChange(c: Change) {
        when (c) {
            Change.GAIN -> {
                // A gain for a request we've since given up (paused, muted) changes nothing.
                if (!held && !waiting) return
                held = true
                waiting = false
                transient = false
                duckedNow = false
                gone = false
            }
            Change.LOSS -> {
                if (held || waiting) api.abandon()
                held = false
                waiting = false
                transient = false
                duckedNow = false
                gone = true
            }
            Change.LOSS_TRANSIENT -> transient = true
            Change.LOSS_TRANSIENT_CAN_DUCK -> duckedNow = true
        }
    }

    private fun sync() {
        val want = active && audible
        if (want && !held && !waiting && !gone) {
            when (api.request()) {
                Request.GRANTED -> {
                    held = true
                    transient = false
                    duckedNow = false
                }
                Request.DELAYED -> waiting = true
                Request.FAILED -> Unit
            }
        } else if (!want && (held || waiting)) {
            api.abandon()
            held = false
            waiting = false
            transient = false
            duckedNow = false
        }
    }
}
