package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.ui.DailyRecord
import com.jaypetez.byrdman.ui.Events
import com.jaypetez.byrdman.ui.FullFlightRules
import com.jaypetez.byrdman.ui.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlinx.datetime.LocalDate
import javax.imageio.ImageIO

/**
 * The store listing's purchase claims (`store/listing.md`, #141) are what parents read
 * before they install. Each one rests on a constant in the build, so a change that makes a claim
 * false (the Supporter Pack back on sale, a subscription, a different free stage) fails here
 * instead of reaching Play with CI green.
 */
class StoreListingTest {
    /** The repo root, from the app module (Gradle) or the repo itself. */
    private val root = listOf(File(".."), File("."))
        .first { File(it, "store/listing.md").isFile }

    private val listing = File(root, "store/listing.md").readText().replace("\r\n", "\n")

    /** The text of the `text` fence under [heading] (what is pasted into Play Console). */
    private fun fence(heading: String): String {
        val after = listing.substringAfter("## $heading", "")
        assertTrue("no \"## $heading\" in listing.md", after.isNotEmpty())
        return after.substringAfter("```text\n").substringBefore("\n```")
    }

    private val full = fence("Full description")
    private val short = fence("Short description")
    private val title = fence("Title")

    /** The app's main sources (Kotlin), from the repo root. */
    private val mainSources = listOf("androidApp/src/main/kotlin", "engine/src/commonMain/kotlin")
        .flatMap { File(root, it).walk().filter { f -> f.extension == "kt" }.toList() }

    @Test
    fun `nothing else to buy holds only while the Supporter Pack is off sale`() {
        assertTrue(full, full.contains("nothing else to buy"))
        assertFalse("the listing says nothing else to buy, but the Supporter Pack is on sale", SupporterPack.ON_SALE)
    }

    @Test
    fun `one price holds while Full Flight is the only product on sale`() {
        assertTrue(full, full.contains("One price."))
        assertTrue(full, full.contains("one one-time purchase called Full Flight"))
        // Every one-time product in the app, by class and by product id: a third one makes
        // "One price" and "nothing else to buy" false, so it has to come through here.
        val text = mainSources.joinToString("\n") { it.readText() }
        // Each "...) : OneTimeProduct(" belongs to the last "class X" before it (a constructor may hold lambdas).
        val products = Regex("""\)\s*:\s*OneTimeProduct\(""").findAll(text).map { sub ->
            Regex("""\bclass (\w+)""").findAll(text.substring(0, sub.range.first)).last().groupValues[1]
        }.toSet()
        assertEquals(setOf("FullFlight", "SupporterPack"), products)
        val ids = Regex("""PRODUCT_ID = "([^"]+)"""").findAll(text).map { it.groupValues[1] }.toSet()
        assertEquals(setOf(FullFlight.PRODUCT_ID, SupporterPack.PRODUCT_ID), ids)
        assertFalse(SupporterPack.ON_SALE)
    }

    @Test
    fun `no subscription holds while every product is a one-time purchase`() {
        assertTrue(full, full.contains("no subscription"))
        val text = mainSources.joinToString("\n") { it.readText() }
        assertTrue(text.contains("ProductType.INAPP"))
        assertFalse("the listing says no subscription, but the app asks for SUBS", text.contains("ProductType.SUBS"))
    }

    @Test
    fun `the free part named in the listing is the free part of the build`() {
        val free = "Training, ${FullFlightRules.freeWorlds()} and the first stage of World ${FullFlightRules.FIRST_PAID_WORLD} are free to play."
        assertTrue(full, full.contains(free))
        assertEquals("${FullFlightRules.FIRST_PAID_WORLD}-1", FullFlightRules.FREE_TASTE_STAGE)
        val taste = "so is the first stage of World ${FullFlightRules.FIRST_PAID_WORLD}, ${Words.worldName(FullFlightRules.FIRST_PAID_WORLD)}."
        assertTrue(full, full.contains(taste))
        // Buying opens the worlds, not the stages: they still open in order, boss by boss.
        assertTrue(FullFlightRules.ORDER_LINE, FullFlightRules.ORDER_LINE.contains("open in order"))
        assertTrue(full, Regex("""in order[^.]*boss""").containsMatchIn(full))
    }

    @Test
    fun `the listing says the grown-up check comes before any price and nothing opens by itself - issue 32`() {
        assertTrue(full, full.contains("A grown-up check (a sum or a times-table question typed on a number pad) comes before the game shows any real-money price"))
        assertTrue(full, full.contains("the purchase screen never opens by itself"))
        // As built: the price is asked for only when the panel opens, which only the check does.
        assertFalse(com.jaypetez.byrdman.ui.Menu.asksForPrice(com.jaypetez.byrdman.ui.Screen.Title, com.jaypetez.byrdman.ui.Screen.Glimpse(com.jaypetez.byrdman.ui.Screen.Title)))
    }

    @Test
    fun `the listing fits Play's limits and names no price`() {
        assertTrue(title, title.length <= 30)
        assertTrue(short, short.length <= 80)
        assertTrue("${full.length}", full.length <= 4000)
        // No price in any currency: Google Play shows the price where the reader lives.
        val price = Regex("""[$€£¥₹]|\b\d+[.,]\d{2}\b|\b(USD|EUR|GBP)\b""")
        for (text in listOf(title, short, full)) assertFalse(text, price.containsMatchIn(text))
        for (text in listOf(title, short)) assertFalse(text, text.contains("free", ignoreCase = true))
    }

    /**
     * Shot 7 shows the title's daily card, which prints a date. The first take printed the day it
     * was taken (FRI 4 DEC), which reads as stale on a store page (owner decision, 2026-12-04), so
     * it was retaken on a neutral date. listing.md names that date; this checks the name is the
     * card's own label for it, and that the day is in no seasonal event (nor the birthday), so the
     * title in the shot is the everyday one. Moving an event or the birthday onto that day fails here.
     */
    @Test
    fun `shot 7's daily card shows a neutral date outside every event`() {
        val m = Regex("""Shot 7's daily card shows `([A-Z]{3} \d{1,2} [A-Z]{3})` \((\d{4}-\d{2}-\d{2})\)""").find(listing)
        assertTrue("listing.md names the date shot 7's daily card shows", m != null)
        val (label, iso) = m!!.destructured
        val date = LocalDate.parse(iso)
        assertEquals("the card's label for $date", DailyRecord.label(date).substringBeforeLast(' '), label)
        assertEquals("$date is in a seasonal event", null, Events.at(date))
        assertFalse("the stale capture date is gone", listing.contains("shows the capture date"))
    }

    /**
     * The date above is only true of the images taken on it, so listing.md records the three shot-7
     * files' SHA-256 beside it and this compares them to the files: a retake (or a restored old FRI
     * 4 DEC capture in one size) fails here until listing.md's date and hashes are updated together.
     */
    @Test
    fun `shot 7's files are the ones listing md dates`() {
        val shots = File(root, "store/screenshots")
        val recorded = Regex("""`((?:phone|tablet)/[\w-]*07-daily-title\.png)`: `([0-9a-f]{64})`""").findAll(listing)
            .associate { it.groupValues[1] to it.groupValues[2] }
        val files = listOf("phone/07-daily-title.png", "tablet/7in-07-daily-title.png", "tablet/10in-07-daily-title.png")
        assertEquals("listing.md records each shot-7 file's SHA-256", files.toSet(), recorded.keys)
        for (name in files) {
            val sha = MessageDigest.getInstance("SHA-256").digest(File(shots, name).readBytes()).joinToString("") { "%02x".format(it) }
            assertEquals("$name is not the image listing.md dates: if shot 7 was retaken, update its date and hashes there",
                recorded[name], sha)
        }
    }

    /**
     * Every store screenshot meets Play's upload rules as listing.md records them (checked
     * 2026-12-03): a 24-bit PNG with no alpha, 16:9 landscape; the phone and 7-inch sets 1920 x 1080
     * and the 10-inch set 2560 x 1440; at most 8 MB; the same seven shots in each set.
     */
    @Test
    fun `every store screenshot meets Play's rules`() {
        val shots = File(root, "store/screenshots")
        val sets = mapOf("phone/" to (1920 to 1080), "tablet/7in-" to (1920 to 1080), "tablet/10in-" to (2560 to 1440))
        val names = File(shots, "phone").list()!!.filter { it.endsWith(".png") }.sorted()
        assertEquals("seven phone shots: $names", 7, names.size)
        assertTrue(names.toString(), "07-daily-title.png" in names)
        for ((prefix, size) in sets) for (name in names) {
            val file = File(shots, prefix + name)
            assertTrue("missing $file", file.isFile)
            assertTrue("$file: ${file.length()} bytes", file.length() <= 8L * 1024 * 1024)
            val img = ImageIO.read(file)
            assertEquals("$file size", size, img.width to img.height)
            assertFalse("$file has alpha", img.colorModel.hasAlpha())
            assertEquals("$file is 24-bit", 24, img.colorModel.pixelSize)
        }
        val tablet = File(shots, "tablet").list()!!.filter { it.endsWith(".png") }.toSet()
        assertEquals("the tablet sets are the phone set's shots", names.flatMap { listOf("7in-$it", "10in-$it") }.toSet(), tablet)
    }
}
