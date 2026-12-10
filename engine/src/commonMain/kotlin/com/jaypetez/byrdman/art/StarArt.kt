package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.StageResult
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A stage's stars (issue #202): a five-pointed gold star with a dark outline, never the blue big-coin
 * gem (the results print "Big coins 1/3" right under them, and a child read the gems as that count).
 * An unearned star is an empty slot: a dark star with a pale edge, so it reads as "not yet" on a
 * bright sky and on a dark one. Pure Kotlin: the renderer draws the shape, tests check it.
 */
object StarArt {
    /** An earned star's fill, its shaded lower half and its outline (the pack's outline colour). */
    val FILL = StageLooks.rgb(255, 214, 54)
    val SHADE = StageLooks.rgb(244, 150, 28)
    val OUTLINE = StageLooks.rgb(62, 39, 49)

    /** An unearned star: a dark fill, mostly opaque, and a pale edge. */
    val EMPTY_FILL = (215 shl 24) or (StageLooks.rgb(46, 38, 60) and 0xFFFFFF)
    val EMPTY_EDGE = StageLooks.rgb(214, 204, 226)

    /** The inner corners' distance from the centre, as a share of the points'. */
    const val INNER = 0.48f

    /** The outline's width, as a share of the star's box. */
    const val OUTLINE_W = 0.09f

    /**
     * The star's ten corners (x, y pairs into [out], 20 floats), the first point straight up, for a
     * star filling a [size] square whose top-left is ([left], [top]) (y down, as on screen).
     */
    fun corners(left: Float, top: Float, size: Float, out: FloatArray) {
        val r = size * 0.5f * (1f - OUTLINE_W)
        val cx = left + size / 2
        // A five-pointed star's points reach higher than its feet go low: centre it on its box.
        val cy = top + size / 2 + r * 0.1f
        for (k in 0 until 10) {
            val a = -PI / 2 + k * PI / 5
            val d = if (k % 2 == 0) r else r * INNER
            out[2 * k] = cx + (d * cos(a)).toFloat()
            out[2 * k + 1] = cy + (d * sin(a)).toFloat()
        }
    }

    /**
     * What each of the three stars is for, as the results' captions say ([com.jaypetez.byrdman.ui.Words.STAR_CAPTIONS]).
     * Only STAGE CLEAR! and the results light stars by this rule: they have the run's [StageResult].
     * The map's stage cards show a count, not which stars: [com.jaypetez.byrdman.ui.Progress] keeps
     * only a stage's best star count, so a card lights that many from the left. A run that missed a
     * big coin but was flawless lights stars 1 and 3 on its results and the first two on its card.
     */
    fun earned(star: Int, r: StageResult): Boolean = when (star) {
        0 -> true
        1 -> r.allBigCoins
        else -> r.flawless
    }
}
