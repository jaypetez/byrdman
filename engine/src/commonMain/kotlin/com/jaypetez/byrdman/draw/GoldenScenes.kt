package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.EndingRules
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate

/**
 * The fixed scenes every backend is checked against (#30, #33): menus at 16:9 and 4:3, the paywall, a
 * stage from worlds 1, 4, 5, 8 and 9, the bosses of worlds 3 and 10, an ending panel. The JVM
 * reference backend's frames of these are the golden PNGs (`engine/src/jvmTest/resources/golden/`,
 * `GoldenFramesTest`); the iOS app draws the same scenes with Metal on the simulator and compares its
 * frames with those files (`iosApp`, #33). Text is measured with [FixedTextMeasurer], so every
 * platform lays them out alike.
 */
object GoldenScenes {
    class Scene(val name: String, val width: Int, val height: Int, internal val draw: (GameRenderer, Canvas) -> Unit)

    private val today = LocalDate(2026, 3, 3)

    private fun clear(id: String) = StageResult(id, 1000, 40, 0, 3, 1, 0, 0)

    private fun menu(upTo: String = "3-5"): Menu {
        val p = Progress()
        for (s in Content.default.stages) {
            p.record(clear(s.id))
            if (s.id == upTo) break
        }
        val m = Menu(Content.default, p, Settings(tutorialDone = true), { 0L }, { today })
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        return m
    }

    private fun play(id: String, ticks: Int): Game {
        val g = Game.stage(id)
        val bot = Autopilot()
        repeat(ticks) { if (g.phase != Phase.FINISHED) g.step(bot.decide(g)) }
        return g
    }

    /** Stage [id] after 420 autopilot ticks. */
    fun stage(id: String) = Scene("stage-$id", W, H) { r, c ->
        r.theme = TileArt.forWorld(id.substringBefore('-').toInt())
        r.draw(c, play(id, 420), demo = false)
    }

    private fun boss(id: String) = Scene("boss-$id", W, H) { r, c ->
        val g = Game.stage(id)
        val bot = Autopilot()
        var n = 0
        while (!(g.boss != null && g.enemyShots.isNotEmpty()) && n++ < 60 * 300 && g.phase != Phase.FINISHED) g.step(bot.decide(g))
        r.theme = TileArt.forWorld(id.substringBefore('-').toInt())
        r.draw(c, g, demo = false)
    }

    /** Every scene, in a fixed order. */
    val all: List<Scene> by lazy {
        listOf(
            Scene("title", W, H) { r, c -> r.drawMenu(c, menu().also { it.tick(30) }) },
            Scene("map", W, H) { r, c -> r.drawMenu(c, menu().also { it.press("play"); it.tick(30) }) },
            // A 4:3 menu (an iPad, a 4:3 tablet): the shop's grid lays out differently from 16:9.
            Scene("shop-4x3", 1024, 768) { r, c -> r.drawMenu(c, menu().also { it.press("shop"); it.tick(30) }) },
            Scene("paywall", W, H) { r, c ->
                val m = menu("2-5")
                m.press("play")
                m.press("stage:3-2")
                // The grown-up check comes first (#32): answer it to reach the paywall.
                val gate = m.screen as Screen.ParentGate
                for (ch in gate.question.answer.toString()) m.press(ParentGate.id(ch.toString()))
                m.press(ParentGate.id(ParentGate.OK))
                check(m.screen is Screen.Paywall) { "paywall: ${m.screen}" }
                m.tick(5)
                r.drawMenu(c, m)
            },
            stage("1-2"), stage("4-2"), stage("5-2"), stage("8-2"), stage("9-2"),
            boss("3-5"), boss("10-5"),
            Scene("ending-last", W, H) { r, c -> r.drawEnding(c, Screen.Ending(EndingRules.PANELS.size - 1), menu()) },
        )
    }

    /** The scene called [name], or null. */
    fun named(name: String): Scene? = all.firstOrNull { it.name == name }

    /** [scene]'s frame recorded into a fresh draw list, by a fresh renderer drawing [images]. */
    fun record(scene: Scene, images: ImageLoader): Canvas {
        DrawPlatform.text = FixedTextMeasurer
        val r = GameRenderer(images)
        val canvas = Canvas()
        canvas.begin(scene.width, scene.height)
        scene.draw(r, canvas)
        return canvas
    }

    const val W = 960
    const val H = 540
}

/**
 * A text measure that is the same on every machine: each character 0.55 of the size (0.6 bold). The
 * golden frames are laid out with it, and the iOS app measures with it until the pixel font (#31).
 * It allocates nothing, so the allocation tests count the renderer alone.
 */
object FixedTextMeasurer : TextMeasurer {
    private fun per(p: Paint) = p.textSize * if (p.isFakeBoldText) 0.6f else 0.55f
    override fun measure(paint: Paint, text: CharSequence, start: Int, count: Int): Float = count * per(paint)
    override fun measure(paint: Paint, text: CharArray, start: Int, count: Int): Float = count * per(paint)
}
