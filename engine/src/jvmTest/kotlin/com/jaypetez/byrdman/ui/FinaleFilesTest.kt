package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** FinaleTest's checks against CREDITS.md, the app's licences file and the sources: file reads, so JVM only. */
class FinaleFilesTest {
    @Test
    fun `the CC0 note covers the third-party packs only, never the game's own art (#182)`() {
        val credits = listOf(java.io.File("../docs/CREDITS.md"), java.io.File("docs/CREDITS.md")).first { it.isFile }.readText()
        val roll = CreditsRoll.LINES.joinToString("\n")
        assertFalse("no blanket CC0 line in the roll", "Every piece above is CC0" in roll)
        assertFalse("no blanket CC0 line in CREDITS.md", "Everything below is **CC0**" in credits)
        // Every line of the roll that says CC0 is one of three kinds, never a blanket claim:
        // a pack line ("Kenney: Pixel Platformer (CC0)"), a heading over packs ("MUSIC (all CC0)"),
        // or the note about the third-party packs.
        val packLine = Regex("^[^:]+: [^:]+ \\(CC0\\)$")
        val heading = Regex("^[A-Z ]+ \\(all CC0\\)$")
        for (line in CreditsRoll.LINES.filter { "CC0" in it }) {
            assertTrue(
                "a CC0 line names packs: $line",
                packLine.matches(line) && "our own" !in line || heading.matches(line) || line == CreditsRoll.PACKS_NOTE,
            )
        }
        // #270: names the packs, so it can't be read as covering our own art (listed with them).
        assertEquals("All the packs above are CC0.", CreditsRoll.PACKS_NOTE)
        assertTrue(CreditsRoll.PACKS_NOTE in CreditsRoll.LINES)
        val ownArt = CreditsRoll.LINES.single { "our own" in it }
        assertFalse("the own-art line says no CC0: $ownArt", "CC0" in ownArt)
        // The line under THE END: its art part gives Kenney's CC0 and says none for our own art.
        val art = CreditsRoll.FINALE_LINE.substringAfter("Art:").substringBefore("•")
        assertTrue(art, "our own" in art && "Kenney (CC0)" in art)
        assertFalse("no CC0 after our own: $art", "CC0" in art.substringAfter("our own"))
        assertFalse("no CC0 for all the art: $art", "all CC0" in art)
        // And CREDITS.md says its CC0 note is for the third-party packs, and that the own art isn't CC0.
        val intro = credits.substringAfter("# Credits").substringBefore("\n## ")
        assertTrue(intro, "third-party" in intro && "is not CC0" in intro)
    }

    @Test
    fun `the own-art credit claims only what is ours, the first worlds' critters being Kenney's (#164)`() {
        // Worlds 1 to 3's critters (flyer, hoverer, diver, squirrel, cannon) are still Kenney's
        // sprites, and some visit Worlds 6 and 7: neither the roll nor the licences page may say
        // every world's critters are ours.
        val ownArt = CreditsRoll.LINES.single { "our own" in it }
        assertEquals("Byrdman, his birds, every boss and the later worlds' own critters: our own pixel art", ownArt)
        val licences = listOf(java.io.File("../androidApp/src/main/assets/${Licences.ASSET}"), java.io.File("androidApp/src/main/assets/${Licences.ASSET}")).first { it.isFile }.readText()
        assertTrue(
            "licences.txt names what is the game's own art",
            "Byrdman himself, his birds, every boss and the critters made for Worlds 4 to 10 are the game's own art: they are not CC0." in licences,
        )
        assertTrue("licences.txt gives the first worlds' critters to Kenney", "The critters of Worlds 1 to 3, some of which visit later worlds, are Kenney's (Pixel Platformer)." in licences)
        for (text in listOf(ownArt, licences)) assertFalse("no claim on every world's critters", "every world's critters" in text)
    }

    @Test
    fun `the credits rolled over the flight name every author, work and pack CREDITS_md lists`() {
        val credits = listOf(java.io.File("../docs/CREDITS.md"), java.io.File("docs/CREDITS.md")).first { it.isFile }.readText()
        val roll = CreditsRoll.LINES
        // Compared without case, spaces or punctuation ("8-bit - Slay The Evil" is "8-bit Slay The Evil").
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        fun section(heading: String) = credits.substringAfter("## $heading\n").substringBefore("\n## ")
        fun rollSection(heading: String) = roll.dropWhile { !it.startsWith(heading) }.drop(1).takeWhile { it.isNotEmpty() }
        // The music table: each row's work (its album, *X* in "from *X*", else its quoted title, less any
        // [tag]) is on its author's line of the roll.
        val music = credits.lines().filter { it.startsWith("| `music/") }.map { it.split('|') }
        assertTrue("found the music table: ${music.size} rows", music.size >= 10)
        val rolledMusic = rollSection("MUSIC")
        for (row in music) {
            val title = row[3]
            val author = row[4].trim()
            val work = Regex("""from \*([^*]+)\*""").find(title)?.groupValues?.get(1)
                ?: requireNotNull(Regex("\"([^\"]+)\"").find(title)) { "no title in $title" }.groupValues[1]
            val name = work.replace(Regex("""\s*\[[^]]*]"""), "")
            val line = rolledMusic.singleOrNull { it.startsWith("$author:") }
            assertNotNull("$author has a line in the roll's MUSIC", line)
            assertTrue("\"$name\" ($author) is in the credits roll: $line", norm(name) in norm(line!!))
        }
        // And the other way: every author the roll names is in the table.
        val authors = music.map { it[4].trim() }.toSet()
        for (line in rolledMusic) assertTrue("$line: its author is in CREDITS.md", line.substringBefore(':') in authors)
        // The art packs (**Author, Pack** in the art list) and the sound effect packs (*Pack*, or the
        // short name in bold, and whoever posted it) each appear in the roll.
        val rolled = norm(roll.joinToString(" "))
        val art = Regex("""^- \*\*([^*,]+), ([^*]+)\*\*""", RegexOption.MULTILINE).findAll(section("Art")).map { it.groupValues }.toList()
        assertTrue("found the art packs", art.isNotEmpty())
        for ((_, author, pack) in art) assertTrue("$author: $pack in the credits roll", "$author: $pack" in roll.joinToString("\n"))
        val sfx = Regex("""^- \*\*([^*]+)\*\* = (.+)$""", RegexOption.MULTILINE).findAll(section("Sound effects")).map { it.groupValues }.toList()
        assertTrue("found the sound effect packs", sfx.size >= 4)
        val rolledSfx = norm(rollSection("SOUND EFFECTS").joinToString(" "))
        for ((_, short, rest) in sfx) {
            val pack = requireNotNull(Regex("""\*([^*]+)\*""").find(rest)).groupValues[1]
            assertTrue("$pack ($short) in the credits roll", norm(pack) in rolledSfx || norm(short) in rolledSfx)
            Regex("""posted by (\w+)""").find(rest)?.let { assertTrue("${it.groupValues[1]} in the credits roll", norm(it.groupValues[1]) in rolled) }
        }
        // The testers (#151): every name under CREDITS.md's Testers is in the roll's TESTERS section.
        val testers = section("Testers").lines().map { it.trim() }.filter { it.isNotEmpty() }
            .flatMap { it.split(Regex(""",\s*|\s+and\s+""")) }.map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals("CREDITS.md's testers, first names only (owner decision on #151)", listOf("Jude", "Otto"), testers)
        val rolledTesters = rollSection("TESTERS").joinToString(" ")
        for (name in testers) assertTrue("$name in the credits roll's TESTERS: $rolledTesters", Regex("""\b$name\b""").containsMatchIn(rolledTesters))
        // The rolled lines rise once through their band over the flight: the first in at the start, the last out by its end.
        assertTrue(CreditsRoll.lineY(0, 0f) >= CreditsRoll.BOTTOM)
        assertTrue(CreditsRoll.lineY(CreditsRoll.LINES.size - 1, 1f) < CreditsRoll.TOP)
    }

    /**
     * The gold Byrdman's rule is the owner's: granted with the ending, the last boss beaten once
     * (`Progress.goldEarned`). #115 first said "every tier-1 feather"; a comment still saying so
     * would invite a later batch to bring the feather gate back, so no comment about it may.
     */
    @Test
    fun `no comment about the gold Byrdman still says it is earned with feathers`() {
        // The app's sources: :engine's (menus, art) and :androidApp's (drawing), from wherever the test runs.
        val roots = listOf("src/commonMain/kotlin", "../androidApp/src/main/kotlin").map { java.io.File(it) }
        assertTrue("found both source folders", roots.all { it.isDirectory })
        val files = roots.flatMap { src -> src.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList() }
        assertTrue("found the app's sources", files.size > 20)
        val stale = files.flatMap { f -> StaleGoldComments.find(f.readLines()).map { "${f.name}:$it" } }
        assertTrue("stale gold Byrdman rule in: $stale", stale.isEmpty())
    }
}
