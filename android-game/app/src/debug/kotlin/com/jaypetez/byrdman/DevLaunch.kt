package com.jaypetez.byrdman

import android.content.Intent

/**
 * Debug builds: the launch extras tests and adb use (`--es stage 0-1`, `--el seed 42`,
 * `--ez autopilot true`). Release builds have their own `DevLaunch` that ignores them all.
 */
object DevLaunch {
    fun read(intent: Intent): LaunchRequest = LaunchRequest(
        stage = intent.getStringExtra(MainActivity.EXTRA_STAGE),
        seed = if (intent.hasExtra(MainActivity.EXTRA_SEED)) intent.getLongExtra(MainActivity.EXTRA_SEED, System.nanoTime()) else null,
        autopilot = intent.getBooleanExtra(MainActivity.EXTRA_AUTOPILOT, false),
    )
}
