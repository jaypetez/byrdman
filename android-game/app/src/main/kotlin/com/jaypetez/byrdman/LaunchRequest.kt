package com.jaypetez.byrdman

/**
 * What a launch asked for through the test and adb extras ([MainActivity.EXTRA_STAGE],
 * [MainActivity.EXTRA_SEED], [MainActivity.EXTRA_AUTOPILOT]). Only debug builds read them
 * (`DevLaunch` in `src/debug`); a release build's `DevLaunch` always answers [NONE], so another
 * app can't start the autopilot demo or skip the menus on a Play install (#157, #227).
 */
data class LaunchRequest(
    /** The stage to start straight away (still subject to Full Flight and bonus rules), or null. */
    val stage: String? = null,
    /** The Endless seed to start straight away (when no stage is asked for), or null. */
    val seed: Long? = null,
    /** The autopilot plays (demo mode: earns and records nothing). */
    val autopilot: Boolean = false,
) {
    companion object {
        /** A plain launch: the menus, the player at the controls. */
        val NONE = LaunchRequest()
    }
}
