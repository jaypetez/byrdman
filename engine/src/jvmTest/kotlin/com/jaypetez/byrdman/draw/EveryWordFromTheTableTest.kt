package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.OneTimeProduct
import com.jaypetez.byrdman.billing.StoreBrand
import com.jaypetez.byrdman.billing.SupporterPack
import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.text.English
import com.jaypetez.byrdman.text.Strings
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.BossBanner
import com.jaypetez.byrdman.ui.CreditsRoll
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.RidePrompt
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.TextSize
import com.jaypetez.byrdman.ui.Tutorial
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * #17 stages 2 and 3: every word the game draws comes from the string table, so a translation reaches all of
 * it. With a stand-in table that turns every letter of English into Q ([Pseudo]), every menu screen
 * ([EveryScreen], at the smallest and the largest TEXT SIZE, on a phone and a tablet) and the run's
 * HUD and banners are drawn, and no drawn word may keep a letter that isn't Q.
 *
 * `:core`'s names (stages, bonus stages and the credits flight) are in the table too, keyed by stage
 * id with the level files' names as their English, so the stand-in turns those to Q as well.
 *
 * Left out, as names that are never translated: the credits roll's people, works and packs, the
 * game's own name, the pause button's II, and the store's name ([StoreBrand]: a brand the shell sets
 * for its store).
 */
class EveryWordFromTheTableTest {
    /** English with every letter turned to Q (placeholders kept, so templates still fill). */
    private object Pseudo : Strings {
        override fun lookup(key: String): String? = (English.lookup(key) ?: levelNames[key])?.let(::q)

        /** `:core`'s names by their keys ("stage_name_1_5"), English from the level files. */
        private val levelNames: Map<String, String> by lazy {
            val c = Content.default
            (c.stages + c.bonus + listOfNotNull(c.credits)).associate { "stage_name_" + it.id.lowercase().replace('-', '_') to it.name }
        }
    }

    /** The text drawn that no table holds (see the class comment), lower case, longest first. */
    private val names: List<String> by lazy {
        (listOf("BYRDMAN", "II") + brandWords)
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().sortedByDescending { it.length }
    }

    /** The stores' names, word by word: a line may wrap inside one ("Google" / "Play."). */
    private val brandWords: List<String>
        get() = listOf(StoreBrand.PLAY, StoreBrand.APP_STORE)
            .flatMap { listOf(it.store, it.storeStart, it.storeCaps, it.account) }
            .flatMap { b -> WORD.findAll(b).map { it.value }.toList() }

    /** [line] with every name in it blanked out. */
    private fun withoutNames(line: String): String {
        var s = line.lowercase()
        for (n in names) s = s.replace(n, " ")
        return s
    }

    private fun shoot(w: Int, h: Int, scale: Float, draw: (GameRenderer, Canvas) -> Unit): List<String> {
        val r = GameRenderer(JvmImages)
        r.textScale = scale
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        draw(r, c)
        return log.map { it.text }.distinct()
    }

    /** [g] played by the autopilot to its end: it must get there. */
    private fun finished(g: Game): Game {
        val bot = Autopilot()
        var n = 0
        while (g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER && n++ < 60 * 600) g.step(bot.decide(g))
        check(g.phase == Phase.FINISHED) { "${g.stageId} never finished: ${g.phase}" }
        repeat(200) { g.step(Input()) }
        return g
    }

    /** [g] started with a tap, then left alone until it is [until] (a fall's respawn, or the run lost). */
    private fun leftAlone(g: Game, until: Phase): Game {
        var n = 0
        while (g.phase != until && n++ < 60 * 600) g.step(Input(jumpHeld = n % 40 < 2 && g.phase == Phase.READY))
        check(g.phase == until) { "${g.stageId} never reached $until: ${g.phase}" }
        if (until == Phase.GAME_OVER) repeat(200) { g.step(Input()) }
        return g
    }

    /** Running a few ticks in (the HUD as it is mid-run). */
    private fun running(g: Game): Game = g.also { repeat(30) { _ -> it.step(Input(jumpHeld = true)) } }

    /** Every screen's drawn lines, by screen name. */
    private fun drawnLines(): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for ((w, h) in listOf(854 to 480, 2560 to 1600)) {
            for (t in listOf(TextSize.entries.first(), TextSize.entries.last())) for (e in EveryScreen.all(textSize = t)) {
                val m: Menu = e.open()
                m.tick(30)
                out["${e.name} ${w}x$h"] = shoot(w, h, t.scale) { r, c ->
                    val s = m.screen
                    if (s is Screen.Playing) r.draw(c, Game.stage(s.stageId ?: "1-1"), demo = false)
                    r.drawMenu(c, m)
                }
            }
            val course = Remix.Course(482913, 5, listOf(1, 2))
            val runs = listOf(
                "stage start" to Game.stage("1-1"),
                "stage" to running(Game.stage("1-1")),
                "stage clear" to finished(Game.stage("1-1")),
                "stage respawn" to leftAlone(Game.stage("1-1"), Phase.RESPAWNING),
                "iron" to running(Game.stage("1-1", iron = true)),
                "iron over" to leftAlone(Game.stage("1-1", iron = true), Phase.GAME_OVER),
                "endless" to running(Game.endless(7L)),
                "endless assisted" to running(Game.endless(7L, assist = Assist(extraHearts = 1))),
                "endless over" to leftAlone(Game.endless(7L), Phase.GAME_OVER),
                "endless assisted over" to leftAlone(Game.endless(7L, assist = Assist(extraHearts = 1)), Phase.GAME_OVER),
                "zen" to running(Game.zen(7L)),
                "zen fall" to leftAlone(Game.zen(7L), Phase.RESPAWNING),
                "daily" to running(Game.daily(7L)),
                "daily done" to finished(Game.daily(7L)),
                "remix" to running(Game.remix(course)),
                "remix clear" to finished(Game.remix(course)),
            )
            for ((name, g) in runs) {
                out["$name ${w}x$h"] = shoot(w, h, 1f) { r, c -> r.draw(c, g, demo = false) }
                out["$name demo ${w}x$h"] = shoot(w, h, 1f) { r, c -> r.draw(c, g, demo = true) }
            }
        }
        // The tutorial's prompts, as the host draws them over a run (each step, both hands), and the rides'
        // prompts, as the HUD shows them.
        for (left in listOf(false, true)) for ((i, step) in Tutorial.TRAINING.withIndex()) {
            out["tutorial ${i + 1}${if (left) " left-handed" else ""}"] = shoot(854, 480, 1f) { r, c -> r.drawTutorial(c, step, left) }
        }
        out["ride prompts"] = RideKind.entries.flatMap { RidePrompt.of(it).let { p -> listOf(p.title, p.hint) } }
        // `:core`'s names where they are drawn: the boss banners, the HUD's label on a bonus stage and the
        // credits flight, and the credits roll.
        val content = Content.default
        out["boss banners"] = content.stages.map { BossBanner.forStage(content, it.id) }.filter { it.isNotEmpty() }
        out["stage labels"] = (content.bonus + listOfNotNull(content.credits)).map { HudLayout.stageLabel(it.id, false) }
        out["credits roll"] = CreditsRoll.LINES
        // The store's notes (no screen in EveryScreen has one): the lines the paywall, Settings and the
        // Supporter Pack's screen show as they are, checked as the shell would hand them over.
        out["store notes"] = listOf(
            OneTimeProduct.CANCELLED, OneTimeProduct.UNAVAILABLE, OneTimeProduct.CONFIRMING, OneTimeProduct.NOT_THROUGH,
            OneTimeProduct.DROPPED, OneTimeProduct.OFFLINE, OneTimeProduct.CHECKING, FullFlight.NOT_FOUND,
        ) + listOf(FullFlight.INFO, SupporterPack.INFO).flatMap { listOf(it.name, it.thanks, it.pending, it.offline, it.notFound, it.kept, it.restored) }
        return out
    }

    @Test
    fun everyDrawnWordComesFromTheTable() {
        val bad = LinkedHashSet<String>()
        val before = Text.strings
        Text.strings = Pseudo
        try {
            for ((screen, lines) in drawnLines()) for (line in lines) {
                val left = WORD.findAll(withoutNames(line)).map { it.value }.filter { word -> word.any { it != 'q' } }.toList()
                if (left.isNotEmpty()) bad += "'$line' (${screen.substringBeforeLast(' ')})"
            }
        } finally {
            Text.strings = before
        }
        assertTrue(bad.isEmpty(), "${bad.size} lines drawn in English, not from the table:\n" + bad.take(300).joinToString("\n"))
    }

    private companion object {
        val WORD = Regex("""\p{L}+""")
        val PLACEHOLDER = Regex("""%%|%\d+\$[sd]""")

        fun q(s: String): String {
            val sb = StringBuilder()
            var at = 0
            for (m in PLACEHOLDER.findAll(s)) {
                sb.append(letters(s.substring(at, m.range.first))).append(m.value)
                at = m.range.last + 1
            }
            return sb.append(letters(s.substring(at))).toString()
        }

        private fun letters(s: String) = s.map { if (!it.isLetter()) it else if (it.isUpperCase()) 'Q' else 'q' }.joinToString("")
    }
}
