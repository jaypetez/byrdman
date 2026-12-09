package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.StageLook
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * The colours and weather of a [StageLook], as pure Kotlin so they are unit-tested. Colours are
 * packed ARGB ints (the same as `android.graphics.Color`).
 *
 * Nothing here is random: every star and every raindrop is a function of its index, the tick and
 * the camera, so a frame is the same every time it is drawn (screenshots are stable), and nothing
 * reaches the game.
 */
object StageLooks {
    fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    /**
     * A colour change, as Android's `LightingColorFilter` does it: each channel times [mul]'s
     * channel / 255, plus [add]'s channel.
     */
    data class Tint(val mul: Int, val add: Int) {
        val none get() = mul == WHITE && add == BLACK
        fun apply(c: Int): Int = (c and (0xFF shl 24)) or (rgb(
            red(c) * red(mul) / 255 + red(add), green(c) * green(mul) / 255 + green(add), blue(c) * blue(mul) / 255 + blue(add),
        ) and 0xFFFFFF)
    }

    private val WHITE = rgb(255, 255, 255)
    private val BLACK = rgb(0, 0, 0)
    val NO_TINT = Tint(WHITE, BLACK)

    enum class BodyKind { SUN, MOON }

    /** The sun or moon: centre as fractions of the screen, radius as a fraction of its height. */
    data class Body(val kind: BodyKind, val fx: Float, val fy: Float, val radius: Float, val color: Int)

    /** Everything a time of day decides. */
    data class Sky(
        /** The sky's gradient, top to the horizon. */
        val top: Int,
        val bottom: Int,
        /** On the far scenery and the colour under it: the full change. */
        val backdrop: Tint,
        /** On ground tiles: the same idea, much gentler, so the ground stays clear. Hazards get none. */
        val tiles: Tint,
        val body: Body,
        /** Stars (night only), and whether the bird and enemies get a pale rim so they read on a dark sky. */
        val stars: Int,
        val rim: Boolean,
    ) {
        /** Fog's colour at this time: the horizon, lifted toward a soft grey. */
        val fog: Int = Tint(rgb(150, 150, 150), rgb(110, 112, 118)).apply(bottom)
    }

    fun sky(time: TimeOfDay): Sky = SKIES.getValue(time)

    private val SKIES = mapOf(
        TimeOfDay.DAWN to Sky(
            rgb(124, 142, 206), rgb(252, 200, 170),
            Tint(rgb(240, 214, 222), rgb(18, 8, 10)), Tint(rgb(248, 236, 238), rgb(6, 0, 2)),
            Body(BodyKind.SUN, 0.16f, 0.23f, 0.055f, rgb(255, 226, 170)), stars = 0, rim = false,
        ),
        TimeOfDay.NOON to Sky(
            rgb(92, 172, 242), rgb(196, 232, 252),
            NO_TINT, NO_TINT,
            Body(BodyKind.SUN, 0.80f, 0.13f, 0.05f, rgb(255, 246, 196)), stars = 0, rim = false,
        ),
        TimeOfDay.SUNSET to Sky(
            rgb(96, 96, 176), rgb(252, 150, 92),
            Tint(rgb(255, 196, 168), rgb(24, 0, 0)), Tint(rgb(255, 228, 210), rgb(8, 0, 0)),
            Body(BodyKind.SUN, 0.84f, 0.25f, 0.065f, rgb(255, 172, 92)), stars = 0, rim = false,
        ),
        TimeOfDay.DUSK to Sky(
            rgb(44, 48, 108), rgb(176, 104, 132),
            Tint(rgb(150, 134, 176), rgb(10, 4, 22)), Tint(rgb(212, 200, 226), rgb(4, 0, 10)),
            Body(BodyKind.MOON, 0.22f, 0.20f, 0.04f, rgb(236, 230, 214)), stars = 14, rim = true,
        ),
        TimeOfDay.NIGHT to Sky(
            rgb(14, 20, 54), rgb(42, 56, 106),
            Tint(rgb(86, 100, 150), rgb(0, 4, 22)), Tint(rgb(172, 180, 214), rgb(0, 2, 14)),
            Body(BodyKind.MOON, 0.78f, 0.16f, 0.045f, rgb(244, 240, 222)), stars = 46, rim = true,
        ),
        // The night city's darkest hour: a near-black sky full of stars over a full moon. The tiles'
        // and scenery tints are night's, so the roofs and the far city stay readable.
        TimeOfDay.MIDNIGHT to Sky(
            rgb(6, 8, 26), rgb(30, 34, 74),
            Tint(rgb(86, 100, 150), rgb(0, 4, 22)), Tint(rgb(172, 180, 214), rgb(0, 2, 14)),
            Body(BodyKind.MOON, 0.62f, 0.14f, 0.05f, rgb(250, 248, 232)), stars = 70, rim = true,
        ),
        // The Clockwork Tower's stopped hour (batch 39): the morning never came. The darkest sky of all, a
        // warm amber glow from the great clock face low down, a few stars and a small, dim moon high up;
        // midnight's tints, so the clock face's floor and the scenery stay readable.
        TimeOfDay.STOPPED to Sky(
            rgb(5, 4, 10), rgb(42, 26, 16),
            Tint(rgb(86, 100, 150), rgb(0, 4, 22)), Tint(rgb(172, 180, 214), rgb(0, 2, 14)),
            Body(BodyKind.MOON, 0.2f, 0.12f, 0.03f, rgb(196, 190, 176)), stars = 24, rim = true,
        ),
    )

    /** The sky colour a fraction [f] of the way from the top (0) to the horizon (1). */
    fun skyAt(time: TimeOfDay, f: Float): Int {
        val s = sky(time)
        val t = f.coerceIn(0f, 1f)
        fun mix(a: Int, b: Int) = (a + (b - a) * t + 0.5f).toInt()
        return rgb(mix(red(s.top), red(s.bottom)), mix(green(s.top), green(s.bottom)), mix(blue(s.top), blue(s.bottom)))
    }

    /** The rim drawn round the bird and enemies after dark. */
    val RIM = rgb(255, 244, 214)

    /** A number in [0, 1) from [i] and [salt]: the same every time. */
    fun hash01(i: Int, salt: Int): Float {
        var h = i * -0x61c88647 + salt * 0x27d4eb2d
        h = h xor (h ushr 15)
        h *= 0x2c1b3c6d
        h = h xor (h ushr 12)
        h *= 0x297a2d39
        h = h xor (h ushr 15)
        return (h ushr 8) / 16777216f
    }

    private fun frac(x: Float) = x - floor(x)

    /** Star [i] at fractions of the screen (x, y) and its brightness 0..1. Stars keep to the sky above the far scenery (the top 30%). */
    fun star(i: Int, out: FloatArray) {
        out[0] = hash01(i, 11)
        out[1] = 0.02f + hash01(i, 12) * 0.25f
        out[2] = 0.45f + hash01(i, 13) * 0.55f
    }

    /** How a weather's particles are drawn. */
    enum class Shape {
        STREAK, FLAKE, LEAF, GLOW,
        /** Blowing sand: a short line along the wind. */
        DUST,
        /** Heat haze: a faint wavy line low over the ground that wobbles in place. */
        SHIMMER,
        /** An ember rising off the lava: a hot dot with a faint tail. */
        SPARK,
        /** A wisp of cloud blown past the sky castle: a long, thin, level streak, faint at its ends. */
        WISP,
        /** A bubble rising through the reef's water: a small pale ring. */
        BUBBLE,
        /** Plankton drifting in the reef's water: a tiny soft dot. */
        MOTE,
        /** Stardust drifting slowly up off the Moon: a tiny square speck, steady (it never twinkles). */
        SPECK,
        NONE,
    }

    /**
     * A weather's particles: how many, how they move (screen heights per tick down, screen widths
     * per tick across), their size (in art pixels), colour and how far they follow the camera.
     * Light on purpose: the play field must stay readable.
     */
    data class Spec(
        val count: Int, val fall: Float, val drift: Float, val size: Float, val color: Int, val alpha: Float,
        val shape: Shape, val sway: Float = 0f, val parallax: Float = 0.6f,
    ) {
        /** Every other leaf or petal is this shade darker. */
        val altColor: Int = Tint(rgb(200, 185, 185), 0).apply(color)
    }

    /** A weather's spec: made once per weather, never in the draw loop. */
    fun spec(weather: Weather): Spec = SPECS[weather.ordinal]

    private val SPECS: Array<Spec> = Weather.entries.map(::makeSpec).toTypedArray()

    private fun makeSpec(weather: Weather): Spec = when (weather) {
        Weather.NONE, Weather.FOG -> Spec(0, 0f, 0f, 0f, 0, 0f, Shape.NONE)
        Weather.RAIN -> Spec(46, 0.020f, -0.004f, 5f, rgb(200, 214, 240), 0.55f, Shape.STREAK)
        Weather.STORM -> Spec(80, 0.026f, -0.008f, 7f, rgb(196, 206, 236), 0.6f, Shape.STREAK)
        Weather.SNOW -> Spec(42, 0.0032f, -0.0008f, 1.6f, rgb(250, 252, 255), 0.85f, Shape.FLAKE, sway = 0.012f)
        Weather.BLIZZARD -> Spec(90, 0.007f, -0.009f, 1.4f, rgb(244, 248, 255), 0.75f, Shape.FLAKE, sway = 0.006f)
        Weather.LEAVES -> Spec(12, 0.0024f, -0.0012f, 2.4f, rgb(214, 120, 46), 0.9f, Shape.LEAF, sway = 0.03f)
        Weather.PETALS -> Spec(16, 0.0018f, -0.001f, 1.8f, rgb(250, 184, 206), 0.9f, Shape.LEAF, sway = 0.025f)
        Weather.FIREFLIES -> Spec(14, 0f, 0f, 1.3f, rgb(236, 255, 140), 0.9f, Shape.GLOW, sway = 0.03f, parallax = 0.3f)
        // Sand blown hard across the screen against the run, barely falling.
        Weather.SANDSTORM -> Spec(70, 0.0025f, -0.016f, 7f, rgb(236, 206, 150), 0.6f, Shape.DUST, sway = 0.004f)
        // A few faint ripples of hot air over the ground.
        Weather.HAZE -> Spec(16, 0f, 0f, 14f, rgb(255, 244, 222), 0.4f, Shape.SHIMMER, sway = 0.01f, parallax = 0.2f)
        // Sparks drifting up off the lava (a negative fall rises), swaying a little.
        Weather.EMBERS -> Spec(34, -0.0035f, 0.0006f, 1.1f, rgb(255, 150, 60), 0.85f, Shape.SPARK, sway = 0.012f)
        // Grey ash drifting down from the smoke, slower and lighter than snow.
        Weather.ASH -> Spec(38, 0.0022f, -0.0005f, 1.3f, rgb(152, 142, 146), 0.7f, Shape.FLAKE, sway = 0.014f)
        // Thin wisps of cloud streaming past against the run, hardly falling: high-altitude wind.
        Weather.WISPS -> Spec(18, 0.0004f, -0.006f, 22f, rgb(250, 252, 255), 0.45f, Shape.WISP, sway = 0.003f, parallax = 0.3f)
        // The coral reef (batch 37): small bubbles rising slowly, swaying; plankton drifting, hardly sinking.
        Weather.BUBBLES -> Spec(22, -0.0022f, 0f, 1.5f, rgb(228, 248, 255), 0.55f, Shape.BUBBLE, sway = 0.008f)
        Weather.PLANKTON -> Spec(40, 0.0005f, -0.0009f, 0.8f, rgb(214, 250, 224), 0.5f, Shape.MOTE, sway = 0.01f, parallax = 0.4f)
        // The Moon (batch 38): fine dust drifting up very slowly in the low gravity, pale and steady.
        Weather.STARDUST -> Spec(30, -0.0008f, -0.0004f, 0.9f, rgb(232, 230, 250), 0.5f, Shape.SPECK, sway = 0.006f, parallax = 0.35f)
    }

    /** The warm wash a sandstorm lays over the sky and the scenery, behind the tiles (ARGB). */
    val SANDSTORM_WASH = (70 shl 24) or (rgb(214, 170, 110) and 0xFFFFFF)

    /**
     * How far down the sandstorm's wash reaches on a screen [screenH] high: the ground's top (two
     * tiles up), never into the pits below it, which it turned a sandy mid-brown (#221).
     */
    fun washBottom(screenH: Float): Float =
        screenH * (com.jaypetez.byrdman.core.Config.VIEW_ROWS - 2) / com.jaypetez.byrdman.core.Config.VIEW_ROWS

    /**
     * Where weather particle [i] is: writes x and y (fractions of the screen, y down) and its
     * alpha (0..1) into [out]. A function of [tick] and [scroll] (the camera, in screen widths)
     * only. With [reducedMotion] nothing moves: tick and scroll count as 0, so the particles stand still.
     */
    fun particle(weather: Weather, i: Int, tick: Int, scroll: Float, reducedMotion: Boolean, out: FloatArray) {
        val s = spec(weather)
        val t = if (reducedMotion) 0f else tick.toFloat()
        val cam = if (reducedMotion) 0f else scroll * s.parallax
        val speed = 0.7f + hash01(i, 3) * 0.6f
        val phase = hash01(i, 4) * 2f * PI.toFloat()
        if (s.shape == Shape.GLOW) {
            // Fireflies wander about a home spot in the lower half and pulse.
            out[0] = frac(hash01(i, 1) - cam + sin(t * 0.021f + phase) * s.sway)
            out[1] = 0.38f + hash01(i, 2) * 0.48f + cos(t * 0.017f + phase) * s.sway
            out[2] = s.alpha * (if (reducedMotion) 0.8f else 0.55f + 0.45f * sin(t * 0.06f + phase) * sin(t * 0.06f + phase))
            return
        }
        if (s.shape == Shape.SHIMMER) {
            // Heat haze sits in the band just above the far scenery and the ground, wobbling and fading in and out.
            out[0] = frac(hash01(i, 1) - cam + sin(t * 0.03f + phase) * s.sway)
            out[1] = 0.34f + hash01(i, 2) * 0.5f + sin(t * 0.05f + phase) * 0.004f
            out[2] = s.alpha * (if (reducedMotion) 0.7f else 0.4f + 0.6f * sin(t * 0.025f + phase) * sin(t * 0.025f + phase))
            return
        }
        out[1] = frac(hash01(i, 2) + t * s.fall * speed)
        out[0] = frac(hash01(i, 1) + t * s.drift * speed - cam + sin(t * 0.04f + phase) * s.sway)
        out[2] = s.alpha * (0.6f + 0.4f * hash01(i, 5))
    }

    /** How many particles [weather] shows: fewer with reduced motion. */
    fun count(weather: Weather, reducedMotion: Boolean): Int = spec(weather).count.let { if (reducedMotion) it / 2 else it }

    /**
     * Fog: [FOG_BANDS] soft bands. Writes band [i]'s horizontal offset (a fraction of the screen
     * width, drifting slowly), its centre height (fraction of the screen) and alpha (0..255) into [out].
     */
    fun fogBand(i: Int, tick: Int, scroll: Float, reducedMotion: Boolean, out: FloatArray) {
        val t = if (reducedMotion) 0f else tick.toFloat()
        val cam = if (reducedMotion) 0f else scroll * (0.3f + 0.15f * i)
        out[0] = frac(hash01(i, 21) + t * 0.0004f * (1 + i) - cam)
        out[1] = 0.42f + i * 0.14f
        out[2] = 44f + 14f * i
    }

    const val FOG_BANDS = 3
}
