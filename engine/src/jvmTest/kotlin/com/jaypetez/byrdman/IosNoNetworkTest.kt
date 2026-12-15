package com.jaypetez.byrdman

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import java.io.File
import kotlin.test.Test

/**
 * The iOS app sends nothing of ours off a child's device (#35, the privacy review): its Swift shell
 * (`iosApp/Byrdman`) and `:engine`'s iOS code (`src/iosMain`) use no network API, no device or
 * advertising identifier, no tracking or ad attribution, no account token with a purchase (StoreKit's
 * `appAccountToken`: the iOS form of #123), no loading from a URL, no web view, and no logging or
 * printing. StoreKit itself talks to Apple, which Apple discloses. Allowed, line by line: the one link
 * out (the privacy policy, past the grown-up check) and the frame-time readout that only Debug and CI
 * timing builds have (`TEST_HOOKS`), printed to the simulator's console for `frame-times.sh`.
 * Android's sources have `NoNetworkTest`; this is the same rule for the iOS ones.
 * It also keeps the privacy manifest true: no file's dates and no disk space are read.
 */
class IosNoNetworkTest {
    private val rules = listOf(
        "an account token with a purchase" to Regex("""appAccountToken"""),
        "a network API" to Regex("""\b(URLSession|CFStream|NSURLConnection|NSURLSession|NW[A-Z]\w*)\b|\bimport\s+Network\b|\bplatform\.Network\b"""),
        "loading from a URL" to Regex("""\bcontentsOf\s*:|ContentsOfURL\b"""),
        "a web view" to Regex("""\b(WKWebView|UIWebView|SFSafariViewController|ASWebAuthenticationSession|SafariServices|WebKit)\b"""),
        "a device or advertising identifier" to Regex("""\b(identifierForVendor|advertisingIdentifier|ASIdentifierManager|DeviceCheck|DCDevice)\b|UIDevice\.current\.name"""),
        "tracking or ad attribution" to Regex("""\b(ATTrackingManager|AppTrackingTransparency|SKAdNetwork|AdServices|AdAttributionKit)\b"""),
        // Any `.open(` but a file of ours: `IosFiles.shared.open(name:)` and `BackupExcludedFiles.open(`.
        "a link out" to Regex("""\bopenURL\b|(?<!Files)\.open\((?!\s*name\s*:)"""),
        "logging" to Regex("""\b(os_log|NSLog|OSLog|Logger\()"""),
        "printing" to Regex("""\b(print|println|debugPrint|dump)\("""),
        // Required-reason APIs that PrivacyInfo.xcprivacy says the app doesn't use (#110).
        "a file's dates or the disk's space" to Regex("""\b(attributesOf(Item|FileSystem)\w*|NSFile(Creation|Modification)Date|file(Creation|Modification)Date|(content)?[mM]odificationDate\w*|creationDate\w*|NSURL(Creation|ContentModification)DateKey|NSURLVolume\w*Capacity\w*|volume(Available|Total)Capacity\w*|NSFileSystem(Free)?Size|system(Free)?Size)\b|\b([fl]?stat|fstatat|f?statv?fs|f?getattrlist\w*)\("""),
    )

    /** A web address, looked for in string contents too (where one would be). */
    private val address = Regex("""https?://""")

    /**
     * The only allowed lines: the privacy policy, opened past the grown-up check ([GameHost.onLink]), and
     * the `TEST_HOOKS` frame-time readout (GameViewController.swift), which a shipped build doesn't have.
     */
    private val allowed = listOf(
        "host.onLink = { url -> NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(",
        "print(\"FRAMETIMES \" + json + \" status=\\\"\" + game.status() + \"\\\"\")",
    )

    /**
     * `rule: line` for each offending line of [text], with comments and string contents left out. An
     * allowed line is let off only for its allowed text: the rest of it is checked like any other line.
     */
    private fun offending(text: String): List<String> = text.lines().flatMap { full ->
        val trimmed = full.trimStart()
        if (trimmed.startsWith("*") || trimmed.startsWith("/*") || trimmed.startsWith("//")) return@flatMap emptyList()
        val raw = allowed.fold(full) { r, ok -> r.replace(ok, " ") }
        val line = raw.substringBefore("//").replace(Regex(""""(?:\\.|[^"\\])*""""), "\"\"")
        val hits = rules.filter { (_, r) -> r.containsMatchIn(line) }.map { (what, _) -> "$what: ${full.trim()}" }
        hits + listOfNotNull(if (address.containsMatchIn(raw)) "a web address: ${full.trim()}" else null)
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
        assertEquals("iOS code that could send or log something, or that the privacy manifest leaves out", emptyList<String>(), found)
    }

    @Test
    fun `the iOS host passes the iOS grown-up questions and shows the address when a link fails - issues 100 and 102`() {
        val game = File("src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosGame.kt").readText()
        assertTrue("IosGame passes ParentGate.IOS_QUESTIONS to HostSetup.create", "gateQuestions = ParentGate.IOS_QUESTIONS" in game)
        val onLink = game.lines().single { "host.onLink =" in it }
        assertTrue("a link that can't open shows the address: $onLink", "linkFailed()" in onLink)
        assertFalse("the link's result isn't thrown away: $onLink", "completionHandler = null" in onLink)
    }

    /** A simulator has Reduce Motion off and the default text size, so the app's own tests can't tell if this goes. */
    @Test
    fun `the iOS host passes the phone's accessibility settings at launch - issue 99`() {
        val game = File("src/iosMain/kotlin/com/jaypetez/byrdman/ios/IosGame.kt").readText()
        assertTrue("IosGame passes IosAccess.phone() to HostSetup.create", "phone = IosAccess.phone()," in game)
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
        assertEquals(1, offending("import Network").size)
        assertEquals(1, offending("let m = NWPathMonitor()").size)
        assertEquals(1, offending("let b = NWBrowser(for: d, using: .tcp)").size)
        assertEquals(1, offending("let d = try Data(contentsOf: url)").size)
        assertEquals(1, offending("val d = NSData.dataWithContentsOfURL(u)").size)
        assertEquals(1, offending("let w = WKWebView(frame: .zero)").size)
        assertEquals(1, offending("let s = SFSafariViewController(url: u)").size)
        assertEquals(1, offending("UIApplication.shared.open(link, options: [:])").size)
        assertEquals(1, offending("print(\"bought\")").size)
        assertEquals(1, offending("debugPrint(purchase)").size)
        assertEquals(1, offending("dump(transaction)").size)
        assertEquals(1, offending("val a = files.attributesOfItemAtPath(path, error = null)").size)
        assertEquals(1, offending("let d = try url.resourceValues(forKeys: [.contentModificationDateKey])").size)
        assertEquals(1, offending("val at = a?.get(NSFileModificationDate)").size)
        assertEquals(1, offending("let free = v.volumeAvailableCapacity").size)
        assertEquals(1, offending("stat(path, &info)").size)
        assertEquals("the folder's names", 0, offending("files.contentsOfDirectoryAtPath(dir, error = null)").size)
        assertEquals(0, offending("/// No appAccountToken is sent (#123).").size)
        assertEquals(0, offending("// URLSession is never used").size)
        val link = allowed[0] + "it, options = emptyMap<Any?, Any>()) { opened: Boolean -> if (!opened) host.menu.linkFailed() } } ?: host.menu.linkFailed() }"
        assertEquals(0, offending("        " + link).size)
        assertEquals("a second link out on the allowed line", 1, offending(link + "; UIApplication.shared.open(other)").size)
        assertEquals("printing on the allowed line", 1, offending(link + "; print(url)").size)
        assertEquals("an address on the allowed line", 1, offending(link + " // https://example.com").size)
        assertEquals(0, offending("            " + allowed[1]).size)
        assertEquals(1, offending("print(\"FRAMETIMES \" + other)").size)
        assertEquals("our own files", 0, offending("marks: IosFiles.shared.open(name: IosFiles.shared.STORE_PENDING))").size)
        assertEquals(0, offending("val unlock = BackupExcludedFiles.open(UNLOCK_FILE)").size)
        assertEquals("reading a file of ours", 0, offending("NSString.stringWithContentsOfFile(file, NSUTF8StringEncoding, null)").size)
        assertEquals(1, offending("println(\"bought\")").size)
    }
}
