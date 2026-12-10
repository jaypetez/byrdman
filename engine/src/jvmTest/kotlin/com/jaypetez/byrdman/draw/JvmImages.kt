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

