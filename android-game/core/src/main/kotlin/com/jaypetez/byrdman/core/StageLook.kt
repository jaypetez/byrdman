package com.jaypetez.byrdman.core

/**
 * The time of day a stage is played at. Looks only: the app picks the sky, tint and sun or moon.
 * [MIDNIGHT] (the night city's, appended) is near-black and full of stars.
 * [STOPPED] (the Clockwork Tower's last stage, appended) is the stopped hour: the clock that brings
 * the morning is jammed, so it is darker still, a near-black sky with a small dim moon, lit by the great
 * clock face's amber glow low down.
 */
enum class TimeOfDay {
    DAWN, NOON, SUNSET, DUSK, NIGHT, MIDNIGHT, STOPPED;

    /** After dark: a moon, stars, and a pale rim round the bird and the critters. */
    val afterDark get() = this == DUSK || this == NIGHT || this == MIDNIGHT || this == STOPPED
}

/**
 * A stage's weather, drawn as a light overlay. Looks only. [SANDSTORM] is blowing sand (the
 * desert's gusts); [HAZE] is heat shimmer over the ground. [EMBERS] are sparks rising from the
 * volcano's lava, [ASH] grey flakes drifting down from its smoke. [WISPS] are thin streaks of cloud
 * blowing past the sky castle. [BUBBLES] (rising) and [PLANKTON] (drifting motes) are the coral reef's.
 * [STARDUST] (motes of dust drifting slowly up off the Moon, glinting, never twinkling) is the Moon's.
 */
enum class Weather { NONE, RAIN, STORM, FOG, LEAVES, PETALS, SNOW, BLIZZARD, FIREFLIES, SANDSTORM, HAZE, EMBERS, ASH, WISPS, BUBBLES, PLANKTON, STARDUST }

/**
 * How a stage looks: its [time] of day and [weather]. It is read from `stages.txt` (a
 * `look: <time> <weather>` line) and only ever drawn: [Game] never sees it, so it can't change
 * play, fingerprints or replays.
 */
data class StageLook(val time: TimeOfDay, val weather: Weather) {
    companion object {
        /** A stage without a `look:` line: a clear noon. */
        val DEFAULT = StageLook(TimeOfDay.NOON, Weather.NONE)

        /** Endless and Zen pick one of these by seed (calm looks: Endless is long). */
        val ENDLESS = listOf(
            StageLook(TimeOfDay.NOON, Weather.NONE),
            StageLook(TimeOfDay.DAWN, Weather.PETALS),
            StageLook(TimeOfDay.SUNSET, Weather.LEAVES),
            StageLook(TimeOfDay.DUSK, Weather.FIREFLIES),
            StageLook(TimeOfDay.NIGHT, Weather.NONE),
        )

        /** The daily challenge picks one of these by its seed, so everyone sees the same sky that day. */
        val DAILY = listOf(
            StageLook(TimeOfDay.DAWN, Weather.NONE),
            StageLook(TimeOfDay.NOON, Weather.PETALS),
            StageLook(TimeOfDay.NOON, Weather.RAIN),
            StageLook(TimeOfDay.SUNSET, Weather.NONE),
            StageLook(TimeOfDay.DUSK, Weather.FOG),
            StageLook(TimeOfDay.NIGHT, Weather.FIREFLIES),
        )

        /** Reads "<time> <weather>" (case-insensitive), e.g. "night storm". */
        fun parse(text: String): StageLook {
            val parts = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            require(parts.size == 2) { "a look is '<time> <weather>', not '$text'" }
            val time = TimeOfDay.entries.firstOrNull { it.name.equals(parts[0], ignoreCase = true) }
                ?: throw IllegalArgumentException("unknown time of day '${parts[0]}' (one of ${TimeOfDay.entries.joinToString { it.name.lowercase() }})")
            val weather = Weather.entries.firstOrNull { it.name.equals(parts[1], ignoreCase = true) }
                ?: throw IllegalArgumentException("unknown weather '${parts[1]}' (one of ${Weather.entries.joinToString { it.name.lowercase() }})")
            return StageLook(time, weather)
        }

        /** One of [list] for [seed]; a plain function of the seed (no randomness). */
        fun pick(list: List<StageLook>, seed: Long): StageLook {
            var h = seed * -0x61c8864680b583ebL
            h = h xor (h ushr 29)
            return list[Math.floorMod(h, list.size.toLong()).toInt()]
        }
    }
}
