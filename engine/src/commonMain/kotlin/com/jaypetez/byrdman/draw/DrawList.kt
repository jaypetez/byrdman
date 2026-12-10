package com.jaypetez.byrdman.draw

/**
 * One frame's drawing as a list of commands in preallocated primitive arrays (#30): what the shared
 * renderer writes through [Canvas], and what a backend replays (Android onto its Canvas, iOS with
 * Metal, a JVM test into a `BufferedImage`). Nothing is allocated per frame once the arrays have grown
 * to a busy frame's size: [reset] only rewinds the counts.
 *
 * Each command is an op code in [ops]; its numbers follow in order in [floats] and [ints] (the layout
 * of each is beside its op code below), so a backend reads the three streams with three cursors.
 * Paint state is copied once per change into the paint table ([paintInts], [paintFloats]); commands
 * name a row of it. Pictures, gradients, filters and the paints themselves are named by their index in
 * [refs]; text is copied into [chars]; paths into [pathVerbs] and [pathPoints].
 */
class DrawList {
    var ops = IntArray(1024)
        private set
    var opCount = 0
        private set
    var ints = IntArray(4096)
        private set
    var intCount = 0
        private set
    var floats = FloatArray(8192)
        private set
    var floatCount = 0
        private set
    var chars = CharArray(4096)
        private set
    var charCount = 0
        private set
    var refs = arrayOfNulls<Any>(512)
        private set
    var refCount = 0
        private set
    var paintInts = IntArray(256 * PI_STRIDE)
        private set
    var paintFloats = FloatArray(256 * PF_STRIDE)
        private set
    var paintCount = 0
        private set
    var pathVerbs = IntArray(256)
        private set
    var pathVerbCount = 0
        private set
    var pathPoints = FloatArray(1024)
        private set
    var pathPointCount = 0
        private set

    /** The frame's size in pixels. */
    var width = 0
        private set
    var height = 0
        private set

    /** Counts frames, so a paint copied last frame is copied again this one. */
    private var frame = 0

    /** Starts a new frame of [width] × [height]: rewinds every count (keeps the arrays). */
    fun reset(width: Int, height: Int) {
        this.width = width
        this.height = height
        opCount = 0
        intCount = 0
        floatCount = 0
        charCount = 0
        for (i in 0 until refCount) refs[i] = null
        refCount = 0
        paintCount = 0
        pathVerbCount = 0
        pathPointCount = 0
        frame++
    }

    // ------------------------------------------------------------------ writing (the Canvas)

    internal fun op(code: Int) {
        if (opCount == ops.size) ops = ops.copyOf(ops.size * 2)
        ops[opCount++] = code
    }

    internal fun i(v: Int) {
        if (intCount == ints.size) ints = ints.copyOf(ints.size * 2)
        ints[intCount++] = v
    }

    internal fun f(v: Float) {
        if (floatCount == floats.size) floats = floats.copyOf(floats.size * 2)
        floats[floatCount++] = v
    }

    internal fun f4(a: Float, b: Float, c: Float, d: Float) {
        if (floatCount + 4 > floats.size) floats = floats.copyOf(floats.size * 2)
        floats[floatCount++] = a
        floats[floatCount++] = b
        floats[floatCount++] = c
        floats[floatCount++] = d
    }

    /** [r]'s index in [refs] (-1 for null). */
    internal fun ref(r: Any?): Int {
        if (r == null) return -1
        if (refCount == refs.size) refs = refs.copyOf(refs.size * 2)
        refs[refCount] = r
        return refCount++
    }

    internal fun text(s: CharSequence, start: Int, end: Int): Int {
        val n = end - start
        while (charCount + n > chars.size) chars = chars.copyOf(chars.size * 2)
        val at = charCount
        for (k in start until end) chars[charCount++] = s[k]
        return at
    }

    internal fun text(s: CharArray, start: Int, count: Int): Int {
        while (charCount + count > chars.size) chars = chars.copyOf(chars.size * 2)
        val at = charCount
        s.copyInto(chars, charCount, start, start + count)
        charCount += count
        return at
    }

    /** Copies [p]'s verbs and points; writes where they start and how many there are to [ints]. */
    internal fun path(p: Path) {
        while (pathVerbCount + p.verbCount > pathVerbs.size) pathVerbs = pathVerbs.copyOf(pathVerbs.size * 2)
        while (pathPointCount + p.pointCount > pathPoints.size) pathPoints = pathPoints.copyOf(pathPoints.size * 2)
        i(pathVerbCount)
        i(p.verbCount)
        i(pathPointCount)
        p.verbs.copyInto(pathVerbs, pathVerbCount, 0, p.verbCount)
        p.points.copyInto(pathPoints, pathPointCount, 0, p.pointCount)
        pathVerbCount += p.verbCount
        pathPointCount += p.pointCount
    }

    /** The paint table's row for [p] as it is now: copied when it changed since it was last copied this frame. */
    internal fun paint(p: Paint?): Int {
        if (p == null) return -1
        val sh = p.shader
        val shaderVersion = if (sh == null) 0 else sh.version
        if (p.recordedIn === this && p.recordedFrame == frame && p.recordedVersion == p.version && p.recordedShaderVersion == shaderVersion) {
            return p.recordedIndex
        }
        if ((paintCount + 1) * PI_STRIDE > paintInts.size) paintInts = paintInts.copyOf(paintInts.size * 2)
        if ((paintCount + 1) * PF_STRIDE > paintFloats.size) paintFloats = paintFloats.copyOf(paintFloats.size * 2)
        val a = paintCount * PI_STRIDE
        val pi = paintInts
        pi[a + PI_PAINT] = ref(p)
        pi[a + PI_VERSION] = p.version
        pi[a + PI_SHADER_VERSION] = shaderVersion
        pi[a + PI_CTOR_FLAGS] = p.constructorFlags
        pi[a + PI_COLOR] = p.color
        pi[a + PI_TRI_FLAGS] = p.triFlags
        pi[a + PI_STYLE] = p.styleSet
        pi[a + PI_CAP] = p.capSet
        pi[a + PI_JOIN] = p.joinSet
        pi[a + PI_ALIGN] = p.alignSet
        pi[a + PI_SHADER] = ref(p.shader)
        pi[a + PI_COLOR_FILTER] = ref(p.colorFilter)
        pi[a + PI_XFERMODE] = ref(p.xfermode)
        pi[a + PI_PATH_EFFECT] = ref(p.pathEffect)
        pi[a + PI_SHADOW_COLOR] = p.shadowColor
        val b = paintCount * PF_STRIDE
        val pf = paintFloats
        pf[b + PF_STROKE_WIDTH] = p.strokeWidthSet
        pf[b + PF_TEXT_SIZE] = p.textSizeSet
        pf[b + PF_STROKE_MITER] = p.strokeMiterSet
        pf[b + PF_SHADOW_RADIUS] = p.shadowRadius
        pf[b + PF_SHADOW_DX] = p.shadowDx
        pf[b + PF_SHADOW_DY] = p.shadowDy
        val m = p.shader?.localMatrix
        for (k in 0 until 9) pf[b + PF_SHADER_MATRIX + k] = if (m != null) m[k] else if (k % 4 == 0) 1f else 0f
        p.recordedIn = this
        p.recordedFrame = frame
        p.recordedVersion = p.version
        p.recordedShaderVersion = shaderVersion
        p.recordedIndex = paintCount
        return paintCount++
    }

    companion object {
        // Ops, with what follows each in floats (f) and ints (i). A paint is a row of the paint table, -1 for none.
        /** No numbers. */
        const val SAVE = 1
        /** No numbers. */
        const val RESTORE = 2
        /** i: the save count to go back to (counted from 1, the frame's own). */
        const val RESTORE_TO = 3
        /** f: left, top, right, bottom; i: paint. */
        const val SAVE_LAYER = 4
        /** f: left, top, right, bottom; i: alpha. */
        const val SAVE_LAYER_ALPHA = 5
        /** f: dx, dy. */
        const val TRANSLATE = 6
        /** f: sx, sy. */
        const val SCALE = 7
        /** f: sx, sy, px, py. */
        const val SCALE_AT = 8
        /** f: degrees. */
        const val ROTATE = 9
        /** f: degrees, px, py. */
        const val ROTATE_AT = 10
        /** f: left, top, right, bottom. */
        const val CLIP_RECT = 11
        /** i: first verb, verb count, first point. */
        const val CLIP_PATH = 12
        /** f: left, top, right, bottom; i: paint. */
        const val RECT = 20
        /** f: left, top, right, bottom, rx, ry; i: paint. */
        const val ROUND_RECT = 21
        /** f: left, top, right, bottom; i: paint. */
        const val OVAL = 22
        /** f: cx, cy, radius; i: paint. */
        const val CIRCLE = 23
        /** f: x0, y0, x1, y1; i: paint. */
        const val LINE = 24
        /** f: left, top, right, bottom, start degrees, sweep degrees; i: use centre (0/1), paint. */
        const val ARC = 25
        /** i: first verb, verb count, first point, paint. */
        const val PATH = 26
        /**
         * A sprite: a region of a picture into a rectangle. i: the [Bitmap]'s ref, has a source (0/1),
         * source left, top, right, bottom (in the bitmap), paint; f: destination left, top, right, bottom.
         */
        const val BITMAP = 27
        /** i: first char, char count, paint; f: x, y (the baseline). */
        const val TEXT = 28
        /** The whole clip with a paint. i: paint. */
        const val PAINT = 29
        /** The whole clip in one colour (source over). i: colour. */
        const val COLOR = 30

        /** How many floats follow [op] (every op has a fixed count). */
        fun floatsOf(op: Int): Int = when (op) {
            SAVE_LAYER, SAVE_LAYER_ALPHA, SCALE_AT, CLIP_RECT, RECT, OVAL, LINE, BITMAP -> 4
            TRANSLATE, SCALE, TEXT -> 2
            ROTATE -> 1
            ROTATE_AT, CIRCLE -> 3
            ROUND_RECT, ARC -> 6
            else -> 0
        }

        /** How many ints follow [op]. */
        fun intsOf(op: Int): Int = when (op) {
            RESTORE_TO, SAVE_LAYER, SAVE_LAYER_ALPHA, RECT, ROUND_RECT, OVAL, CIRCLE, LINE, PAINT, COLOR -> 1
            ARC -> 2
            CLIP_PATH, TEXT -> 3
            PATH -> 4
            BITMAP -> 7
            else -> 0
        }

        // Path verbs, with their numbers in pathPoints.
        /** x, y. */
        const val PATH_MOVE = 1
        /** x, y. */
        const val PATH_LINE = 2
        /** No numbers. */
        const val PATH_CLOSE = 3
        /** cx, cy, radius, direction (0 CW, 1 CCW). */
        const val PATH_CIRCLE = 4
        /** left, top, right, bottom, direction. */
        const val PATH_OVAL = 5
        /** left, top, right, bottom, start degrees, sweep degrees. */
        const val PATH_ARC = 6
        /** left, top, right, bottom, direction. */
        const val PATH_RECT = 7
        /** No numbers: the shape so far is put aside, and the verbs up to the matching [PATH_OP_END] make another. */
        const val PATH_OP_BEGIN = 8
        /** The [Path.Op]'s ordinal: the shape put aside becomes it, combined with the one just made. */
        const val PATH_OP_END = 9

        // The paint table: ints.
        const val PI_STRIDE = 16
        /** The [Paint] itself (a ref), for a backend keeping one platform paint per paint. */
        const val PI_PAINT = 0
        const val PI_VERSION = 1
        const val PI_SHADER_VERSION = 2
        const val PI_CTOR_FLAGS = 3
        const val PI_COLOR = 4
        /** Two bits a flag ([Paint.AA_SHIFT] and the rest): 0 unset, 1 false, 2 true. */
        const val PI_TRI_FLAGS = 5
        /** The enums' ordinals, -1 unset. */
        const val PI_STYLE = 6
        const val PI_CAP = 7
        const val PI_JOIN = 8
        const val PI_ALIGN = 9
        /** Refs, -1 none. */
        const val PI_SHADER = 10
        const val PI_COLOR_FILTER = 11
        const val PI_XFERMODE = 12
        const val PI_PATH_EFFECT = 13
        const val PI_SHADOW_COLOR = 14

        // The paint table: floats (NaN: unset).
        const val PF_STRIDE = 16
        const val PF_STROKE_WIDTH = 0
        const val PF_TEXT_SIZE = 1
        const val PF_STROKE_MITER = 2
        /** 0: no shadow. */
        const val PF_SHADOW_RADIUS = 3
        const val PF_SHADOW_DX = 4
        const val PF_SHADOW_DY = 5
        /** The shader's local matrix, 9 floats row major. */
        const val PF_SHADER_MATRIX = 6
    }
}
