package com.jaypetez.byrdman

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The manifest and resources Launch 06 relies on: the game category that keeps tablets in landscape
 * (#136) and the adaptive launcher icon with its themed layer (#166). The release build's merged
 * manifest is checked for the category too (`checkReleasePermissions`).
 */
class PlatformResourcesTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val res = File("src/main/res")

    private fun xml(f: File) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(f)

    private fun application() = xml(File("src/main/AndroidManifest.xml")).getElementsByTagName("application").item(0) as org.w3c.dom.Element

    @Test
    fun `the app says it is a game, so Android 16 tablets keep it landscape - 136`() {
        assertEquals("game", application().getAttributeNS(android, "appCategory"))
        val activity = xml(File("src/main/AndroidManifest.xml")).getElementsByTagName("activity").item(0) as org.w3c.dom.Element
        assertEquals("sensorLandscape", activity.getAttributeNS(android, "screenOrientation"))
    }

    @Test
    fun `no settings change restarts the game and drops the run - Bold text among them - 161`() {
        val activity = xml(File("src/main/AndroidManifest.xml")).getElementsByTagName("activity").item(0) as org.w3c.dom.Element
        val handled = activity.getAttributeNS(android, "configChanges").split('|').toSet()
        for (c in listOf(
            "orientation", "screenSize", "smallestScreenSize", "screenLayout", "density", "uiMode", "keyboard",
            "keyboardHidden", "navigation", "fontScale", "locale", "layoutDirection",
            "fontWeightAdjustment", "touchscreen", "colorMode", "grammaticalGender",
        )) {
            assertTrue("configChanges handles $c: $handled", c in handled)
        }
    }

    @Test
    fun `the launcher icon is adaptive, round too, with a monochrome layer - 166`() {
        val app = application()
        assertEquals("@mipmap/ic_launcher", app.getAttributeNS(android, "icon"))
        assertEquals("@mipmap/ic_launcher_round", app.getAttributeNS(android, "roundIcon"))
        for (name in listOf("ic_launcher", "ic_launcher_round")) {
            val f = File(res, "mipmap-anydpi-v26/$name.xml")
            assertTrue("$f exists", f.isFile)
            val icon = xml(f).documentElement
            assertEquals("adaptive-icon", icon.tagName)
            for (layer in listOf("background", "foreground", "monochrome")) {
                val e = icon.getElementsByTagName(layer).item(0) as org.w3c.dom.Element?
                assertTrue("$name has a $layer layer", e != null)
                val ref = e!!.getAttributeNS(android, "drawable")
                if (ref.startsWith("@drawable/")) assertTrue("$ref exists", File(res, "drawable/${ref.removePrefix("@drawable/")}.xml").isFile)
            }
        }
        // The foreground and the monochrome layer are full 108 dp adaptive layers.
        for (layer in listOf("ic_launcher_foreground", "ic_launcher_monochrome")) {
            val v = xml(File(res, "drawable/$layer.xml")).documentElement
            assertEquals("$layer width", "108dp", v.getAttributeNS(android, "width"))
            assertEquals("$layer height", "108dp", v.getAttributeNS(android, "height"))
        }
    }

    @Test
    fun `the splash is the game's sky blue on Android 12 and later - 166`() {
        val theme = File(res, "values-v31/themes.xml").readText()
        assertTrue(theme.contains("android:windowSplashScreenBackground\">@color/byrdman_sky"))
        assertEquals("@style/Theme.Byrdman", application().getAttributeNS(android, "theme"))
    }
}
