package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.JvmSynchronized

/**
 * A picture the renderer draws: art made once from its pixels (sprites, a backdrop's strips), a
 * picture shipped with the app (the Kenney sheets), or a region of another one (a cell of a sheet).
 * The draw list names it by [id], an atlas id: a backend uploads it once ([Resource.platform]) and
 * draws a region of it with a transform and a tint, never a bitmap object per frame.
 */
class Bitmap private constructor(
    val width: Int,
    val height: Int,
    /** Its own pixels (ARGB, row by row), or null for a region (read through [parent]). */
    private val pixels: IntArray?,
    /** The picture this is a region of (null: it is its own). */
    val parent: Bitmap?,
    /** Where the region starts in [parent]. */
    val srcX: Int,
    val srcY: Int,
    /** The app's file it was loaded from (null: made from pixels), for a backend that loads it itself. */
    val assetPath: String?,
    /** An alpha mask (the pixel font's atlas, #31): drawn in the paint's colour, its pixels only saying where. */
    val isMask: Boolean = false,
) : Resource() {
    enum class Config { ARGB_8888 }

    /** Its atlas id, unique for the run: a backend packing pictures into an atlas keys them by it. */
    val id: Int = nextId()

    /** Its own pixels (ARGB, row by row), for a backend to upload; null for a region or a loaded picture's backend copy. */
    fun ownPixels(): IntArray? = pixels

    var isRecycled = false
        private set

    /** The root picture whose pixels this one shows, and where in it. */
    val root: Bitmap get() = parent?.root ?: this
    val rootX: Int get() = srcX + (parent?.rootX ?: 0)
    val rootY: Int get() = srcY + (parent?.rootY ?: 0)

    /** Its pixels (ARGB) as Android's `getPixels`: [w] × [h] from ([x], [y]) into [out], rows [stride] apart. */
    fun getPixels(out: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        val r = root
        val px = requireNotNull(r.pixels) { "no pixels" }
        val x0 = rootX + x
        val y0 = rootY + y
        for (row in 0 until h) px.copyInto(out, offset + row * stride, (y0 + row) * r.width + x0, (y0 + row) * r.width + x0 + w)
    }

    fun getPixel(x: Int, y: Int): Int {
        val r = root
        return requireNotNull(r.pixels)[(rootY + y) * r.width + rootX + x]
    }

    /** Lets it go: the backend frees its copy ([DrawPlatform.release]). */
    fun recycle() {
        if (isRecycled) return
        isRecycled = true
        val p = platform
        platform = null
        if (p != null) DrawPlatform.release(p)
    }

    companion object {
        /** A picture of [width] × [height] from [pixels] (ARGB, row by row), as Android's `createBitmap`. */
        fun createBitmap(pixels: IntArray, width: Int, height: Int, @Suppress("UNUSED_PARAMETER") config: Config): Bitmap {
            require(pixels.size >= width * height) { "too few pixels" }
            return Bitmap(width, height, pixels.copyOf(width * height), null, 0, 0, null)
        }

        /** The region [width] × [height] of [source] from ([x], [y]): a cell of a sheet. */
        fun createBitmap(source: Bitmap, x: Int, y: Int, width: Int, height: Int): Bitmap {
            require(x >= 0 && y >= 0 && x + width <= source.width && y + height <= source.height) { "region outside the picture" }
            return Bitmap(width, height, null, source, x, y, null)
        }

        /**
         * An alpha mask of [width] × [height] from [pixels] (only their alpha counts): a backend draws it in
         * the paint's colour, as Android draws an ALPHA_8 bitmap (#31: the pixel font's glyphs).
         */
        fun createMask(pixels: IntArray, width: Int, height: Int): Bitmap {
            require(pixels.size >= width * height) { "too few pixels" }
            return Bitmap(width, height, pixels.copyOf(width * height), null, 0, 0, null, isMask = true)
        }

        /** A picture loaded from the app's file [path], with its [pixels] (a platform's [ImageLoader] makes these). */
        fun asset(path: String, pixels: IntArray, width: Int, height: Int): Bitmap = Bitmap(width, height, pixels, null, 0, 0, path)

        private var ids = 0

        @JvmSynchronized
        private fun nextId(): Int = ids++
    }
}

