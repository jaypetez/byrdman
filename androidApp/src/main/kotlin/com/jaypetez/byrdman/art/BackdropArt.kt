package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.art.StageLooks.blue
import com.jaypetez.byrdman.art.StageLooks.green
import com.jaypetez.byrdman.art.StageLooks.hash01
import com.jaypetez.byrdman.art.StageLooks.red
import com.jaypetez.byrdman.art.StageLooks.rgb
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.TimeOfDay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The parallax backdrop sets behind a stage: each set is 4–5 ground layers (far to near, each
 * scrolling faster than the one behind), optional sky layers (clouds, a cave ceiling) and a band
 * of far haze. Pure Kotlin, so the sets are unit-tested; the app turns the baked pixels into
 * bitmaps once per set, screen height and time of day (`BackdropRenderer`).
 *
 * The art is drawn here in pixels, flat colours with a lit edge, to sit with the Kenney tiles.
 * Every layer is a strip [STRIP_W] art pixels wide that tiles seamlessly (all drawing wraps round),
 * placed by its [Layer.top] on a screen [ART_H] art pixels tall. Nothing is random: the same set
 * always bakes to the same pixels.
 *
 * To add a set: add its name to the core's `StageBackdrop.NAMES` and its layers to [SETS].
 */
object BackdropArt {
    /** How wide every layer strip is, in art pixels. */
    const val STRIP_W = 320

    /** The screen's height in art pixels (the view is [Config.VIEW_ROWS] tiles tall). */
    val ART_H: Int = (Config.VIEW_ROWS * Config.TILE).roundToInt()

    /** A window: shade by day, its layer's [Layer.lights] colour (untinted, so it glows) after dark. */
    const val LIGHT = 0xFF010203.toInt()

    /**
     * Where the scenery stops: the top of the ground (two tiles up). Below it the screen is the
     * pit colour ([pit]), so a gap in the ground reads as a drop, not as more grass or snow.
     */
    val PIT_TOP: Int = ART_H - (2 * Config.TILE).roundToInt()

    private val PIT_DARK = rgb(22, 18, 30)

    /** The sheet's plain earth, under the ground's surface (#221: a pit is measured against it). */
    private val EARTH = rgb(203, 129, 94)

    /**
     * The colour inside pits for [set] at [time]: its nearest layer's shade, tinted, then pushed most
     * of the way to a deep dusk. In an open-air set ([BackdropSet.openAir], the sky castle) a pit is
     * a drop into the sky: the horizon's own colour at its top, fading to [pitDeep] far below.
     */
    fun pit(set: BackdropSet, time: TimeOfDay): Int {
        if (set.openAir) return mix(StageLooks.sky(time).bottom, OPEN_AIR, 0.7f)
        var pit = mix(StageLooks.sky(time).backdrop.apply(set.ground.last().shade), PIT_DARK, 0.62f)
        // Issue #221: a pit is a drop, never a darker patch of ground. Pushed on towards the dusk until
        // it is at least [PIT_CONTRAST] darker than the earth beside it at this time of day.
        val earth = pitEarth(time)
        var n = 0
        while (contrast(pit, earth) < PIT_CONTRAST && n++ < 16) pit = mix(pit, PIT_DARK, 0.25f)
        return pit
    }

    /** The least contrast between a pit and the ground's earth beside it ([pitEarth]), as WCAG measures it (#221). */
    const val PIT_CONTRAST = 3.2f

    /** The earth a pit cuts through (the sheet's plain ground under its surface), in [time]'s tile tint. */
    fun pitEarth(time: TimeOfDay): Int = StageLooks.sky(time).tiles.apply(EARTH)


    /** WCAG contrast between two colours (1 to 21). */
    fun contrast(a: Int, b: Int): Float {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        fun l(c: Int) = 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
        val la = l(a)
        val lb = l(b)
        return ((maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)).toFloat()
    }

    /** The colour at the bottom of a pit: [pit] for a plain set, a deep blue a long way down for an open-air one. */
    fun pitDeep(set: BackdropSet, time: TimeOfDay): Int =
        if (set.openAir) mix(StageLooks.sky(time).top, PIT_DARK, 0.45f) else pit(set, time)

    private val OPEN_AIR = rgb(90, 130, 220)

    /** What a layer is drawn as. Sky layers ([overlay]) hang in the sky; the rest are ground, filled down to their foot. */
    enum class Kind(val overlay: Boolean = false) {
        HILLS, PEAKS, TREES, TRUNKS, PINES, HOUSES, RUINS, CLIFFS, WATER, ICE, BRAMBLES, CRAGS, FIELDS, CLOUD_SEA, PILLARS, WALL,
        DUNES, PALMS,
        CEILING(overlay = true), CLOUDS(overlay = true),
        // The volcano's (appended: a kind's place seeds its art, so the older sets keep their pixels).
        CONE, LAVA_FLOW,
        // The sky castle's (appended likewise).
        TOWERS, ISLES(overlay = true),
        // The night city's (appended, likewise).
        SKYLINE, ROOFTOPS, TOWER,
        // The coral reef's (batch 37, appended likewise).
        CORAL, KELP,
        // The Moon's (batch 38, appended likewise).
        CRATERS, DOMES,
        // The Clockwork Tower's (batch 39, appended likewise).
        GEARWORK, CLOCKFACE,
    }

    /**
     * One layer. [top] is where its highest point can be (art pixels from the top of the screen),
     * [rise] how much its skyline varies below that (a sky layer's height). [color] is its body,
     * [shade] the darker detail (trunks, roofs, shadow sides), [accent] the lit detail (highlights,
     * walls, stone, shimmer), [snow] snow on tops (0 for none). [count] is how many things (trees,
     * peaks, houses...) it has per strip. [parallax] is how fast it scrolls against the ground (0 =
     * still, 1 = with the ground); [haze] how far its colours fade toward the horizon (0..1).
     */
    data class Layer(
        val kind: Kind,
        val top: Int,
        val rise: Int,
        val color: Int,
        val shade: Int,
        val accent: Int,
        val parallax: Float,
        val haze: Float = 0f,
        val count: Int = 6,
        val seed: Int = 0,
        val snow: Int = 0,
        val lights: Int = 0,
    )

    /** Far fog: a band of the horizon's colour from [top] to [bottom], densest ([alpha]) 60% of the way down, drawn just after ground layer [after]. */
    data class Haze(val top: Int, val bottom: Int, val alpha: Int, val after: Int)

    /**
     * [openAir]: high in the sky, so a pit is a long fall through open air ([pit], [pitDeep]).
     * [space]: on the Moon (batch 38): the sky above it is the black of space at every time of day
     * ([MoonSprites.space]), full of stars, with the Earth hanging in it instead of a sun or moon.
     */
    data class BackdropSet(val name: String, val layers: List<Layer>, val haze: Haze, val openAir: Boolean = false, val space: Boolean = false) {
        val ground: List<Layer> get() = layers.filter { !it.kind.overlay }
    }

    /**
     * A baked layer: [height] rows of [width] ARGB pixels (0 = see-through), placed at [top], then
     * [fillRows] more rows all of colour [fill] (drawn as a plain band, so they cost no bitmap).
     */
    class Baked(
        val top: Int,
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val parallax: Float,
        val fill: Int = 0,
        val fillRows: Int = 0,
    ) {
        /** Where the layer ends: below its pixels and its fill. */
        val bottom: Int get() = top + height + fillRows

        /** The haze is drawn after this layer. */
        var hazeAfter = false
    }

    /**
     * How far a layer's strip is shifted, in screen pixels (0 until [stripPx]), when the camera is
     * [camPx] screen pixels along. Reduced motion: no drift, the strips stand still.
     */
    fun offset(camPx: Float, parallax: Float, stripPx: Int, reducedMotion: Boolean): Int =
        if (reducedMotion || stripPx <= 0) 0 else Math.floorMod(floor(camPx.toDouble() * parallax).toLong(), stripPx.toLong()).toInt()

    fun of(name: String): BackdropSet = SETS[name] ?: throw IllegalArgumentException("no backdrop set '$name'")

    /** How many art rows above the ground a ground critter (a squirrel or a cannon, 20 units tall) covers. */
    const val CRITTER_ROWS = 20

    /**
     * Issue #99: the mean WCAG luminance of set [name] at [time], as baked, in the band where ground
     * critters stand (the [CRITTER_ROWS] art rows above the ground's top), over one strip. The
     * renderer works it out once per set and time, and gives critters a dark coat on a bright band
     * and a light one on a dark band (a cavern at sunset, the volcano's rock).
     */
    fun critterBand(name: String, time: TimeOfDay): Double {
        val baked = bake(of(name), time)
        val sky = StageLooks.sky(time).bottom
        var sum = 0.0
        var n = 0
        for (row in PIT_TOP - CRITTER_ROWS until PIT_TOP) for (x in 0 until STRIP_W) {
            var c = sky
            for (b in baked) {
                if (row >= b.top && row < b.top + b.height) {
                    val p = b.pixels[(row - b.top) * b.width + x % b.width]
                    val a = (p ushr 24) and 255
                    if (a == 255) c = p else if (a > 0) c = mix(c, p or (0xFF shl 24), a / 255f)
                } else if (b.fillRows > 0 && row >= b.top + b.height && row < b.bottom) {
                    c = b.fill
                }
            }
            sum += ByrdmanSprites.luminance(c)
            n++
        }
        return sum / n
    }

    // ------------------------------------------------------------------ baking

    /** [set]'s layers in the colours of [time], in its order (far to near). Slow-ish: call once per set and time. */
    fun bake(set: BackdropSet, time: TimeOfDay): List<Baked> {
        val sky = StageLooks.sky(time)
        val dark = time.afterDark
        val ordered = set.layers
        val raws = ordered.map(::paint)
        val out = ArrayList<Baked>(ordered.size)
        val groundAt = ordered.indices.filter { !ordered[it].kind.overlay }
        for ((i, layer) in ordered.withIndex()) {
            val raw = raws[i]
            // A ground layer only needs to reach down to where the next one is solid all the way down.
            val next = groundAt.firstOrNull { it > i && !layer.kind.overlay }
            // The nearest stops at the ground's top: below it is the pit colour.
            val h = if (next == null) (PIT_TOP - layer.top).coerceIn(1, raw.h) else {
                var deepest = 0
                for (x in 0 until raw.w) deepest = maxOf(deepest, ordered[next].top + solidFrom(raws[next], x))
                (deepest - layer.top + 1).coerceIn(1, raw.h)
            }
            // Rows at the foot that are all one colour aren't kept as pixels: they're drawn as a plain fill.
            var rows = h
            val footColour = raw.p[(h - 1) * raw.w]
            while (rows > 1 && footColour != 0 && (0 until raw.w).all { raw.p[(rows - 1) * raw.w + it] == footColour }) rows--
            // Nor are empty rows at the top.
            var skip = 0
            while (skip < rows - 1 && (0 until raw.w).all { raw.p[skip * raw.w + it] == 0 }) skip++
            val px = IntArray(raw.w * (rows - skip))
            for (k in px.indices) px[k] = colour(raw.p[skip * raw.w + k], layer, sky, dark)
            val fill = if (rows < h) colour(footColour, layer, sky, dark) else 0
            out += Baked(layer.top + skip, raw.w, rows - skip, px, layer.parallax, fill, h - rows).also {
                it.hazeAfter = !layer.kind.overlay && groundAt.indexOf(i) == set.haze.after
            }
        }
        return out
    }

    /** The first row of [px]'s column [x] from which it is solid to its foot ([Px.h] if its foot is see-through). */
    private fun solidFrom(px: Px, x: Int): Int {
        var y = px.h
        while (y > 0 && px.get(x, y - 1) != 0) y--
        return y
    }

    private fun colour(c: Int, layer: Layer, sky: StageLooks.Sky, dark: Boolean): Int {
        if (c == 0) return 0
        if (c == LIGHT && dark && layer.lights != 0) return layer.lights
        val base = if (c == LIGHT) layer.shade else c
        return mix(sky.backdrop.apply(base), sky.bottom, layer.haze)
    }

    /** [a] faded [t] of the way to [b]. */
    fun mix(a: Int, b: Int, t: Float): Int {
        if (t <= 0f) return a
        fun ch(x: Int, y: Int) = (x + (y - x) * t + 0.5f).toInt()
        return rgb(ch(red(a), red(b)), ch(green(a), green(b)), ch(blue(a), blue(b)))
    }

    // ------------------------------------------------------------------ painting

    /** A pixel grid whose x wraps round, so everything drawn on it tiles. */
    private class Px(val w: Int, val h: Int) {
        val p = IntArray(w * h)
        fun get(x: Int, y: Int): Int = if (y in 0 until h) p[y * w + Math.floorMod(x, w)] else 0
        fun set(x: Int, y: Int, c: Int) {
            if (y in 0 until h) p[y * w + Math.floorMod(x, w)] = c
        }
        /** Fills column [x] from row [y0] to the foot. */
        fun down(x: Int, y0: Int, c: Int) {
            for (y in maxOf(0, y0) until h) p[y * w + Math.floorMod(x, w)] = c
        }
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
            for (y in y0 until y1) for (x in x0 until x1) set(x, y, c)
        }
        fun disc(cx: Float, cy: Float, r: Float, c: Int, only: Int = -1) {
            for (y in floor(cy - r).toInt()..ceil(cy + r).toInt()) for (x in floor(cx - r).toInt()..ceil(cx + r).toInt()) {
                val dx = x + 0.5f - cx
                val dy = y + 0.5f - cy
                if (dx * dx + dy * dy <= r * r && (only == -1 || get(x, y) == only)) set(x, y, c)
            }
        }
        /** Recolours the top [n] pixels of every column's solid run that is [from] to [to]. */
        fun edge(from: Int, to: Int, n: Int) {
            for (x in 0 until w) {
                var y = 0
                while (y < h && get(x, y) == 0) y++
                for (k in 0 until n) if (get(x, y + k) == from) set(x, y + k, to)
            }
        }
    }

    private fun rnd(layer: Layer, i: Int, salt: Int) = hash01(i + layer.seed * 7919, salt + layer.kind.ordinal * 101)

    /** A smooth wave over the strip, -1..1: [terms] sines at whole multiples of [base] turns, so it tiles. */
    private fun wave(layer: Layer, x: Int, base: Int = 1, terms: Int = 3, salt: Int = 0): Float {
        var v = 0f
        var norm = 0f
        for (k in 1..terms) {
            val a = 1f / k
            v += a * sin((2 * PI * (k * base * x / STRIP_W.toFloat() + rnd(layer, k, 40 + salt))).toFloat())
            norm += a
        }
        return v / norm
    }

    /** The depth below the layer's top of a rolling skyline at [x]: 0 at its highest, [rise] at its lowest. */
    private fun rolling(layer: Layer, x: Int, rise: Int = layer.rise, base: Int = 1) =
        ((1f - wave(layer, x, base)) / 2f * rise).roundToInt()

    /** Where thing [j] of [n] stands along the strip: spread out, a little jittered. */
    private fun spot(layer: Layer, j: Int, n: Int) = ((j + 0.15f + rnd(layer, j, 1) * 0.7f) * STRIP_W / n).toInt()

    private fun dist(a: Int, b: Int): Int {
        val d = Math.floorMod(a - b, STRIP_W)
        return minOf(d, STRIP_W - d)
    }

    private fun paint(layer: Layer): Px {
        val h = if (layer.kind.overlay) layer.rise else ART_H - layer.top
        val px = Px(STRIP_W, h)
        when (layer.kind) {
            Kind.HILLS -> hills(px, layer)
            Kind.PEAKS -> peaks(px, layer, steep = 1f)
            Kind.CRAGS -> crags(px, layer)
            Kind.TREES -> trees(px, layer)
            Kind.TRUNKS -> trunks(px, layer)
            Kind.PINES -> pines(px, layer)
            Kind.HOUSES -> houses(px, layer)
            Kind.RUINS -> ruins(px, layer)
            Kind.CLIFFS -> cliffs(px, layer)
            Kind.WATER -> water(px, layer)
            Kind.ICE -> ice(px, layer)
            Kind.BRAMBLES -> brambles(px, layer)
            Kind.FIELDS -> fields(px, layer)
            Kind.CLOUD_SEA -> cloudSea(px, layer)
            Kind.PILLARS -> pillars(px, layer)
            Kind.WALL -> wall(px, layer)
            Kind.CEILING -> ceiling(px, layer)
            Kind.CLOUDS -> clouds(px, layer)
            Kind.DUNES -> dunes(px, layer)
            Kind.PALMS -> palms(px, layer)
            Kind.CONE -> cone(px, layer)
            Kind.LAVA_FLOW -> lavaFlow(px, layer)
            Kind.TOWERS -> towers(px, layer)
            Kind.ISLES -> isles(px, layer)
            Kind.SKYLINE -> skyline(px, layer)
            Kind.ROOFTOPS -> rooftops(px, layer)
            Kind.TOWER -> tower(px, layer)
            Kind.CORAL -> coral(px, layer)
            Kind.KELP -> kelp(px, layer)
            Kind.CRATERS -> craters(px, layer)
            Kind.DOMES -> domes(px, layer)
            Kind.GEARWORK -> gearwork(px, layer)
            Kind.CLOCKFACE -> clockface(px, layer)
        }
        return px
    }

    /**
     * Castle towers on a crenellated curtain wall: each tower lit on its left and shaded on its
     * right, a crenellated top or (every other one) a pointed roof, arrow slits ([Layer.shade]) down
     * its face and one small window ([LIGHT], never bigger than 1 x 2 pixels) that glows after dark.
     */
    private fun towers(px: Px, l: Layer) {
        val wallTop = (l.rise * 0.62f).toInt()
        for (x in 0 until STRIP_W) {
            px.down(x, wallTop, l.color)
            if (Math.floorMod(x, 6) < 3) { px.set(x, wallTop - 1, l.color); px.set(x, wallTop - 2, l.color) }
        }
        val n = maxOf(1, l.count)
        for (j in 0 until n) {
            val x0 = spot(l, j, n)
            val w = 10 + (rnd(l, j, 80) * 9).toInt()
            val top = 4 + (rnd(l, j, 81) * l.rise * 0.4f).toInt()
            for (xx in x0 until x0 + w) px.down(xx, top, if (xx >= x0 + w - 2) l.shade else if (xx == x0) l.accent else l.color)
            if (j % 2 == 0) {
                // A pointed roof.
                for (dy in 0..w / 2) px.rect(x0 + dy - 1, top - 1 - dy, x0 + w - dy + 1, top - dy, l.shade)
            } else {
                for (k in 0 until w step 3) { px.set(x0 + k, top - 1, l.color); px.set(x0 + k, top - 2, l.color) }
            }
            for (y in top + 6 until px.h - 6 step 12) px.rect(x0 + w / 2, y, x0 + w / 2 + 1, y + 3, l.shade)
            px.set(x0 + w / 2 - 3, top + 9, LIGHT)
            px.set(x0 + w / 2 - 3, top + 10, LIGHT)
        }
    }

    /**
     * Islands floating far off in the sky: a grassy top ([Layer.accent]) over rock ([Layer.color])
     * that tapers to a point below, shaded ([Layer.shade]) on the right. High up, over the play.
     */
    private fun isles(px: Px, l: Layer) {
        for (j in 0 until l.count) {
            val cx = spot(l, j, l.count)
            val half = 8 + (rnd(l, j, 82) * 10).toInt()
            val top = 4 + (rnd(l, j, 83) * maxOf(1, l.rise - half - 10)).toInt()
            for (dx in -half..half) {
                val f = dx.toFloat() / half
                val depth = 2 + ((1f - f * f) * half * 0.9f).toInt()
                for (y in top until top + depth) {
                    val c = if (y < top + 2) l.accent else if (dx > half / 3) l.shade else l.color
                    px.set(cx + dx, y, c)
                }
            }
        }
    }

    /**
     * Volcano cones: steep sides up to a flat crater, lit on the left and shaded on the right, lava
     * streaks ([Layer.accent]) down the lit face, a crater that glows after dark ([LIGHT], in the
     * layer's [Layer.lights]) and a plume of smoke ([Layer.snow]) rising from it.
     */
    private fun cone(px: Px, l: Layer) {
        val n = maxOf(1, l.count)
        val crest = IntArray(n) { spot(l, it, n) }
        val crater = IntArray(n) { 4 + (rnd(l, it, 60) * 5).toInt() }
        val top = IntArray(n) { 26 + (rnd(l, it, 61) * l.rise * 0.25f).toInt() }
        val slope = FloatArray(n) { 0.55f + rnd(l, it, 62) * 0.3f }
        val best = IntArray(STRIP_W) { Int.MAX_VALUE }
        val who = IntArray(STRIP_W)
        for (x in 0 until STRIP_W) for (j in 0 until n) {
            val out = maxOf(0, dist(x, crest[j]) - crater[j])
            val y = top[j] + (out * slope[j]).toInt()
            if (y < best[x]) { best[x] = y; who[x] = j }
        }
        for (x in 0 until STRIP_W) {
            val j = who[x]
            val lit = Math.floorMod(x - crest[j], STRIP_W) > STRIP_W / 2 || dist(x, crest[j]) <= crater[j]
            px.down(x, best[x], if (lit) l.color else l.shade)
        }
        for (j in 0 until n) {
            val cx = crest[j]
            // The crater's rim glows after dark.
            for (dx in -crater[j]..crater[j]) {
                px.set(cx + dx, top[j], LIGHT)
                if (abs(dx) < crater[j] - 1) px.set(cx + dx, top[j] + 1, LIGHT)
            }
            // Lava streaks down the lit face, wandering a little.
            for (k in 0 until 2) {
                var x = cx - crater[j] + 1 + k * 2
                var y = top[j] + 1
                val len = 10 + (rnd(l, j * 3 + k, 63) * 18).toInt()
                for (s in 0 until len) {
                    px.set(x, y, l.accent)
                    y++
                    if (hash01(j * 37 + k * 11 + s, 64) < 0.55f) x--
                }
            }
            // Smoke: puffs drifting up and to the right of the crater.
            if (l.snow != 0) for (p in 0 until 5) {
                val r = 3f + p * 0.9f
                val py = top[j] - 4f - p * 5f
                if (py - r < 0) break
                px.disc(cx + p * 2.2f + rnd(l, j * 5 + p, 65) * 2f, py, r, l.snow)
            }
        }
    }

    /**
     * A field of cooling lava: a dark crust ([Layer.color]) rolling low, lit along its top, broken by
     * cracks and pools of molten rock ([LIGHT]: [Layer.shade] by day, glowing [Layer.lights] after dark).
     */
    /**
     * Lit windows on a wall from [x0] until [x1], rows [y0] until [y1]: one pixel wide, two tall,
     * three apart, about [lit] of them lit ([LIGHT]) and the rest dark ([Layer.shade]). Never two
     * side by side, so no lit patch is ever a blob or a bar that could pass for a coin or a sign.
     */
    private fun windows(px: Px, l: Layer, j: Int, x0: Int, x1: Int, y0: Int, y1: Int, lit: Float) {
        var k = 0
        for (y in y0 until y1 - 1 step 4) for (x in x0 until x1 step 3) {
            px.set(x, y, if (hash01(j * 977 + k, 80 + l.seed) < lit) LIGHT else l.shade)
            px.set(x, y + 1, px.get(x, y))
            k++
        }
    }

    /**
     * A city skyline: blocks of flat-roofed towers of many heights, lit on the left edge ([Layer.accent]),
     * shaded on the right, with rows of small windows that light up after dark ([Layer.lights]),
     * and an antenna or a water tank on some roofs.
     */
    private fun skyline(px: Px, l: Layer) {
        val ground = l.rise
        for (x in 0 until STRIP_W) px.down(x, ground, l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val w = 12 + (rnd(l, j, 81) * 14).toInt()
            val tall = (l.rise * (0.35f + 0.65f * rnd(l, j, 82))).toInt().coerceAtLeast(10)
            val top = ground - tall
            px.rect(x, top, x + w, ground + 1, l.color)
            px.rect(x, top, x + 1, ground + 1, l.accent)
            px.rect(x + w - 2, top, x + w, ground + 1, l.shade)
            px.rect(x, top, x + w, top + 1, l.accent)
            windows(px, l, j, x + 2, x + w - 3, top + 3, ground - 2, 0.42f)
            when (j % 3) {
                // An antenna: a mast with a cross-bar.
                0 -> {
                    val h = 5 + (rnd(l, j, 83) * 6).toInt()
                    px.rect(x + w / 2, top - h, x + w / 2 + 1, top, l.shade)
                    px.rect(x + w / 2 - 1, top - h + 2, x + w / 2 + 2, top - h + 3, l.shade)
                }
                // A water tank on legs.
                1 -> {
                    px.rect(x + 3, top - 6, x + 8, top - 2, l.shade)
                    px.rect(x + 3, top - 2, x + 4, top, l.shade)
                    px.rect(x + 7, top - 2, x + 8, top, l.shade)
                }
                else -> Unit
            }
        }
    }

    /**
     * Near rooftops: flat roofs in steps of different heights, each with a parapet ([Layer.accent]),
     * a few windows in the walls below and a ventilation box; no chimney, so nothing back here looks
     * like the chimneys on the roofs you run along.
     */
    private fun rooftops(px: Px, l: Layer) {
        val n = maxOf(1, l.count)
        val height = IntArray(STRIP_W)
        for (j in 0 until n) {
            val from = spot(l, j, n)
            val to = spot(l, (j + 1) % n, n).let { if (it <= from) it + STRIP_W else it }
            val h = (rnd(l, j, 84) * (l.rise - 8)).toInt()
            for (x in from until to) height[Math.floorMod(x, STRIP_W)] = h
        }
        for (x in 0 until STRIP_W) px.down(x, height[x], l.color)
        for (x in 0 until STRIP_W) {
            px.set(x, height[x], l.accent)
            // The step's side, shaded.
            if (height[Math.floorMod(x - 1, STRIP_W)] < height[x]) for (y in height[Math.floorMod(x - 1, STRIP_W)] until height[x]) px.set(x, y, l.shade)
        }
        for (j in 0 until n) {
            val x = spot(l, j, n)
            val top = height[Math.floorMod(x + 4, STRIP_W)]
            px.rect(x + 4, top - 3, x + 10, top, l.shade)
            windows(px, l, j + 50, x + 3, x + 22, top + 5, minOf(px.h, top + 22), 0.3f)
        }
    }

    /**
     * A bell tower over the roofs (the bat's roost): a tall square shaft lit on the left, a pointed
     * roof and an open belfry with its bell hanging dark inside, above the rows the bird plays in;
     * a low line of houses at its foot.
     */
    private fun tower(px: Px, l: Layer) {
        val ground = l.rise
        for (x in 0 until STRIP_W) px.down(x, ground - 6 + rolling(l, x, rise = 4, base = 3), l.color)
        for (j in 0 until l.count) {
            val cx = spot(l, j, l.count)
            val hw = 8
            val roofTop = 2
            val shaftTop = roofTop + 16
            // The roof: a steep point.
            for (t in 0 until 16) {
                val w = (t * hw / 16f).roundToInt()
                for (dx in -w..w) px.set(cx + dx, roofTop + t, if (dx < 0) l.shade else l.color)
            }
            px.rect(cx - hw, shaftTop, cx + hw + 1, ground + 1, l.color)
            px.rect(cx - hw, shaftTop, cx - hw + 2, ground + 1, l.accent)
            px.rect(cx + hw - 1, shaftTop, cx + hw + 1, ground + 1, l.shade)
            // The belfry: a dark arch with the bell in it.
            px.rect(cx - 5, shaftTop + 3, cx + 6, shaftTop + 14, l.shade)
            px.disc(cx + 0.5f, shaftTop + 8f, 3f, l.color)
            px.rect(cx - 3, shaftTop + 10, cx + 4, shaftTop + 11, l.color)
            // Narrow slit windows down the shaft (no round clock face: nothing round and pale in
            // the rows the bird plays in, where it could pass for a sonic ring).
            windows(px, l, j + 90, cx - 5, cx + 6, shaftTop + 20, ground - 4, 0.3f)
        }
    }

    private fun lavaFlow(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) px.down(x, rolling(l, x, rise = l.rise, base = 2), l.color)
        px.edge(l.color, l.accent, 1)
        for (j in 0 until l.count * 4) {
            var x = (rnd(l, j, 66) * STRIP_W).toInt()
            var y = 3 + (rnd(l, j, 67) * (px.h - 4)).toInt()
            val len = 6 + (rnd(l, j, 68) * 16).toInt()
            for (k in 0 until len) {
                if (px.get(x, y) == l.color) px.set(x, y, LIGHT)
                x++
                if (hash01(j * 17 + k, 69) < 0.3f) y += if (hash01(j * 13 + k, 70) < 0.5f) 1 else -1
            }
        }
        // Molten runs: long and flat, never two pixels taller, so none can pass for a fireball or a
        // coin hanging in the rows the bird plays in.
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val y = rolling(l, x, rise = l.rise, base = 2) + 4 + (rnd(l, j, 71) * 6).toInt()
            val len = 8 + (rnd(l, j, 72) * 10).toInt()
            for (k in -len / 2 until len / 2) if (px.get(x + k, y) == l.color) px.set(x + k, y, LIGHT)
            for (k in -len / 2 + 3 until len / 2 - 3) if (px.get(x + k, y + 1) == l.color) px.set(x + k, y + 1, LIGHT)
        }
        // Where cracks and runs cross, keep the molten rock at most two pixels tall.
        for (x in 0 until STRIP_W) for (y in 1 until px.h - 1) {
            if (px.get(x, y) == LIGHT && px.get(x, y - 1) == LIGHT && px.get(x, y + 1) == LIGHT) px.set(x, y, l.color)
        }
    }

    /**
     * Sand dunes: sharp crests, lit on the windward (left) face and shaded on the lee, with
     * wind ripples across the lit sand.
     */
    private fun dunes(px: Px, l: Layer) {
        val n = maxOf(2, l.count)
        val crest = IntArray(n) { spot(l, it, n) }
        val height = IntArray(n) { (l.rise * (0.15f + 0.5f * rnd(l, it, 50))).toInt() }
        for (x in 0 until STRIP_W) {
            var best = l.rise
            var who = 0
            for (j in 0 until n) {
                val d = dist(x, crest[j])
                // Long gentle windward slope, a short steep lee.
                val lee = Math.floorMod(x - crest[j], STRIP_W) < STRIP_W / 2
                val y = height[j] + (d * if (lee) 0.9f else 0.35f).toInt()
                if (y < best) { best = y; who = j }
            }
            val lee = Math.floorMod(x - crest[who], STRIP_W) < STRIP_W / 2
            px.down(x, best, if (lee) l.shade else l.color)
            if (!lee) for (y in best + 3 until px.h step 5) if (hash01(x / 3 + y, 51) < 0.55f) px.set(x, y, l.accent)
        }
    }

    /** Date palms around a pool: curved trunks and drooping fronds, on a low sandy bank. */
    private fun palms(px: Px, l: Layer) {
        val ground = l.rise
        for (x in 0 until STRIP_W) px.down(x, ground + rolling(l, x, rise = 3, base = 2), l.accent)
        for (j in 0 until l.count) {
            val x0 = spot(l, j, l.count)
            val tall = (l.rise * (0.5f + 0.45f * rnd(l, j, 52))).toInt().coerceAtLeast(10)
            val lean = if (rnd(l, j, 53) < 0.5f) -1 else 1
            var topX = x0
            for (t in 0 until tall) {
                val x = x0 + lean * (t * t) / (tall * 3)
                px.set(x, ground - t, l.shade)
                px.set(x + 1, ground - t, if (t % 3 == 0) l.accent else l.shade)
                topX = x
            }
            val topY = ground - tall
            // Fronds: arcs out and down on both sides.
            for (side in listOf(-1, 1)) for (f in 0..1) {
                val len = 7 + f * 3
                for (k in 0 until len) px.set(topX + side * k, topY + (k * k) / (len + 2) - f, l.color)
                for (k in 0 until len - 2) px.set(topX + side * k, topY + 1 + (k * k) / (len + 2) - f, l.color)
            }
            px.disc(topX + 0.5f, topY + 0.5f, 2f, l.color)
        }
    }

    /** Rolling hills with a lit edge and a few bushes on top. */
    private fun hills(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) px.down(x, rolling(l, x, base = 1 + l.seed % 2), l.color)
        px.edge(l.color, l.accent, 2)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val y = rolling(l, x, base = 1 + l.seed % 2)
            px.disc(x.toFloat(), y + 1f, 2.5f + rnd(l, j, 2) * 2f, l.shade)
        }
    }

    /** A range of peaks: lit on the left, shaded on the right, with snow on the tops when [Layer.snow] is set. */
    private fun peaks(px: Px, l: Layer, steep: Float) {
        val n = l.count
        val tipX = IntArray(n) { spot(l, it, n) }
        val tipY = IntArray(n) { (l.rise * (0.45f * rnd(l, it, 3))).toInt() }
        val slope = FloatArray(n) { (0.55f + rnd(l, it, 4) * 0.5f) * steep }
        for (x in 0 until STRIP_W) {
            var best = l.rise
            var who = -1
            for (j in 0 until n) {
                val d = tipY[j] + (dist(x, tipX[j]) * slope[j]).toInt() + (if (hash01(x, 5 + j) < 0.18f) 1 else 0)
                if (d < best) { best = d; who = j }
            }
            if (who < 0) { px.down(x, l.rise, l.color); continue }
            val left = Math.floorMod(x - tipX[who], STRIP_W) > STRIP_W / 2
            px.down(x, best, if (left) l.color else l.shade)
            if (l.snow != 0) {
                val cap = tipY[who] + 3 + (l.rise - tipY[who]) / 4 + (if (hash01(x, 9) < 0.5f) 1 else 0)
                for (y in best until cap) px.set(x, y, if (left) l.snow else mix(l.snow, l.shade, 0.25f))
            }
        }
    }

    /** Tall jagged spires with bare, crooked trees between them. */
    private fun crags(px: Px, l: Layer) {
        peaks(px, l, steep = 2.6f)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count) + STRIP_W / (2 * l.count)
            var y = 0
            while (y < px.h && px.get(x, y) == 0) y++
            val tall = 7 + (rnd(l, j, 6) * 8).toInt()
            for (k in 0 until tall) px.set(x, y - k, l.shade)
            for (k in 1..3) {
                px.set(x - k, y - tall + 3 + k / 2, l.shade)
                px.set(x + k, y - tall + 5 - k, l.shade)
            }
        }
    }

    /** Round-topped trees on a low rolling ground, their crowns lit at the top left. */
    private fun trees(px: Px, l: Layer) {
        val ground = l.rise - 4
        for (x in 0 until STRIP_W) px.down(x, ground + rolling(l, x, rise = 4, base = 2), l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count).toFloat()
            val r = 4f + rnd(l, j, 7) * 4f + l.rise / 12f
            val cy = r + (ground - 2 * r) * rnd(l, j, 8)
            px.rect(x.toInt() - 1, cy.toInt(), x.toInt() + 1, ground + 4, l.shade)
            px.disc(x, cy, r, l.color)
            px.disc(x - r * 0.6f, cy + r * 0.5f, r * 0.7f, l.color)
            px.disc(x + r * 0.6f, cy + r * 0.4f, r * 0.65f, l.color)
            px.disc(x - r * 0.3f, cy - r * 0.35f, r * 0.5f, l.accent, only = l.color)
        }
    }

    /** A deep wood: tall straight trunks under a ragged canopy. */
    private fun trunks(px: Px, l: Layer) {
        val ground = l.rise
        for (x in 0 until STRIP_W) px.down(x, ground + rolling(l, x, rise = 3, base = 3), l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val w = 3 + (rnd(l, j, 10) * 4).toInt()
            val from = (rnd(l, j, 11) * 10).toInt()
            px.rect(x, from + 6, x + w, ground + 3, l.shade)
            px.rect(x, from + 6, x + 1, ground + 3, l.accent)
            // Roots, and a crown of leaves at the top.
            px.set(x - 1, ground + 1, l.shade)
            px.set(x + w, ground + 1, l.shade)
            for (k in 0..4) px.disc(x + w / 2f + (k - 2) * 4.5f, from + 4f + rnd(l, j * 5 + k, 41) * 5f, 4.5f + rnd(l, j * 5 + k, 12) * 3f, l.color)
        }
    }

    /** Pines in three tiers on a low ground, snow on their tiers when [Layer.snow] is set. */
    private fun pines(px: Px, l: Layer) {
        val ground = l.rise - 3
        for (x in 0 until STRIP_W) px.down(x, ground + rolling(l, x, rise = 3, base = 2), if (l.snow != 0) l.snow else l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val tall = (l.rise * (0.45f + 0.55f * rnd(l, j, 13))).toInt().coerceAtLeast(8)
            val tip = ground - tall
            val tier = tall / 3
            for (t in 0 until tall) {
                val inTier = t % tier
                val hw = ((t / tier) * 1.4f + inTier * 0.55f + 0.5f).toInt()
                for (dx in -hw..hw) px.set(x + dx, tip + t, if (dx < 0) l.color else l.shade)
                if (l.snow != 0 && inTier == 0) for (dx in -hw..hw) px.set(x + dx, tip + t, l.snow)
            }
            px.rect(x, ground, x + 1, ground + 3, l.shade)
        }
    }

    /** A village: cottages with pitched roofs and windows that light up after dark, a windmill, hedges. */
    private fun houses(px: Px, l: Layer) {
        val ground = l.rise
        for (x in 0 until STRIP_W) px.down(x, ground + rolling(l, x, rise = 3, base = 2), l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            if (j == 0) {
                // The windmill: a tapering tower and four sails.
                for (t in 0 until 22) {
                    val hw = 2 + t / 6
                    for (dx in -hw..hw) px.set(x + dx, ground - 22 + t, l.accent)
                }
                px.rect(x - 1, ground - 6, x + 1, ground, LIGHT)
                for (k in 0..9) {
                    px.set(x - k, ground - 20 - k, l.shade)
                    px.set(x + k, ground - 20 + k, l.shade)
                    px.set(x + k, ground - 20 - k, l.shade)
                    px.set(x - k, ground - 20 + k, l.shade)
                }
                continue
            }
            val w = 12 + (rnd(l, j, 14) * 9).toInt()
            val wall = 8 + (rnd(l, j, 15) * 6).toInt()
            val roof = w / 2 - 1
            px.rect(x, ground - wall, x + w, ground + 2, l.accent)
            for (t in 0 until roof) for (dx in -1 + t..w - t) px.set(x + dx, ground - wall - roof + t + 1, l.shade)
            // A chimney on some, windows on all.
            if (j % 2 == 0) px.rect(x + w - 4, ground - wall - roof, x + w - 2, ground - wall - roof / 2, l.shade)
            for (wx in x + 2 until x + w - 3 step 5) px.rect(wx, ground - wall + 3, wx + 2, ground - wall + 5, LIGHT)
            // A hedge beside it.
            px.disc(x + w + 4f, ground + 0.5f, 3f, l.shade)
        }
    }

    /** Ruins: broken columns and standing arches on a grassy rise, with fallen blocks. */
    private fun ruins(px: Px, l: Layer) {
        val ground = l.rise
        for (x in 0 until STRIP_W) px.down(x, ground + rolling(l, x, rise = 4, base = 2), l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val tall = (l.rise * (0.4f + 0.6f * rnd(l, j, 16))).toInt().coerceAtLeast(8)
            if (j % 3 == 1) {
                // An arch: two piers, a lintel, an open round-topped doorway.
                val w = 16 + (rnd(l, j, 17) * 8).toInt()
                px.rect(x, ground - tall, x + w, ground + 2, l.accent)
                val r = (w - 8) / 2f
                val cx = x + w / 2f
                for (y in ground - tall + 4 until ground + 2) for (xx in x + 4 until x + w - 4) {
                    val dy = (ground - tall + 4 + r) - (y + 0.5f)
                    val dx = xx + 0.5f - cx
                    if (dy <= 0 || dx * dx + dy * dy <= r * r) px.set(xx, y, 0)
                }
                for (xx in x + 4 until x + w - 4) if (px.get(xx, ground + 1) == 0) px.set(xx, ground + 1, l.color)
                px.rect(x, ground - tall, x + w, ground - tall + 1, l.shade)
                // A broken corner.
                px.rect(x + w - 3, ground - tall, x + w, ground - tall + 2, 0)
            } else {
                val w = 5 + (rnd(l, j, 18) * 3).toInt()
                for (dx in 0 until w) {
                    val top = ground - tall + (hash01(x + dx, 19) * 4).toInt()
                    for (y in top until ground + 2) px.set(x + dx, y, if (dx % 3 == 1) l.shade else l.accent)
                }
                px.rect(x - 1, ground - 1, x + w + 1, ground + 2, l.shade)
            }
            // Fallen blocks.
            px.rect(x - 7, ground - 2, x - 3, ground + 1, l.accent)
        }
    }

    /** Flat-topped cliffs with sheer sides, banded rock and grass along their tops. */
    private fun cliffs(px: Px, l: Layer) {
        var x = 0
        var j = 0
        while (x < STRIP_W) {
            val w = minOf(STRIP_W - x, 22 + (rnd(l, j, 20) * 40).toInt())
            val top = (l.rise * 0.8f * rnd(l, j, 21)).toInt()
            for (xx in x until x + w) {
                px.down(xx, top, l.color)
                for (y in top + 5 until px.h step 9) if (hash01((xx + y * 7) / 11, y + j) < 0.5f) px.set(xx, y, l.shade)
                px.set(xx, top, l.accent)
                px.set(xx, top + 1, l.accent)
            }
            // A shaded right-hand face.
            for (y in top until px.h) { px.set(x + w - 1, y, l.shade); px.set(x + w - 2, y, l.shade) }
            x += w
            j++
        }
    }

    /** Still water: the far shore's reflection along the top, and glints. */
    private fun water(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) {
            px.down(x, 0, l.color)
            val refl = 2 + rolling(l, x, rise = l.rise, base = 2)
            for (y in 0 until refl) px.set(x, y, l.shade)
        }
        for (j in 0 until l.count * 6) {
            val x = (rnd(l, j, 22) * STRIP_W).toInt()
            val y = 1 + (rnd(l, j, 23) * (px.h - 2)).toInt()
            val n = 2 + (rnd(l, j, 24) * 6).toInt()
            for (k in 0 until n) px.set(x + k, y, l.accent)
        }
    }

    /** A frozen lake: pale ice under a snowy bank, with cracks and shine. */
    private fun ice(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) {
            px.down(x, 0, l.color)
            val bank = 1 + rolling(l, x, rise = 3, base = 3)
            for (y in 0 until bank) px.set(x, y, if (l.snow != 0) l.snow else l.accent)
        }
        for (j in 0 until l.count) {
            var x = (rnd(l, j, 25) * STRIP_W).toInt()
            var y = 5 + (rnd(l, j, 26) * (px.h - 8)).toInt()
            val dir = if (rnd(l, j, 27) < 0.5f) -1 else 1
            repeat(10 + (rnd(l, j, 28) * 14).toInt()) { k ->
                px.set(x, y, l.shade)
                x += dir
                if (hash01(j * 31 + k, 29) < 0.35f) y++
            }
        }
        for (j in 0 until l.count * 3) {
            val x = (rnd(l, j, 30) * STRIP_W).toInt()
            val y = 4 + (rnd(l, j, 31) * (px.h - 6)).toInt()
            for (k in 0 until 4) px.set(x + k, y, l.accent)
        }
    }

    /** A tangle of thorny brambles: a ragged, spiky top with curling stems. */
    private fun brambles(px: Px, l: Layer) {
        val base = { x: Int -> 6 + rolling(l, x, rise = l.rise - 6, base = 2) }
        for (x in 0 until STRIP_W) {
            val spike = if (x % 4 == 0) 2 + (hash01(x, 32) * 3).toInt() else if (x % 4 == 1) 1 else 0
            px.down(x, base(x) - spike, l.color)
        }
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val r = 3f + rnd(l, j, 33) * 4f
            val cy = base(x) - r + 1
            for (k in 0 until 24) {
                val a = k * 2 * PI / 24
                if (k in 15..19) continue // an open curl
                px.set((x + r * kotlin.math.cos(a)).roundToInt(), (cy + r * sin(a)).roundToInt(), l.color)
            }
            px.set(x, (cy - r - 1).toInt(), l.shade)
        }
        px.edge(l.color, l.accent, 1)
    }

    /** Ploughed fields in stripes, haystacks and a fence along the front. */
    private fun fields(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) {
            val top = rolling(l, x, rise = l.rise, base = 1)
            for (y in top until px.h) {
                val band = (y - top) / (3 + (y - top) / 8)
                px.set(x, y, if (band % 2 == 0) l.color else l.shade)
            }
            px.set(x, top, l.accent)
        }
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val top = rolling(l, x, rise = l.rise, base = 1)
            val r = 3f + rnd(l, j, 34) * 2.5f
            for (y in 0..r.toInt()) for (dx in -r.toInt()..r.toInt()) {
                if (dx * dx + y * y <= r * r) px.set(x + dx, top + 4 - y, if (dx < 0) mix(l.accent, l.shade, 0.15f) else mix(l.accent, l.shade, 0.35f))
            }
        }
        // A fence, a little way down, on near fields only.
        if (l.parallax >= 0.5f) for (x in 0 until STRIP_W) {
            val top = rolling(l, x, rise = l.rise, base = 1) + 14
            px.set(x, top, l.accent)
            if (x % 9 == 0) for (k in -3..2) px.set(x, top + k, l.accent)
        }
    }

    /** A sea of cloud seen from above: puffy tops, flat shaded body. */
    private fun cloudSea(px: Px, l: Layer) {
        val base = l.rise
        for (x in 0 until STRIP_W) px.down(x, base, l.color)
        for (j in 0 until l.count * 3) {
            val x = spot(l, j, l.count * 3).toFloat()
            val r = 4f + rnd(l, j, 35) * (l.rise * 0.6f)
            px.disc(x, base + r * 0.4f, r, l.color)
        }
        px.edge(l.color, l.accent, 2)
        for (x in 0 until STRIP_W) for (y in base + 8 until px.h step 7) if (hash01(x / 5, y) < 0.6f) px.set(x, y, l.shade)
    }

    /**
     * The back wall of a cave, from the top of the screen to the floor, with [Layer.count] openings
     * high up where the sky (and anything farther) shows through. Streaked only above the floor,
     * so its plain lower part costs no bitmap.
     */
    private fun wall(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) px.down(x, 0, l.color)
        val streaks = l.rise
        for (j in 0 until l.count * 12) {
            val x = (rnd(l, j, 42) * STRIP_W).toInt()
            val y = (rnd(l, j, 43) * streaks).toInt()
            val n = 4 + (rnd(l, j, 44) * 10).toInt()
            for (k in 0 until n) px.set(x + k, y, if (j % 3 == 0) l.accent else l.shade)
        }
        for (j in 0 until l.count) {
            val cx = spot(l, j, l.count) + 0.5f
            val rx = 16f + rnd(l, j, 45) * 22f
            val ry = 12f + rnd(l, j, 46) * 18f
            val cy = 10f + ry * 0.6f + rnd(l, j, 47) * 30f
            for (y in (cy - ry - 2).toInt()..(cy + ry + 2).toInt()) for (x in (cx - rx - 2).toInt()..(cx + rx + 2).toInt()) {
                val dx = (x + 0.5f - cx) / rx
                val dy = (y + 0.5f - cy) / ry
                val d = dx * dx + dy * dy
                if (d <= 1f) px.set(x, y, 0) else if (d <= 1.18f && px.get(x, y) != 0) px.set(x, y, if (dy > 0) l.accent else l.shade)
            }
        }
    }

    /** Cave pillars from the roof to the floor, ragged at the edges, on a rubbly floor. */
    private fun pillars(px: Px, l: Layer) {
        val floor = px.h - (ART_H - (l.top + l.rise))
        for (x in 0 until STRIP_W) px.down(x, floor.coerceAtMost(px.h - 1) + rolling(l, x, rise = 3, base = 3), l.color)
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val w = 8 + (rnd(l, j, 36) * 12).toInt()
            for (y in 0 until px.h) {
                // Narrowest in the middle, wider at roof and floor.
                val mid = abs(y - px.h / 2f) / (px.h / 2f)
                val half = (w / 2f * (0.6f + 0.6f * mid) + sin(y * 0.07f + j * 1.7f) * 2f).toInt()
                for (dx in -half..half) px.set(x + dx, y, if (dx < -half + 2) l.accent else if (dx > half - 2) l.shade else l.color)
            }
        }
    }

    /** A cave roof hanging from the top of the screen, with stalactites (icicle-tipped when [Layer.snow] is set). */
    private fun ceiling(px: Px, l: Layer) {
        val thick = IntArray(STRIP_W) { 3 + rolling(l, it, rise = l.rise / 3, base = 2) }
        for (x in 0 until STRIP_W) {
            for (y in 0 until thick[x]) px.set(x, y, l.color)
            px.set(x, thick[x] - 1, l.shade)
        }
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count)
            val len = 5 + (rnd(l, j, 37) * (l.rise - thick[x] - 6)).toInt()
            val w = 2 + (rnd(l, j, 38) * 3).toInt()
            for (t in 0 until len) {
                val hw = (w * (1f - t.toFloat() / len)).roundToInt()
                val tip = l.snow != 0 && t > len * 2 / 3
                for (dx in -hw..hw) px.set(x + dx, thick[x] + t, if (tip) l.snow else if (dx > 0) l.shade else l.color)
            }
        }
    }

    /** Fluffy clouds in the sky, lit on top. */
    private fun clouds(px: Px, l: Layer) {
        for (j in 0 until l.count) {
            val x = spot(l, j, l.count).toFloat()
            val y = 6f + rnd(l, j, 39) * (l.rise - 14)
            val r = 4f + rnd(l, j, 40) * 4f
            for (k in -2..2) px.disc(x + k * r * 0.9f, y + abs(k) * 1.2f, r * (1.2f - abs(k) * 0.2f), l.color)
            px.rect(x.toInt() - (3 * r).toInt(), (y + r * 0.9f).toInt(), x.toInt() + (3 * r).toInt(), (y + r * 0.9f).toInt() + 1, 0)
        }
        // The undersides shaded.
        for (x in 0 until STRIP_W) for (y in px.h - 1 downTo 1) {
            if (px.get(x, y) == l.color && px.get(x, y + 1) == 0) px.set(x, y, l.shade)
        }
    }

    // ------------------------------------------------------------------ the sets

    private fun c(hex: Int) = (0xFF shl 24) or hex

    private val WHITE_CLOUD = c(0xFAFCFF)
    private val CLOUD_SHADE = c(0xDCE6F2)
    private val SNOW = c(0xF4F8FF)

    /** Distant blue mountains, used far back by several sets. */
    private fun farRange(top: Int, seed: Int, snow: Int = 0, color: Int = c(0x9DBAD8), shade: Int = c(0x86A5C9)) =
        Layer(Kind.PEAKS, top, 48, color, shade, color, parallax = 0.06f, haze = 0.45f, count = 5, seed = seed, snow = snow)

    private fun sky(seed: Int) = Layer(Kind.CLOUDS, 0, 56, WHITE_CLOUD, CLOUD_SHADE, WHITE_CLOUD, parallax = 0.03f, count = 4, seed = seed)

    private fun def(name: String, layers: List<Layer>, haze: Haze = Haze(70, 170, 110, 1)) = name to BackdropSet(name, layers, haze)

    /** Every set by name. */
    val SETS: Map<String, BackdropSet> = mapOf(
        // ------------------------------------------------------------ training and the Meadow
        def("village", listOf(
            sky(1),
            farRange(62, 1),
            Layer(Kind.HILLS, 108, 26, c(0x96CFA0), c(0x7FBF8C), c(0xAEDDB4), 0.14f, haze = 0.3f, count = 6, seed = 1),
            Layer(Kind.HOUSES, 120, 46, c(0x6FB678), c(0xB0574A), c(0xF2E2C4), 0.3f, haze = 0.08f, count = 7, seed = 1, lights = c(0xFFD86A)),
            Layer(Kind.TREES, 150, 44, c(0x4E9E5C), c(0x6A4A3A), c(0x74C27A), 0.48f, count = 6, seed = 2),
            Layer(Kind.HILLS, 186, 16, c(0x5FA85C), c(0x3F7E46), c(0x7CC06A), 0.64f, count = 8, seed = 3),
        )),
        def("ruins", listOf(
            sky(2),
            farRange(66, 2, color = c(0xA9B8D6), shade = c(0x93A4C9)),
            Layer(Kind.HILLS, 112, 24, c(0xA4C99A), c(0x8DB585), c(0xBBD9AE), 0.14f, haze = 0.3f, count = 4, seed = 4),
            Layer(Kind.RUINS, 118, 52, c(0x7DB070), c(0x9C9186), c(0xD8D0C2), 0.3f, haze = 0.06f, count = 7, seed = 2),
            Layer(Kind.HILLS, 168, 26, c(0x6BA65F), c(0x4D8546), c(0x86BD70), 0.48f, count = 5, seed = 5),
            Layer(Kind.RUINS, 190, 30, c(0x5C9650), c(0x837766), c(0xC4B9A6), 0.66f, count = 4, seed = 3),
        )),
        def("cavern", listOf(
            Layer(Kind.PEAKS, 24, 56, c(0x9C98B4), c(0x8884A4), c(0x9C98B4), 0.04f, haze = 0.4f, count = 6, seed = 7),
            Layer(Kind.WALL, 0, 110, c(0x6C6078), c(0x5A4E66), c(0x82769A), 0.1f, haze = 0.2f, count = 3, seed = 1),
            Layer(Kind.CEILING, 0, 44, c(0x55495E), c(0x41374A), c(0x665A70), 0.16f, count = 14, seed = 1),
            Layer(Kind.PILLARS, 0, 190, c(0x7A6F86), c(0x5E5469), c(0x948AA0), 0.24f, haze = 0.1f, count = 4, seed = 1),
            Layer(Kind.CRAGS, 150, 34, c(0x5E5370), c(0x4A4058), c(0x5E5370), 0.42f, count = 9, seed = 2),
            Layer(Kind.HILLS, 186, 18, c(0x54495E), c(0x40374A), c(0x6A5E76), 0.62f, count = 5, seed = 9),
        ), Haze(30, 120, 110, 0)),
        def("rolling_hills", listOf(
            sky(3),
            farRange(70, 3),
            Layer(Kind.HILLS, 110, 30, c(0x8FD0A0), c(0x7BBE8F), c(0xA8DEB6), 0.16f, haze = 0.28f, count = 3, seed = 6),
            Layer(Kind.TREES, 124, 52, c(0x5FAE68), c(0x76533F), c(0x82CC83), 0.32f, haze = 0.08f, count = 7, seed = 3),
            Layer(Kind.HILLS, 172, 24, c(0x67AE5E), c(0x4B8B48), c(0x84C670), 0.5f, count = 7, seed = 7),
            Layer(Kind.HILLS, 200, 14, c(0x579C50), c(0x3E7A3F), c(0x73B562), 0.68f, count = 5, seed = 8),
        )),
        def("lakeside", listOf(
            sky(4),
            farRange(60, 4, snow = SNOW),
            Layer(Kind.PINES, 108, 30, c(0x6E9F86), c(0x5B8C74), c(0x6E9F86), 0.12f, haze = 0.3f, count = 22, seed = 4),
            Layer(Kind.WATER, 136, 6, c(0x6FA8D6), c(0x5E93C2), c(0xC6E4F6), 0.2f, haze = 0.12f, count = 8, seed = 4),
            Layer(Kind.HILLS, 176, 22, c(0x74B36A), c(0x587F48), c(0x8CC77C), 0.46f, count = 6, seed = 10),
            Layer(Kind.TREES, 182, 40, c(0x4F9A58), c(0x6A4A3A), c(0x6FBA6E), 0.64f, count = 4, seed = 5),
        ), Haze(66, 150, 100, 0)),
        def("windy_cliffs", listOf(
            sky(5),
            Layer(Kind.CLIFFS, 70, 54, c(0xA9B6CC), c(0x95A3BC), c(0xB7C9D2), 0.07f, haze = 0.4f, seed = 1),
            Layer(Kind.WATER, 128, 4, c(0x7BA7CF), c(0x6C97C0), c(0xD0E6F4), 0.12f, haze = 0.2f, count = 6, seed = 6),
            Layer(Kind.CLIFFS, 112, 64, c(0xA88F76), c(0x8D7561), c(0x86BD6E), 0.3f, haze = 0.06f, seed = 2),
            Layer(Kind.HILLS, 180, 22, c(0x7DB466), c(0x5E9150), c(0x99CA7E), 0.5f, count = 3, seed = 11),
            Layer(Kind.HILLS, 204, 12, c(0x689F57), c(0x4C8044), c(0x85B96C), 0.68f, count = 2, seed = 12),
        ), Haze(80, 150, 100, 0)),
        def("farmland", listOf(
            sky(6),
            farRange(74, 5, color = c(0xA7BFD2), shade = c(0x93ADC4)),
            Layer(Kind.HILLS, 112, 22, c(0x9CCB94), c(0x86B880), c(0xB2D9A6), 0.14f, haze = 0.3f, count = 4, seed = 13),
            Layer(Kind.FIELDS, 128, 18, c(0xC9B26A), c(0xA88F4E), c(0xE8D488), 0.28f, haze = 0.06f, count = 5, seed = 1),
            Layer(Kind.HOUSES, 158, 30, c(0x77AE62), c(0x9E4A3E), c(0xE6D2B0), 0.44f, count = 3, seed = 2, lights = c(0xFFD86A)),
            Layer(Kind.FIELDS, 196, 10, c(0x8FB55A), c(0x76994A), c(0xB4D27A), 0.64f, count = 3, seed = 2),
        )),
        def("crow_crags", listOf(
            sky(7),
            farRange(64, 6, color = c(0x8E92B0), shade = c(0x7A7EA0)),
            Layer(Kind.CRAGS, 96, 64, c(0x7C7690), c(0x67617C), c(0x7C7690), 0.16f, haze = 0.25f, count = 7, seed = 3),
            Layer(Kind.HILLS, 150, 26, c(0x7A8E66), c(0x5D4A44), c(0x8FA076), 0.34f, haze = 0.06f, count = 6, seed = 14),
            Layer(Kind.CRAGS, 164, 50, c(0x5E5A6E), c(0x47434F), c(0x5E5A6E), 0.52f, count = 5, seed = 4),
            Layer(Kind.HILLS, 204, 14, c(0x66784F), c(0x4E5D3E), c(0x7A8C5E), 0.7f, count = 4, seed = 15),
        )),
        // ------------------------------------------------------------ the Forest
        def("forest_edge", listOf(
            sky(8),
            farRange(70, 7, color = c(0x96B4C8), shade = c(0x82A2BA)),
            Layer(Kind.TREES, 100, 44, c(0x7DB08E), c(0x6A8F78), c(0x92C2A0), 0.12f, haze = 0.32f, count = 16, seed = 6),
            Layer(Kind.TREES, 128, 56, c(0x4F9460), c(0x5E4434), c(0x6CB070), 0.28f, haze = 0.1f, count = 11, seed = 7),
            Layer(Kind.HILLS, 180, 20, c(0x4F8C4C), c(0x386B3A), c(0x68A85C), 0.48f, count = 9, seed = 16),
            Layer(Kind.TRUNKS, 150, 70, c(0x447E44), c(0x5A3E30), c(0x7A5A44), 0.68f, count = 3, seed = 1),
        )),
        def("mossy_hollow", listOf(
            Layer(Kind.TREES, 76, 60, c(0x86AE90), c(0x6E8E78), c(0x9CC0A4), 0.06f, haze = 0.45f, count = 18, seed = 8),
            Layer(Kind.TRUNKS, 92, 90, c(0x6E9A70), c(0x5E6E58), c(0x7E8E70), 0.16f, haze = 0.25f, count = 9, seed = 2),
            Layer(Kind.HILLS, 150, 34, c(0x5E9A5A), c(0x3F7440), c(0x86C070), 0.32f, count = 6, seed = 17),
            Layer(Kind.TRUNKS, 120, 82, c(0x4C8048), c(0x4E5A3E), c(0x7FA868), 0.5f, count = 5, seed = 3),
            Layer(Kind.HILLS, 200, 16, c(0x4A8244), c(0x36663A), c(0x6EAA5A), 0.7f, count = 7, seed = 18),
        ), Haze(70, 190, 130, 1)),
        def("thorn_thicket", listOf(
            sky(9),
            farRange(72, 8, color = c(0x9AAAC6), shade = c(0x8696B6)),
            Layer(Kind.TREES, 104, 46, c(0x6E9A7E), c(0x5E7666), c(0x82AE8E), 0.13f, haze = 0.3f, count = 13, seed = 9),
            Layer(Kind.BRAMBLES, 138, 38, c(0x587A48), c(0x8A4458), c(0x739456), 0.3f, haze = 0.06f, count = 9, seed = 1),
            Layer(Kind.TRUNKS, 140, 70, c(0x4A6E40), c(0x4E3A34), c(0x6A5446), 0.48f, count = 4, seed = 4),
            Layer(Kind.BRAMBLES, 192, 24, c(0x46663C), c(0x7A3A4C), c(0x5E8248), 0.68f, count = 7, seed = 2),
        )),
        def("deepwood", listOf(
            Layer(Kind.TRUNKS, 60, 110, c(0x5E7E74), c(0x4E6660), c(0x6A8A80), 0.07f, haze = 0.45f, count = 16, seed = 5),
            Layer(Kind.TRUNKS, 70, 112, c(0x4A6E58), c(0x3E5244), c(0x587E64), 0.18f, haze = 0.22f, count = 11, seed = 6),
            Layer(Kind.HILLS, 168, 24, c(0x3E6A44), c(0x2E5034), c(0x56885A), 0.34f, count = 8, seed = 19),
            Layer(Kind.TRUNKS, 90, 108, c(0x355E3A), c(0x3A2E28), c(0x5C4636), 0.52f, count = 5, seed = 7),
            Layer(Kind.HILLS, 206, 12, c(0x325A36), c(0x24442A), c(0x4A7A4E), 0.7f, count = 6, seed = 20),
        ), Haze(60, 200, 120, 1)),
        def("owl_ruins", listOf(
            sky(10),
            Layer(Kind.TREES, 86, 54, c(0x7A9C96), c(0x66847E), c(0x8EAEA8), 0.08f, haze = 0.4f, count = 17, seed = 10),
            Layer(Kind.RUINS, 104, 70, c(0x5E8A6A), c(0x7E7A86), c(0xB8B4C0), 0.2f, haze = 0.12f, count = 5, seed = 4),
            Layer(Kind.TREES, 140, 50, c(0x467A50), c(0x4E3A30), c(0x5E9662), 0.38f, count = 8, seed = 11),
            Layer(Kind.RUINS, 172, 40, c(0x3E6A44), c(0x6A6672), c(0xA29EAC), 0.56f, count = 4, seed = 5),
            Layer(Kind.HILLS, 208, 12, c(0x3A6440), c(0x2A4A30), c(0x528058), 0.72f, count = 5, seed = 21),
        )),
        // ------------------------------------------------------------ Snowy Peaks
        def("pine_ridge", listOf(
            sky(11),
            farRange(58, 9, snow = SNOW, color = c(0xA4B6D4), shade = c(0x8FA2C6)),
            Layer(Kind.PINES, 100, 40, c(0x7EA2A6), c(0x6C8E94), c(0x7EA2A6), 0.13f, haze = 0.32f, count = 24, seed = 12, snow = c(0xE8F0F8)),
            Layer(Kind.HILLS, 150, 26, c(0xDCE8F2), c(0xBCCDE0), c(0xF4F8FF), 0.3f, haze = 0.08f, count = 0, seed = 22),
            Layer(Kind.PINES, 140, 60, c(0x3E7A62), c(0x2E5E4C), c(0x3E7A62), 0.48f, count = 9, seed = 13, snow = SNOW),
            Layer(Kind.HILLS, 204, 12, c(0xC8D8E8), c(0xA8BCD2), c(0xE6EEF8), 0.68f, count = 0, seed = 23),
        )),
        def("ice_cavern", listOf(
            Layer(Kind.PEAKS, 22, 58, c(0xA8C4DE), c(0x92B0D0), c(0xA8C4DE), 0.04f, haze = 0.35f, count = 7, seed = 11, snow = c(0xE8F4FF)),
            Layer(Kind.WALL, 0, 110, c(0x7088AE), c(0x5E76A0), c(0xA6C2E2), 0.1f, haze = 0.15f, count = 4, seed = 2),
            Layer(Kind.CEILING, 0, 52, c(0x6E84AA), c(0x5A709A), c(0x86A0C4), 0.16f, count = 16, seed = 2, snow = c(0xDDF2FF)),
            Layer(Kind.PILLARS, 0, 192, c(0x8AA6C8), c(0x6E8AB2), c(0xC2DCF2), 0.24f, haze = 0.1f, count = 5, seed = 2),
            Layer(Kind.ICE, 168, 0, c(0xB4D2EC), c(0x8EB0D2), c(0xE6F4FF), 0.42f, count = 10, seed = 1, snow = SNOW),
            Layer(Kind.CRAGS, 176, 40, c(0x7A94BA), c(0x627CA4), c(0x7A94BA), 0.62f, count = 6, seed = 6, snow = c(0xDDF2FF)),
        ), Haze(30, 120, 110, 0)),
        def("snow_peaks", listOf(
            sky(12),
            farRange(46, 10, snow = SNOW, color = c(0xA8B8D8), shade = c(0x92A4CC)),
            Layer(Kind.PEAKS, 84, 74, c(0x8E9EBE), c(0x7686AA), c(0x8E9EBE), 0.15f, haze = 0.15f, count = 4, seed = 14, snow = SNOW),
            Layer(Kind.HILLS, 152, 30, c(0xE2ECF6), c(0xC2D2E4), c(0xF6FAFF), 0.32f, haze = 0.05f, count = 0, seed = 24),
            Layer(Kind.PINES, 156, 48, c(0x467E68), c(0x346452), c(0x467E68), 0.5f, count = 6, seed = 15, snow = SNOW),
            Layer(Kind.HILLS, 200, 14, c(0xCCDAEA), c(0xAEC0D6), c(0xEAF2FA), 0.7f, count = 0, seed = 25),
        )),
        def("frozen_lake", listOf(
            sky(13),
            farRange(60, 11, snow = SNOW, color = c(0x9EB2D2), shade = c(0x899EC4)),
            Layer(Kind.PINES, 108, 30, c(0x6E9294), c(0x5C7E84), c(0x6E9294), 0.12f, haze = 0.3f, count = 26, seed = 16, snow = c(0xE6EEF6)),
            Layer(Kind.ICE, 136, 0, c(0xBCD8EE), c(0x96B6D4), c(0xF0FAFF), 0.22f, haze = 0.05f, count = 12, seed = 2, snow = SNOW),
            Layer(Kind.HILLS, 182, 20, c(0xD6E2F0), c(0xB4C6DC), c(0xF2F6FC), 0.46f, count = 0, seed = 26),
            Layer(Kind.PINES, 172, 46, c(0x3A7260), c(0x2A584A), c(0x3A7260), 0.64f, count = 5, seed = 17, snow = SNOW),
        ), Haze(70, 150, 100, 0)),
        def("storm_summit", listOf(
            Layer(Kind.CLOUDS, 0, 64, c(0xC8CEDC), c(0xA8B0C2), c(0xC8CEDC), 0.03f, count = 6, seed = 14),
            Layer(Kind.PEAKS, 50, 96, c(0x96A2C2), c(0x7E8AAE), c(0x96A2C2), 0.08f, haze = 0.3f, count = 3, seed = 18, snow = SNOW),
            Layer(Kind.CLOUD_SEA, 140, 14, c(0xDCE2EE), c(0xC2CADC), c(0xF2F6FC), 0.2f, haze = 0.1f, count = 6, seed = 1),
            Layer(Kind.CRAGS, 150, 56, c(0x7886A6), c(0x606E90), c(0x7886A6), 0.4f, count = 6, seed = 7, snow = SNOW),
            Layer(Kind.HILLS, 196, 18, c(0xD0DCEA), c(0xB0C0D6), c(0xEEF4FA), 0.6f, count = 0, seed = 27),
        ), Haze(110, 170, 120, 0)),
        // ------------------------------------------------------------ the Desert canyon
        def("dunes", listOf(
            farRange(70, 20, color = c(0xD2B8B0), shade = c(0xC0A39C)),
            Layer(Kind.DUNES, 100, 30, c(0xEBCB94), c(0xD3AC72), c(0xF6DDAC), 0.14f, haze = 0.3f, count = 4, seed = 1),
            Layer(Kind.DUNES, 130, 36, c(0xE4B97A), c(0xC99A58), c(0xF0CC92), 0.3f, haze = 0.08f, count = 3, seed = 2),
            Layer(Kind.DUNES, 170, 26, c(0xDCAA66), c(0xBD8848), c(0xE9BE80), 0.5f, count = 3, seed = 3),
            Layer(Kind.DUNES, 198, 14, c(0xD29C58), c(0xB07A44), c(0xE0B072), 0.68f, count = 4, seed = 4),
        )),
        def("oasis", listOf(
            sky(15),
            farRange(64, 21, color = c(0xC8B4B8), shade = c(0xB6A0A6)),
            Layer(Kind.DUNES, 108, 26, c(0xEAD0A0), c(0xD4B07C), c(0xF6E2BA), 0.12f, haze = 0.3f, count = 4, seed = 5),
            Layer(Kind.WATER, 140, 5, c(0x5FB0C8), c(0x4E9AB4), c(0xD4F0F6), 0.22f, haze = 0.06f, count = 8, seed = 7),
            Layer(Kind.PALMS, 120, 56, c(0x4E9A56), c(0x7A5434), c(0xD8B074), 0.44f, count = 6, seed = 1),
            Layer(Kind.DUNES, 196, 16, c(0xD8A860), c(0xB88846), c(0xE6BC7A), 0.66f, count = 3, seed = 6),
        ), Haze(66, 150, 100, 0)),
        def("canyon_walls", listOf(
            sky(16),
            Layer(Kind.CLIFFS, 64, 60, c(0xC98A6A), c(0xB07658), c(0xD9A07C), 0.07f, haze = 0.4f, seed = 3),
            Layer(Kind.CLIFFS, 96, 70, c(0xB86A48), c(0x96523A), c(0xD08A5E), 0.2f, haze = 0.15f, seed = 4),
            Layer(Kind.CRAGS, 140, 50, c(0xA25A3E), c(0x84462F), c(0xA25A3E), 0.38f, count = 6, seed = 8),
            Layer(Kind.CLIFFS, 168, 30, c(0x9A5236), c(0x7A3E28), c(0xC07A4E), 0.56f, seed = 5),
            Layer(Kind.DUNES, 204, 10, c(0xC88C52), c(0xA86E3C), c(0xD8A066), 0.7f, count = 3, seed = 9),
        ), Haze(80, 150, 100, 0)),
        def("mesa", listOf(
            sky(17),
            farRange(72, 22, color = c(0xB8A0B4), shade = c(0xA48CA2)),
            Layer(Kind.CLIFFS, 118, 30, c(0xC2806A), c(0xA4664F), c(0xD89A7A), 0.16f, haze = 0.25f, seed = 6),
            Layer(Kind.DUNES, 160, 24, c(0xD7A468), c(0xB8864C), c(0xE6B97E), 0.34f, haze = 0.05f, count = 4, seed = 10),
            Layer(Kind.CLIFFS, 172, 26, c(0xA65C40), c(0x844630), c(0xC2785A), 0.52f, seed = 7),
            Layer(Kind.DUNES, 206, 10, c(0xCB9658), c(0xAA7840), c(0xDBAA6C), 0.7f, count = 5, seed = 11),
        )),
        def("vulture_roost", listOf(
            sky(18),
            Layer(Kind.CRAGS, 70, 80, c(0xA88E9A), c(0x917682), c(0xA88E9A), 0.08f, haze = 0.35f, count = 5, seed = 9),
            Layer(Kind.CLIFFS, 120, 50, c(0x9C6450), c(0x7E4C3C), c(0xB47A62), 0.22f, haze = 0.1f, seed = 8),
            // Jagged rock with bare, crooked trees: where the vulture roosts.
            Layer(Kind.CRAGS, 150, 46, c(0x7E5446), c(0x623E34), c(0x7E5446), 0.42f, count = 7, seed = 10),
            Layer(Kind.DUNES, 196, 16, c(0xB98A58), c(0x96683E), c(0xCA9C6A), 0.66f, count = 3, seed = 12),
        ), Haze(90, 160, 110, 0)),
        // ------------------------------------------------------------ the Volcano
        // Dark basalt and ash under smoke; lava ([Kind.LAVA_FLOW]) and craters ([Kind.CONE]) glow after dark.
        def("lava_fields", listOf(
            smoke(19, c(0x8C8488), c(0x6E676C)),
            farRange(70, 23, color = c(0x8E7E8C), shade = c(0x786A78)),
            Layer(Kind.CONE, 52, 90, c(0x6A5560), c(0x4E3E48), c(0xE8642C), 0.1f, haze = 0.3f, count = 2, seed = 1, snow = c(0x9A9296), lights = c(0xFFA040)),
            Layer(Kind.LAVA_FLOW, 150, 16, c(0x3C2C30), c(0xE0521E), c(0x5A4448), 0.3f, haze = 0.06f, count = 5, seed = 1, lights = c(0xFF8A2A)),
            Layer(Kind.CRAGS, 168, 40, c(0x433840), c(0x2E262C), c(0x433840), 0.46f, count = 7, seed = 11),
            Layer(Kind.HILLS, 204, 12, c(0x4A3E46), c(0x241C22), c(0x60545C), 0.66f, count = 4, seed = 31),
        ), Haze(70, 170, 100, 1)),
        def("obsidian_cliffs", listOf(
            sky(20),
            Layer(Kind.CLIFFS, 66, 56, c(0x5E5470), c(0x4A4060), c(0x7A70A0), 0.07f, haze = 0.4f, seed = 13),
            // Black glass: a dark face with a bright edge where the light catches it.
            Layer(Kind.CLIFFS, 100, 66, c(0x3A3448), c(0x26222F), c(0x8A84B0), 0.2f, haze = 0.15f, seed = 14),
            Layer(Kind.LAVA_FLOW, 158, 14, c(0x342A34), c(0xD84A1E), c(0x4E424E), 0.36f, haze = 0.04f, count = 6, seed = 2, lights = c(0xFF8A2A)),
            Layer(Kind.CRAGS, 170, 36, c(0x2E2836), c(0x1E1A24), c(0x2E2836), 0.5f, count = 8, seed = 12),
            Layer(Kind.HILLS, 206, 10, c(0x4A4256), c(0x1E1924), c(0x5E5670), 0.68f, count = 3, seed = 32),
        ), Haze(80, 160, 100, 0)),
        def("smoking_cone", listOf(
            smoke(21, c(0x7A7276), c(0x5E575C)),
            farRange(76, 24, color = c(0x9A8090), shade = c(0x846C7C)),
            // One great cone, smoking.
            Layer(Kind.CONE, 44, 120, c(0x5A4650), c(0x3E3038), c(0xF06A2C), 0.12f, haze = 0.2f, count = 1, seed = 2, snow = c(0x8E8488), lights = c(0xFFA040)),
            Layer(Kind.HILLS, 156, 24, c(0x5C5256), c(0x463E42), c(0x746A6E), 0.3f, haze = 0.05f, count = 5, seed = 33),
            Layer(Kind.LAVA_FLOW, 182, 12, c(0x3A2C2E), c(0xE45A20), c(0x564246), 0.48f, count = 5, seed = 3, lights = c(0xFF9030)),
            Layer(Kind.CRAGS, 192, 22, c(0x4C4046), c(0x221A1E), c(0x4C4046), 0.66f, count = 6, seed = 13),
        ), Haze(76, 170, 100, 1)),
        def("magma_cave", listOf(
            Layer(Kind.PEAKS, 24, 56, c(0x6A3A3A), c(0x582E30), c(0x6A3A3A), 0.04f, haze = 0.4f, count = 6, seed = 17),
            Layer(Kind.WALL, 0, 110, c(0x4A2C30), c(0x3A2024), c(0x7A3A2C), 0.1f, haze = 0.2f, count = 3, seed = 2),
            Layer(Kind.CEILING, 0, 44, c(0x3A2226), c(0x2A181C), c(0x4E3034), 0.16f, count = 14, seed = 2),
            Layer(Kind.PILLARS, 0, 190, c(0x52343A), c(0x3E262C), c(0x6E4448), 0.24f, haze = 0.1f, count = 4, seed = 2),
            Layer(Kind.LAVA_FLOW, 160, 18, c(0x3A2226), c(0xE0481C), c(0x5A3236), 0.42f, count = 6, seed = 4, lights = c(0xFF7A20)),
            Layer(Kind.HILLS, 196, 14, c(0x523236), c(0x26161A), c(0x6A4448), 0.62f, count = 5, seed = 34),
        ), Haze(30, 120, 110, 0)),
        def("phoenix_nest", listOf(
            smoke(23, c(0x6E5A62), c(0x56444C)),
            Layer(Kind.CRAGS, 60, 90, c(0x5A4456), c(0x463444), c(0x5A4456), 0.08f, haze = 0.35f, count = 5, seed = 14),
            Layer(Kind.CONE, 90, 70, c(0x4A3640), c(0x34262E), c(0xF0602A), 0.2f, haze = 0.12f, count = 2, seed = 3, snow = c(0x7A6870), lights = c(0xFFB04A)),
            Layer(Kind.LAVA_FLOW, 168, 14, c(0x36262A), c(0xE65220), c(0x523A3E), 0.4f, count = 6, seed = 5, lights = c(0xFF9A30)),
            // Jagged rock where the phoenix nests.
            Layer(Kind.CRAGS, 176, 32, c(0x4E3842), c(0x221820), c(0x4E3842), 0.64f, count = 6, seed = 15),
        ), Haze(90, 170, 110, 0)),
        // ------------------------------------------------------------ the Sky castle
        // High over a sea of cloud (every set is open air: a pit is a long fall). Pale, soft and
        // unoutlined, so no backdrop cloud can pass for a bouncy cloud or a storm cloud, and the
        // only warm light is a tower's 1 x 2 window after dark.
        sky("cloud_sea", listOf(
            sky(31),
            Layer(Kind.ISLES, 14, 40, c(0xA79CB4), c(0x8C82A0), c(0xB4D8A4), 0.02f, haze = 0.5f, count = 2, seed = 1),
            Layer(Kind.TOWERS, 92, 56, c(0xC9C6D8), c(0xA9A6BE), c(0xE6E4F0), 0.05f, haze = 0.4f, count = 3, seed = 1, lights = c(0xFFE08A)),
            Layer(Kind.CLOUD_SEA, 112, 12, c(0xEEF3FB), c(0xD8E2F0), c(0xFFFFFF), 0.12f, haze = 0.25f, count = 6, seed = 31),
            Layer(Kind.CLOUD_SEA, 168, 16, c(0xF4F7FC), c(0xDCE4F0), c(0xFFFFFF), 0.3f, haze = 0.05f, count = 7, seed = 32),
            Layer(Kind.CLOUD_SEA, 206, 12, c(0xFAFCFF), c(0xE2E9F4), c(0xFFFFFF), 0.55f, count = 6, seed = 33),
        ), Haze(60, 160, 90, 0)),
        sky("floating_isles", listOf(
            sky(32),
            Layer(Kind.ISLES, 10, 58, c(0x9E8FA8), c(0x7E7090), c(0xA6D98A), 0.04f, haze = 0.3f, count = 4, seed = 2),
            Layer(Kind.TOWERS, 96, 56, c(0xC4BED2), c(0xA49EB8), c(0xE2DEEC), 0.07f, haze = 0.35f, count = 2, seed = 4, lights = c(0xFFE08A)),
            Layer(Kind.CLOUD_SEA, 124, 10, c(0xF2EEF6), c(0xDCD6E6), c(0xFFFFFF), 0.14f, haze = 0.25f, count = 6, seed = 34),
            Layer(Kind.CLOUD_SEA, 176, 14, c(0xF8F4FA), c(0xE2DCEA), c(0xFFFFFF), 0.34f, haze = 0.05f, count = 7, seed = 35),
            Layer(Kind.CLOUD_SEA, 210, 10, c(0xFCFAFF), c(0xE8E4F0), c(0xFFFFFF), 0.58f, count = 6, seed = 36),
        ), Haze(64, 160, 90, 0)),
        sky("castle_towers", listOf(
            sky(33),
            Layer(Kind.TOWERS, 66, 92, c(0xC0BCD0), c(0xA09CB6), c(0xDEDAEA), 0.07f, haze = 0.45f, count = 4, seed = 2, lights = c(0xFFE08A)),
            Layer(Kind.CLOUD_SEA, 150, 12, c(0xEEF0F8), c(0xD6DAE8), c(0xFFFFFF), 0.18f, haze = 0.2f, count = 6, seed = 37),
            Layer(Kind.TOWERS, 112, 86, c(0xB6B2C8), c(0x96A0B4), c(0xD8D6E6), 0.3f, haze = 0.12f, count = 3, seed = 3, lights = c(0xFFD878)),
            Layer(Kind.CLOUD_SEA, 208, 10, c(0xF6F8FC), c(0xDEE4EE), c(0xFFFFFF), 0.56f, count = 6, seed = 38),
        ), Haze(70, 170, 100, 0)),
        sky("storm_front", listOf(
            Layer(Kind.CLOUDS, 0, 66, c(0x9096AA), c(0x7C8298), c(0x9096AA), 0.03f, count = 6, seed = 41),
            Layer(Kind.CLOUD_SEA, 120, 10, c(0xB4BACC), c(0xA0A6BA), c(0xC8CCDA), 0.05f, haze = 0.45f, count = 6, seed = 45),
            Layer(Kind.TOWERS, 92, 70, c(0xA8A6BC), c(0x8C8AA4), c(0xC4C2D4), 0.1f, haze = 0.35f, count = 3, seed = 5, lights = c(0xFFE08A)),
            Layer(Kind.CLOUD_SEA, 146, 14, c(0xC6CCDA), c(0xAEB6C8), c(0xDCE0EA), 0.22f, haze = 0.15f, count = 6, seed = 39),
            Layer(Kind.CLOUD_SEA, 196, 12, c(0xD2D8E4), c(0xBAC2D2), c(0xE6EAF2), 0.5f, count = 7, seed = 40),
        ), Haze(70, 170, 110, 0)),
        sky("eagle_spire", listOf(
            Layer(Kind.CLOUDS, 0, 62, c(0x8E92AA), c(0x7A7E96), c(0x8E92AA), 0.03f, count = 5, seed = 42),
            Layer(Kind.ISLES, 12, 48, c(0x9A90A8), c(0x7E7490), c(0xA0B8A0), 0.03f, haze = 0.4f, count = 2, seed = 3),
            // One great spire where the eagle roosts.
            Layer(Kind.CLOUD_SEA, 118, 10, c(0xC6CAD8), c(0xB0B6C8), c(0xD8DCE6), 0.04f, haze = 0.45f, count = 6, seed = 46),
            Layer(Kind.TOWERS, 40, 150, c(0xB2AEC6), c(0x9290AA), c(0xD2D0E2), 0.08f, haze = 0.3f, count = 1, seed = 6, lights = c(0xFFE08A)),
            Layer(Kind.CLOUD_SEA, 150, 14, c(0xD8DCEA), c(0xC0C6D8), c(0xEEF0F6), 0.24f, haze = 0.15f, count = 6, seed = 43),
            Layer(Kind.CLOUD_SEA, 204, 12, c(0xE4E8F2), c(0xCCD2E0), c(0xF4F6FA), 0.54f, count = 6, seed = 44),
        ), Haze(70, 170, 110, 0)),
    ) + nightSets() + reefSets() + moonSets() + clockSets()

    /** An open-air sky castle set: a pit in front of it is a long fall. */
    private fun sky(name: String, layers: List<Layer>, haze: Haze) = name to BackdropSet(name, layers, haze, openAir = true)

    /** Smoke and ash clouds hanging in the sky over the volcano. */
    private fun smoke(seed: Int, color: Int, shade: Int) =
        Layer(Kind.CLOUDS, 0, 56, color, shade, color, parallax = 0.03f, count = 4, seed = seed)

    // ------------------------------------------------------------ the night city
    // Towers and roofs in slate and brick, their windows lit after dark ([Kind.SKYLINE] warm, the
    // neon district's pink and cyan); every lit thing is a single pixel wide, never a blob or a bar.
    private fun nightSets(): Map<String, BackdropSet> = mapOf(
        def("city_skyline", listOf(
            smoke(25, c(0xC8C4D8), c(0xAAA6C0)),
            Layer(Kind.SKYLINE, 58, 96, c(0x8A8CB0), c(0x76789C), c(0xA4A6C6), 0.06f, haze = 0.42f, count = 9, seed = 1, lights = c(0xFFE2A0)),
            Layer(Kind.SKYLINE, 86, 92, c(0x6C6E92), c(0x585A7C), c(0x8A8CAE), 0.16f, haze = 0.24f, count = 7, seed = 2, lights = c(0xFFD27A)),
            Layer(Kind.SKYLINE, 128, 70, c(0x56587A), c(0x444664), c(0x72749A), 0.3f, haze = 0.1f, count = 6, seed = 3, lights = c(0xFFC860)),
            Layer(Kind.ROOFTOPS, 186, 30, c(0x5C4E5E), c(0x382E3A), c(0x7E7080), 0.56f, count = 5, seed = 1, lights = c(0xFFC860)),
        ), Haze(80, 180, 100, 1)),
        def("rooftops", listOf(
            smoke(26, c(0xBCC0D0), c(0xA0A4B8)),
            Layer(Kind.SKYLINE, 66, 90, c(0x8C92A8), c(0x787E96), c(0xA6ACC2), 0.06f, haze = 0.4f, count = 8, seed = 4, lights = c(0xFFE2A0)),
            Layer(Kind.ROOFTOPS, 120, 52, c(0x6E5E64), c(0x584A50), c(0x8E7E84), 0.2f, haze = 0.18f, count = 6, seed = 2, lights = c(0xFFD27A)),
            Layer(Kind.ROOFTOPS, 150, 44, c(0x5A4A50), c(0x46383E), c(0x7C6A70), 0.36f, haze = 0.08f, count = 5, seed = 3, lights = c(0xFFC860)),
            Layer(Kind.ROOFTOPS, 190, 26, c(0x5C4C52), c(0x362A2E), c(0x7C6A70), 0.58f, count = 4, seed = 4, lights = c(0xFFC860)),
        ), Haze(90, 180, 100, 1)),
        def("alleys", listOf(
            Layer(Kind.SKYLINE, 48, 120, c(0x7A7894), c(0x666480), c(0x9492AE), 0.08f, haze = 0.34f, count = 10, seed = 5, lights = c(0xFFDC94)),
            // Tall brick walls close by, on both sides of the alley.
            Layer(Kind.SKYLINE, 60, 130, c(0x6A4E4E), c(0x563E3E), c(0x8A6A66), 0.2f, haze = 0.16f, count = 5, seed = 6, lights = c(0xFFC870)),
            Layer(Kind.SKYLINE, 96, 110, c(0x5A4242), c(0x463232), c(0x7A5E5A), 0.34f, haze = 0.06f, count = 4, seed = 7, lights = c(0xFFBE5C)),
            Layer(Kind.ROOFTOPS, 196, 20, c(0x5A4C50), c(0x3C3034), c(0x7A6C70), 0.56f, count = 6, seed = 5, lights = c(0xFFBE5C)),
        ), Haze(70, 190, 120, 1)),
        def("neon_district", listOf(
            smoke(27, c(0xD0C0D8), c(0xB4A4C0)),
            Layer(Kind.SKYLINE, 60, 100, c(0x7C7AA2), c(0x68668E), c(0x9896BE), 0.06f, haze = 0.4f, count = 9, seed = 8, lights = c(0xFF7AD0)),
            Layer(Kind.SKYLINE, 90, 96, c(0x5E5C86), c(0x4A4872), c(0x7E7CA8), 0.18f, haze = 0.22f, count = 7, seed = 9, lights = c(0x6AF0FF)),
            Layer(Kind.SKYLINE, 132, 72, c(0x4C4A70), c(0x3A385C), c(0x6C6A92), 0.32f, haze = 0.08f, count = 6, seed = 10, lights = c(0xFF8AE0)),
            Layer(Kind.ROOFTOPS, 188, 28, c(0x585472), c(0x34304A), c(0x7874A0), 0.58f, count = 5, seed = 6, lights = c(0x7AF4FF)),
        ), Haze(80, 180, 100, 1)),
        def("bell_tower", listOf(
            smoke(28, c(0xB8B4CC), c(0x9C98B2)),
            Layer(Kind.SKYLINE, 70, 90, c(0x86849E), c(0x72708A), c(0xA09EB8), 0.06f, haze = 0.42f, count = 8, seed = 11, lights = c(0xFFE2A0)),
            // The bell tower, the bat's roost, high over the roofs.
            Layer(Kind.TOWER, 42, 190, c(0x6A6276), c(0x524A5E), c(0xC8C0B0), 0.14f, haze = 0.18f, count = 1, seed = 1, lights = c(0xFFD27A)),
            Layer(Kind.ROOFTOPS, 150, 44, c(0x56484E), c(0x42363C), c(0x786A70), 0.34f, haze = 0.06f, count = 5, seed = 7, lights = c(0xFFC860)),
            Layer(Kind.ROOFTOPS, 194, 22, c(0x584A50), c(0x342A2E), c(0x786A70), 0.58f, count = 4, seed = 8, lights = c(0xFFC860)),
        ), Haze(90, 180, 100, 1)),
    )

    // ------------------------------------------------------------ the coral reef
    // A sandbank and coral under a pale sea sky: coral mounds in warm pinks and oranges with pale
    // tips, kelp in deep greens, sea rock in blues. Nothing in it is round and white (an air
    // bubble), navy-outlined (a hazard) or as bright as a pickup.

    /**
     * Coral mounds: a low rolling bank ([Layer.color]) with branching coral heads on it, each a few
     * stubby branches ([Layer.shade]) with rounded pale tips ([Layer.accent]).
     */
    private fun coral(px: Px, l: Layer) {
        val bank = (l.rise * 0.6f).toInt()
        for (x in 0 until STRIP_W) px.down(x, bank + rolling(l, x, rise = maxOf(2, l.rise / 5), base = 2), l.color)
        for (j in 0 until l.count) {
            val x0 = spot(l, j, l.count)
            val tall = (l.rise * (0.35f + 0.5f * rnd(l, j, 60))).toInt().coerceAtLeast(6)
            val branches = 3 + (rnd(l, j, 61) * 3).toInt()
            for (b in 0 until branches) {
                val bx = x0 + (b - branches / 2) * 3
                val top = bank - tall + (rnd(l, j * 7 + b, 62) * tall * 0.4f).toInt()
                for (y in top until bank + 2) { px.set(bx, y, l.shade); px.set(bx + 1, y, l.shade) }
                px.disc(bx + 1f, top + 0.5f, 1.6f, l.accent)
            }
        }
    }

    /** Kelp: tall wavy strands from the foot up ([Layer.color]), a darker one between ([Layer.shade]), with leaves ([Layer.accent]). */
    private fun kelp(px: Px, l: Layer) {
        val foot = l.rise
        for (x in 0 until STRIP_W) px.down(x, foot + rolling(l, x, rise = 3, base = 3), l.shade)
        val n = maxOf(1, l.count)
        for (j in 0 until n) {
            val x0 = spot(l, j, n)
            val tall = (l.rise * (0.55f + 0.4f * rnd(l, j, 63))).toInt().coerceAtLeast(10)
            val colour = if (j % 3 == 1) l.shade else l.color
            for (t in 0 until tall) {
                val x = x0 + (sin(t * 0.25f + j).toFloat() * 2f).roundToInt()
                px.set(x, foot - t, colour)
                px.set(x + 1, foot - t, colour)
                if (t % 7 == 3) { px.set(x + 2, foot - t, l.accent); px.set(x + 3, foot - t - 1, l.accent) }
            }
        }
    }

    private fun reefSets(): Map<String, BackdropSet> = mapOf(
        def("sunlit_reef", listOf(
            Layer(Kind.WATER, 112, 10, c(0x9CD8EC), c(0x7CC4DE), c(0xD8F4FC), 0.05f, haze = 0.35f, count = 5, seed = 81),
            Layer(Kind.DUNES, 140, 30, c(0xE8D8B4), c(0xD2C098), c(0xF4E8CC), 0.14f, haze = 0.2f, count = 4, seed = 82),
            Layer(Kind.CORAL, 150, 40, c(0xD8B890), c(0xE8806C), c(0xFFD8C4), 0.3f, haze = 0.1f, count = 5, seed = 1),
            Layer(Kind.CORAL, 176, 34, c(0xD2B086), c(0xD86A5E), c(0xFFCDB8), 0.52f, count = 4, seed = 2),
        ), Haze(80, 180, 90, 0)),
        def("kelp_forest", listOf(
            Layer(Kind.HILLS, 104, 30, c(0x6AA8B4), c(0x5A96A4), c(0x82BCC6), 0.05f, haze = 0.4f, count = 4, seed = 83),
            Layer(Kind.KELP, 70, 120, c(0x3E8A5E), c(0x2E6E4C), c(0x6AB07A), 0.14f, haze = 0.25f, count = 9, seed = 1),
            Layer(Kind.KELP, 96, 100, c(0x357C52), c(0x265E40), c(0x5EA070), 0.3f, haze = 0.1f, count = 7, seed = 2),
            Layer(Kind.CORAL, 182, 28, c(0xCDAA82), c(0xC8705E), c(0xF6CDB4), 0.54f, count = 5, seed = 3),
        ), Haze(80, 180, 100, 0)),
        def("coral_garden", listOf(
            Layer(Kind.HILLS, 110, 28, c(0x7CB4C0), c(0x6AA2B0), c(0x94C6D0), 0.05f, haze = 0.4f, count = 4, seed = 84),
            Layer(Kind.CORAL, 124, 50, c(0xCAA88A), c(0xC4709A), c(0xF6D2E4), 0.14f, haze = 0.25f, count = 7, seed = 4),
            Layer(Kind.CORAL, 150, 44, c(0xD0AC86), c(0xE07A5A), c(0xFFD6BC), 0.3f, haze = 0.1f, count = 6, seed = 5),
            Layer(Kind.CORAL, 180, 30, c(0xD4B08A), c(0xD86460), c(0xFFCCB8), 0.54f, count = 5, seed = 6),
        ), Haze(80, 180, 90, 0)),
        def("deep_reef", listOf(
            Layer(Kind.CLIFFS, 72, 80, c(0x4A6A90), c(0x3A5878), c(0x6484A8), 0.05f, haze = 0.4f, count = 4, seed = 85),
            Layer(Kind.KELP, 90, 104, c(0x2E7254), c(0x225A42), c(0x56966A), 0.16f, haze = 0.22f, count = 6, seed = 4),
            Layer(Kind.CORAL, 150, 44, c(0xA88C78), c(0xB45E7E), c(0xE8B8D0), 0.3f, haze = 0.1f, count = 6, seed = 7),
            Layer(Kind.CORAL, 182, 28, c(0xB89A7E), c(0xC0605C), c(0xF2C2B0), 0.54f, count = 5, seed = 8),
        ), Haze(70, 180, 110, 0)),
        def("crab_cove", listOf(
            Layer(Kind.CLIFFS, 60, 100, c(0x6A7C98), c(0x566882), c(0x8496B2), 0.05f, haze = 0.38f, count = 3, seed = 86),
            Layer(Kind.WATER, 124, 10, c(0x8ACCE2), c(0x6CB6D2), c(0xCCEEF8), 0.12f, haze = 0.25f, count = 5, seed = 87),
            Layer(Kind.DUNES, 150, 34, c(0xDCCAA4), c(0xC6B28A), c(0xEEE0C0), 0.28f, haze = 0.1f, count = 4, seed = 88),
            Layer(Kind.CORAL, 182, 28, c(0xD2B08A), c(0xD46A5A), c(0xFFCCB6), 0.54f, count = 4, seed = 9),
        ), Haze(80, 180, 100, 1)),
    )

    // ------------------------------------------------------------ the Moon
    // Grey dust and rock under the black of space: rolling plains pocked with craters, each with a
    // lit rim and a shadowed bowl, and the domes of a lunar base with small windows. Nothing in it is
    // orange or glowing (a rover or a meteor), violet (a crystal) or pale green (a fuel can).

    /**
     * Crater plains: a low rolling plain ([Layer.color]) pocked with craters, each a shadowed bowl
     * ([Layer.shade]) under a lit rim ([Layer.accent]) on its far side.
     */
    private fun craters(px: Px, l: Layer) {
        val base = (l.rise * 0.5f).toInt()
        for (x in 0 until STRIP_W) px.down(x, base + rolling(l, x, rise = maxOf(2, l.rise / 4), base = 2), l.color)
        for (j in 0 until l.count) {
            val x0 = spot(l, j, l.count)
            val r = (4 + rnd(l, j, 70) * l.rise * 0.35f).coerceAtLeast(4f)
            val y = base + rolling(l, x0, rise = maxOf(2, l.rise / 4), base = 2) + 1
            // The bowl: a flattened disc of shade cut into the plain, its lit rim on the right.
            for (dy in 0..(r * 0.45f).toInt()) for (dx in -r.toInt()..r.toInt()) {
                val fx = dx / r
                val fy = dy / (r * 0.45f)
                if (fx * fx + fy * fy <= 1f) px.set(x0 + dx, y + dy, l.shade)
            }
            for (dx in -r.toInt()..r.toInt()) {
                val lift = (r * 0.18f * (1f - (dx / r) * (dx / r))).roundToInt()
                if (dx > 0) px.set(x0 + dx, y - lift, l.accent)
                px.set(x0 + dx, y - lift - 1, if (dx > 0) l.accent else l.color)
            }
        }
    }

    /**
     * A lunar base: a dusty plain ([Layer.color]) with domes on it ([Layer.shade], lit on their left
     * with [Layer.accent]), each with a few small windows ([LIGHT]: glowing after dark) and an antenna.
     */
    private fun domes(px: Px, l: Layer) {
        val foot = l.rise
        for (x in 0 until STRIP_W) px.down(x, foot + rolling(l, x, rise = 3, base = 3), l.color)
        for (j in 0 until maxOf(1, l.count)) {
            val x0 = spot(l, j, l.count)
            val r = 6f + rnd(l, j, 71) * (l.rise * 0.4f)
            for (y in (foot - r).toInt()..foot) for (x in (x0 - r).toInt()..(x0 + r).toInt()) {
                val dx = x - x0
                val dy = foot - y
                if (dx * dx + dy * dy <= r * r) px.set(x, y, if (dx < -r * 0.35f) l.accent else l.shade)
            }
            // Windows: a short row of 1 x 1 lights across the dome's middle.
            val wy = (foot - r * 0.45f).toInt()
            var wx = (x0 - r * 0.5f).toInt()
            while (wx < x0 + r * 0.5f) { px.set(wx, wy, LIGHT); wx += 3 }
            // An antenna on top.
            for (y in (foot - r - 4).toInt()..(foot - r).toInt()) px.set(x0, y, l.accent)
        }
    }

    /** A Moon set: open to space ([BackdropSet.space]), and next to no haze (there is no air to haze in). */
    private fun moon(name: String, layers: List<Layer>) = name to BackdropSet(name, layers, Haze(120, 180, 1, 0), space = true)

    private fun moonSets(): Map<String, BackdropSet> = mapOf(
        moon("earthrise", listOf(
            Layer(Kind.HILLS, 124, 22, c(0x6C6C78), c(0x5A5A66), c(0x8C8C98), 0.05f, count = 4, seed = 91),
            Layer(Kind.CRATERS, 140, 28, c(0x7C7C88), c(0x5C5C68), c(0xA4A4B0), 0.12f, count = 6, seed = 1),
            Layer(Kind.CRATERS, 158, 30, c(0x8A8A94), c(0x60606C), c(0xB8B8C2), 0.24f, count = 5, seed = 2),
            Layer(Kind.CRATERS, 180, 22, c(0x9C9CA6), c(0x6E6E7A), c(0xC8C8D2), 0.44f, count = 4, seed = 3),
        )),
        moon("crater_plains", listOf(
            Layer(Kind.CRATERS, 128, 24, c(0x70707A), c(0x52525C), c(0x92929C), 0.05f, count = 8, seed = 4),
            Layer(Kind.CRATERS, 142, 26, c(0x7A7A84), c(0x585862), c(0xA0A0AA), 0.12f, count = 7, seed = 5),
            Layer(Kind.CRATERS, 156, 30, c(0x84848E), c(0x5E5E68), c(0xAEAEB8), 0.24f, count = 6, seed = 6),
            Layer(Kind.CRATERS, 178, 22, c(0x96969F), c(0x6A6A75), c(0xC2C2CC), 0.44f, count = 5, seed = 7),
        )),
        moon("star_fields", listOf(
            Layer(Kind.PEAKS, 116, 40, c(0x62626E), c(0x50505C), c(0x82828E), 0.05f, count = 5, seed = 92),
            Layer(Kind.HILLS, 140, 24, c(0x72727C), c(0x5C5C66), c(0x92929C), 0.12f, count = 4, seed = 94),
            Layer(Kind.CRATERS, 160, 26, c(0x82828C), c(0x5C5C66), c(0xACACB6), 0.24f, count = 5, seed = 8),
            Layer(Kind.CRATERS, 182, 20, c(0x9494A0), c(0x686874), c(0xC0C0CC), 0.46f, count = 4, seed = 9),
        )),
        moon("lunar_base", listOf(
            Layer(Kind.HILLS, 126, 20, c(0x6E6E7A), c(0x585864), c(0x8E8E9A), 0.05f, count = 4, seed = 95),
            Layer(Kind.CRATERS, 136, 24, c(0x76767F), c(0x56565F), c(0x9898A1), 0.12f, count = 5, seed = 10),
            Layer(Kind.DOMES, 140, 36, c(0x88888F), c(0x9EA6B6), c(0xD2D8E4), 0.24f, count = 3, seed = 1, lights = c(0xFFE6A0)),
            Layer(Kind.CRATERS, 180, 22, c(0x9A9AA4), c(0x6C6C78), c(0xC6C6D0), 0.44f, count = 4, seed = 11),
        )),
        moon("ufo_sky", listOf(
            Layer(Kind.CLIFFS, 108, 50, c(0x5C5C68), c(0x4A4A56), c(0x7A7A86), 0.05f, count = 4, seed = 93),
            Layer(Kind.HILLS, 138, 26, c(0x6A6A76), c(0x56565F), c(0x8A8A96), 0.12f, count = 4, seed = 96),
            Layer(Kind.CRATERS, 156, 28, c(0x7E7E88), c(0x585862), c(0xA6A6B0), 0.24f, count = 6, seed = 12),
            Layer(Kind.CRATERS, 180, 22, c(0x9090A0), c(0x666672), c(0xBEBEC8), 0.44f, count = 4, seed = 13),
        )),
    )

    // ------------------------------------------------------------ the Clockwork Tower
    // Inside and around the great clock tower, from sunset to the darkest night: dark wood and
    // tarnished brass, slow gears turning in the walls, stained glass and giant dials. Kept dark and
    // greyed (the tower's brass hazards are the bright, warm things), and nothing here is round and
    // pale in the rows the bird plays in, where it could pass for a spinning gear or a cork.

    /**
     * A wall of the works ([Layer.color]) with great gears set into it: each a ring of teeth
     * ([Layer.accent]) round a dark body ([Layer.shade]) with spokes and a hub of the wall's colour.
     */
    private fun gearwork(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) px.down(x, (l.rise * 0.15f).toInt() + rolling(l, x, rise = 3, base = 3), l.color)
        for (j in 0 until l.count) {
            val cx = spot(l, j, l.count) + 0.5f
            val r = 9f + rnd(l, j, 101) * l.rise * 0.22f
            val cy = l.rise * 0.2f + r + rnd(l, j, 102) * l.rise * 0.3f
            px.disc(cx, cy, r + 2f, l.accent)
            // Teeth: the rim cut into twelve square notches.
            for (y in (cy - r - 3).toInt()..(cy + r + 3).toInt()) for (x in (cx - r - 3).toInt()..(cx + r + 3).toInt()) {
                val dx = x + 0.5f - cx
                val dy = y + 0.5f - cy
                val d = sqrt(dx * dx + dy * dy)
                if (d > r && d <= r + 2f && Math.floorMod((atan2(dy, dx) / (2 * PI.toFloat()) * 24f).toInt(), 2) == 1) px.set(x, y, l.color)
            }
            px.disc(cx, cy, r - 1f, l.shade)
            // Spokes and a hub.
            for (k in 0 until 4) {
                val a = k * PI.toFloat() / 4 + j
                for (t in 0 until r.toInt()) {
                    px.set((cx + cos(a) * t).toInt(), (cy + sin(a) * t).toInt(), l.color)
                    px.set((cx - cos(a) * t).toInt(), (cy - sin(a) * t).toInt(), l.color)
                }
            }
            px.disc(cx, cy, 2.5f, l.accent)
        }
    }

    /**
     * A wall ([Layer.color]) with a giant clock dial high on it: a dark face ([Layer.shade]) in a
     * rim ([Layer.accent]), twelve hour marks and two hands stopped at a quarter to twelve; narrow
     * stained-glass slits ([LIGHT] after dark) down the wall below it.
     */
    private fun clockface(px: Px, l: Layer) {
        for (x in 0 until STRIP_W) px.down(x, 0, l.color)
        for (j in 0 until l.count) {
            val cx = spot(l, j, l.count) + 0.5f
            val r = l.rise * (0.3f + 0.08f * rnd(l, j, 103))
            val cy = r + 4f
            px.disc(cx, cy, r + 2f, l.accent)
            px.disc(cx, cy, r, l.shade)
            for (k in 0 until 12) {
                val a = k * PI.toFloat() / 6
                for (t in (r * 0.78f).toInt() until (r * 0.92f).toInt()) px.set((cx + cos(a) * t).toInt(), (cy + sin(a) * t).toInt(), l.accent)
            }
            // The hands, stopped: the hour hand at twelve, the minute hand at nine.
            for (t in 0 until (r * 0.55f).toInt()) px.set(cx.toInt(), (cy - t).toInt(), l.accent)
            for (t in 0 until (r * 0.75f).toInt()) px.set((cx - t).toInt(), cy.toInt(), l.accent)
            windows(px, l, j + 120, (cx - r * 0.6f).toInt(), (cx + r * 0.6f).toInt(), (cy + r + 6).toInt(), px.h - 4, 0.35f)
        }
    }

    private fun clock(name: String, layers: List<Layer>, haze: Haze) = name to BackdropSet(name, layers, haze)

    private fun clockSets(): Map<String, BackdropSet> = mapOf(
        // 10-1: the tower's gardens at sunset, the tower dark against the sky behind.
        clock("clock_gardens", listOf(
            Layer(Kind.TOWER, 44, 150, c(0x3A3436), c(0x2A2628), c(0x544C4C), 0.04f, haze = 0.35f, count = 1, seed = 97, lights = c(0xFFD890)),
            Layer(Kind.HILLS, 124, 30, c(0x3C4A3E), c(0x303C32), c(0x4C5C4C), 0.1f, haze = 0.28f, count = 4, seed = 98),
            Layer(Kind.TREES, 132, 52, c(0x2C4232), c(0x203226), c(0x3A5440), 0.22f, haze = 0.12f, count = 6, seed = 41),
            Layer(Kind.BRAMBLES, 178, 26, c(0x3C5442), c(0x0E140F), c(0x4C6A54), 0.46f, count = 6, seed = 42),
        ), Haze(70, 170, 90, 1)),
        // 10-2: the gear works, lamp-lit, gears turning in its brick.
        clock("gear_works", listOf(
            Layer(Kind.WALL, 60, 60, c(0x3E3230), c(0x2E2422), c(0x4E403A), 0.04f, haze = 0.3f, count = 3, seed = 43),
            Layer(Kind.GEARWORK, 76, 110, c(0x40362E), c(0x2A221C), c(0x6A5A44), 0.1f, haze = 0.22f, count = 4, seed = 1),
            Layer(Kind.PILLARS, 96, 110, c(0x463A30), c(0x302620), c(0x5C4C3E), 0.24f, haze = 0.1f, count = 5, seed = 44),
            Layer(Kind.GEARWORK, 150, 60, c(0x463A2E), c(0x100C08), c(0x5E4E3A), 0.46f, count = 3, seed = 2),
        ), Haze(70, 170, 100, 1)),
        // 10-3: the pendulum hall of an evening: a great dial, columns, stained glass.
        clock("pendulum_hall", listOf(
            Layer(Kind.CLOCKFACE, 48, 120, c(0x463C5C), c(0x1E1A28), c(0x6A5E80), 0.04f, haze = 0.3f, count = 1, seed = 3, lights = c(0xC8A0FF)),
            Layer(Kind.PILLARS, 88, 120, c(0x4E4464), c(0x241F2E), c(0x5E547A), 0.1f, haze = 0.2f, count = 4, seed = 45),
            Layer(Kind.WALL, 120, 60, c(0x443A56), c(0x201A28), c(0x564C6C), 0.24f, haze = 0.1f, count = 3, seed = 46),
            Layer(Kind.PILLARS, 150, 70, c(0x3E3650), c(0x0E0C14), c(0x504866), 0.46f, count = 5, seed = 47),
        ), Haze(70, 170, 100, 1)),
        // 10-4: the bell tower's top at midnight, over the roofs far below.
        clock("bell_tower_top", listOf(
            Layer(Kind.SKYLINE, 120, 50, c(0x262A3A), c(0x1A1E2C), c(0x343A4E), 0.04f, haze = 0.35f, count = 8, seed = 48, lights = c(0xFFD890)),
            Layer(Kind.TOWERS, 136, 60, c(0x2C2A34), c(0x1E1C24), c(0x403C48), 0.1f, haze = 0.2f, count = 2, seed = 7, lights = c(0xFFD890)),
            Layer(Kind.TOWER, 70, 130, c(0x34302C), c(0x22201E), c(0x4C463E), 0.24f, haze = 0.1f, count = 1, seed = 99, lights = c(0xFFD890)),
            Layer(Kind.ROOFTOPS, 176, 30, c(0x3A3434), c(0x0E0C0C), c(0x4C4442), 0.46f, count = 6, seed = 49, lights = c(0xFFD890)),
        ), Haze(70, 170, 110, 0)),
        // 10-5: the clock face itself at the stopped hour, gears all round it.
        clock("clock_face", listOf(
            Layer(Kind.CLOCKFACE, 44, 150, c(0x3A2E1E), c(0x1E160E), c(0x7A6038), 0.04f, haze = 0.25f, count = 1, seed = 4, lights = c(0xFFC870)),
            Layer(Kind.GEARWORK, 100, 90, c(0x2E2418), c(0x1C150E), c(0x5C4A30), 0.1f, haze = 0.18f, count = 4, seed = 5),
            Layer(Kind.GEARWORK, 130, 70, c(0x2A2016), c(0x18120C), c(0x54442C), 0.24f, haze = 0.08f, count = 3, seed = 6),
            Layer(Kind.WALL, 170, 30, c(0x3E3222), c(0x0E0A06), c(0x504230), 0.46f, count = 2, seed = 50),
        ), Haze(70, 170, 100, 1)),
    )
}
