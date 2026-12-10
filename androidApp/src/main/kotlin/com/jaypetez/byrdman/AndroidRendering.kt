package com.jaypetez.byrdman

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.ImageLoader
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.TextMeasurer
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.TutorialStep

/*
 * The shared renderer ([GameRenderer], in :engine) on Android (#30): it writes each frame into a draw
 * list, and [AndroidCanvasBackend] replays the list onto an Android Canvas. These helpers keep the
 * old calls (`GameRenderer(assets)`, `renderer.draw(canvas, …)` with an Android canvas) working, so
 * the view and the device tests draw as they always did.
 */

/** Android's side of the shared drawing: fonts measured with Android's `Paint`, bitmaps freed with `recycle`. */
object AndroidDraw {
    private var installed = false

    /** Sets [DrawPlatform] up for Android, once. */
    @Synchronized
    fun install() {
        if (installed) return
        DrawPlatform.text = AndroidTextMeasurer
        DrawPlatform.release = { (it as? android.graphics.Bitmap)?.recycle() }
        installed = true
    }
}

/**
 * Text measured exactly as the backend will draw it: with the engine paint's own Android measuring
 * paint, set to its text state (flags, size), kept beside its drawing paint and set again only when it changes.
 */
object AndroidTextMeasurer : TextMeasurer {
    private fun measuring(p: Paint): android.graphics.Paint {
        val slot = AndroidCanvasBackend.slot(p)
        val m = slot.measure
        if (slot.measureVersion != p.version) {
            slot.measureVersion = p.version
            val tri = p.triFlags
            if ((tri shr Paint.AA_SHIFT) and 3 != 0) m.isAntiAlias = p.isAntiAlias
            if ((tri shr Paint.FILTER_SHIFT) and 3 != 0) m.isFilterBitmap = p.isFilterBitmap
            if ((tri shr Paint.BOLD_SHIFT) and 3 != 0) m.isFakeBoldText = p.isFakeBoldText
            if ((tri shr Paint.DITHER_SHIFT) and 3 != 0) m.isDither = p.isDither
            if (!p.textSizeSet.isNaN()) m.textSize = p.textSizeSet
            if (p.alignSet >= 0) m.textAlign = android.graphics.Paint.Align.entries[p.alignSet]
        }
        return m
    }

    override fun measure(paint: Paint, text: CharSequence, start: Int, count: Int): Float =
        if (text is String && start == 0 && count == text.length) measuring(paint).measureText(text)
        else measuring(paint).measureText(text, start, start + count)

    override fun measure(paint: Paint, text: CharArray, start: Int, count: Int): Float = measuring(paint).measureText(text, start, count)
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
