package com.jaypetez.byrdman

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import java.io.File
import kotlin.test.Test

/**
 * The iOS app sends nothing of ours off a child's device (#35, the privacy review): its Swift shell
 * (`iosApp/Byrdman`) and `:engine`'s iOS code (`src/iosMain`) use no network API, no device or
 * advertising identifier, no tracking or ad attribution, no account token with a purchase (StoreKit's
 * `appAccountToken`: the iOS form of #123) and no logging. StoreKit itself talks to Apple, which Apple
 * discloses. The one link out, the privacy policy past the grown-up check, is the allowed `openURL`.
 * Android's sources have `NoNetworkTest`; this is the same rule for the iOS ones.
 */
class IosNoNetworkTest {
    private val rules = listOf(
        "an account token with a purchase" to Regex("""appAccountToken"""),
        "a network API" to Regex("""\b(URLSession|NWConnection|NWPathMonitor|CFStream|NSURLConnection|NSURLSession)\b"""),
        "a device or advertising identifier" to Regex("""\b(identifierForVendor|advertisingIdentifier|ASIdentifierManager|DeviceCheck|DCDevice)\b|UIDevice\.current\.name"""),
        "tracking or ad attribution" to Regex("""\b(ATTrackingManager|AppTrackingTransparency|SKAdNetwork|AdServices|AdAttributionKit)\b"""),
        "a link out" to Regex("""\bopenURL\b|\.open\(\s*url"""),
        "logging" to Regex("""\b(os_log|NSLog|OSLog|Logger\()"""),
    )

    /** A web address, looked for in string contents too (where one would be). */
    private val address = Regex("""https?://""")

    /** The only allowed use: the privacy policy, opened past the grown-up check ([GameHost.onLink]). */
    private val allowed = listOf("host.onLink = { url -> NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(")

    /** `rule: line` for each offending line of [text], with comments and string contents left out. */
    private fun offending(text: String): List<String> = text.lines().flatMap { raw ->
        val trimmed = raw.trimStart()
        if (trimmed.startsWith("*") || trimmed.startsWith("/*") || trimmed.startsWith("//")) return@flatMap emptyList()
        if (allowed.any { it in raw }) return@flatMap emptyList()
        val line = raw.substringBefore("//").replace(Regex(""""(?:\\.|[^"\\])*""""), "\"\"")
        val hits = rules.filter { (_, r) -> r.containsMatchIn(line) }.map { (what, _) -> "$what: ${raw.trim()}" }
        hits + listOfNotNull(if (address.containsMatchIn(raw)) "a web address: ${raw.trim()}" else null)
    }

    private fun sources(): List<File> {
        val swift = File("../iosApp/Byrdman").walkTopDown().filter { it.isFile && it.extension == "swift" }.toList()
        val kotlin = File("src/iosMain/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("found the iOS app's Swift sources", swift.any { it.name == "StoreKitStore.swift" })
        assertTrue("found engine's iOS sources", kotlin.any { it.name == "IosGame.kt" })
        return swift + kotlin
    }

    @Test
    fun `the iOS sources send nothing of ours and log nothing`() {
        val found = sources().flatMap { f -> offending(f.readText()).map { "${f.name}: $it" } }
        assertEquals("iOS code that could send or log something", emptyList<String>(), found)
    }

    @Test
    fun `the check catches each kind of use but not a comment or the privacy link`() {
        assertEquals(1, offending("let r = try await product.purchase(options: [.appAccountToken(UUID())])").size)
        assertEquals(1, offending("let t = URLSession.shared.dataTask(with: u)").size)
        assertEquals(1, offending("let id = UIDevice.current.identifierForVendor").size)
        assertEquals(1, offending("ATTrackingManager.requestTrackingAuthorization { _ in }").size)
        assertEquals(1, offending("UIApplication.shared.open(url)").size)
        assertEquals(1, offending("NSLog(\"bought\")").size)
        assertEquals(1, offending("let u = URL(string: \"https://example.com\")").size)
        assertEquals(0, offending("/// No appAccountToken is sent (#123).").size)
        assertEquals(0, offending("// URLSession is never used").size)
        assertEquals(0, offending("        " + allowed[0] + "it, options = emptyMap<Any?, Any>(), completionHandler = null) } }").size)
    }
}
