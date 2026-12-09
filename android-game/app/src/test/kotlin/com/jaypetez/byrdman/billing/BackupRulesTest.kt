package com.jaypetez.byrdman.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The Full Flight unlock never leaves the phone through Android backup or device transfer: its
 * preferences file is in no backup set (so a restored backup can't carry it to another account or
 * phone), while the save itself still is.
 */
class BackupRulesTest {
    private val xmlDir = listOf(File("src/main/res/xml"), File("app/src/main/res/xml"), File("android-game/app/src/main/res/xml"))
        .first { it.isDirectory }

    private val unlockFile = "${FullFlight.PREFS}.xml"
    private val fakeFile = "${FakeStore.PREFS}.xml"

    /** The grown-up check's wait (#235): an elapsed-realtime reading, meaningless on another boot or phone. */
    private val gateFile = "${com.jaypetez.byrdman.MainActivity.GATE_PREFS}.xml"

    /** The `<include>` and `<exclude>` rules of each backup set in [file]: set name to (domain/path) lists. */
    private fun sets(file: String, setTags: List<String>): Map<String, Pair<List<String>, List<String>>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(xmlDir, file))
        return setTags.associateWith { tag ->
            val set = if (doc.documentElement.tagName == tag) doc.documentElement else doc.getElementsByTagName(tag).item(0) as Element
            fun rules(kind: String) = (0 until set.getElementsByTagName(kind).length).map {
                val e = set.getElementsByTagName(kind).item(it) as Element
                "${e.getAttribute("domain")}/${e.getAttribute("path")}"
            }
            rules("include") to rules("exclude")
        }
    }

    private fun check(name: String, rules: Pair<List<String>, List<String>>) {
        val (includes, excludes) = rules
        // With any <include>, only what is included is backed up.
        assertTrue("$name lists what it includes", includes.isNotEmpty())
        assertTrue("$name still backs up the save", "sharedpref/byrdman.xml" in includes)
        // Lint rejects an <exclude> outside an included path, so the unlock stays out by never being
        // included: not by name, and not by including the whole sharedpref domain.
        for (f in listOf(unlockFile, fakeFile, gateFile)) {
            assertFalse("$name never includes $f", includes.any { it == "sharedpref/$f" || it == "sharedpref/" || it == "sharedpref/." })
        }
        assertTrue("$name: every sharedpref it includes is the save", includes.filter { it.startsWith("sharedpref/") }.all { it == "sharedpref/byrdman.xml" })
        assertTrue("$name: nothing excluded is needed", excludes.none { it == "sharedpref/byrdman.xml" })
    }

    @Test
    fun `the unlock's own file is excluded from backup on Android 11 and older`() {
        val s = sets("backup_rules.xml", listOf("full-backup-content"))
        check("full-backup-content", s.getValue("full-backup-content"))
    }

    @Test
    fun `the unlock's own file is excluded from cloud backup and device transfer on Android 12+`() {
        val s = sets("data_extraction_rules.xml", listOf("cloud-backup", "device-transfer"))
        assertEquals(2, s.size)
        for ((name, rules) in s) check(name, rules)
    }

    @Test
    fun `every product's own file - the one the activity opens, from its ProductInfo - is never backed up or transferred`() {
        val products = listOf(FullFlight.INFO, SupporterPack.INFO)
        val files = products.map { "${it.prefs}.xml" }
        assertEquals("one file each, never the save", files.size, (files + "byrdman.xml").toSet().size - 1)
        val all = sets("backup_rules.xml", listOf("full-backup-content")) +
            sets("data_extraction_rules.xml", listOf("cloud-backup", "device-transfer"))
        assertEquals(3, all.size)
        for ((name, rules) in all) for (f in files) {
            val includes = rules.first
            assertFalse("$name never includes $f", includes.any { it == "sharedpref/$f" || it == "sharedpref/" || it == "sharedpref/." })
            assertTrue("$name: only the save from sharedpref", includes.filter { it.startsWith("sharedpref/") }.all { it == "sharedpref/byrdman.xml" })
        }
        // The companions' PREFS (used by the device tests) name the same files.
        assertEquals(FullFlight.PREFS, FullFlight.INFO.prefs)
        assertEquals(SupporterPack.PREFS, SupporterPack.INFO.prefs)
    }

    @Test
    fun `the unlock is not in the backed-up save file`() {
        assertFalse(FullFlight.PREFS == "byrdman")
        assertEquals("full_flight.xml", unlockFile)
    }
}
