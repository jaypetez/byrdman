package com.jaypetez.byrdman.draw

/** Loads a picture that ships with the app (`assets/` on Android), with its pixels. */
fun interface ImageLoader {
    fun load(path: String): Bitmap
}

/**
 * What the shared renderer needs from the platform it runs on, set once at start-up by the app (or a
 * test): how to free a backend's bitmap when the renderer lets one go. Text needs nothing from the
 * platform: it is drawn and measured in the pixel font ([PixelFont], #31).
 */
object DrawPlatform {
    /** Frees a backend's object for a bitmap the renderer has let go ([Bitmap.recycle]). */
    var release: (Any) -> Unit = {}
}
