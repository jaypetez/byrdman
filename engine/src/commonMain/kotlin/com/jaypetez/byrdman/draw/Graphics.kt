package com.jaypetez.byrdman.draw

/*
 * The small graphics vocabulary the renderer draws with (#30): colours, rectangles, paths, gradients,
 * colour filters and blend modes. The names and the maths follow Android's `android.graphics`, which
 * the renderer was written against, so the Android backend can replay a frame onto Canvas exactly as
 * it was drawn before the draw list (pixel-identical), and the iOS backend (#33) reads the same values.
 * None of these talk to a platform: a backend keeps whatever it builds from one in [Resource.platform].
 */

/** Colours as ARGB ints, as Android packs them. */
object Color {
    const val BLACK: Int = -0x1000000
    const val DKGRAY: Int = -0xbbbbbc
    const val GRAY: Int = -0x777778
    const val LTGRAY: Int = -0x333334
    const val WHITE: Int = -0x1
    const val RED: Int = -0x10000
    const val GREEN: Int = -0xff0100
    const val BLUE: Int = -0xffff01
    const val YELLOW: Int = -0x100
    const val CYAN: Int = -0xff0001
    const val MAGENTA: Int = -0xff01
    const val TRANSPARENT: Int = 0

    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    fun rgb(red: Int, green: Int, blue: Int): Int = -0x1000000 or (red shl 16) or (green shl 8) or blue
    fun alpha(color: Int): Int = color ushr 24
    fun red(color: Int): Int = color shr 16 and 0xFF
    fun green(color: Int): Int = color shr 8 and 0xFF
    fun blue(color: Int): Int = color and 0xFF
}

/** An integer rectangle (a bitmap's source rectangle). */
class Rect(var left: Int = 0, var top: Int = 0, var right: Int = 0, var bottom: Int = 0) {
    fun set(left: Int, top: Int, right: Int, bottom: Int) {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }
    fun width(): Int = right - left
    fun height(): Int = bottom - top
}

/** A float rectangle, as Android's `RectF`. */
class RectF(var left: Float = 0f, var top: Float = 0f, var right: Float = 0f, var bottom: Float = 0f) {
    constructor(r: RectF) : this(r.left, r.top, r.right, r.bottom)

    fun set(left: Float, top: Float, right: Float, bottom: Float) {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }
    fun set(r: RectF) = set(r.left, r.top, r.right, r.bottom)
    fun width(): Float = right - left
    fun height(): Float = bottom - top
    fun centerX(): Float = (left + right) * 0.5f
    fun centerY(): Float = (top + bottom) * 0.5f
    fun inset(dx: Float, dy: Float) {
        left += dx
        top += dy
        right -= dx
        bottom -= dy
    }
    fun offset(dx: Float, dy: Float) {
        left += dx
        top += dy
        right += dx
        bottom += dy
    }
    fun contains(x: Float, y: Float): Boolean = left < right && top < bottom && x >= left && x < right && y >= top && y < bottom
    fun isEmpty(): Boolean = left >= right || top >= bottom
}

/** Something a backend builds a platform object for once and keeps in [platform] (a shader, a filter, a bitmap). */
abstract class Resource {
    /** The backend's own object for this one (Android: its `Shader`, `ColorFilter`, `Bitmap`), made on first use. */
    var platform: Any? = null
}

/** A 3×3 matrix, row major, as Android's `Matrix` (only what the renderer uses: scale, then translate). */
class Matrix {
    val values = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    fun reset() {
        values.fill(0f)
        values[0] = 1f
        values[4] = 1f
        values[8] = 1f
    }
    fun setScale(sx: Float, sy: Float) {
        reset()
        values[0] = sx
        values[4] = sy
    }
    fun postTranslate(dx: Float, dy: Float) {
        // [1 0 dx; 0 1 dy; 0 0 1] × this: an affine matrix keeps its last row, so only the translation moves.
        values[2] += dx * values[8]
        values[5] += dy * values[8]
        values[0] += dx * values[6]
        values[1] += dx * values[7]
        values[3] += dy * values[6]
        values[4] += dy * values[7]
    }
    val isIdentity: Boolean
        get() = values[0] == 1f && values[1] == 0f && values[2] == 0f && values[3] == 0f && values[4] == 1f &&
            values[5] == 0f && values[6] == 0f && values[7] == 0f && values[8] == 1f
}

/** How a gradient fills past its ends. */
abstract class Shader : Resource() {
    enum class TileMode { CLAMP, REPEAT, MIRROR }

    /** Bumped when [setLocalMatrix] changes it, so a paint holding it is recorded afresh. */
    var version = 0
        private set

    /** Where the gradient sits, on top of its own coordinates (row-major 3×3). */
    val localMatrix = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    fun setLocalMatrix(m: Matrix?) {
        if (m == null) Matrix().values.copyInto(localMatrix) else m.values.copyInto(localMatrix)
        version++
    }
}

/** A straight gradient from (x0, y0) to (x1, y1). */
class LinearGradient(
    val x0: Float, val y0: Float, val x1: Float, val y1: Float,
    val colors: IntArray, val positions: FloatArray?, val tile: TileMode,
) : Shader() {
    /** Two colours (Android keeps this form apart: it is drawn the same as the array form with no positions). */
    val twoColor: Boolean get() = pair

    private var pair = false

    constructor(x0: Float, y0: Float, x1: Float, y1: Float, color0: Int, color1: Int, tile: TileMode) :
        this(x0, y0, x1, y1, intArrayOf(color0, color1), null, tile) {
        pair = true
    }
}

/** A round gradient about (cx, cy), out to [radius]. */
class RadialGradient(
    val cx: Float, val cy: Float, val radius: Float,
    val colors: IntArray, val positions: FloatArray?, val tile: TileMode,
) : Shader() {
    val twoColor: Boolean get() = pair

    private var pair = false

    constructor(cx: Float, cy: Float, radius: Float, center: Int, edge: Int, tile: TileMode) :
        this(cx, cy, radius, intArrayOf(center, edge), null, tile) {
        pair = true
    }
}

/** Porter-Duff blend modes (only those the renderer uses are drawn by every backend). */
object PorterDuff {
    enum class Mode { CLEAR, SRC, DST, SRC_OVER, DST_OVER, SRC_IN, DST_IN, SRC_OUT, DST_OUT, SRC_ATOP, DST_ATOP, XOR, MULTIPLY, SCREEN, ADD }
}

/** A paint's blend mode. */
class PorterDuffXfermode(val mode: PorterDuff.Mode) : Resource()

/** A colour filter applied to what a paint draws (a sprite's tint). */
abstract class ColorFilter : Resource()

/** Every pixel becomes [color], blended by [mode] (SRC_IN: the sprite's shape in one colour). */
class PorterDuffColorFilter(val color: Int, val mode: PorterDuff.Mode) : ColorFilter()

/** Each channel times [mul]'s (÷ 255), plus [add]'s. */
class LightingColorFilter(val mul: Int, val add: Int) : ColorFilter()

/** A 4×5 colour matrix, as Android's `ColorMatrix`, with its maths. */
class ColorMatrix(src: FloatArray) {
    val array = src.copyOf(20)

    /** this = [post] × this (Android's `postConcat`, the same sums in the same order). */
    fun postConcat(post: ColorMatrix) {
        val a = post.array
        val b = array
        val tmp = FloatArray(20)
        var index = 0
        var j = 0
        while (j < 20) {
            for (i in 0 until 4) {
                tmp[index++] = a[j + 0] * b[i + 0] + a[j + 1] * b[i + 5] + a[j + 2] * b[i + 10] + a[j + 3] * b[i + 15]
            }
            tmp[index++] = a[j + 0] * b[4] + a[j + 1] * b[9] + a[j + 2] * b[14] + a[j + 3] * b[19] + a[j + 4]
            j += 5
        }
        tmp.copyInto(array)
    }
}

/** A colour filter from a [ColorMatrix] (a copy of it as it is now). */
class ColorMatrixColorFilter(m: ColorMatrix) : ColorFilter() {
    val array: FloatArray = m.array.copyOf()
}

/** What a stroke's outline is made of. */
abstract class PathEffect : Resource()

/** A dashed stroke: on and off lengths, starting [phase] in. */
class DashPathEffect(val intervals: FloatArray, val phase: Float) : PathEffect()

/**
 * A shape as a list of drawing verbs, as Android's `Path` builds it. A frame copies the verbs into its
 * [DrawList], so the same path can be rebuilt and drawn again next frame with nothing new made.
 */
class Path {
    enum class Direction { CW, CCW }

    /** The verbs ([DrawList.PATH_MOVE] and the rest), and their numbers in [points]. */
    var verbs = IntArray(16)
        private set
    var verbCount = 0
        private set
    var points = FloatArray(64)
        private set
    var pointCount = 0
        private set

    fun reset() = rewind()
    fun rewind() {
        verbCount = 0
        pointCount = 0
    }

    /** Verb [v] with up to six numbers ([n] of them): no varargs, so building a path every frame makes nothing. */
    private fun verb(v: Int, n: Int, a: Float, b: Float, c: Float, d: Float, e: Float = 0f, f: Float = 0f) {
        if (verbCount == verbs.size) verbs = verbs.copyOf(verbs.size * 2)
        verbs[verbCount++] = v
        while (pointCount + n > points.size) points = points.copyOf(points.size * 2)
        points[pointCount++] = a
        points[pointCount++] = b
        points[pointCount++] = c
        points[pointCount++] = d
        if (n > 4) points[pointCount++] = e
        if (n > 5) points[pointCount++] = f
    }

    private fun verb2(v: Int, a: Float, b: Float) {
        if (verbCount == verbs.size) verbs = verbs.copyOf(verbs.size * 2)
        verbs[verbCount++] = v
        if (pointCount + 2 > points.size) points = points.copyOf(points.size * 2)
        points[pointCount++] = a
        points[pointCount++] = b
    }

    fun moveTo(x: Float, y: Float) = verb2(DrawList.PATH_MOVE, x, y)
    fun lineTo(x: Float, y: Float) = verb2(DrawList.PATH_LINE, x, y)
    fun close() {
        if (verbCount == verbs.size) verbs = verbs.copyOf(verbs.size * 2)
        verbs[verbCount++] = DrawList.PATH_CLOSE
    }
    fun addCircle(x: Float, y: Float, radius: Float, dir: Direction) =
        verb(DrawList.PATH_CIRCLE, 4, x, y, radius, dir.ordinal.toFloat())
    fun addOval(left: Float, top: Float, right: Float, bottom: Float, dir: Direction) =
        verb(DrawList.PATH_OVAL, 5, left, top, right, bottom, dir.ordinal.toFloat())
    fun addArc(left: Float, top: Float, right: Float, bottom: Float, startAngle: Float, sweepAngle: Float) =
        verb(DrawList.PATH_ARC, 6, left, top, right, bottom, startAngle, sweepAngle)
    fun addRect(left: Float, top: Float, right: Float, bottom: Float, dir: Direction) =
        verb(DrawList.PATH_RECT, 5, left, top, right, bottom, dir.ordinal.toFloat())

    /** A boolean operation on two shapes (Android's `Path.op`). */
    enum class Op { DIFFERENCE, INTERSECT, UNION, XOR, REVERSE_DIFFERENCE }

    /**
     * This shape becomes this [op] [other], as Android's `Path.op`. Recorded, not worked out: the
     * verbs say "the shape so far, [op] this one" ([DrawList.PATH_OP_BEGIN] … [DrawList.PATH_OP_END]),
     * and a backend combines them as it rebuilds the path (Android with Skia's path ops, exactly as
     * before). Only fixed icons use it, built once.
     */
    fun op(other: Path, op: Op): Boolean {
        val vs = other.verbs.copyOf(other.verbCount)
        val ps = other.points.copyOf(other.pointCount)
        if (verbCount + vs.size + 2 > verbs.size) verbs = verbs.copyOf(maxOf(verbs.size * 2, verbCount + vs.size + 2))
        if (pointCount + ps.size + 1 > points.size) points = points.copyOf(maxOf(points.size * 2, pointCount + ps.size + 1))
        verbs[verbCount++] = DrawList.PATH_OP_BEGIN
        vs.copyInto(verbs, verbCount)
        verbCount += vs.size
        ps.copyInto(points, pointCount)
        pointCount += ps.size
        verbs[verbCount++] = DrawList.PATH_OP_END
        points[pointCount++] = op.ordinal.toFloat()
        return true
    }
}
