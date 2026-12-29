package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.text.AndroidStrings
import com.jaypetez.byrdman.text.PseudoLocale
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.ui.EveryScreen
import com.jaypetez.byrdman.ui.FullFlightRules
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.SupporterRules
import com.jaypetez.byrdman.ui.TextFit
import com.jaypetez.byrdman.ui.TextSize
import com.jaypetez.byrdman.ui.answerGate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #17: the game in the en-XA pseudo-locale ([PseudoLocale]: every word accented, a third longer, in
 * brackets) fits, but for the screens listed as not fitting yet ([knownMenus], [knownRuns]), a list
 * that only shrinks. Every menu screen ([EveryScreen], but the results, as `TextLayoutTest` leaves
 * them to their own test) at every TEXT SIZE on phones, a 4:3 screen and a tablet, and the run's HUD
 * and banners, are drawn in it: no line leaves the screen, no two lines overlap, and the font has a
 * glyph for every letter drawn.
 */
class PseudoLocaleTest {
    /** The kinds of screen (a name's first word) [pageProblems] turned a page of. */
    private val turned = HashSet<String>()

    /** Every purchase screen's CONTINUE. */
    private val NEXT = setOf(Menu.PAYWALL_NEXT, Menu.SUPPORT_NEXT, Menu.CHECK_NEXT)

    private val sizes = listOf(854 to 480, 960 to 720, 1920 to 1080, 2400 to 1080, 2560 to 1600)

    private class Shot(val name: String, val boxes: List<Canvas.TextBox>, val w: Int, val h: Int)

    private fun shoot(name: String, t: TextSize, w: Int, h: Int, draw: (GameRenderer, Canvas) -> Unit): Shot {
        val r = GameRenderer(JvmImages)
        r.textScale = t.scale
        val c = Canvas()
        c.begin(w, h)
        val log = ArrayList<Canvas.TextBox>()
        c.textLog = log
        draw(r, c)
        return Shot("$name ${w}x$h $t", log, w, h)
    }

    /** [boxes] with each line's rim, fill and shadow (the same words, overlapping) merged into one box. */
    private fun lines(boxes: List<Canvas.TextBox>): List<Canvas.TextBox> {
        val out = ArrayList<Canvas.TextBox>()
        for (b in boxes) {
            val i = out.indexOfFirst { it.text == b.text && overlap(it, b) > 0f }
            if (i < 0) out += b else {
                val a = out[i]
                out[i] = Canvas.TextBox(a.text, minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom), a.size)
            }
        }
        return out
    }

    private fun overlap(a: Canvas.TextBox, b: Canvas.TextBox): Float {
        val x = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val y = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (x > 0f && y > 0f) x * y else 0f
    }

    /** [s]'s lines that leave the screen or overlap; with [uncut], also those cut short with [TextFit.ELLIPSIS]. */
    private fun problems(s: Shot, uncut: Boolean = false): List<String> {
        val bad = ArrayList<String>()
        val ls = lines(s.boxes)
        for (b in ls) {
            if (b.left < -0.5f || b.top < -0.5f || b.right > s.w + 0.5f || b.bottom > s.h + 0.5f) bad += "${s.name}: '${b.text}' leaves the screen"
            if (uncut && b.text.contains(TextFit.ELLIPSIS)) bad += "${s.name}: '${b.text}' is cut short"
        }
        for (i in ls.indices) for (j in i + 1 until ls.size) {
            if (overlap(ls[i], ls[j]) > 0f) bad += "${s.name}: '${ls[i].text}' overlaps '${ls[j].text}'"
        }
        return bad
    }

    private fun <T> speaking(body: () -> T): T {
        val before = Text.strings
        Text.strings = PseudoLocale
        try {
            return body()
        } finally {
            Text.strings = before
        }
    }

    /** [g] played on until it is [until] (a tap to start, then left alone), then 200 ticks more. */
    private fun leftAlone(g: Game, until: Phase): Game {
        var n = 0
        while (g.phase != until && n++ < 60 * 600) g.step(Input(jumpHeld = n % 40 < 2 && g.phase == Phase.READY))
        check(g.phase == until) { "${g.stageId} never reached $until: ${g.phase}" }
        repeat(200) { g.step(Input()) }
        return g
    }

    /**
     * The screens that don't fit en-XA yet (#169), by [EveryScreen] name: today's layouts, made for English,
     * that a longer language would crowd. A ratchet: a screen not listed must fit, and a listed one that
     * fits now must come off the list, so the list only shrinks. Each is to be fixed with English drawn
     * as before.
     */
    private val knownMenus = emptySet<String>()

    /**
     * Screens in [knownMenus] that don't fit only at these sizes ("854x480"): at every other size they must fit
     * (#171 review), so a fix there is checked though the screen stays listed.
     */
    private val knownOnlyAt = emptyMap<String, Set<String>>()

    /**
     * Screens whose words are never cut short with an ellipsis, as well as fitting (#171 review): what a grown-up
     * reads before a purchase or a link out of the game. Shrunk or wrapped, never cut.
     */
    private fun uncut(name: String) = name.startsWith("grown-up check") || name.startsWith("paywall") || name.startsWith("support")

    /** Fails on a size [knownOnlyAt] lists for [screens] where [misfits] has nothing: it fits now, so it must come off (#171 review). */
    private fun staleSizes(misfits: Map<Pair<String, String>, Int>, screens: Set<String>) {
        val stale = screens.flatMap { n -> knownOnlyAt.getValue(n).filter { (misfits[n to it] ?: 0) == 0 }.map { "$n at $it" } }
        assertTrue(stale.isEmpty(), "these fit en-XA now: take the sizes off knownOnlyAt: $stale")
    }

    /** The problems of a screen [knownOnlyAt] lists, at a size it doesn't list: each must fit there. */
    private fun outsideListedSizes(outside: List<String>) {
        assertTrue(knownMenus.containsAll(knownOnlyAt.keys), "knownOnlyAt lists screens knownMenus doesn't: ${knownOnlyAt.keys - knownMenus}")
        assertTrue(
            outside.isEmpty(),
            "${outside.size} problems at sizes knownOnlyAt doesn't list for their screen (fix them, or list the size):\n" +
                outside.take(40).joinToString("\n") { "  $it" },
        )
    }

    /** The run's views that don't fit en-XA yet, as [knownMenus]. */
    private val knownRuns = emptySet<String>()

    /** Fails on a screen in [problems] that [known] doesn't list, and on one [known] lists that fits now. */
    private fun ratchet(problems: Map<String, List<String>>, known: Set<String>, all: Set<String>) {
        val misfit = problems.filterValues { it.isNotEmpty() }.keys
        val new = misfit - known
        val fits = known - misfit
        val report = StringBuilder()
        if (new.isNotEmpty()) {
            report.append("${new.size} screens don't fit en-XA:\n")
            for (n in new.sorted()) problems.getValue(n).take(4).forEach { report.append("  ").append(it).append('\n') }
        }
        if (fits.isNotEmpty()) report.append("these fit en-XA now (or don't exist): take them off the list: ${fits.sorted()}\n")
        if (report.isNotEmpty()) report.append("The list as it should be: ${misfit.sorted().joinToString(", ") { "\"$it\"" }}\n")
        assertTrue(report.isEmpty(), report.toString())
        assertTrue(all.containsAll(known), "listed screens that aren't drawn: ${known - all}")
    }

    @Test
    fun everyMenuScreenFitsInEnXa() = speaking {
        val found = LinkedHashMap<String, MutableList<String>>()
        val outside = ArrayList<String>()
        val listed = HashMap<Pair<String, String>, Int>()
        val seen = HashSet<String>()
        val paged = HashSet<String>()
        for ((w, h) in sizes) for (t in TextSize.entries) for (e in EveryScreen.all(textSize = t)) {
            if (e.name.startsWith("results")) continue
            val m = e.open()
            m.tick(30)
            val s = shoot(e.name, t, w, h) { r, c -> r.drawMenu(c, m) }
            if (s.boxes.isNotEmpty()) seen += e.name
            // The other pages of a purchase screen too, where it takes more than one (#177).
            val fw = w.toFloat()
            val fh = h.toFloat()
            val open = m.screen
            val plan = when (open) {
                is Screen.Paywall -> m.paywallPlan(fw, fh).pages
                is Screen.Support -> m.supportPages(fw, fh)
                is Screen.ParentGate -> m.checkPlan(open, fw, fh).pages
                else -> null
            }
            val next = when (open) {
                is Screen.Paywall -> Menu.PAYWALL_NEXT
                is Screen.Support -> Menu.SUPPORT_NEXT
                else -> Menu.CHECK_NEXT
            }
            val sells = setOf("buy", "supportBuy", ParentGate.id(ParentGate.OK))
            val pages = plan?.size ?: 1
            val later = (2..pages).flatMap { page ->
                val ids = m.buttons(fw, fh).map { it.id }
                assertTrue(next in ids && ids.none { it in sells }, "${e.name} ${w}x$h page ${page - 1} of $pages: $ids")
                m.press(next)
                paged += e.name.substringBefore(" (")
                problems(shoot("${e.name} page $page", t, w, h) { r, c -> r.drawMenu(c, m) }, uncut(e.name))
            }
            if (open is Screen.Paywall || open is Screen.Support || open is Screen.ParentGate) {
                assertTrue(m.buttons(fw, fh).any { it.id in sells }, "${e.name} ${w}x$h: BUY, or the keypad, on the last page")
            }
            if (plan != null) {
                val words = plan.flatten().joinToString(" ") { it.text }
                val all = when (open) {
                    is Screen.Support -> listOf(Text["support_pack"], Text["support_contents"], Text["support_looks_only"], SupporterRules.COST_LINE, SupporterRules.priceLine(m.supporterPrice))
                    is Screen.ParentGate -> listOf(ParentGate.why(open.gateFor), open.question.text, Text["gate_no_rush"])
                    else -> m.worlds.filter(FullFlightRules::needsFullFlight).map(m::worldName) +
                        listOf(FullFlightRules.WHAT_LINE, FullFlightRules.freeLine(), FullFlightRules.ORDER_LINE, FullFlightRules.ASK_LINE, FullFlightRules.priceLine(m.price))
                }
                for (line in all) assertTrue(line in words, "${e.name} ${w}x$h: '$line' isn't whole on the pages")
            }
            val p = problems(s, uncut(e.name)) + later
            found.getOrPut(e.name) { ArrayList() } += p
            if (knownOnlyAt[e.name]?.contains("${w}x$h") == false) outside += p
            listed[e.name to "${w}x$h"] = p.size
        }
        assertTrue(seen.size >= 100, "only ${seen.size} screens drew text")
        assertTrue(paged == setOf("paywall", "support", "grown-up check"), "only $paged took more than one page: the others' weren't checked")
        ratchet(found, knownMenus, found.keys)
        outsideListedSizes(outside)
        // The grown-up check has more words than the one drawn here: everyGrownUpCheckFitsInEnXa has its sizes.
        staleSizes(listed, knownOnlyAt.keys.filterNot { it.startsWith("grown-up check") }.toSet())
    }

    /**
     * #171 review: every grown-up check (Full Flight, the Supporter Pack, a restore, erasing, the privacy link), each
     * with a few questions (times tables, sums, and the harder set's three-digit sums and sums in words), at every
     * TEXT SIZE on every size [knownOnlyAt] doesn't list for it: no line leaves the screen, overlaps or is cut short.
     * On a size it lists, at least one of them still doesn't fit.
     */
    @Test
    fun everyGrownUpCheckFitsInEnXa() = speaking {
        val bad = ArrayList<String>()
        val listed = HashMap<Pair<String, String>, Int>()
        var drawn = 0
        for ((w, h) in sizes) for (t in TextSize.entries) {
            val name = "grown-up check" + if (t == TextSize.NORMAL) "" else " (${t.name.lowercase()})"
            val misfits = name in knownMenus && knownOnlyAt[name]?.contains("${w}x$h") != false
            for (gateFor in ParentGate.For.entries) for (set in ParentGate.Questions.entries) for (seed in 0..3) {
                val m = EveryScreen.gate(gateFor, t, kotlin.random.Random(seed), set)
                m.tick(30)
                fun shot() = problems(shoot("$name $gateFor ${(m.screen as Screen.ParentGate).question.text}", t, w, h) { r, c -> r.drawMenu(c, m) }, uncut = true)
                var p = shot()
                // Its second page too (#177), and that page with the keypad resting.
                if (m.checkPlan(m.screen as Screen.ParentGate, w.toFloat(), h.toFloat()).pages != null) {
                    m.press(Menu.CHECK_NEXT)
                    p = p + shot()
                    m.restoreGate(ParentGate.MISSES_BEFORE_WAIT, ParentGate.WAIT_TICKS.toLong())
                    p = p + shot()
                }
                if (misfits) listed[name to "${w}x$h"] = (listed[name to "${w}x$h"] ?: 0) + p.size else bad += p
                drawn++
            }
        }
        assertTrue(drawn > 0, "no grown-up check drawn")
        assertTrue(bad.isEmpty(), "${bad.size} problems on the grown-up check in en-XA:\n" + bad.take(40).joinToString("\n") { "  $it" })
        staleSizes(listed, knownOnlyAt.keys.filter { it.startsWith("grown-up check") }.toSet())
    }

    /** [m]'s screen, page after page with CONTINUE, on sizes the other tests leave out: its problems, and a page number under a button. */
    private fun pageProblems(name: String, m: Menu, t: TextSize, w: Int, h: Int): List<String> {
        val bad = ArrayList<String>()
        var page = 1
        while (true) {
            val s = shoot("$name page $page", t, w, h) { r, c -> r.drawMenu(c, m) }
            bad += problems(s, uncut = true)
            val buttons = m.buttons(w.toFloat(), h.toFloat())
            for (b in lines(s.boxes).filter { Regex("""\d / \d""").matches(it.text) }) for (o in buttons) {
                if (b.right > o.left && b.left < o.right && b.bottom > o.top && b.top < o.bottom) bad += "${s.name}: '${b.text}' is under ${o.id}"
            }
            val next = buttons.firstOrNull { it.id in NEXT } ?: return bad
            m.press(next.id)
            turned += name.substringBefore(' ')
            check(page++ < 9) { "$name never ends" }
        }
    }

    /** #177 review: purchase screens on unfolded phones, nearly square, and on a phone with a navigation bar at its side. */
    @Test
    fun purchaseScreensFitUnfoldedAndNarrowScreensInEnXa() = speaking {
        val bad = ArrayList<String>()
        for ((w, h) in listOf(2208 to 1840, 2176 to 1812, 2160 to 1856, 782 to 444)) for (t in TextSize.entries) {
            val m = EveryScreen.all(textSize = t).first { it.name.startsWith("paywall") }.open()
            m.tick(30)
            bad += pageProblems("paywall", m, t, w, h)
        }
        // Support before its price, with a long one, and owned; every check, with both sets of questions (#177).
        for ((w, h) in sizes + listOf(2208 to 1840, 2176 to 1812, 2160 to 1856, 782 to 444)) for (t in TextSize.entries) {
            for ((state, price) in listOf(Entitlement.NONE to null, Entitlement.NONE to "IDR 1.234.567,00", Entitlement.OWNED to "$2.99")) {
                val m = EveryScreen.gate(ParentGate.For.SUPPORTER, t, kotlin.random.Random(1), ParentGate.Questions.STANDARD)
                m.answerGate()
                check(m.screen is Screen.Support)
                m.setSupporter(state, price, null)
                m.tick(30)
                val words = m.supportPages(w.toFloat(), h.toFloat())
                val line = if (state == Entitlement.OWNED) Text.format("support_thanks", SupporterRules.CREDITS_THANKS) else SupporterRules.priceLine(price)
                if (words != null && line !in words.last().joinToString(" ") { it.text }) bad += "support $state $price ${w}x$h $t: '$line' isn't whole"
                if (words != null && Text["support_pack"] !in words.last().joinToString(" ") { it.text }) bad += "support $state $price ${w}x$h $t: BUY's page doesn't name the pack"
                bad += pageProblems("support $state $price", m, t, w, h)
            }
            for (gateFor in ParentGate.For.entries) for (set in ParentGate.Questions.entries) {
                val m = EveryScreen.gate(gateFor, t, kotlin.random.Random(1), set)
                m.tick(30)
                bad += pageProblems("check $gateFor $set", m, t, w, h)
            }
        }
        assertEquals(emptyList(), bad)
        assertEquals(setOf("paywall", "support", "check"), turned, "each took more than one page somewhere, or its page number wasn't checked")
    }

    @Test
    fun theRunsHudAndBannersFitInEnXa() = speaking {
        val found = LinkedHashMap<String, MutableList<String>>()
        for ((w, h) in sizes) {
            val runs = listOf(
                "stage start" to Game.stage("1-1"),
                "stage" to Game.stage("1-1").also { g -> repeat(30) { g.step(Input(jumpHeld = true)) } },
                "endless over" to leftAlone(Game.endless(7L), Phase.GAME_OVER),
                "daily" to Game.daily(7L).also { g -> repeat(30) { g.step(Input(jumpHeld = true)) } },
                "remix" to Game.remix(Remix.Course.of(5L, 5, listOf(1, 2))).also { g -> repeat(30) { g.step(Input(jumpHeld = true)) } },
                // ASSISTED follows BEST and TIME on the same line, and its accents reach higher than theirs.
                "endless assisted" to Game.endless(7L, assist = Assist(extraHearts = 1)).also { g -> repeat(30) { g.step(Input(jumpHeld = true)) } },
                "remix assisted" to Game.remix(Remix.Course.of(5L, 5, listOf(1, 2)), assist = Assist(extraHearts = 1)).also { g -> repeat(30) { g.step(Input(jumpHeld = true)) } },
                "iron over" to leftAlone(Game.stage("1-1", iron = true), Phase.GAME_OVER),
                "zen fall" to leftAlone(Game.zen(7L), Phase.RESPAWNING),
            )
            for ((name, g) in runs) found.getOrPut(name) { ArrayList() } += problems(shoot(name, TextSize.NORMAL, w, h) { r, c -> r.draw(c, g, demo = false) })
        }
        ratchet(found, knownRuns, found.keys)
    }

    /**
     * The languages other than English a build would ship, by where each is found: Android's `res/values-<language>`
     * ([dirs], every resource folder's name), a language in the iOS String Catalog ([catalog]) or an `.lproj`
     * folder ([dirs] too), and a [Strings] table in the engine's or the Android app's code ([sources]) besides English and en-XA.
     */
    private fun translations(dirs: List<String>, catalog: String, sources: List<String>): List<String> {
        val android = Regex("""values-(b\+.+|[a-z]{2,3}(-r[A-Z]{2})?(-.+)?)""")
        // Not a language: the screen, mode and platform qualifiers two or three letters long.
        val other = Regex("""values-(car|sw\d.*|night.*|v\d.*)""")
        val folders = dirs.filter { (android.matches(it) && !other.matches(it) && !it.startsWith("values-en")) || (it.endsWith(".lproj") && it != "en.lproj" && it != "Base.lproj") }
        // In the catalog a language is a key whose value holds its "stringUnit" or its plural "variations"; the plural
        // forms inside those ("one", "two", "few"; the rest are longer) look the same and aren't languages.
        val apple = Regex(""""([A-Za-z]{2,3}(?:-[A-Za-z0-9]+)*)"\s*:\s*\{\s*"(?:stringUnit|variations)"""").findAll(catalog)
            .map { it.groupValues[1] }.filter { it !in setOf("en", "one", "two", "few") }.distinct().map { "Localizable.xcstrings: $it" }.toList()
        // A table is an object or class that is a Strings, or a val holding `Strings { }` or `object : Strings`.
        val named = Regex("""\b(?:object|class)\s+(\w+)\s*(?:\([^()\n]*\))?\s*:(?:[^{()\n]|\([^()\n]*\))*\bStrings\b""")
        val held = Regex("""\b(?:val|var)\s+(\w+)[^=\n]*=\s*(?:object\s*:\s*)?(?:\w+\.)*Strings\s*\{""")
        val tables = sources.flatMap { t -> (named.findAll(t) + held.findAll(t)).map { it.groupValues[1] } }
            .filter { it != "English" && it != "PseudoLocale" }
        return folders + apple + tables
    }

    /**
     * #177: no translation ships while a purchase screen (the paywall, Support, the grown-up check) is on
     * [knownMenus] at any size: on a small phone its price, what it buys or its fine print would overlap or be cut.
     */
    @Test
    fun noTranslationShipsWhileAPurchaseScreenDoesNotFit() {
        val root = listOf(File(".."), File(".")).first { File(it, "androidApp/src").isDirectory }
        val dirs = listOf("androidApp/src", "iosApp/Byrdman").flatMap { d -> File(root, d).walkTopDown().filter { it.isDirectory }.map { it.name } }
        assertTrue("values" in dirs, "found Android's resources")
        val catalog = File(root, "iosApp/Byrdman/Localizable.xcstrings").readText()
        assertTrue(catalog.contains("\"en\""), "found the iOS String Catalog's English")
        val sources = listOf("engine/src/commonMain", "engine/src/iosMain", "androidApp/src/main/kotlin").flatMap { d ->
            File(root, d).also { assertTrue(it.isDirectory, "found $d") }.walkTopDown().filter { it.extension == "kt" }.map { it.readText() }
        }
        assertTrue(sources.any { it.contains("object English : Strings") }, "found the engine's tables")
        val shipped = translations(dirs, catalog, sources)
        val crowded = knownMenus.filter(::uncut)
        assertTrue(
            shipped.isEmpty() || crowded.isEmpty(),
            "A language other than English is being added ($shipped) while purchase screens don't fit a longer language: $crowded.\n" +
                "Make them fit first, or decide what they do on small screens: https://github.com/jaypetez/byrdman/issues/177",
        )
    }

    @Test
    fun aTranslationIsFoundWhereverItIsAdded() {
        val english = """{ "strings" : { "a" : { "localizations" : { "en" : { "stringUnit" : { "value" : "A" } } } } } }"""
        val tables = listOf(
            "object English : Strings {", "object PseudoLocale : Strings {", "private var linesFor: Strings? = null",
            "fun interface Strings {", "var strings: Strings = English", "class Roll(private val table: Strings, val n: Int) {",
        )
        val res = listOf("values", "values-v31", "values-night", "values-sw600dp", "values-land", "values-en-rGB", "en.lproj", "Base.lproj")
        assertEquals(emptyList(), translations(res, english, tables))
        for (d in listOf("values-fr", "values-pt-rBR", "values-fil", "values-b+sr+Latn", "fr.lproj", "zh-Hans.lproj")) assertEquals(listOf(d), translations(res + d, english, tables))
        assertEquals(listOf("Localizable.xcstrings: de"), translations(res, english.replace("\"en\" :", "\"de\" : { \"stringUnit\" : { } }, \"en\" :"), tables))
        assertEquals(listOf("Localizable.xcstrings: pt-BR"), translations(res, english.replace("\"en\" :", "\"pt-BR\" : { \"variations\" : { } }, \"en\" :"), tables))
        for (t in listOf(
            "object French : Strings {", "internal class French(val region: String) : Table(), Strings {", "object French : com.jaypetez.byrdman.text.Strings {",
            "val French = Strings { key -> FR[key] }", "private val French: Strings = object : Strings {",
        )) assertEquals(listOf("French"), translations(res, english, tables + t), t)
    }

    @Test
    fun theFontHasEveryLetterEnXaUses() {
        val missing = sortedSetOf<Char>()
        for ((key, _) in AndroidStrings.entries) {
            val text = PseudoLocale.lookup(key) ?: continue
            for (c in text) if (c != '\n' && !(PixelFont.REGULAR.has(c.code) && PixelFont.BOLD.has(c.code))) missing += c
        }
        assertTrue(missing.isEmpty(), "no glyph for: ${missing.joinToString(" ") { "$it (U+${it.code.toString(16)})" }}")
    }

    @Test
    fun enXaAccentsPadsAndBracketsEveryLine() {
        assertEquals("[Pláý óñé]", PseudoLocale.pseudo("Play"))
        assertEquals("[PLÅÝ ÓÑÉ]", PseudoLocale.pseudo("PLAY"))
        assertEquals("[%1\$d stárs óñé]", PseudoLocale.pseudo("%1\$d stars"))
        assertEquals("[Ñéw óñé]\n[líñé óñé]", PseudoLocale.pseudo("New\nline"))
        assertEquals("%1\$d / %2\$d", PseudoLocale.pseudo("%1\$d / %2\$d"))
        assertEquals("", PseudoLocale.pseudo(""))
        assertTrue(PseudoLocale.wants("en-XA") && PseudoLocale.wants("en-xa") && !PseudoLocale.wants("en-US") && !PseudoLocale.wants("en"))
        val placeholder = Regex("""%%|%\d+\$[sd]""")
        for ((key, english) in AndroidStrings.entries) {
            val p = PseudoLocale.lookup(key) ?: error("no en-XA for $key")
            val plain = placeholder.replace(english, "")
            if (plain.any { it.isLetter() }) assertTrue(placeholder.replace(p, "").length * 10 >= plain.length * 13, "$key is not longer: $p")
            assertEquals(placeholder.findAll(english).map { it.value }.toList(), placeholder.findAll(p).map { it.value }.toList(), "$key keeps its placeholders")
        }
    }
}
