package com.jaypetez.byrdman.draw

/** Measures text with the platform's fonts, the way its backend will draw it (#30; #31 replaces it with the pixel font). */
interface TextMeasurer {
    /** How wide [count] characters of [text] from [start] are with [paint] (its size, bold and the rest). */
    fun measure(paint: Paint, text: CharSequence, start: Int, count: Int): Float

    fun measure(paint: Paint, text: CharArray, start: Int, count: Int): Float
}

/** Loads a picture that ships with the app (`assets/` on Android), with its pixels. */
fun interface ImageLoader {
    fun load(path: String): Bitmap
}

/**
 * What the shared renderer needs from the platform it runs on, set once at start-up by the app (or a
 * test): the text measurer, and how to free a backend's bitmap when the renderer lets one go.
 */
object DrawPlatform {
    /** Until a platform sets one: a rough measure (0.55 of the size a character), so a JVM test can lay text out. */
    val ROUGH: TextMeasurer = object : TextMeasurer {
        override fun measure(paint: Paint, text: CharSequence, start: Int, count: Int): Float = count * paint.textSize * 0.55f
        override fun measure(paint: Paint, text: CharArray, start: Int, count: Int): Float = count * paint.textSize * 0.55f
    }

    var text: TextMeasurer = ROUGH

    /** Frees a backend's object for a bitmap the renderer has let go ([Bitmap.recycle]). */
    var release: (Any) -> Unit = {}
}
