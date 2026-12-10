package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.PorterDuff
import com.jaypetez.byrdman.draw.PorterDuffColorFilter
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.art.RidePose
import com.jaypetez.byrdman.art.RideSprites
import com.jaypetez.byrdman.art.StageLooks
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.RideKind
import kotlin.math.round

/**
 * Draws the rides (batch 31) for [GameRenderer]: rail track, and the vehicle round the bird
 * (the glider's wing over him, the cart round his legs, the board under his feet, the bubble
 * round all of him). Looks only: it reads the game and never changes it. The renderer turns the
 * canvas for a tilt or a flip before calling [behind] and [front], so both stay in world
 * coordinates here. Nothing here allocates per frame.
 *
 * Screen mapping as the renderer's: world x → `(x - left) * scale`, world y → `height - (y + lift) * scale`.
 */
class RidePainter {
    val names: List<String> = RideSprites.ALL.keys.toList()
    private val bitmaps: Array<Bitmap> = Array(names.size) { i ->
        val rows = RideSprites.ALL.getValue(names[i])
        Bitmap.createBitmap(RideSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    private val glider = names.indexOf("glider")
    private val cart = names.indexOf("cart")
    private val board = names.indexOf("board")
    private val rail = names.indexOf("rail")
    private val flags = BooleanArray(names.size)

    /** Tests: the ride pictures drawn in the last frame, by name. */
    val drawn: Set<String> get() = names.filterIndexed { i, _ -> flags[i] }.toSet()

    /** Tests: the last frame drew a bubble, its dodge streak. */
    @Volatile var bubbleDrawn = false
        private set
    @Volatile var streakDrawn = false
        private set

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }

    /**
     * The whole ride's opacity, set by the renderer to the bird's: a player who can't be hit fades
     * with his ride, steadily (issue #70, [com.jaypetez.byrdman.art.Flashes]).
     */
    var alpha = 255

    /** Sets [p] to [color], scaled by [alpha]. */
    private fun tint(p: Paint, color: Int) {
        p.color = color
        p.alpha = Color.alpha(color) * alpha / 255
    }
    private val rimPaint = Paint(pixel).apply { colorFilter = PorterDuffColorFilter(StageLooks.RIM, PorterDuff.Mode.SRC_IN) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val dst = RectF()
    private val rimRect = RectF()

    private var scale = 1f
    private var left = 0f
    private var height = 0f
    private var lift = 0f
    private var rimOn = false

    /** Called by the renderer at the start of each game frame with its camera; [rim] after dark. */
    fun begin(scale: Float, left: Float, height: Float, lift: Float, rim: Boolean) {
        this.scale = scale
        this.left = left
        this.height = height
        this.lift = lift
        rimOn = rim
        flags.fill(false)
        bubbleDrawn = false
        streakDrawn = false
    }

    private fun sx(x: Float) = (x - left) * scale
    private fun sy(y: Float) = height - (y + lift) * scale

    /** Picture [i], its bottom-left at world ([x], [y]), at one world unit a pixel; rimmed after dark if [rim]. */
    private fun sprite(c: Canvas, i: Int, x: Float, y: Float, paint: Paint = pixel, rim: Boolean = true) {
        flags[i] = true
        val b = bitmaps[i]
        dst.set(round(sx(x)), round(sy(y + b.height)), round(sx(x + b.width)), round(sy(y)))
        if (rim && rimOn) {
            rimPaint.alpha = paint.alpha * 3 / 4
            for (k in RIM_DX.indices) {
                rimRect.set(dst.left + RIM_DX[k] * scale, dst.top + RIM_DY[k] * scale, dst.right + RIM_DX[k] * scale, dst.bottom + RIM_DY[k] * scale)
                c.drawBitmap(b, null, rimRect, rimPaint)
            }
        }
        c.drawBitmap(b, null, dst, paint)
    }

    /** A rail tile at [col], [row]: track along the top of its cell, in the ground's tint ([paint]). */
    fun rail(c: Canvas, col: Int, row: Int, paint: Paint) {
        val t = Config.TILE
        sprite(c, rail, col * t, (row + 1) * t - RideSprites.RAIL.size, paint, rim = false)
    }

    /**
     * What goes behind the bird on [kind]: the glider's wing and its struts (over his head), or
     * the bubble's see-through fill and, while it dodges, its streak. The bird's feet are at
     * [feet], his middle at ([cx], [cy]), his head's top at [head].
     */
    fun behind(c: Canvas, g: Game, kind: RideKind, cx: Float, cy: Float, head: Float, still: Boolean) {
        pixel.alpha = alpha
        when (kind) {
            RideKind.GLIDER -> {
                val w = RideSprites.GLIDER[0].length
                val wingY = head + 3f
                // The A-frame: two struts from the wing's middle down to his hands, and the bar.
                tint(stroke, RideSprites.PALETTE.getValue('K'))
                stroke.strokeWidth = 1.2f * scale
                c.drawLine(sx(cx - 1f), sy(wingY), sx(cx - 7f), sy(cy - 1f), stroke)
                c.drawLine(sx(cx + 1f), sy(wingY), sx(cx + 7f), sy(cy - 1f), stroke)
                c.drawLine(sx(cx - 8f), sy(cy - 1f), sx(cx + 8f), sy(cy - 1f), stroke)
                sprite(c, glider, cx - w / 2f + 2f, wingY)
            }
            RideKind.BUBBLE -> {
                val r = RideSprites.BUBBLE_RADIUS
                if (RidePose.streak(g.dashTicks, still)) {
                    // A dodge: three speed lines trailing behind it, longest in the middle.
                    streakDrawn = true
                    tint(stroke, Color.argb(200, 255, 255, 255))
                    stroke.strokeWidth = 1.2f * scale
                    val k = g.dashTicks.toFloat() / Config.BUBBLE_DASH_TICKS
                    for (i in -1..1) {
                        val len = (if (i == 0) 16f else 10f) * (0.5f + 0.5f * k)
                        val y = cy + i * 6f
                        c.drawLine(sx(cx - r - 3f - len), sy(y), sx(cx - r - 3f), sy(y), stroke)
                    }
                }
                tint(fill, RideSprites.BUBBLE_FILL)
                c.drawCircle(sx(cx), sy(cy), r * scale, fill)
            }
            RideKind.CART, RideKind.BOARD -> Unit
        }
    }

    /** What goes in front of the bird on [kind]: the cart round his legs, the board under his feet, the bubble's rims and shine. */
    fun front(c: Canvas, kind: RideKind, cx: Float, cy: Float, feet: Float) {
        pixel.alpha = alpha
        when (kind) {
            RideKind.CART -> sprite(c, cart, cx - RideSprites.CART[0].length / 2f, feet)
            RideKind.BOARD -> sprite(c, board, cx - RideSprites.BOARD[0].length / 2f, feet - 1f)
            RideKind.BUBBLE -> {
                bubbleDrawn = true
                val r = RideSprites.BUBBLE_RADIUS
                tint(stroke, RideSprites.BUBBLE_RIM)
                stroke.strokeWidth = 1.6f * scale
                c.drawCircle(sx(cx), sy(cy), r * scale, stroke)
                tint(stroke, RideSprites.BUBBLE_EDGE)
                stroke.strokeWidth = 0.8f * scale
                c.drawCircle(sx(cx), sy(cy), (r - 1.2f) * scale, stroke)
                // The shine: an arc and a dot, top left.
                tint(stroke, RideSprites.BUBBLE_SHINE)
                stroke.strokeWidth = 1.4f * scale
                dst.set(sx(cx - r + 4f), sy(cy + r - 4f), sx(cx + r - 4f), sy(cy - r + 4f))
                c.drawArc(dst, 195f, 50f, false, stroke)
                tint(fill, RideSprites.BUBBLE_SHINE)
                c.drawCircle(sx(cx - r * 0.25f), sy(cy + r * 0.72f), 1f * scale, fill)
            }
            RideKind.GLIDER -> Unit
        }
    }

    private companion object {
        // The after-dark rim: one art pixel left, right and up (as the renderer's).
        val RIM_DX = floatArrayOf(-1f, 1f, 0f)
        val RIM_DY = floatArrayOf(0f, 0f, -1f)
    }
}
