package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.Bitmap

/**
 * Where each picture lives on the GPU (#33): pages of [pageSize] square, shelf-packed, each picture
 * with a one-pixel border copied from its own edge (so smooth sampling at a sprite's edge clamps as
 * Android's does, and never reads a neighbour). A picture bigger than a page gets a page of its own.
 *
 * A picture is placed the first frame it is drawn, and that frame's [uploads] tell the backend which
 * pixels to copy where; after that it costs nothing. Regions of a sheet ([Bitmap.parent]) share their
 * sheet's place. A recycled picture frees its room ([release]): a page whose pictures are all gone
 * starts empty again. When more than [maxPages] are in use the whole atlas starts again at the next
 * frame (never part way through one, whose draws already name their pages).
 */
class GpuAtlas(val pageSize: Int = 2048, val maxPages: Int = 6) {
    /** A picture's place: its page, and where its pixel (0, 0) is on it. */
    class Entry internal constructor(val page: Int, val x: Int, val y: Int, val width: Int, val height: Int, internal val generation: Int)

    /**
     * Unique to this atlas and this start of it ([clear]): an entry another atlas set on the same
     * picture (a test's second backend, the app's golden check) is never mistaken for one of ours.
     */
    private var generation = nextGeneration()

    var pageCount = 0
        private set
    private var pageW = IntArray(8)
    private var pageH = IntArray(8)
    private var live = IntArray(8)
    /** Dedicated pages (one big picture) are never packed again. */
    private var dedicated = BooleanArray(8)
    private var nextY = IntArray(8)
    private var shelfY = Array(8) { IntArray(MAX_SHELVES) }
    private var shelfH = Array(8) { IntArray(MAX_SHELVES) }
    private var shelfX = Array(8) { IntArray(MAX_SHELVES) }
    private var shelves = IntArray(8)

    /** A page's size (0: a dedicated page that was freed; the backend may drop its texture). */
    fun pageWidth(page: Int): Int = pageW[page]
    fun pageHeight(page: Int): Int = pageH[page]

    // This frame's uploads.
    private var upBitmaps = arrayOfNulls<Bitmap>(64)
    private var upEntries = arrayOfNulls<Entry>(64)
    var uploadCount = 0
        private set

    /** Upload [i]'s page, and the rectangle it fills there (the border included). */
    fun uploadPage(i: Int): Int = upEntries[i]!!.page
    fun uploadX(i: Int): Int = upEntries[i]!!.x - 1
    fun uploadY(i: Int): Int = upEntries[i]!!.y - 1
    fun uploadWidth(i: Int): Int = upEntries[i]!!.width + 2
    fun uploadHeight(i: Int): Int = upEntries[i]!!.height + 2

    /**
     * Upload [i]'s pixels, [uploadWidth] × [uploadHeight] into [out] from [offset]: RGBA bytes
     * premultiplied, packed little-endian (r in the low byte), the border copied from the edge.
     */
    fun writeUpload(i: Int, out: IntArray, offset: Int = 0) {
        val b = upBitmaps[i]!!
        val e = upEntries[i]!!
        val w = e.width
        val h = e.height
        val ow = w + 2
        val row = rowScratch(w)
        for (y in 0 until h + 2) {
            val sy = (y - 1).coerceIn(0, h - 1)
            b.getPixels(row, 0, w, 0, sy, w, 1)
            val at = offset + y * ow
            for (x in 0 until ow) {
                val sx = (x - 1).coerceIn(0, w - 1)
                out[at + x] = premultiplied(row[sx])
            }
        }
    }

    private var row = IntArray(256)

    private fun rowScratch(w: Int): IntArray {
        if (row.size < w) row = IntArray(w)
        return row
    }

    /**
     * The backend copied every upload queued so far into its pages ([uploads]). Until it says so they
     * stay queued, frame after frame: a frame the backend couldn't present (no drawable) loses nothing.
     */
    fun acknowledgeUploads() {
        for (i in 0 until uploadCount) {
            upBitmaps[i] = null
            upEntries[i] = null
        }
        uploadCount = 0
        uploadsReuseRoom = false
    }

    /**
     * Whether the queued uploads may land on texels an earlier frame sampled: the atlas started again
     * ([clear]) or a page was emptied ([release]) since the last [acknowledgeUploads]. A backend with
     * frames still in flight on the GPU waits for them before copying such uploads. Otherwise every
     * upload lands on room no frame has drawn from (rooms are only ever handed out fresh), so copying
     * while earlier frames are in flight is safe.
     */
    var uploadsReuseRoom = false
        private set

    /** Starts a frame: starts the atlas again if it outgrew [maxPages]. Uploads not yet acknowledged stay queued. */
    fun beginFrame() {
        if (pageCount > maxPages) clear()
    }

    /** Forgets every place (and every queued upload): each picture is placed and uploaded again when next drawn. */
    fun clear() {
        acknowledgeUploads()
        generation = nextGeneration()
        pageCount = 0
        uploadsReuseRoom = true
    }

    /** [b]'s place (its sheet's, for a region), placing and queueing it for upload if it has none. */
    fun locate(b: Bitmap): Entry {
        val root = b.root
        val p = root.platform
        if (p is Entry && p.generation == generation) return p
        val e = place(root.width, root.height)
        root.platform = e
        if (uploadCount == upBitmaps.size) {
            upBitmaps = upBitmaps.copyOf(uploadCount * 2)
            upEntries = upEntries.copyOf(uploadCount * 2)
        }
        upBitmaps[uploadCount] = root
        upEntries[uploadCount] = e
        uploadCount++
        return e
    }

    /** [p] (a [Bitmap.platform] this atlas set) was recycled: its room is free once its page is empty. */
    fun release(p: Any) {
        val e = p as? Entry ?: return
        if (e.generation != generation || e.page >= pageCount) return
        // A picture let go before the backend copied it: nothing to copy now.
        var i = 0
        while (i < uploadCount) {
            if (upEntries[i] === e) {
                uploadCount--
                upBitmaps[i] = upBitmaps[uploadCount]
                upEntries[i] = upEntries[uploadCount]
                upBitmaps[uploadCount] = null
                upEntries[uploadCount] = null
            } else {
                i++
            }
        }
        if (--live[e.page] > 0) return
        uploadsReuseRoom = true
        if (dedicated[e.page]) {
            pageW[e.page] = 0
            pageH[e.page] = 0
        } else {
            shelves[e.page] = 0
            nextY[e.page] = 0
        }
    }

    private fun place(w: Int, h: Int): Entry {
        val gw = w + 2
        val gh = h + 2
        if (gw > pageSize || gh > pageSize) {
            val page = newPage(gw, gh, true)
            live[page]++
            return Entry(page, 1, 1, w, h, generation)
        }
        for (page in 0 until pageCount) {
            if (dedicated[page]) continue
            val at = fit(page, gw, gh)
            if (at >= 0) {
                live[page]++
                return Entry(page, (at ushr 16) + 1, (at and 0xFFFF) + 1, w, h, generation)
            }
        }
        val page = newPage(pageSize, pageSize, false)
        val at = fit(page, gw, gh)
        check(at >= 0) { "a ${w}x$h picture fits no page" }
        live[page]++
        return Entry(page, (at ushr 16) + 1, (at and 0xFFFF) + 1, w, h, generation)
    }

    /** A spot for [gw] × [gh] on [page] as (x shl 16) or y, or -1. */
    private fun fit(page: Int, gw: Int, gh: Int): Int {
        val ys = shelfY[page]
        val hs = shelfH[page]
        val xs = shelfX[page]
        for (s in 0 until shelves[page]) {
            if (gh <= hs[s] && gh * 2 >= hs[s] && xs[s] + gw <= pageW[page]) {
                val x = xs[s]
                xs[s] += gw
                return (x shl 16) or ys[s]
            }
        }
        if (shelves[page] < MAX_SHELVES && nextY[page] + gh <= pageH[page]) {
            val s = shelves[page]++
            ys[s] = nextY[page]
            hs[s] = gh
            xs[s] = gw
            nextY[page] += gh
            return ys[s]
        }
        return -1
    }

    private fun newPage(w: Int, h: Int, own: Boolean): Int {
        if (pageCount == pageW.size) {
            val n = pageCount * 2
            pageW = pageW.copyOf(n)
            pageH = pageH.copyOf(n)
            live = live.copyOf(n)
            dedicated = dedicated.copyOf(n)
            nextY = nextY.copyOf(n)
            shelves = shelves.copyOf(n)
            shelfY = Array(n) { if (it < pageCount) shelfY[it] else IntArray(MAX_SHELVES) }
            shelfH = Array(n) { if (it < pageCount) shelfH[it] else IntArray(MAX_SHELVES) }
            shelfX = Array(n) { if (it < pageCount) shelfX[it] else IntArray(MAX_SHELVES) }
        }
        val p = pageCount++
        pageW[p] = w
        pageH[p] = h
        live[p] = 0
        dedicated[p] = own
        nextY[p] = 0
        shelves[p] = 0
        return p
    }

    companion object {
        const val MAX_SHELVES = 256

        /** Atlases are made and used on one thread (the app's main thread, a test's). */
        private var generations = 0

        private fun nextGeneration(): Int = ++generations

        /** ARGB (straight alpha) to RGBA bytes premultiplied, little-endian. */
        fun premultiplied(argb: Int): Int {
            val a = argb ushr 24
            if (a == 0) return 0
            var r = (argb shr 16) and 0xFF
            var g = (argb shr 8) and 0xFF
            var b = argb and 0xFF
            if (a < 255) {
                r = (r * a + 127) / 255
                g = (g * a + 127) / 255
                b = (b * a + 127) / 255
            }
            return r or (g shl 8) or (b shl 16) or (a shl 24)
        }
    }
}
