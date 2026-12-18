package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.StoreBrand
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.text.English
import com.jaypetez.byrdman.text.Strings
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.CreditsRoll
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.SeasonEvent
import com.jaypetez.byrdman.ui.TextSize
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * #17 stage 2: every word the game draws comes from the string table, so a translation reaches all of
 * it. With a stand-in table that turns every letter of English into Q ([Pseudo]), every menu screen
 * ([EveryScreen], at the smallest and the largest TEXT SIZE, on a phone and a tablet) and the run's
 * HUD and banners are drawn, and no drawn word may keep a letter that isn't Q.
 *
 * Left out until later stages move them: `:core`'s content (stage, bonus and credits-flight names) and the
 * credits roll, both mostly names (stage 3); the missions' words on the Goals screens and the results
 * (stage 4: they are counted, so they move with the plurals); the game's own name, the pause
 * button's II, and the store's name ([StoreBrand]: a brand the shell sets for its store).
 */
class EveryWordFromTheTableTest {
    /** English with every letter turned to Q (placeholders kept, so templates still fill). */
    private object Pseudo : Strings {
        override fun lookup(key: String): String? = English.lookup(key)?.let(::q)
    }

    /** The text drawn that a table doesn't hold yet (see the class comment), lower case, longest first. */
    private val names: List<String> by lazy {
        val c = Content.default
        (c.stages.map { it.name } + c.bonus.map { it.name } + listOfNotNull(c.credits?.name) + CreditsRoll.LINES + "BYRDMAN" + "II" +
            listOf(StoreBrand.PLAY, StoreBrand.APP_STORE).flatMap { listOf(it.store, it.storeStart, it.storeCaps, it.account) })
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().sortedByDescending { it.length }
    }

    /** The missions' words (stage 4), lower case: allowed on the Goals screens and the results only. */
    private val missionWords: Set<String> by lazy {
        val texts = (Goals.POOL + SeasonEvent.entries.flatMap { it.missions }).map { it.text(0) }
        val parts = texts.flatMap { t -> listOf(true, false).flatMap { GoalsLayout.missionParts(t, it).toList() } }
        (texts + parts).flatMap { WORD.findAll(it.lowercase()).map { m -> m.value }.toList() }.toSet()
    }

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

    private fun finished(g: Game): Game {
        val bot = Autopilot()
        var n = 0
        while (g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER && n++ < 60 * 600) g.step(bot.decide(g))
        repeat(200) { g.step(Input()) }
        return g
    }

    private fun lost(g: Game): Game {
        var n = 0
        while (g.phase != Phase.GAME_OVER && n++ < 60 * 600) g.step(Input(jumpHeld = n % 40 < 2 && g.phase == Phase.READY))
        repeat(200) { g.step(Input()) }
        return g
    }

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
            val runs = listOf(
                "stage start" to Game.stage("1-1"),
                "stage clear" to finished(Game.stage("1-1")),
                "endless" to Game.endless(7L).also { it.step(Input(jumpHeld = true)) },
                "endless over" to lost(Game.endless(7L)),
                "zen" to Game.zen(7L).also { it.step(Input(jumpHeld = true)) },
                "daily" to Game.daily(7L).also { it.step(Input(jumpHeld = true)) },
            )
            for ((name, g) in runs) {
                out["$name ${w}x$h"] = shoot(w, h, 1f) { r, c -> r.draw(c, g, demo = false) }
                out["$name demo ${w}x$h"] = shoot(w, h, 1f) { r, c -> r.draw(c, g, demo = true) }
            }
        }
        return out
    }

    @Test
    fun everyDrawnWordComesFromTheTable() {
        val bad = LinkedHashSet<String>()
        val before = Text.strings
        Text.strings = Pseudo
        try {
            for ((screen, lines) in drawnLines()) for (line in lines) {
                val missions = screen.startsWith("goals") || screen.startsWith("results")
                val left = WORD.findAll(withoutNames(line)).map { it.value }
                    .filter { word -> word.any { it != 'q' } && !(missions && word in missionWords) }.toList()
                if (left.isNotEmpty()) bad += "'$line' (${screen.substringBeforeLast(' ')})"
            }
        } finally {
            Text.strings = before
        }
        assertTrue(bad.isEmpty(), "${bad.size} lines drawn in English, not from the table:\n" + bad.take(300).joinToString("\n"))
    }

    /** Temporary (#17 stage 2 review): every screen's lines in English, compared before and after the move. Removed before merge. */
    @Test
    fun dumpEnglish() {
        val sb = StringBuilder()
        for ((screen, lines) in drawnLines()) for (line in lines) sb.append("DUMP|").append(screen).append('|').append(line).append('\n')
        println(sb)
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
