package com.jaypetez.byrdman.draw

import java.io.File
import javax.imageio.ImageIO

/** The app's pictures for JVM tests: read from `androidApp/src/main/assets/` with ImageIO. */
object JvmImages : ImageLoader {
    private val root: File = listOf(File("../androidApp/src/main/assets"), File("androidApp/src/main/assets")).first { it.isDirectory }

    override fun load(path: String): Bitmap {
        val img = ImageIO.read(File(root, path)) ?: error("can't read $path")
        val px = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)
        return Bitmap.asset(path, px, img.width, img.height)
    }
}

/**
 * A text measure for JVM tests that is the same on every machine: each character 0.55 of the size
 * (0.6 bold). It allocates nothing, so the allocation test can count the renderer alone.
 */
object FixedTextMeasurer : TextMeasurer {
    private fun per(p: Paint) = p.textSize * if (p.isFakeBoldText) 0.6f else 0.55f
    override fun measure(paint: Paint, text: CharSequence, start: Int, count: Int): Float = count * per(paint)
    override fun measure(paint: Paint, text: CharArray, start: Int, count: Int): Float = count * per(paint)
}
