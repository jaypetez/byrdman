package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.TimeOfDay

/**
 * The time of day each world's map is drawn at, in front of that world's own scenery (looks only):
 * Night City and the Clockwork Tower after dark, the Volcano at sunset, the Forest at dawn, the rest at noon. Every map's
 * text keeps its dark rim on all of them (`PolishRenderTest`).
 */
object WorldMapLook {
    fun time(world: Int): TimeOfDay = when (world) {
        2 -> TimeOfDay.DAWN
        5 -> TimeOfDay.SUNSET
        7, 10 -> TimeOfDay.NIGHT
        else -> TimeOfDay.NOON
    }
}
