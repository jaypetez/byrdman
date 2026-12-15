package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.ui.FullFlightRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/**
 * The Play listing graphics (`store/graphics/`, #141) meet Play's upload rules, checked
 * 2026-12-04: the icon is 512 x 512, a 32-bit PNG of at most 1,024 KB with a full-square opaque
 * background (Play rounds the corners itself), and the feature graphic is 1024 x 500 with no alpha.
 * A regenerated or hand-edited file that breaks one fails here, not at upload time. The icon's
 * background is the launcher icon's (`byrdman_sky`), so the two stay recognisably the same.
 */
class StoreGraphicsTest {
    private val root = listOf(File(".."), File("."))
        .first { File(it, "store/listing.md").isFile }
    private val dir = File(root, "store/graphics")

    @Test
    fun `the icon is a 512 square 32-bit PNG, opaque, under 1 MB, on the launcher's sky`() {
        val file = File(dir, "icon-512.png")
        assertTrue("missing $file", file.isFile)
        assertTrue("${file.length()} bytes", file.length() <= 1024 * 1024)
        val img = ImageIO.read(file)
        assertEquals(512, img.width)
        assertEquals(512, img.height)
        assertTrue("32-bit (RGBA) PNG", img.colorModel.hasAlpha() && img.colorModel.pixelSize == 32)
        for (y in 0 until 512) for (x in 0 until 512) {
            assertEquals("pixel ($x, $y) not opaque", 255, img.getRGB(x, y) ushr 24)
        }
        val sky = Regex("""<color name="byrdman_sky">#([0-9A-Fa-f]{6})</color>""")
            .find(File(root, "androidApp/src/main/res/values/colors.xml").readText())!!.groupValues[1].toInt(16)
        for ((x, y) in listOf(0 to 0, 511 to 0, 0 to 511, 511 to 511, 256 to 20)) {
            assertEquals("($x, $y) is the launcher icon's background", sky, img.getRGB(x, y) and 0xFFFFFF)
        }
    }

    /**
     * The iOS app icon (#103): one 1024 x 1024 image in the asset catalog, with no alpha channel at
     * all (App Store Connect rejects one, even fully opaque), drawn by `render.sh` like icon-512.png.
     */
    @Test
    fun `the iOS app icon is a 1024 square PNG with no alpha channel, on the launcher's sky`() {
        val set = File(root, "iosApp/Byrdman/Assets.xcassets/AppIcon.appiconset")
        val contents = File(set, "Contents.json").readText()
        assertTrue("Contents.json names AppIcon-1024.png", contents.contains("\"filename\" : \"AppIcon-1024.png\""))
        assertTrue("single-size 1024 icon", contents.contains("\"size\" : \"1024x1024\""))
        assertTrue("one universal icon", contents.contains("\"idiom\" : \"universal\""))
        assertTrue("for iOS", contents.contains("\"platform\" : \"ios\""))
        val file = File(set, "AppIcon-1024.png")
        assertTrue("missing $file", file.isFile)
        // PNG colour type (byte 25 of the IHDR): 2 is truecolour RGB, no alpha; 6 would be RGBA.
        assertEquals("PNG colour type", 2, file.readBytes()[25].toInt())
        val img = ImageIO.read(file)
        assertEquals(1024, img.width)
        assertEquals(1024, img.height)
        assertFalse("no alpha channel", img.colorModel.hasAlpha())
        val sky = Regex("""<color name="byrdman_sky">#([0-9A-Fa-f]{6})</color>""")
            .find(File(root, "androidApp/src/main/res/values/colors.xml").readText())!!.groupValues[1].toInt(16)
        for ((x, y) in listOf(0 to 0, 1023 to 0, 0 to 1023, 1023 to 1023, 512 to 40)) {
            assertEquals("($x, $y) is the launcher icon's background", sky, img.getRGB(x, y) and 0xFFFFFF)
        }
        // The same drawing as Play's icon: each 512 px pixel matches the average of the 2 x 2 block
        // under it in the 1024 icon. The committed pair differs on 0 pixels; a moved pupil differs
        // on about 690 and a missing beak on about 1490, so the limit of 100 catches a stale copy.
        val play = ImageIO.read(File(dir, "icon-512.png"))
        var differ = 0
        for (y in 0 until 512) for (x in 0 until 512) {
            val a = play.getRGB(x, y)
            val block = listOf(img.getRGB(2 * x, 2 * y), img.getRGB(2 * x + 1, 2 * y), img.getRGB(2 * x, 2 * y + 1), img.getRGB(2 * x + 1, 2 * y + 1))
            val d = listOf(16, 8, 0).maxOf { c -> Math.abs((a shr c and 0xFF) - block.sumOf { it shr c and 0xFF } / 4) }
            if (d > 48) differ++
        }
        assertTrue("$differ of 262144 pixels differ from icon-512.png", differ <= 100)
    }

    /**
     * `icon-512.png` is drawn by hand in `StoreGraphics.icon` from the launcher foreground's paths. The
     * generator's own checks run only when someone runs `render.sh`, so an edit to Byrdman's face in
     * the XML would otherwise pass every gate and leave a Play icon that no longer matches the
     * launcher. This pins the XML's paths, fill colours and group transform to what the generator draws.
     */
    @Test
    fun `the launcher foreground is the face the Play icon was drawn from`() {
        val xml = File(root, "androidApp/src/main/res/drawable/ic_launcher_foreground.xml").readText()
        val tool = File(dir, "tools/StoreGraphics.java").readText()

        val drawnPaths = Regex("""FOREGROUND_PATHS = List\.of\(([^)]*)\)""").find(tool)!!.groupValues[1]
            .let { block -> Regex("\"([^\"]*)\"").findAll(block).map { it.groupValues[1] }.toList() }
        val xmlPaths = Regex("""android:pathData="([^"]*)"""").findAll(xml).map { it.groupValues[1] }.toList()
        assertEquals("ic_launcher_foreground.xml changed: update StoreGraphics.icon and rerun render.sh", drawnPaths, xmlPaths)

        val drawnColours = Regex("""for \(String c : List\.of\(([^)]*)\)\)""").find(tool)!!.groupValues[1]
            .let { block -> Regex("\"(#[0-9A-Fa-f]{6})\"").findAll(block).map { it.groupValues[1] }.toList() }
        val xmlColours = Regex("""android:fillColor="(#[0-9A-Fa-f]{6})"""").findAll(xml).map { it.groupValues[1] }.toList()
        assertEquals("foreground colours changed: rerun render.sh", drawnColours, xmlColours)

        fun attr(name: String) = Regex("""android:$name="([^"]*)"""").find(xml)!!.groupValues[1]
        assertEquals("1.25", attr("scaleX"))
        assertEquals("1.25", attr("scaleY"))
        assertEquals("23.4", attr("translateX"))
        assertEquals("22.75", attr("translateY"))
        assertTrue("the generator draws the XML's group transform",
            tool.contains("g.translate(${attr("translateX")}, ${attr("translateY")});") &&
                tool.contains("g.scale(${attr("scaleX")}, ${attr("scaleY")});"))
    }

    /** The iOS launch screen is Android's splash screen (#101): the launcher's sky, and the same face at the same size. */
    @Test
    fun `the iOS launch screen is the launcher foreground on the launcher's sky`() {
        val assets = File(root, "iosApp/Byrdman/Assets.xcassets")
        val plist = File(root, "iosApp/Byrdman/Info.plist").readText().substringAfter("<key>UILaunchScreen</key>").substringBefore("</dict>")
        fun named(key: String) = Regex("<key>$key</key>\\s*<string>([^<]*)</string>").find(plist)?.groupValues?.get(1)
        assertEquals("LaunchSky", named("UIColorName"))
        assertEquals("LaunchIcon", named("UIImageName"))

        val sky = Regex("""<color name="byrdman_sky">#([0-9A-Fa-f]{6})</color>""")
            .find(File(root, "androidApp/src/main/res/values/colors.xml").readText())!!.groupValues[1].uppercase()
        val colour = File(assets, "LaunchSky.colorset/Contents.json").readText()
        val rgb = listOf("red", "green", "blue").joinToString("") { c -> Regex(""""$c" : "0x([0-9A-F]{2})"""").find(colour)!!.groupValues[1] }
        assertEquals("the launcher's sky", sky, rgb)

        assertTrue(File(assets, "LaunchIcon.imageset/Contents.json").readText().contains("\"filename\" : \"LaunchIcon.svg\""))
        val svg = File(assets, "LaunchIcon.imageset/LaunchIcon.svg").readText()
        val xml = File(root, "androidApp/src/main/res/drawable/ic_launcher_foreground.xml").readText()
        fun all(re: String, s: String) = Regex(re).findAll(s).map { it.groupValues[1] }.toList()
        assertEquals("the face's paths", all("""android:pathData="([^"]*)"""", xml), all(""" d="([^"]*)"""", svg))
        assertEquals("the face's colours", all("""android:fillColor="([^"]*)"""", xml), all(""" fill="([^"]*)"""", svg))
        fun attr(name: String) = all("""android:$name="([^"]*)"""", xml).single()
        assertTrue("the face's place", svg.contains(
            "translate(${attr("translateX")} ${attr("translateY")}) scale(${attr("scaleX")} ${attr("scaleY")})"))
        assertTrue("a 108 canvas at 288 dp, as Android 12's splash screen draws it",
            svg.contains("""width="288" height="288" viewBox="0 0 108 108""""))
    }

    /**
     * The committed graphic is the Roboto render (#281 review): its bytes are pinned, not re-rendered
     * (JDK anti-aliasing differs between machines), so an old Segoe UI graphic restored by a bad merge
     * or an old checkout's `render.sh` fails here instead of shipping to Play.
     */
    @Test
    fun `the feature graphic is 1024 by 500 with no alpha`() {
        val file = File(dir, "feature-1024x500.png")
        assertTrue("missing $file", file.isFile)
        val img = ImageIO.read(file)
        assertEquals(1024, img.width)
        assertEquals(500, img.height)
        assertFalse("24-bit PNG, no alpha", img.colorModel.hasAlpha())
        assertEquals(24, img.colorModel.pixelSize)
        assertEquals("feature-1024x500.png changed. If you reran render.sh on purpose, open the image, check the " +
            "title is Roboto Bold and the scene is right, then update this hash", FEATURE_SHA256, sha256(file))
    }

    private companion object {
        /** SHA-256 of the committed `feature-1024x500.png` (Roboto Bold title, 2026-12-04). */
        const val FEATURE_SHA256 = "4f488fc7b1c00fb32cf0712e0deec4b83d14df459c29bdb4c76b31bc036078d7"

        fun sha256(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `the feature graphic's text is the name only`() {
        val listing = File(root, "store/listing.md").readText().replace("\r\n", "\n")
        val text = listing.substringAfter("## Feature graphic text").substringAfter("```text\n").substringBefore("\n```")
        assertEquals("Byrdman", text)
        val tool = File(dir, "tools/StoreGraphics.java").readText()
        assertTrue("the generator draws the listed text", tool.contains("title(g, font, \"$text\","))
    }

    /**
     * The feature graphic is the listing's main promotional image, so it shows only what a player
     * gets without Full Flight (#141 review): every backdrop the generator draws is the backdrop of
     * a stage that is playable for free.
     */
    @Test
    fun `the feature graphic pictures only free stages' backdrops`() {
        val tool = File(dir, "tools/StoreGraphics.java").readText()
        val drawn = Regex("""scene\("([a-z_]+)"""").findAll(tool).map { it.groupValues[1] }.toList()
        assertTrue("the generator draws backdrops: $drawn", drawn.size >= 3)
        val stages = File(root, "core/levels/stages.txt").readText().replace("\r\n", "\n")
        val free = Regex("""^=== (\S+).*\n(?:(?!===).*\n)*?backdrop: (\S+)""", RegexOption.MULTILINE).findAll(stages)
            .map { it.groupValues[1] to it.groupValues[2] }
            .filter { (id, _) -> FullFlightRules.playable(id, fullFlight = false) }
            .map { it.second }.toSet()
        assertTrue("free stages found: $free", free.contains("rolling_hills"))
        for (name in drawn) assertTrue("backdrop '$name' is not a free stage's (free: $free)", name in free)
    }

    private val fonts = File(dir, "tools/fonts")
    private val robotoBold = File(fonts, "Roboto-Bold.ttf")

    /**
     * The feature graphic's title is set in Roboto Bold v2.138 (googlefonts/roboto, Apache License
     * 2.0), committed beside the generator, not in whatever bold sans the machine has installed:
     * Segoe UI's licence doesn't allow it in a store graphic (owner decision, 2026-12-04). This pins
     * the file, its licence, the generator's pinned hash, the credit, and the absence of a fallback.
     */
    @Test
    fun `the title font is the committed Roboto Bold under Apache 2, with no system font fallback`() {
        assertTrue("missing $robotoBold", robotoBold.isFile)
        val sha = sha256(robotoBold)
        val tool = File(dir, "tools/StoreGraphics.java").readText()
        assertTrue("StoreGraphics pins the committed font's SHA-256 ($sha)", tool.contains("ROBOTO_BOLD_SHA256 = \"$sha\""))
        val names = windowsNames(robotoBold.readBytes())
        assertEquals("family (nameID 1)", "Roboto", names[1])
        assertEquals("full name (nameID 4)", "Roboto Bold", names[4])

        val licence = File(fonts, "LICENSE-Roboto.txt").readText()
        assertTrue("Roboto's licence is the Apache License 2.0", licence.contains("Apache License") && licence.contains("Version 2.0, January 2004"))

        for (system in listOf("getAvailableFontFamilyNames", "Segoe", "Arial", "SANS_SERIF", "new Font(")) {
            assertFalse("the generator must not pick an installed font ($system)", tool.contains(system))
        }
        assertTrue("render.sh passes the committed font",
            File(dir, "tools/render.sh").readText().contains("store/graphics/tools/fonts/Roboto-Bold.ttf"))

        val credits = File(root, "docs/CREDITS.md").readText()
        assertTrue("CREDITS.md credits Roboto, its version, its licence and its file",
            Regex("""Roboto.*v2\.138.*Apache License 2\.0""").containsMatchIn(credits) &&
                credits.contains("store/graphics/tools/fonts/LICENSE-Roboto.txt"))
        val notice = names[0]!!
        assertEquals("copyright (nameID 0)", "Copyright 2011 Google Inc. All Rights Reserved.", notice)
        assertTrue("CREDITS.md quotes the font's own copyright notice \"$notice\"", credits.contains("\"$notice\""))
        val listing = File(root, "store/listing.md").readText()
        assertFalse("listing.md no longer says the title is set in an installed font", listing.contains("Segoe"))
    }

    /**
     * The font's Windows-platform names (platform 3, encoding 1, UTF-16BE) by nameID, read straight
     * from the sfnt `name` table. Pure Kotlin, not AWT: a headless Linux runner without fontconfig
     * can't load a font through `java.awt.Font`.
     */
    private fun windowsNames(ttf: ByteArray): Map<Int, String> {
        val buf = ByteBuffer.wrap(ttf)
        val numTables = buf.getShort(4).toInt() and 0xFFFF
        val name = (0 until numTables).map { 12 + 16 * it }
            .firstOrNull { String(ttf, it, 4, Charsets.US_ASCII) == "name" }
            ?.let { buf.getInt(it + 8) } ?: error("no name table")
        val count = buf.getShort(name + 2).toInt() and 0xFFFF
        val strings = name + (buf.getShort(name + 4).toInt() and 0xFFFF)
        val names = mutableMapOf<Int, String>()
        for (i in 0 until count) {
            val r = name + 6 + 12 * i
            fun u16(at: Int) = buf.getShort(r + at).toInt() and 0xFFFF
            if (u16(0) == 3 && u16(2) == 1 && u16(4) == 0x409) {
                names[u16(6)] = String(ttf, strings + u16(10), u16(8), Charsets.UTF_16BE)
            }
        }
        return names
    }

    /**
     * The generator itself refuses to draw without that exact font: run it (the JDK's single-file
     * launcher, on this test's classpath, which holds the app and core classes it imports) on a
     * missing file and on a file that isn't the font, and it fails naming Roboto; on the committed
     * file its hash check passes. The check doesn't touch AWT, so it runs on a runner with no fonts.
     */
    @Test
    fun `the generator fails when Roboto Bold is missing instead of falling back`() {
        val log = File.createTempFile("store-graphics", ".log").apply { deleteOnExit() }
        fun run(font: File): Pair<Int, String> {
            val java = File(System.getProperty("java.home"), "bin/java").path
            val p = ProcessBuilder(java, "-Djava.awt.headless=true", "-cp", System.getProperty("java.class.path"),
                File(dir, "tools/StoreGraphics.java").path, "--check-font", font.path)
                .redirectErrorStream(true).redirectOutput(log).start()
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly()
                throw AssertionError("StoreGraphics timed out: ${log.readText()}")
            }
            return p.exitValue() to log.readText()
        }
        val (okCode, okOut) = run(robotoBold)
        assertEquals(okOut, 0, okCode)

        val (missingCode, missingOut) = run(File(fonts, "no-such-font.ttf"))
        assertTrue("a missing font fails the generator", missingCode != 0)
        assertTrue(missingOut, missingOut.contains("Roboto Bold not found"))

        val (wrongCode, wrongOut) = run(File(fonts, "LICENSE-Roboto.txt"))
        assertTrue("a file that isn't the pinned font fails the generator", wrongCode != 0)
        assertTrue(wrongOut, wrongOut.contains("is not Roboto Bold v2.138"))
    }
}
