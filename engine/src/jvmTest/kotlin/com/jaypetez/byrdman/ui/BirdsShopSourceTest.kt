package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** BirdsShopTest's check on Menu.kt's own source (a file read, so JVM only). */
class BirdsShopSourceTest {
    @Test
    fun `the birds page's and the upgrades' actions each keep their own KDoc, none stacked on another`() {
        val src = java.io.File("src/commonMain/kotlin/com/jaypetez/byrdman/ui/Menu.kt").readText().replace("\r\n", "\n")
        // A many-line KDoc's closing line straight above another KDoc: the first one documents nothing.
        assertFalse("a KDoc block straight after another (one of them documents nothing)", Regex("""\n\s*\*/\n\s*/\*\*""").containsMatchIn(src))
        fun docOf(decl: String): String {
            val at = src.indexOf(decl)
            assertTrue(decl, at > 0)
            val end = src.lastIndexOf("*/", at)
            assertTrue("$decl has its KDoc right above it", src.substring(end + 2, at).isBlank())
            return src.substring(src.lastIndexOf("/**", end), end)
        }
        assertTrue(docOf("fun upgradeAction(").contains("power-up [u]"))
        assertTrue(docOf("fun birdAction(").contains("birds page"))
    }
}
