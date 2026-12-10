package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.RideKind
import kotlin.math.max
import kotlin.math.sin

/**
 * The rides' own pixel art (batch 31): the hang-glider's wing, the mine cart, the snowboard and
 * the rail track (the bubble is drawn as circles). Like [VolcanoSprites]: one character per pixel,
 * the pack's dark outline round everything, so each reads over every world's backdrop, and turned
 * into bitmaps once, when the renderer starts.
 */
object RideSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'R' to 0xFFE8483C.toInt(), // glider sail
        'r' to 0xFF9E2A2E.toInt(), // glider sail shade
        'F' to 0xFFFFF2C8.toInt(), // glider sail stripe
        'I' to 0xFF5A6E96.toInt(), // cart iron
        'i' to 0xFF3C4A6A.toInt(), // cart rivets
        'G' to 0xFFB4C2DA.toInt(), // cart rim and band
        'D' to 0xFF2A2433.toInt(), // wheel
        'H' to 0xFFE6ECF2.toInt(), // wheel hub, rail shine
        'S' to 0xFF98A2B0.toInt(), // rail steel
        'W' to 0xFFA0683C.toInt(), // sleeper wood
        'w' to 0xFF6E4426.toInt(), // sleeper shade
        'C' to 0xFFD63C8C.toInt(), // snowboard
        'Y' to 0xFFFFD541.toInt(), // snowboard stripe
    )

    /** The hang-glider's wing, over the bird's head (he hangs from it). */
    val GLIDER = listOf(
        "............KKKKKKKKKK............",
        "......KKKKKKRRRRRRRRRRKKKKKK......",
        "...KKKRRRRRRRRRFFFFRRRRRRRRRKKK...",
        ".KKRRRRRRFFFFFFFFFFFFFFFFRRRRRRKK.",
        "KRRRRFFFFFFFFFFFFFFFFFFFFFFFFRRRRK",
        "KrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrK",
        ".KKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKK.",
    )

    /** The mine cart: an iron tub round his legs and middle, on two wheels. */
    val CART = listOf(
        "KKKKKKKKKKKKKKKKKKKKKK",
        "KGGGGGGGGGGGGGGGGGGGGK",
        "KKKKKKKKKKKKKKKKKKKKKK",
        ".KIIIIIIIIIIIIIIIIIIK.",
        ".KIiIIIIIIIIIIIIIIiIK.",
        ".KIIIIIIIIIIIIIIIIIIK.",
        ".KGGGGGGGGGGGGGGGGGGK.",
        "..KIIIIIIIIIIIIIIIIK..",
        "..KKKKKKKKKKKKKKKKKK..",
        "....KKKK......KKKK....",
        "...KDHHDK....KDHHDK...",
        "....KKKK......KKKK....",
    )

    /** The snowboard under his feet, its nose and tail turned up. */
    val BOARD = listOf(
        "KK....................KK",
        "KCK..................KCK",
        ".KCKKKKKKKKKKKKKKKKKKCK.",
        ".KCCCCYYYYYYYYYYYYCCCCK.",
        "..KKKKKKKKKKKKKKKKKKKK..",
    )

    /**
     * A rail tile's track, along the top of its cell (where it is stood on): two steel rails on
     * wooden sleepers. It repeats seamlessly from cell to cell.
     */
    val RAIL = listOf(
        "KKKKKKKKKKKKKKKKKK",
        "HHHHHHHHHHHHHHHHHH",
        "SSSSSSSSSSSSSSSSSS",
        "KKKKKKKKKKKKKKKKKK",
        "..KWWK.....KWWK...",
        "KKKKKKKKKKKKKKKKKK",
        "SSSSSSSSSSSSSSSSSS",
        "KKKKKKKKKKKKKKKKKK",
        "..KwwK.....KwwK...",
        "..KKKK.....KKKK...",
    )

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf("glider" to GLIDER, "cart" to CART, "board" to BOARD, "rail" to RAIL)

    /** The bubble's colours: a pale see-through fill, a dark rim and a light one inside it, and its shine. */
    const val BUBBLE_FILL = 0x46AADCFF
    const val BUBBLE_RIM = 0xD21E3C64.toInt()
    const val BUBBLE_EDGE = 0xE6C8F0FF.toInt()
    const val BUBBLE_SHINE = 0xDCFFFFFF.toInt()
    /** The bubble's radius (world units) round the bird's middle. */
    const val BUBBLE_RADIUS = 15f

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}

/**
 * How the bird sits on a ride, as pure maths (JVM-tested): which frame of him to draw, how high
 * he sits, how the vehicle tilts and spins. Reduced motion ([still]) shows a flip as a static
 * trick pose instead of a spin, and drops the bubble's bob and its dodge streak.
 */
object RidePose {
    /** The static trick pose for a flip under reduced motion (degrees, nose up). */
    const val TRICK_POSE = -30f
    const val BOARD_TILT = 20f
    const val GLIDER_TILT = 12f

    /** A flip [flipTicks] in: a full turn backwards (nose up first) over [Config.FLIP_TICKS]; with [still], the trick pose. */
    fun flipDegrees(flipTicks: Int, still: Boolean): Float = when {
        flipTicks <= 0 -> 0f
        still -> TRICK_POSE
        else -> -360f * flipTicks.coerceAtMost(Config.FLIP_TICKS) / Config.FLIP_TICKS
    }

    /** Tilted with the climb: nose up rising, down falling ([perVy] degrees a unit of speed), no more than [limit]. */
    fun tilt(vy: Float, perVy: Float, limit: Float): Float = (-vy * perVy).coerceIn(-limit, limit)

    /** The snowboard's (and the bird's on it) angle: level on the ground, tilted with the jump, spinning in a flip. */
    fun boardDegrees(vy: Float, onGround: Boolean, flipTicks: Int, still: Boolean): Float = when {
        flipTicks > 0 -> flipDegrees(flipTicks, still)
        onGround -> 0f
        else -> tilt(vy, 4f, BOARD_TILT)
    }

    fun gliderDegrees(vy: Float): Float = tilt(vy, 5f, GLIDER_TILT)

    /** The whole ride's angle on screen (degrees, clockwise). */
    fun degrees(kind: RideKind, vy: Float, onGround: Boolean, flipTicks: Int, still: Boolean): Float = when (kind) {
        RideKind.BOARD -> boardDegrees(vy, onGround, flipTicks, still)
        RideKind.GLIDER -> gliderDegrees(vy)
        RideKind.CART, RideKind.BUBBLE -> 0f
    }

    /** Which of his frames: hanging from the glider (wing up), sat in the cart, standing on the board, curled in the bubble. */
    fun frame(kind: RideKind): String = when (kind) {
        RideKind.GLIDER -> "jump"
        RideKind.CART, RideKind.BOARD -> "run1"
        RideKind.BUBBLE -> "fall"
    }

    /** How far above his feet he is drawn: up in the cart's seat, on top of the board. */
    fun seat(kind: RideKind): Float = when (kind) {
        RideKind.CART -> 2f
        RideKind.BOARD -> 3f
        RideKind.GLIDER, RideKind.BUBBLE -> 0f
    }

    /** The bubble's gentle bob (world units), none with reduced motion. */
    fun bob(tick: Int, still: Boolean): Float = if (still) 0f else sin(tick * 0.1f) * 1.2f

    /** A streak behind the bubble while it dodges, none with reduced motion. */
    fun streak(dashTicks: Int, still: Boolean): Boolean = dashTicks > 0 && !still

    /** Coins a trick paid: the flips landed since [before], [Config.FLIP_COINS] each. */
    fun trickCoins(before: Int, now: Int): Int = max(0, now - before) * Config.FLIP_COINS

    private val LABELS = Array(64) { "+$it" }

    /** "+N", made once for every likely N (drawing it allocates nothing). */
    fun label(n: Int): String = if (n in LABELS.indices) LABELS[n] else "+$n"
}
