package com.jaypetez.byrdman.art

import kotlin.math.sin

/**
 * The small decorative movements of things in a stage (#208), each still with reduced motion, as
 * [FeatherArt.bob] already was: a pickup's bob and a crumbling tile's shake.
 */
object Bobbing {
    /** How high pickup [id] (a coin, seeds, a power-up ring or bubble) floats at [tick], world units; 0 with [reducedMotion]. */
    fun pickup(tick: Int, id: Int, reducedMotion: Boolean): Float =
        if (reducedMotion) 0f else sin((tick + id * 13) * 0.12f) * 1.5f

    /**
     * How far a crumbling tile is shaken sideways at [tick], world units: a fast jitter while it
     * [crumbling], none otherwise or with [reducedMotion] (it shows [CRACKS] instead, standing still).
     */
    fun crumble(tick: Int, crumbling: Boolean, reducedMotion: Boolean): Float =
        if (!crumbling || reducedMotion) 0f else sin(tick * 2.1f) * 1.2f

    /** A crumbling tile's cracks with reduced motion: line segments (x0, y0, x1, y1) in a tile's 0..1 box, y down. */
    val CRACKS = floatArrayOf(
        0.20f, 0.05f, 0.40f, 0.35f,
        0.40f, 0.35f, 0.30f, 0.60f,
        0.40f, 0.35f, 0.70f, 0.50f,
        0.70f, 0.50f, 0.80f, 0.90f,
    )
}
