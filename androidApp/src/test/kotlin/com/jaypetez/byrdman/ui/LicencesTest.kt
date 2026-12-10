package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** The open-source licences page (#137) and the privacy link behind the grown-up check (#138). */
class LicencesTest {
    private val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 2960f to 1440f)
    private val w = 1920f
    private val h = 1080f

    private fun file(vararg candidates: String) = candidates.map(::File).first { it.isFile }

    private val asset by lazy { file("src/main/assets/${Licences.ASSET}", "androidApp/src/main/assets/${Licences.ASSET}").readText() }

    private fun menu() = Menu(Content.default, Progress()).also { it.licencePages = Licences.pages(asset) }

    @Test
    fun `the licences' text is read and paged only when the page is first opened, and only once`() {
        var reads = 0
        val m = Menu(Content.default, Progress())
        m.licenceSource = { reads++; asset }
        m.press("settings")
        m.press("tab:about")
        m.buttons(w, h)
        assertEquals("not read at start or on Settings (round-2 review)", 0, reads)
        m.press("set:licences")
        m.buttons(w, h)
        assertEquals(1, reads)
        assertEquals(Licences.pages(asset).size, m.licencePages.size)
        m.press(Licences.NEXT)
        m.back()
        m.press("set:licences")
        m.buttons(w, h)
        assertEquals("paged once", 1, reads)
    }

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).first { it.id == id && it.enabled }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun Menu.label(id: String) = buttons(w, h).single { it.id == id }.label

    /** The string literals in `name.set(setOf(...))` in androidApp/build.gradle.kts. */
    private fun pinned(name: String): Set<String> {
        val gradle = file("build.gradle.kts", "androidApp/build.gradle.kts").readText()
        val block = gradle.substringAfter("$name.set(").substringBefore("\n    )")
        return Regex("\"([^\"]+)\"").findAll(block).map { it.groupValues[1] }.toSet()
    }

    @Test
    fun `every library the release build pins has an entry on the licences page, and nothing else`() {
        val groups = pinned("expectedRuntimeGroups")
        val modules = pinned("expectedRuntimeModules")
        assertTrue("found the pinned groups: $groups", "androidx.core" in groups && "org.jetbrains.kotlin" in groups)
        assertTrue("found the pinned modules: $modules", "com.android.billingclient:billing" in modules && "com.google.firebase:firebase-encoders" in modules)
        val listed = Licences.libraries(asset)
        // A new dependency in the release SDK pin without a licence entry fails here (and the other way round).
        assertEquals(groups + modules, listed)
        // Each library's entry names its licence.
        val blocks = Licences.shipsSection(asset).split("\n\n").filter { b -> b.lines().any { it.startsWith(Licences.LIBRARY) } }
        assertEquals(listed.size, blocks.sumOf { b -> b.lines().count { it.startsWith(Licences.LIBRARY) } })
        for (b in blocks) assertTrue("a licence line: $b", b.lines().any { it.startsWith("Licence: ") })
        // The Apache License 2.0, which most of them use, is given in full once, in its own section at
        // the end (the Kotlin and J2ObjC notices, reproduced whole, carry their own copies too).
        val terms = Regex("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION")
        assertEquals(1, Regex("(?m)^== APACHE LICENSE 2.0 ==$").findAll(asset).count())
        assertEquals(1, terms.findAll(asset.substringAfter("== APACHE LICENSE 2.0 ==")).count())
        assertEquals(0, terms.findAll(asset.substringBefore("== OPEN-SOURCE PARTS")).count())
    }

    @Test
    fun `the intro says what of Kotlin and J2ObjC ships, and the standard library's BSD notice is on the page (#270)`() {
        val intro = asset.substringAfter("== OPEN-SOURCE PARTS INSIDE GOOGLE'S LIBRARIES ==").trimStart().lineSequence().first()
        assertTrue(intro, "Every other notice follows in full" in intro)
        val sentence = "The Kotlin and J2ObjC notices are given in full as Google ships them. " +
            "Of Kotlin, only the Kotlin standard library is in this game: it is under the Apache License 2.0, " +
            "with some code under the 3-clause BSD licence (ThreeTen-BP, in kotlin.time) and the Boost Software License 1.0 (MathJVM.kt), " +
            "whose notices are on this page (ThreeTen-BP's in the standard library's entry above, Boost's in Kotlin's notice below). " +
            "No J2ObjC code is in this game."
        assertTrue(intro, sentence in intro)
        // Kotlin's license/README.md: the stdlib is not Apache alone, so the page never says it is.
        assertFalse(intro, "only their Apache-licensed parts" in intro)
        // The generator writes the same line, so a regenerated page keeps it.
        val gen = file("../scripts/licences/gen_licences.py", "scripts/licences/gen_licences.py").readText()
        val genText = Regex("\"([^\"]*)\"").findAll(gen.substringAfter("# #270:").substringBefore("printed = {}"))
            .joinToString("") { it.groupValues[1] }
        assertEquals("gen_licences.py writes the #270 sentence", sentence, genText)
        // The standard library's entry carries ThreeTen-BP's BSD notice (license/third_party/threetenbp_license.txt).
        val stdlib = Licences.shipsSection(asset).substringAfter("LIBRARY org.jetbrains.kotlin\n").substringBefore("\nLIBRARY ")
        for (line in listOf(
            "Copyright (c) 2007-present, Stephen Colebourne & Michael Nascimento Santos.",
            "Redistribution and use in source and binary forms, with or without",
            "* Neither the name of JSR-310 nor the names of its contributors",
            "SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.",
        )) assertTrue("the stdlib entry has: $line", line in stdlib)
        assertTrue(stdlib, stdlib.lines().any { it.startsWith("Licence: Apache License 2.0.") && "MathJVM.kt" in it && "Boost" in it })
        // kotlinx-datetime's date calculations are ThreeTen-BP's too (its license/README.md; in the -jvm jar, #29):
        // its entry names that BSD licence and points to the notice above, which comes before it on the page.
        val datetime = Licences.shipsSection(asset).substringAfter("LIBRARY org.jetbrains.kotlinx:kotlinx-datetime-jvm\n").substringBefore("\nLIBRARY ")
        assertTrue(datetime, datetime.lines().any { it.startsWith("Licence: Apache License 2.0.") && "ThreeTen-BP" in it && "3-clause BSD" in it && "Kotlin standard library" in it })
        assertTrue("the BSD notice comes first", asset.indexOf("LIBRARY org.jetbrains.kotlin\n") < asset.indexOf("LIBRARY org.jetbrains.kotlinx:kotlinx-datetime\n"))
        // Boost's licence is given in full in Kotlin's notice, as the intro says.
        val kotlin = asset.substringAfter("\nKotlin: Apache License 2.0 and the other licences in its notice.\n").substringBefore("\nkotlin: BSD-style licence.")
        assertTrue("Boost's licence in Kotlin's notice", "Boost Software License - Version 1.0 - August 17th, 2003" in kotlin)
        // No J2ObjC on the release runtime classpath: the release SDK pins (checkReleaseManifest) name none.
        assertTrue((pinned("expectedRuntimeGroups") + pinned("expectedRuntimeModules")).none { "j2objc" in it })
    }

    @Test
    fun `the page is cut into pages of short lines, none starting blank`() {
        val pages = Licences.pages(asset)
        assertTrue("${pages.size} pages", pages.size > 10)
        for (p in pages) {
            assertTrue(p.size in 1..Licences.ROWS)
            assertTrue("a page starts with text", p.first().isNotEmpty())
            for (line in p) assertTrue("${line.length}: $line", line.length <= Licences.COLS)
        }
        // Nothing is lost: the text and the pages hold the same characters, in order (a too-long word is cut, not dropped).
        val chars = { s: String -> s.filterNot { it.isWhitespace() } }
        assertEquals(chars(asset), chars(pages.flatten().joinToString("\n")))
        assertEquals(listOf("aaa bbb", "ccc"), Licences.wrap("aaa bbb ccc", cols = 7))
        assertEquals(listOf("abcde", "fg"), Licences.wrap("abcdefg", cols = 5))
        assertEquals(emptyList<List<String>>(), Licences.pages("\n\n"))
    }

    @Test
    fun `Settings ABOUT opens the licences, which turn their pages and go back to Settings`() {
        val m = menu()
        m.tapButton("settings")
        m.tapButton("tab:about")
        val settings = m.screen
        m.tapButton("set:licences")
        assertEquals(Screen.Licences(settings), m.screen)
        // At the first page: no going back a page.
        assertFalse(m.buttons(w, h).single { it.id == Licences.PREV }.enabled)
        m.tapButton(Licences.NEXT)
        assertEquals(1, (m.screen as Screen.Licences).page)
        m.tapButton(Licences.FAR_NEXT)
        assertEquals(1 + Licences.jump(m.licencePages.size), (m.screen as Screen.Licences).page)
        m.tapButton(Licences.FAR_PREV)
        m.tapButton(Licences.PREV)
        assertEquals(0, (m.screen as Screen.Licences).page)
        // The last page: no further.
        repeat(m.licencePages.size) { m.press(Licences.FAR_NEXT) }
        assertEquals(m.licencePages.size - 1, (m.screen as Screen.Licences).page)
        assertFalse(m.buttons(w, h).single { it.id == Licences.NEXT }.enabled)
        // BACK, and the system back, both return to Settings' ABOUT tab.
        m.tapButton("back")
        assertEquals(settings, m.screen)
        m.tapButton("set:licences")
        m.back()
        assertEquals(settings, m.screen)
        // Text only: no grown-up check on the way.
        assertTrue(m.screen !is Screen.ParentGate)
    }

    @Test
    fun `the credits flight's results have LICENCES, and back returns to them`() {
        val p = Progress()
        val m = Menu(Content.default, p).also { it.licencePages = Licences.pages(asset) }
        m.finished(StageResult(Credits.STAGE_ID, 1000, 0, 0, 3, 1, 0, 0))
        val results = m.screen as Screen.Results
        assertNotNull(results.credits)
        m.tapButton(Menu.LICENCES)
        assertEquals(Screen.Licences(results), m.screen)
        m.tapButton("back")
        assertEquals(results, m.screen)
        m.tapButton(Menu.LICENCES)
        m.back()
        assertEquals(results, m.screen)
        // Other results have no LICENCES button.
        m.finished(StageResult("1-1", 1000, 0, 0, 3, 1, 0, 0))
        assertFalse(m.buttons(w, h).any { it.id == Menu.LICENCES })
    }

    @Test
    fun `the licences' buttons sit inside the screen at every size`() {
        for ((sw, sh) in sizes) {
            val m = menu()
            m.press("settings")
            m.press("tab:about")
            m.press("set:licences")
            for (b in m.buttons(sw, sh)) {
                assertTrue("$b on $sw x $sh", b.left >= 0f && b.right <= sw && b.top >= 0f && b.bottom <= sh)
            }
            val bs = m.buttons(sw, sh)
            for (a in bs) for (b in bs) if (a !== b) {
                assertFalse("$a overlaps $b on $sw x $sh", a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom)
            }
            // The page's last line is above the page buttons.
            val u = sh / 100f
            assertTrue((Licences.TOP + (Licences.ROWS - 1) * Licences.PITCH) * u < Menu.LICENCE_BUTTONS_TOP * u - Licences.SIZE * u)
        }
    }

    @Test
    fun `PRIVACY POLICY asks a grown-up first, and a wrong answer opens nothing`() {
        val m = menu()
        m.tapButton("settings")
        m.tapButton("tab:about")
        val settings = m.screen
        m.tapButton("set:privacy")
        val gate = m.screen as Screen.ParentGate
        assertEquals(ParentGate.For.PRIVACY, gate.gateFor)
        assertFalse("not a purchase", gate.gateFor.purchase)
        assertNull("nothing opens before the answer", m.takeLinkRequest())
        m.answerGate(right = false)
        assertEquals(settings, m.screen)
        assertNull("a wrong answer opens nothing", m.takeLinkRequest())
        assertEquals(Menu.NOT_OPENED, m.label("set:privacy"))
        // Back out of the check: nothing opens either.
        m.tapButton("set:privacy")
        m.back()
        assertEquals(settings, m.screen)
        assertNull(m.takeLinkRequest())
    }

    @Test
    fun `the right answer asks the activity to open the privacy policy, once`() {
        val m = menu()
        m.tapButton("settings")
        m.tapButton("tab:about")
        val settings = m.screen
        m.tapButton("set:privacy")
        m.answerGate()
        assertEquals(settings, m.screen)
        assertEquals(PrivacyLink.URL, m.takeLinkRequest())
        assertNull("once", m.takeLinkRequest())
        assertEquals("PRIVACY POLICY", m.label("set:privacy"))
        // No browser on the phone: the row says so, with the address as plain text; leaving Settings forgets it.
        m.linkFailed()
        assertEquals(Menu.NO_BROWSER, m.label("set:privacy"))
        assertTrue(PrivacyLink.URL.removePrefix("https://") in Menu.NO_BROWSER)
        m.tapButton("back")
        m.tapButton("settings")
        m.tapButton("tab:about")
        assertEquals("PRIVACY POLICY", m.label("set:privacy"))
    }

    @Test
    fun `the privacy link is the site's page, over https, and PUBLISHING_md names it`() {
        assertTrue(PrivacyLink.URL.startsWith("https://jaypetez.github.io/work/byrdman/privacy"))
        val publishing = file("../docs/PUBLISHING.md", "docs/PUBLISHING.md").readText()
        assertTrue("PUBLISHING.md lists the policy URL", PrivacyLink.URL in publishing)
    }

    /** Pause a run of 1-1 and open its Settings' ABOUT tab. */
    private fun Menu.pausedAbout(): Screen.Settings {
        press("stage:1-1")
        press("pause")
        tapButton("settings")
        tapButton("tab:about")
        return screen as Screen.Settings
    }

    @Test
    fun `the licences and the privacy check from a paused run keep that run on hold, and GameView keeps its tutorial`() {
        val m = menu()
        val settings = m.pausedAbout()
        assertEquals(Screen.Playing("1-1", paused = true), settings.from)
        m.tapButton("set:licences")
        assertTrue("the licences from a paused run's Settings", m.inRun(m.screen))
        m.back()
        m.tapButton("set:privacy")
        assertTrue("the privacy check from a paused run's Settings", m.inRun(m.screen))
        // From the title: no run.
        assertFalse(m.inRun(Screen.Licences(Screen.Settings("about", Screen.Title))))
        assertFalse(m.inRun(Screen.Licences(Screen.Title)))
        // GameView's "left the stage" guard (it drops the tutorial) asks the menu the same question,
        // so a trip to the licences or the grown-up check from the pause menu keeps the tutorial.
        val view = file("src/main/kotlin/com/jaypetez/byrdman/GameView.kt", "androidApp/src/main/kotlin/com/jaypetez/byrdman/GameView.kt").readText()
        val guard = view.substringAfter("// Left the stage: the tutorial stops").substringBefore("syncPractice()")
        assertTrue(guard, "if (!m.inRun(s))" in guard)
    }

    @Test
    fun `PRIVACY POLICY from a paused run's Settings returns to that Settings after the right answer`() {
        val m = menu()
        val settings = m.pausedAbout()
        m.tapButton("set:privacy")
        assertEquals(settings, (m.screen as Screen.ParentGate).back)
        m.answerGate()
        assertEquals(settings, m.screen)
        assertEquals(PrivacyLink.URL, m.takeLinkRequest())
        // And back again reaches the run on hold.
        m.back()
        assertEquals(Screen.Playing("1-1", paused = true), m.screen)
    }

    @Test
    fun `the licences play what the screen they came from plays`() {
        fun music(s: Screen, stage: String = "3-2") = SoundMap.musicFor(s, Mode.STAGE, stage, false, Phase.RUNNING)
        // From the title's Settings: the title track.
        assertEquals(Track.TITLE, music(Screen.Licences(Screen.Settings("about", Screen.Title))))
        // From a paused run's Settings: that stage's track (World 3: snow), as in its Settings.
        val paused = Screen.Settings("about", Screen.Playing("3-2", paused = true))
        assertEquals(Track.SNOW, music(Screen.Licences(paused)))
        assertEquals(music(paused), music(Screen.Licences(paused)))
        // From the credits flight's results: as quiet as the results.
        val p = Progress()
        val m = Menu(Content.default, p).also { it.licencePages = Licences.pages(asset) }
        m.finished(StageResult(Credits.STAGE_ID, 1000, 0, 0, 3, 1, 0, 0))
        m.tapButton(Menu.LICENCES)
        assertNull(music(m.screen, Credits.STAGE_ID))
    }

    @Test
    fun `the outer page buttons jump further on a long page`() {
        assertEquals(10, Licences.turn(Licences.FAR_NEXT, 0, 100))
        assertEquals(10, Licences.turn(Licences.FAR_NEXT, 0, 210))
        assertEquals(25, Licences.turn(Licences.FAR_NEXT, 0, 500))
        assertEquals(475, Licences.turn(Licences.FAR_PREV, 500, 500))
        // The asset's own pages: at most 20 or so presses of the outer buttons cover it.
        val pages = Licences.pages(asset).size
        var page = 0
        var presses = 0
        while (page < pages - 1) {
            page = Licences.turn(Licences.FAR_NEXT, page, pages)!!
            presses++
        }
        assertTrue("$presses presses for $pages pages", presses <= 21)
    }

    @Test
    fun `ABOUT says in a line a child can read what the game keeps, with no check and nothing to tap`() {
        val m = menu()
        m.tapButton("settings")
        m.tapButton("tab:about")
        val row = m.settingRows("about").single { it.id == "privacyNote" }
        assertTrue(row.info)
        val b = m.buttons(w, h).single { it.id == "set:privacyNote" }
        assertEquals(Menu.PRIVACY_NOTE, b.label)
        assertEquals("WE DON'T ASK WHO YOU ARE. YOUR GAME IS SAVED ON THIS PHONE.", Menu.PRIVACY_NOTE)
        assertFalse("a label, not a control", b.enabled)
        val before = m.screen
        assertNull(m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
        assertEquals("no grown-up check", before, m.screen)
        assertNull(m.takeLinkRequest())
        // From a paused run's Settings too.
        val n = menu()
        n.pausedAbout()
        assertEquals(Menu.PRIVACY_NOTE, n.label("set:privacyNote"))
    }

    @Test
    fun `the only link out is the gated privacy link, opened in a browsable app`() {
        val root = listOf(File("src/main/kotlin"), File("androidApp/src/main/kotlin")).first { it.isDirectory }
        val sources = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.associate { it.name to it.readText() }
        val views = sources.filterValues { "ACTION_VIEW" in it }
        assertEquals("ACTION_VIEW only in MainActivity", setOf("MainActivity.kt"), views.keys)
        val activity = views.getValue("MainActivity.kt")
        assertEquals(1, Regex("ACTION_VIEW").findAll(activity).count())
        assertEquals("one startActivity in the app", 1, sources.values.sumOf { Regex("startActivity\\(").findAll(it).count() })
        // Only a browser (an app that handles browsable https links) may open it.
        val opener = activity.substringAfter("gameView.onLink = ").substringBefore("gameView.onBilling")
        assertTrue(opener, "ACTION_VIEW" in opener && "addCategory(android.content.Intent.CATEGORY_BROWSABLE)" in opener)
        // GameView calls onLink in one place, fed only by the menu's link request (set after the grown-up check).
        val view = sources.getValue("GameView.kt")
        val calls = view.lines().filter { "onLink?." in it }
        assertEquals(1, calls.size)
        assertTrue(calls.single(), "m.takeLinkRequest()" in calls.single())
    }

    /** [t] as the generator cleans it: bad bytes (Windows-1252 quotes) to quotes, tabs to spaces, trailing spaces and blank edges dropped. */
    private fun clean(t: String): String {
        val lines = t.replace('�', '"').replace("\r\n", "\n").replace("\t", "    ").split("\n").map { it.trimEnd() }.toMutableList()
        while (lines.isNotEmpty() && lines.first().isBlank()) lines.removeAt(0)
        while (lines.isNotEmpty() && lines.last().isBlank()) lines.removeAt(lines.size - 1)
        return lines.joinToString("\n")
    }

    private fun norm(t: String) = t.replace(Regex("\\s+"), " ").trim()

    /**
     * A notice that is the Apache License 2.0 alone (the page only names it): the standard text,
     * at most a short copyright notice or title before it, and no other licence in it.
     */
    private fun apacheOnly(t: String): Boolean {
        val n = norm(t)
        val k = n.indexOf("Apache License Version 2.0, January 2004")
        val others = listOf(
            "Redistribution and use", "Permission is hereby granted", "GNU", "Mozilla", "Eclipse",
            "BSD", "MIT License", "provided 'as-is'", "Permission to use, copy, modify",
        )
        return t.length <= 11500 && k in 0..1000 && "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION" in n &&
            others.none { it in n }
    }

    @Test
    fun `every notice in Google's libraries that isn't Apache alone is on the page in full`() {
        val cache = File(System.getProperty("user.home"), ".gradle/caches/modules-2/files-2.1")
        val aars = listOf(
            "com.android.billingclient/billing/8.3.0",
            "com.google.android.gms/play-services-base/18.5.0",
            "com.google.android.gms/play-services-basement/18.9.0",
            "com.google.android.gms/play-services-location/19.0.0",
            "com.google.android.gms/play-services-places-placereport/17.0.0",
            "com.google.android.gms/play-services-tasks/18.2.0",
        ).mapNotNull { m -> File(cache, m).walkTopDown().firstOrNull { it.isFile && it.extension == "aar" } }
        // CI resolves these too, so there a missing AAR fails; a machine without the cache (or with
        // GRADLE_USER_HOME elsewhere) skips.
        if (System.getenv("CI") != null) assertEquals("the six Play AARs in $cache on CI", 6, aars.size)
        assumeTrue("the Play AARs are in the Gradle cache", aars.size == 6)
        val page = norm(asset)
        var full = 0
        var named = 0
        val entry = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\\{([^}]*)\\}")
        for (aar in aars) ZipFile(aar).use { z ->
            val index = z.getInputStream(z.getEntry("third_party_licenses.json")).readBytes().toString(Charsets.UTF_8)
            val raw = z.getInputStream(z.getEntry("third_party_licenses.txt")).readBytes()
            for (e in entry.findAll(index)) {
                val name = e.groupValues[1]
                val start = Regex("\"start\"\\s*:\\s*(\\d+)").find(e.groupValues[2])!!.groupValues[1].toInt()
                val length = Regex("\"length\"\\s*:\\s*(\\d+)").find(e.groupValues[2])!!.groupValues[1].toInt()
                val text = clean(String(raw, start, length, Charsets.UTF_8))
                assertTrue("$name is named on the page (${aar.name})", asset.lines().any { it.startsWith("$name: ") })
                if (apacheOnly(text)) {
                    named++
                } else {
                    full++
                    assertTrue("$name's notice (${aar.name}, ${text.length} chars) is on the page in full", norm(text) in page)
                }
            }
        }
        assertTrue("$full in full, $named Apache alone", full > 10 && named > 10)
        assertFalse("no undrawable replacement characters", '�' in asset)
    }
}
