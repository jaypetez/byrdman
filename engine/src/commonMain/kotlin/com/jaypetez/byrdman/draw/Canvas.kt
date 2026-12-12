package com.jaypetez.byrdman.draw

/**
 * What the shared renderer draws on (#30): Android `Canvas`'s calls, each written as a command into
 * [list] instead of drawn. A backend replays the list. [width] and [height] are the frame's.
 */
class Canvas(val list: DrawList = DrawList()) {
    val width: Int get() = list.width
    val height: Int get() = list.height

    /** Saves made and not yet restored, plus 1 (Android counts the frame's own as the first). */
    var saveCount = 1
        private set

    /** Starts a new frame of [width] × [height] in [list]. */
    fun begin(width: Int, height: Int) {
        list.reset(width, height)
        saveCount = 1
        depth = 0
        tx[0] = 0f
        ty[0] = 0f
        moved[0] = false
    }

    fun save(): Int {
        push()
        list.op(DrawList.SAVE)
        return saveCount++
    }

    fun restore() {
        check(saveCount > 1) { "restore without a save" }
        if (depth > 0) depth--
        list.op(DrawList.RESTORE)
        saveCount--
    }

    fun restoreToCount(count: Int) {
        require(count >= 1) { "save count $count" }
        list.op(DrawList.RESTORE_TO)
        list.i(count)
        if (count < saveCount) saveCount = count
        depth = (count - 1).coerceIn(0, depth)
    }

    fun saveLayer(left: Float, top: Float, right: Float, bottom: Float, paint: Paint?): Int {
        push()
        list.op(DrawList.SAVE_LAYER)
        list.f4(left, top, right, bottom)
        list.i(list.paint(paint))
        return saveCount++
    }

    fun saveLayerAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Int): Int {
        push()
        list.op(DrawList.SAVE_LAYER_ALPHA)
        list.f4(left, top, right, bottom)
        list.i(alpha)
        return saveCount++
    }

    fun translate(dx: Float, dy: Float) {
        tx[depth] += dx
        ty[depth] += dy
        list.op(DrawList.TRANSLATE)
        list.f(dx)
        list.f(dy)
    }

    fun scale(sx: Float, sy: Float) {
        moved[depth] = true
        list.op(DrawList.SCALE)
        list.f(sx)
        list.f(sy)
    }

    fun scale(sx: Float, sy: Float, px: Float, py: Float) {
        moved[depth] = true
        list.op(DrawList.SCALE_AT)
        list.f4(sx, sy, px, py)
    }

    fun rotate(degrees: Float) {
        moved[depth] = true
        list.op(DrawList.ROTATE)
        list.f(degrees)
    }

    fun rotate(degrees: Float, px: Float, py: Float) {
        moved[depth] = true
        list.op(DrawList.ROTATE_AT)
        list.f(degrees)
        list.f(px)
        list.f(py)
    }

    fun clipRect(left: Float, top: Float, right: Float, bottom: Float): Boolean {
        list.op(DrawList.CLIP_RECT)
        list.f4(left, top, right, bottom)
        return true
    }

    fun clipRect(r: RectF): Boolean = clipRect(r.left, r.top, r.right, r.bottom)

    fun clipPath(path: Path): Boolean {
        list.op(DrawList.CLIP_PATH)
        list.path(path)
        return true
    }

    fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
        list.op(DrawList.RECT)
        list.f4(left, top, right, bottom)
        list.i(list.paint(paint))
    }

    fun drawRect(r: RectF, paint: Paint) = drawRect(r.left, r.top, r.right, r.bottom, paint)

    fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, rx: Float, ry: Float, paint: Paint) {
        list.op(DrawList.ROUND_RECT)
        list.f4(left, top, right, bottom)
        list.f(rx)
        list.f(ry)
        list.i(list.paint(paint))
    }

    fun drawRoundRect(r: RectF, rx: Float, ry: Float, paint: Paint) = drawRoundRect(r.left, r.top, r.right, r.bottom, rx, ry, paint)

    fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
        list.op(DrawList.OVAL)
        list.f4(left, top, right, bottom)
        list.i(list.paint(paint))
    }

    fun drawOval(r: RectF, paint: Paint) = drawOval(r.left, r.top, r.right, r.bottom, paint)

    fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) {
        list.op(DrawList.CIRCLE)
        list.f(cx)
        list.f(cy)
        list.f(radius)
        list.i(list.paint(paint))
    }

    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) {
        list.op(DrawList.LINE)
        list.f4(x0, y0, x1, y1)
        list.i(list.paint(paint))
    }

    fun drawArc(left: Float, top: Float, right: Float, bottom: Float, startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: Paint) {
        list.op(DrawList.ARC)
        list.f4(left, top, right, bottom)
        list.f(startAngle)
        list.f(sweepAngle)
        list.i(if (useCenter) 1 else 0)
        list.i(list.paint(paint))
    }

    fun drawArc(oval: RectF, startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: Paint) =
        drawArc(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle, useCenter, paint)

    fun drawPath(path: Path, paint: Paint) {
        list.op(DrawList.PATH)
        list.path(path)
        list.i(list.paint(paint))
    }

    /** A region [src] of [bitmap] (all of it when null) into [dst]. */
    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
        list.op(DrawList.BITMAP)
        list.i(list.ref(bitmap))
        if (src == null) {
            list.i(0)
            list.i(0)
            list.i(0)
            list.i(0)
            list.i(0)
        } else {
            list.i(1)
            list.i(src.left)
            list.i(src.top)
            list.i(src.right)
            list.i(src.bottom)
        }
        list.i(list.paint(paint))
        list.f4(dst.left, dst.top, dst.right, dst.bottom)
        val images = imageLog
        if (images != null && !moved[depth]) images += RectF(dst.left + tx[depth], dst.top + ty[depth], dst.right + tx[depth], dst.bottom + ty[depth])
    }

    /**
     * [text] in the pixel font ([PixelFont], #31): written as glyph sprites from its atlas, never as text,
     * so no backend draws or measures text. Baseline at [y]; [paint]'s colour, size, bold, alignment,
     * stroke (the rim) and shadow.
     */
    fun drawText(text: String, x: Float, y: Float, paint: Paint) = drawText(text, 0, text.length, x, y, paint)

    /** Characters [start] until [end] of [text]. */
    fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: Paint) {
        val n = end - start
        if (textBuf.size < n) textBuf = CharArray(maxOf(n, textBuf.size * 2))
        for (k in 0 until n) textBuf[k] = text[start + k]
        log(textBuf, 0, n, x, y, paint)
        PixelFont.draw(list, textBuf, 0, n, x, y, paint, glyphPaint, shadowPaint)
    }

    /** [count] characters of [text] from [start] (a buffer the renderer reuses: nothing new a frame). */
    fun drawText(text: CharArray, start: Int, count: Int, x: Float, y: Float, paint: Paint) {
        log(text, start, count, x, y, paint)
        PixelFont.draw(list, text, start, count, x, y, paint, glyphPaint, shadowPaint)
    }

    /** The glyph sprites' paints ([PixelFont.draw] sets their colour): nearest-neighbour, no smoothing. */
    private val glyphPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val shadowPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }

    /**
     * A drawn line of text (tests, #31): its characters and its ink box (with the rim) in screen pixels.
     * For the contrast audit (#16): its paint's [color], whether it is a [rim] (a stroked paint) and
     * [bold], and [firstOp], the index in [list] of the first op its glyphs (or their shadow) wrote.
     */
    class TextBox(
        val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float, val size: Float,
        val color: Int = 0, val rim: Boolean = false, val bold: Boolean = false, val firstOp: Int = -1,
    )

    /**
     * Tests (#31): when set, every line of text drawn is added here with its box, so a layout test can
     * check that no two overlap and none leaves the screen. Text under a scale or rotation is skipped
     * (its box isn't a screen box). Null in the game: nothing is recorded.
     */
    var textLog: MutableList<TextBox>? = null

    /** Tests (#31): when set, every bitmap drawn (an icon, a sprite; not text) is added here with its screen box, as [textLog]. */
    var imageLog: MutableList<RectF>? = null

    private var depth = 0
    private var tx = FloatArray(16)
    private var ty = FloatArray(16)
    private var moved = BooleanArray(16)

    private fun push() {
        if (depth + 1 == tx.size) {
            tx = tx.copyOf(tx.size * 2)
            ty = ty.copyOf(ty.size * 2)
            moved = moved.copyOf(moved.size * 2)
        }
        tx[depth + 1] = tx[depth]
        ty[depth + 1] = ty[depth]
        moved[depth + 1] = moved[depth]
        depth++
    }

    private fun log(text: CharArray, start: Int, count: Int, x: Float, y: Float, paint: Paint) {
        val out = textLog ?: return
        if (moved[depth] || count <= 0) return
        val b = FloatArray(4)
        if (!PixelFont.box(text, start, count, x, y, paint, b)) return
        out += TextBox(
            text.concatToString(start, start + count), b[0] + tx[depth], b[1] + ty[depth], b[2] + tx[depth], b[3] + ty[depth], paint.textSize,
            paint.color, paint.style != Paint.Style.FILL, paint.isFakeBoldText, list.opCount,
        )
    }

    /** A string's characters, copied out so one routine draws every kind of text (grows to the longest line). */
    private var textBuf = CharArray(128)

    fun drawPaint(paint: Paint) {
        list.op(DrawList.PAINT)
        list.i(list.paint(paint))
    }

    fun drawColor(color: Int) {
        list.op(DrawList.COLOR)
        list.i(color)
    }
}
