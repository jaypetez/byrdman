package com.jaypetez.byrdman

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.ImageLoader
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.TutorialStep

/*
 * The shared renderer ([GameRenderer], in :engine) on Android (#30): it writes each frame into a draw
 * list, and [AndroidCanvasBackend] replays the list onto an Android Canvas. These helpers keep the
 * old calls (`GameRenderer(assets)`, `renderer.draw(canvas, …)` with an Android canvas) working, so
 * the view and the device tests draw as they always did.
 */

/** Android's side of the shared drawing: bitmaps freed with `recycle` (text is the engine's pixel font, #31). */
object AndroidDraw {
    private var installed = false

    /** Sets [DrawPlatform] up for Android, once. */
    @Synchronized
    fun install() {
        if (installed) return
        DrawPlatform.release = { (it as? android.graphics.Bitmap)?.recycle() }
        installed = true
    }
}

/** The app's pictures from `assets/`, decoded as before (no density scaling), with their pixels for the renderer. */
class AndroidImageLoader(private val assets: AssetManager) : ImageLoader {
    override fun load(path: String): Bitmap {
        val decoded = assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false }) }
            ?: error("can't read $path")
        val px = IntArray(decoded.width * decoded.height)
        decoded.getPixels(px, 0, decoded.width, 0, 0, decoded.width, decoded.height)
        return Bitmap.asset(path, px, decoded.width, decoded.height).also { it.platform = decoded }
    }
}

/** A renderer for Android, drawing the pictures in [assets]. */
fun GameRenderer(assets: AssetManager): GameRenderer {
    AndroidDraw.install()
    return GameRenderer(AndroidImageLoader(assets))
}

/** A renderer's draw list, the canvas that writes it, and the backend that replays it. */
class AndroidFrame {
    val canvas = com.jaypetez.byrdman.draw.Canvas()
    val backend = AndroidCanvasBackend()
}

/** This renderer's [AndroidFrame], made on first use. */
val GameRenderer.androidFrame: AndroidFrame
    get() = (backendState as AndroidFrame?) ?: AndroidFrame().also { backendState = it }

/** Records what [draw] draws into this renderer's draw list, then replays it onto [c]. */
inline fun GameRenderer.onAndroid(c: android.graphics.Canvas, draw: (com.jaypetez.byrdman.draw.Canvas) -> Unit) {
    val f = androidFrame
    f.canvas.begin(c.width, c.height)
    draw(f.canvas)
    f.backend.replay(f.canvas.list, c)
}

fun GameRenderer.draw(c: android.graphics.Canvas, g: Game, demo: Boolean, ghost: Game? = null, fraction: Float = 1f) =
    onAndroid(c) { draw(it, g, demo, ghost, fraction) }

fun GameRenderer.drawMenu(c: android.graphics.Canvas, menu: Menu) = onAndroid(c) { drawMenu(it, menu) }

fun GameRenderer.drawTutorial(c: android.graphics.Canvas, step: TutorialStep, leftHanded: Boolean) =
    onAndroid(c) { drawTutorial(it, step, leftHanded) }

fun GameRenderer.drawEnding(c: android.graphics.Canvas, s: Screen.Ending, menu: Menu) = onAndroid(c) { drawEnding(it, s, menu) }
