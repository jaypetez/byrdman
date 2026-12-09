package com.jaypetez.byrdman.core

/**
 * The names of the parallax backdrop sets a stage can be drawn in front of. A stage names one in
 * `stages.txt` (a `backdrop: <name>` line); the app draws it (`art/BackdropArt.kt` holds each set's
 * layers). Looks only: [Game] never sees it, so it can't change play, fingerprints or replays.
 *
 * To add a set: add its name here and its layers in the app's `BackdropArt` (a test checks the two
 * lists match).
 */
object StageBackdrop {
    /** Every set, in no particular order. Names are lower case, `a-z` and `_`. */
    val NAMES: List<String> = listOf(
        // Meadow and training
        "village", "ruins", "cavern", "rolling_hills", "lakeside", "windy_cliffs", "farmland", "crow_crags",
        // Forest
        "forest_edge", "mossy_hollow", "thorn_thicket", "deepwood", "owl_ruins",
        // Snowy Peaks
        "pine_ridge", "ice_cavern", "snow_peaks", "frozen_lake", "storm_summit",
        // Desert canyon
        "dunes", "oasis", "canyon_walls", "mesa", "vulture_roost",
        // Volcano
        "lava_fields", "obsidian_cliffs", "smoking_cone", "magma_cave", "phoenix_nest",
        // Sky castle
        "cloud_sea", "floating_isles", "castle_towers", "storm_front", "eagle_spire",
        // Night city
        "city_skyline", "rooftops", "alleys", "neon_district", "bell_tower",
        // Coral reef
        "sunlit_reef", "kelp_forest", "coral_garden", "deep_reef", "crab_cove",
        // Moon
        "earthrise", "star_fields", "crater_plains", "lunar_base", "ufo_sky",
        // Clockwork Tower
        "clock_gardens", "gear_works", "pendulum_hall", "bell_tower_top", "clock_face",
    )

    /** A stage without a `backdrop:` line (and a hand-made test level). */
    const val DEFAULT = "rolling_hills"

    /** Endless and Zen pick one of these by seed (they run on Meadow ground). */
    val ENDLESS = listOf("rolling_hills", "lakeside", "village", "farmland", "ruins", "forest_edge")

    /** The daily challenge picks one of these by its seed. */
    val DAILY = listOf("rolling_hills", "lakeside", "ruins", "windy_cliffs", "forest_edge", "farmland")

    /** Reads a `backdrop:` value: one known name. */
    fun parse(text: String): String {
        val name = text.trim()
        require(name in NAMES) { "unknown backdrop '$name' (one of ${NAMES.joinToString()})" }
        return name
    }

    /**
     * One of [list] for [seed]; a plain function of the seed (no randomness), mixed differently from
     * [StageLook.pick] so a seed's backdrop and sky don't always come as the same pair.
     */
    fun pick(list: List<String>, seed: Long): String {
        var h = (seed xor 0x5DEECE66DL) * -0x40a7b892e31b1a47L
        h = h xor (h ushr 31)
        return list[Math.floorMod(h, list.size.toLong()).toInt()]
    }
}
