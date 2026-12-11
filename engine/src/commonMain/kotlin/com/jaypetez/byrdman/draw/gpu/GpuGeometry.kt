package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.DrawList
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The shapes [GpuBuilder] draws, as polygons (#33): curves cut into straight pieces fine enough for
 * the size they are drawn at, contours with their closed flag, and strokes as triangles. Works in
 * scratch arrays that only grow, so a frame allocates nothing.
 *
 * A shape is built in local coordinates ([begin], then [rect], [oval], [path] …), then [transform]
 * puts its points in target pixels ([dev]); a stroke is made in local coordinates (so a scaled
 * stroke is scaled too) and [transformStroke] moves its triangles.
 */
class GpuGeometry {
    // Points in local coordinates, x and y.
    private var pts = FloatArray(512)
    var pointCount = 0
        private set

    /** The points in target pixels, after [transform]. */
    var dev = FloatArray(512)
        private set

    private var cStart = IntArray(32)
    private var cSize = IntArray(32)
    private var cClosed = BooleanArray(32)
    private var cLeaf = IntArray(32)
    var contourCount = 0
        private set

    /** The contour being built: its first point, or -1 when there is none. */
    private var open = -1
    private var openClosed = false
    private var lastX = 0f
    private var lastY = 0f
    private var moveX = 0f
    private var moveY = 0f

    /** Each contour is convex and none overlaps another (text's boxes): each can be fanned on its own. */
    var allDisjointConvex = false
        private set

    // The box round the points in target pixels.
    var minX = 0f
        private set
    var minY = 0f
        private set
    var maxX = 0f
        private set
    var maxY = 0f
        private set

    // A boolean path: its operands (leaves) and the operation, in postfix.
    var hasBoolean = false
        private set
    var leafCount = 0
        private set
    private var leafNow = -1
    private var prog = IntArray(32)
    private var progLen = 0
    private var levelHasExpr = BooleanArray(16)
    private var level = 0
    private val evalStack = BooleanArray(32)

    fun contourStart(c: Int): Int = cStart[c]
    fun contourSize(c: Int): Int = cSize[c]
    fun leafOf(c: Int): Int = cLeaf[c]

    /** Starts a new shape. */
    fun begin() {
        pointCount = 0
        contourCount = 0
        open = -1
        openClosed = false
        lastX = 0f
        lastY = 0f
        moveX = 0f
        moveY = 0f
        allDisjointConvex = false
        hasBoolean = false
        leafCount = 0
        leafNow = -1
        progLen = 0
        level = 0
        levelHasExpr[0] = false
    }

    fun markDisjointConvex() {
        allDisjointConvex = true
    }

    // ------------------------------------------------------------------ building

    private fun point(x: Float, y: Float) {
        if (pointCount * 2 + 2 > pts.size) pts = pts.copyOf(pts.size * 2)
        pts[pointCount * 2] = x
        pts[pointCount * 2 + 1] = y
        pointCount++
        lastX = x
        lastY = y
    }

    private fun startContour(x: Float, y: Float) {
        endContour()
        open = pointCount
        openClosed = false
        point(x, y)
    }

    /** Ends the contour being built, keeping it if it has a point. */
    private fun endContour() {
        if (open < 0) return
        val size = pointCount - open
        if (size > 0) {
            if (contourCount == cStart.size) {
                val n = contourCount * 2
                cStart = cStart.copyOf(n)
                cSize = cSize.copyOf(n)
                cClosed = cClosed.copyOf(n)
                cLeaf = cLeaf.copyOf(n)
            }
            if (hasBoolean && leafNow < 0) leafNow = leafCount++
            cStart[contourCount] = open
            cSize[contourCount] = size
            cClosed[contourCount] = openClosed
            cLeaf[contourCount] = if (leafNow < 0) 0 else leafNow
            contourCount++
        }
        open = -1
        openClosed = false
    }

    fun moveTo(x: Float, y: Float) {
        startContour(x, y)
        moveX = x
        moveY = y
    }

    fun lineTo(x: Float, y: Float) {
        if (open < 0) startContour(lastX, lastY)
        point(x, y)
    }

    fun close() {
        if (open >= 0) {
            openClosed = true
            endContour()
        }
        lastX = moveX
        lastY = moveY
    }

    /** Every contour is closed (a rectangle's or an oval's outline when stroked). */
    fun closeAll() {
        endContour()
        for (c in 0 until contourCount) cClosed[c] = true
    }

    fun rect(l: Float, t: Float, r: Float, b: Float, ccw: Boolean = false) {
        startContour(l, t)
        if (ccw) {
            point(l, b); point(r, b); point(r, t)
        } else {
            point(r, t); point(r, b); point(l, b)
        }
        openClosed = true
        endContour()
        lastX = l
        lastY = t
    }

    fun oval(l: Float, t: Float, r: Float, b: Float, scale: Float, ccw: Boolean = false) {
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        val rx = abs(r - l) / 2f
        val ry = abs(b - t) / 2f
        val n = max(8, segments(max(rx, ry) * scale, TWO_PI))
        startContour(cx + rx, cy)
        for (k in 1 until n) {
            val a = (if (ccw) -k else k) * TWO_PI / n
            point(cx + rx * cos(a), cy + ry * sin(a))
        }
        openClosed = true
        endContour()
        lastX = cx + rx
        lastY = cy
    }

    fun roundRect(l: Float, t: Float, r: Float, b: Float, rxIn: Float, ryIn: Float, scale: Float) {
        val rx = min(abs(rxIn), abs(r - l) / 2f)
        val ry = min(abs(ryIn), abs(b - t) / 2f)
        if (rx <= 0f || ry <= 0f) {
            rect(l, t, r, b)
            return
        }
        val n = max(1, segments(max(rx, ry) * scale, HALF_PI))
        // From the left edge's top, down the left side first, as the reference backend's (Java2D's)
        // outline runs: a dashed border's dashes then fall where the golden frames have them.
        startContour(l, t + ry)
        for (corner in 0 until 4) {
            // Bottom-left, bottom-right, top-right, top-left; each corner's angles run backwards.
            val cx = if (corner == 0 || corner == 3) l + rx else r - rx
            val cy = if (corner == 0 || corner == 1) b - ry else t + ry
            val a0 = PI_F - corner * HALF_PI
            for (k in 0..n) {
                val a = a0 - k * HALF_PI / n
                point(cx + rx * cos(a), cy + ry * sin(a))
            }
        }
        openClosed = true
        endContour()
    }

    /**
     * An arc of the oval in ([l], [t], [r], [b]) from [startDeg], [sweepDeg] round (clockwise on screen),
     * as Canvas.drawArc: with [center] a pie (closed), else open (a fill closes it: a chord). A sweep of
     * a whole turn or more is the whole oval.
     */
    fun arc(l: Float, t: Float, r: Float, b: Float, startDeg: Float, sweepDeg: Float, center: Boolean, scale: Float) {
        if (abs(sweepDeg) >= 360f) {
            oval(l, t, r, b, scale)
            return
        }
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        val rx = abs(r - l) / 2f
        val ry = abs(b - t) / 2f
        val a0 = startDeg * DEG
        val sweep = sweepDeg * DEG
        val n = max(1, segments(max(rx, ry) * scale, abs(sweep)))
        if (center) {
            startContour(cx, cy)
            for (k in 0..n) {
                val a = a0 + sweep * k / n
                point(cx + rx * cos(a), cy + ry * sin(a))
            }
            openClosed = true
            endContour()
        } else {
            startContour(cx + rx * cos(a0), cy + ry * sin(a0))
            for (k in 1..n) {
                val a = a0 + sweep * k / n
                point(cx + rx * cos(a), cy + ry * sin(a))
            }
            endContour()
        }
    }

    /** Path.addArc: a new contour along the arc, left open so a lineTo carries on from its end. */
    private fun pathArc(l: Float, t: Float, r: Float, b: Float, startDeg: Float, sweepDeg: Float, scale: Float) {
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        val rx = abs(r - l) / 2f
        val ry = abs(b - t) / 2f
        val a0 = startDeg * DEG
        val sweep = sweepDeg * DEG
        val n = max(1, segments(max(rx, ry) * scale, abs(sweep)))
        startContour(cx + rx * cos(a0), cy + ry * sin(a0))
        moveX = lastX
        moveY = lastY
        for (k in 1..n) {
            val a = a0 + sweep * k / n
            point(cx + rx * cos(a), cy + ry * sin(a))
        }
    }

    /** The path in [list]'s path arrays; false when it has no points. */
    fun path(list: DrawList, first: Int, count: Int, firstPoint: Int, scale: Float): Boolean {
        val v = list.pathVerbs
        val p = list.pathPoints
        var i = firstPoint
        for (k in first until first + count) {
            when (v[k]) {
                DrawList.PATH_MOVE -> { moveTo(p[i], p[i + 1]); i += 2 }
                DrawList.PATH_LINE -> { lineTo(p[i], p[i + 1]); i += 2 }
                DrawList.PATH_CLOSE -> close()
                DrawList.PATH_CIRCLE -> {
                    val r = p[i + 2]
                    oval(p[i] - r, p[i + 1] - r, p[i] + r, p[i + 1] + r, scale, p[i + 3] != 0f)
                    i += 4
                }
                DrawList.PATH_OVAL -> { oval(p[i], p[i + 1], p[i + 2], p[i + 3], scale, p[i + 4] != 0f); i += 5 }
                DrawList.PATH_ARC -> { pathArc(p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 4], p[i + 5], scale); i += 6 }
                DrawList.PATH_RECT -> { rect(p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 4] != 0f); i += 5 }
                DrawList.PATH_OP_BEGIN -> {
                    if (!hasBoolean) {
                        // Everything so far is the first operand.
                        endContour()
                        hasBoolean = true
                        if (contourCount > 0) leafNow = leafCount++
                        for (c in 0 until contourCount) cLeaf[c] = 0
                    }
                    closeLeaf()
                    if (!levelHasExpr[level]) emit(EMPTY)
                    level++
                    if (level == levelHasExpr.size) levelHasExpr = levelHasExpr.copyOf(level * 2)
                    levelHasExpr[level] = false
                }
                DrawList.PATH_OP_END -> {
                    val op = p[i++].toInt()
                    closeLeaf()
                    if (!levelHasExpr[level]) emit(EMPTY)
                    if (level > 0) level--
                    emit(-1 - op)
                    levelHasExpr[level] = true
                }
            }
        }
        if (hasBoolean) closeLeaf() else endContour()
        return pointCount > 0
    }

    /** The operand being built is done: it joins the expression at this level (a union with what is there). */
    private fun closeLeaf() {
        endContour()
        if (leafNow >= 0) {
            emit(leafNow)
            if (levelHasExpr[level]) emit(-1 - Path.Op.UNION.ordinal)
            levelHasExpr[level] = true
        }
        leafNow = -1
    }

    private fun emit(token: Int) {
        if (progLen == prog.size) prog = prog.copyOf(progLen * 2)
        prog[progLen++] = token
    }

    /** True when a point inside exactly the leaves in [pattern] (bit i: leaf i) is inside the boolean path. */
    fun holds(pattern: Int): Boolean {
        var sp = 0
        for (k in 0 until progLen) {
            val t = prog[k]
            when {
                t == EMPTY -> evalStack[sp++] = false
                t >= 0 -> evalStack[sp++] = (pattern shr t) and 1 != 0
                else -> {
                    if (sp < 2) return false
                    val b = evalStack[--sp]
                    val a = evalStack[--sp]
                    evalStack[sp++] = when (Path.Op.entries[-1 - t]) {
                        Path.Op.DIFFERENCE -> a && !b
                        Path.Op.INTERSECT -> a && b
                        Path.Op.UNION -> a || b
                        Path.Op.XOR -> a != b
                        Path.Op.REVERSE_DIFFERENCE -> b && !a
                    }
                }
            }
        }
        return sp > 0 && evalStack[sp - 1]
    }

    // ------------------------------------------------------------------ into target pixels

    /** Puts every point in target pixels ([dev]) and finds their box. */
    fun transform(m00: Float, m01: Float, m02: Float, m10: Float, m11: Float, m12: Float) {
        endContour()
        if (dev.size < pts.size) dev = FloatArray(pts.size)
        var x0 = Float.MAX_VALUE
        var y0 = Float.MAX_VALUE
        var x1 = -Float.MAX_VALUE
        var y1 = -Float.MAX_VALUE
        for (i in 0 until pointCount) {
            val x = pts[i * 2]
            val y = pts[i * 2 + 1]
            val dx = m00 * x + m01 * y + m02
            val dy = m10 * x + m11 * y + m12
            dev[i * 2] = dx
            dev[i * 2 + 1] = dy
            if (dx < x0) x0 = dx
            if (dx > x1) x1 = dx
            if (dy < y0) y0 = dy
            if (dy > y1) y1 = dy
        }
        minX = x0; minY = y0; maxX = x1; maxY = y1
    }

    /**
     * True when contour [c] (in target pixels) is convex and simple: every turn the same way, and each
     * axis changes direction at most twice (which rules out a star whose turns all agree).
     */
    fun isConvex(c: Int): Boolean {
        val s = cStart[c]
        val n = cSize[c]
        if (n < 3) return true
        var sign = 0
        var xChanges = 0
        var yChanges = 0
        var lastDx = 0
        var lastDy = 0
        var firstDx = 0
        var firstDy = 0
        for (k in 0 until n) {
            val a = (s + k) * 2
            val b = (s + (k + 1) % n) * 2
            val cc = (s + (k + 2) % n) * 2
            val ex = dev[b] - dev[a]
            val ey = dev[b + 1] - dev[a + 1]
            val fx = dev[cc] - dev[b]
            val fy = dev[cc + 1] - dev[b + 1]
            val cross = ex * fy - ey * fx
            if (abs(cross) > EPS) {
                val sg = if (cross > 0f) 1 else -1
                if (sign == 0) sign = sg else if (sg != sign) return false
            }
            val dx = if (ex > EPS) 1 else if (ex < -EPS) -1 else 0
            val dy = if (ey > EPS) 1 else if (ey < -EPS) -1 else 0
            if (dx != 0) {
                if (lastDx != 0 && dx != lastDx) xChanges++
                if (firstDx == 0) firstDx = dx
                lastDx = dx
            }
            if (dy != 0) {
                if (lastDy != 0 && dy != lastDy) yChanges++
                if (firstDy == 0) firstDy = dy
                lastDy = dy
            }
        }
        // The turn back to the first edge's direction counts too.
        if (firstDx != 0 && lastDx != 0 && firstDx != lastDx) xChanges++
        if (firstDy != 0 && lastDy != 0 && firstDy != lastDy) yChanges++
        return xChanges <= 2 && yChanges <= 2
    }

    // ------------------------------------------------------------------ strokes

    /** The stroke's triangles (x, y a vertex), local until [transformStroke]. */
    var strokeOut = FloatArray(2048)
        private set
    var strokeFloats = 0
        private set
    var strokeMinX = 0f
        private set
    var strokeMinY = 0f
        private set
    var strokeMaxX = 0f
        private set
    var strokeMaxY = 0f
        private set

    private var sp = FloatArray(256)
    private var dp = FloatArray(256)

    // The stroke being made.
    private var hw = 1f
    private var cap = 0
    private var join = 0
    private var miter = 4f
    private var scale = 1f

    /**
     * Strokes every contour [halfWidth] each side, with [capKind] and [joinKind] (the [Paint.Cap] and
     * [Paint.Join] ordinals), dashed by [intervals] from [phase] when given. [scaleNow] is how much
     * the transform enlarges it (round parts are cut finer when drawn bigger).
     */
    fun stroke(halfWidth: Float, capKind: Int, joinKind: Int, miterLimit: Float, scaleNow: Float, intervals: FloatArray?, phase: Float) {
        endContour()
        strokeFloats = 0
        hw = halfWidth
        cap = capKind
        join = joinKind
        miter = miterLimit
        scale = scaleNow
        var total = 0f
        if (intervals != null) for (v in intervals) total += max(0f, v)
        for (c in 0 until contourCount) {
            val n = dedupe(c)
            if (n == 0) continue
            val closed = cClosed[c] && n > 2
            if (intervals != null && intervals.size >= 2 && total > 0f) dashed(n, closed, intervals, total, phase)
            else polyline(sp, n, closed)
        }
    }

    /** Contour [c]'s points into [sp] with repeats dropped; returns how many. */
    private fun dedupe(c: Int): Int {
        val s = cStart[c]
        val n = cSize[c]
        if (sp.size < n * 2 + 4) sp = FloatArray(n * 2 + 4)
        var m = 0
        for (k in 0 until n) {
            val x = pts[(s + k) * 2]
            val y = pts[(s + k) * 2 + 1]
            if (m > 0 && abs(x - sp[m * 2 - 2]) < EPS && abs(y - sp[m * 2 - 1]) < EPS) continue
            sp[m * 2] = x
            sp[m * 2 + 1] = y
            m++
        }
        // A closed contour whose last point is its first.
        if (cClosed[c] && m > 1 && abs(sp[0] - sp[m * 2 - 2]) < EPS && abs(sp[1] - sp[m * 2 - 1]) < EPS) m--
        return m
    }

    private fun dashed(n: Int, closed: Boolean, intervals: FloatArray, total: Float, phase: Float) {
        val count = intervals.size and 1.inv()
        var idx = 0
        var rem = max(0f, intervals[0])
        var on = true
        var ph = phase % total
        if (ph < 0f) ph += total
        while (ph > 0f) {
            if (ph >= rem) {
                ph -= rem
                idx = (idx + 1) % count
                rem = max(0f, intervals[idx])
                on = idx % 2 == 0
            } else {
                rem -= ph
                ph = 0f
            }
        }
        var m = 0
        if (on) m = dashPoint(m, sp[0], sp[1])
        val segs = if (closed) n else n - 1
        for (k in 0 until segs) {
            val ax = sp[k * 2]
            val ay = sp[k * 2 + 1]
            val j = (k + 1) % n
            val bx = sp[j * 2]
            val by = sp[j * 2 + 1]
            val len = sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay))
            if (len <= 0f) continue
            var pos = 0f
            while (len - pos > rem) {
                pos += rem
                val x = ax + (bx - ax) * pos / len
                val y = ay + (by - ay) * pos / len
                if (on) {
                    m = dashPoint(m, x, y)
                    if (m >= 2) polyline(dp, m, false)
                    m = 0
                } else {
                    m = dashPoint(0, x, y)
                }
                on = !on
                idx = (idx + 1) % count
                rem = max(0f, intervals[idx])
            }
            rem -= len - pos
            if (on) m = dashPoint(m, bx, by)
        }
        if (on && m >= 2) polyline(dp, m, false)
    }

    private fun dashPoint(m: Int, x: Float, y: Float): Int {
        if (dp.size < m * 2 + 2) dp = dp.copyOf(dp.size * 2)
        dp[m * 2] = x
        dp[m * 2 + 1] = y
        return m + 1
    }

    private fun out(x: Float, y: Float) {
        if (strokeFloats + 2 > strokeOut.size) strokeOut = strokeOut.copyOf(strokeOut.size * 2)
        strokeOut[strokeFloats++] = x
        strokeOut[strokeFloats++] = y
    }

    private fun triangle(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) {
        out(ax, ay)
        out(bx, by)
        out(cx, cy)
    }

    /** A full disc of radius [hw] at ([x], [y]): a round cap or a dot. */
    private fun disc(x: Float, y: Float) {
        val n = max(8, segments(hw * scale, TWO_PI))
        var px = x + hw
        var py = y
        for (k in 1..n) {
            val a = k * TWO_PI / n
            val nx = x + hw * cos(a)
            val ny = y + hw * sin(a)
            triangle(x, y, px, py, nx, ny)
            px = nx
            py = ny
        }
    }

    /** One polyline of [n] points in [p] (closed or not) as triangles. */
    private fun polyline(p: FloatArray, n: Int, closed: Boolean) {
        if (n == 1) {
            when (cap) {
                Paint.Cap.ROUND.ordinal -> disc(p[0], p[1])
                Paint.Cap.SQUARE.ordinal -> {
                    val x = p[0]
                    val y = p[1]
                    triangle(x - hw, y - hw, x + hw, y - hw, x + hw, y + hw)
                    triangle(x - hw, y - hw, x + hw, y + hw, x - hw, y + hw)
                }
            }
            return
        }
        val segs = if (closed) n else n - 1
        for (k in 0 until segs) {
            var ax = p[k * 2]
            var ay = p[k * 2 + 1]
            val j = (k + 1) % n
            var bx = p[j * 2]
            var by = p[j * 2 + 1]
            val dx = bx - ax
            val dy = by - ay
            val len = sqrt(dx * dx + dy * dy)
            if (len <= 0f) continue
            val ux = dx / len
            val uy = dy / len
            if (!closed && cap == Paint.Cap.SQUARE.ordinal) {
                if (k == 0) { ax -= ux * hw; ay -= uy * hw }
                if (k == segs - 1) { bx += ux * hw; by += uy * hw }
            }
            val nx = -uy * hw
            val ny = ux * hw
            triangle(ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny)
            triangle(ax + nx, ay + ny, bx - nx, by - ny, ax - nx, ay - ny)
        }
        // Joins where two segments meet.
        val first = if (closed) 0 else 1
        val last = if (closed) n - 1 else n - 2
        for (k in first..last) {
            val pi = (k - 1 + n) % n
            val ni = (k + 1) % n
            val vx = p[k * 2]
            val vy = p[k * 2 + 1]
            var ix = vx - p[pi * 2]
            var iy = vy - p[pi * 2 + 1]
            var ox = p[ni * 2] - vx
            var oy = p[ni * 2 + 1] - vy
            val il = sqrt(ix * ix + iy * iy)
            val ol = sqrt(ox * ox + oy * oy)
            if (il <= 0f || ol <= 0f) continue
            ix /= il; iy /= il; ox /= ol; oy /= ol
            val cross = ix * oy - iy * ox
            val dot = ix * ox + iy * oy
            if (abs(cross) < 1e-6f && dot > 0f) continue
            // The outer side: away from the turn.
            val s = if (cross > 0f) -1f else 1f
            val inX = -iy * hw * s
            val inY = ix * hw * s
            val outX = -oy * hw * s
            val outY = ox * hw * s
            when (join) {
                Paint.Join.ROUND.ordinal -> {
                    val a0 = atan2(inY, inX)
                    var a1 = atan2(outY, outX)
                    var sweep = a1 - a0
                    while (sweep > PI_F) sweep -= TWO_PI
                    while (sweep < -PI_F) sweep += TWO_PI
                    a1 = a0 + sweep
                    val m = max(1, segments(hw * scale, abs(sweep)))
                    var px = vx + inX
                    var py = vy + inY
                    for (q in 1..m) {
                        val a = a0 + sweep * q / m
                        val qx = vx + hw * cos(a)
                        val qy = vy + hw * sin(a)
                        triangle(vx, vy, px, py, qx, qy)
                        px = qx
                        py = qy
                    }
                }
                Paint.Join.MITER.ordinal -> {
                    val mx = inX + outX
                    val my = inY + outY
                    val ml = sqrt(mx * mx + my * my)
                    // 1 / cos(half the turn): how far the miter reaches, in half widths.
                    val ratio = if (ml > 1e-6f) hw / ((mx / ml) * inX + (my / ml) * inY) * 1f else Float.MAX_VALUE
                    if (ml > 1e-6f && ratio <= miter) {
                        val px = vx + mx / ml * hw * ratio
                        val py = vy + my / ml * hw * ratio
                        triangle(vx, vy, vx + inX, vy + inY, px, py)
                        triangle(vx, vy, px, py, vx + outX, vy + outY)
                    } else {
                        triangle(vx, vy, vx + inX, vy + inY, vx + outX, vy + outY)
                    }
                }
                else -> triangle(vx, vy, vx + inX, vy + inY, vx + outX, vy + outY)
            }
        }
        if (!closed && cap == Paint.Cap.ROUND.ordinal) {
            disc(p[0], p[1])
            disc(p[(n - 1) * 2], p[(n - 1) * 2 + 1])
        }
    }

    /** Moves the stroke's triangles into target pixels and finds their box. */
    fun transformStroke(m00: Float, m01: Float, m02: Float, m10: Float, m11: Float, m12: Float) {
        var x0 = Float.MAX_VALUE
        var y0 = Float.MAX_VALUE
        var x1 = -Float.MAX_VALUE
        var y1 = -Float.MAX_VALUE
        val t = strokeOut
        var i = 0
        while (i < strokeFloats) {
            val x = t[i]
            val y = t[i + 1]
            val dx = m00 * x + m01 * y + m02
            val dy = m10 * x + m11 * y + m12
            t[i] = dx
            t[i + 1] = dy
            if (dx < x0) x0 = dx
            if (dx > x1) x1 = dx
            if (dy < y0) y0 = dy
            if (dy > y1) y1 = dy
            i += 2
        }
        strokeMinX = x0; strokeMinY = y0; strokeMaxX = x1; strokeMaxY = y1
    }

    companion object {
        private const val PI_F = PI.toFloat()
        private const val TWO_PI = (2 * PI).toFloat()
        private const val HALF_PI = (PI / 2).toFloat()
        private const val DEG = (PI / 180).toFloat()
        private const val EPS = 1e-4f
        private const val EMPTY = Int.MIN_VALUE

        /** How far a straight piece may stray from the true curve, in target pixels. */
        const val TOLERANCE = 0.2f

        /** Pieces for a curve of radius [radius] (target pixels) over [sweep] radians. */
        fun segments(radius: Float, sweep: Float): Int {
            if (sweep <= 0f) return 1
            val r = max(radius, 0.5f)
            val c = 1f - TOLERANCE / r
            val step = if (c <= 0f) HALF_PI else 2f * acos(c)
            return ceil(sweep / step).toInt().coerceIn(1, 1024)
        }
    }
}
