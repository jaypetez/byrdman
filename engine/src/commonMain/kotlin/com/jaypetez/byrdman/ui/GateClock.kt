package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Config

/**
 * The grown-up check's wait kept across the app being closed (#235). In the game the wait counts
 * menu ticks ([Menu.tick]); while the app is closed it is kept as a wake-up time on the phone's
 * time since boot (the activity passes `SystemClock.elapsedRealtime()` as `now`), which a child
 * can't wind on by changing the date. Pure, so it is tested on the JVM.
 */
object GateClock {
    /** The time since boot (ms) a wait of [waitTicks] ends at, from [now]; 0 when there is no wait. */
    fun wakeAt(waitTicks: Long, now: Long): Long =
        if (waitTicks <= 0L) 0L else now + (waitTicks * 1000L + Config.TICKS_PER_SECOND - 1) / Config.TICKS_PER_SECOND

    /**
     * The ticks of wait left at [now] for a wait ending at [wakeAt] (0: none, or over). Never more
     * than [ParentGate.WAIT_TICKS]: after a restart of the phone the time since boot starts again,
     * so a wake-up time from before it can look far off; it then waits once more in full.
     */
    fun ticksLeft(wakeAt: Long, now: Long): Long {
        if (wakeAt <= 0L || wakeAt <= now) return 0L
        val ticks = ((wakeAt - now) * Config.TICKS_PER_SECOND + 999L) / 1000L
        return ticks.coerceAtMost(ParentGate.WAIT_TICKS.toLong())
    }
}
