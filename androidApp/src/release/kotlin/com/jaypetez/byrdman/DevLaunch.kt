package com.jaypetez.byrdman

import android.content.Intent

/**
 * Release builds: no launch extras. The activity is exported (it is the launcher), so any app
 * could send them; a Play build always opens the menus with the player at the controls
 * (#157, #227). Debug builds have their own `DevLaunch` that reads them.
 */
object DevLaunch {
    @Suppress("UNUSED_PARAMETER")
    fun read(intent: Intent): LaunchRequest = LaunchRequest.NONE
}
