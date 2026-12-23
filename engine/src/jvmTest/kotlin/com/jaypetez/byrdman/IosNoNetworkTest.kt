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
 *
 * Together these back the App Store's "Data Not Collected" answer (#38, #179): no iCloud (CloudKit or
 * the iCloud key-value store, the #39 path), no Game Center, no MetricKit reports, no notifications,
 * no App Store app-transaction ID, and outside the code no Swift package, no entitlement, no
 * permission prompt (a `*UsageDescription` key) and a privacy manifest that declares nothing collected.
 */
class IosNoNetworkTest {
    private val rules = listOf(
        // `AppTransaction` and its `appTransactionID` identify the buyer's account to the app (#179);
        // StoreKit's `Transaction` (a purchase of Full Flight) is allowed.
        "an account token with a purchase" to Regex("""appAccountToken|\b(AppTransaction|appTransactionID)\b"""),
        "iCloud" to Regex("""\b(CloudKit|NSUbiquitousKeyValueStore|CK[A-Z][a-z]\w*)\b|ubiquityIdentityToken|URLForUbiquityContainerIdentifier|url\(forUbiquityContainerIdentifier"""),
        "Game Center" to Regex("""\b(GameKit|GK[A-Z][a-z]\w*)\b"""),
        "MetricKit reports" to Regex("""\b(MetricKit|MX[A-Z][a-z]\w*)\b"""),
        "notifications" to Regex("""\b(UserNotifications|UN\w*Notification\w*)\b|registerForRemoteNotifications"""),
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

    /**
     * `project.yml` adds no Swift package or linked binary (an SDK that could collect: `packages:`,
     * `localPackages:`, `- package:`, `- framework:`, `- carthage:`), no entitlement (iCloud, Game Center,
     * push) and no Info.plist key of its own (`INFOPLIST_KEY_*` or an `info:` block could bring in a
     * `*UsageDescription` the committed Info.plist doesn't show).
     */
    private fun projectProblems(yml: String): List<String> = yml.lines()
        .map { it.substringBefore("#") }
        .filter { line -> projectRules.any { it.containsMatchIn(line) } }
        .map { it.trim() }

    private val projectRules = listOf(
        Regex("""^\s*(-\s*)?(packages?|localPackages|framework|carthage)\s*:"""),
        Regex("""(?i)entitlements"""),
        Regex("""UsageDescription|INFOPLIST_KEY_|^\s*info\s*:"""),
    )

    /** `Info.plist` asks for no permission: no camera, microphone, location, contacts, tracking... (`*UsageDescription`). */
    private fun infoPlistProblems(plist: String): List<String> =
        Regex("""<key>\s*(\w*UsageDescription\w*)\s*</key>""").findAll(noXmlComments(plist)).map { it.groupValues[1] }.toList()

    /** The privacy manifest says no tracking, no tracking domains and no data collected. */
    private fun manifestProblems(manifest: String): List<String> {
        val m = noXmlComments(manifest)
        val empty = """\s*(<array\s*/>|<array>\s*</array>)"""
        return listOfNotNull(
            if (Regex("""<key>NSPrivacyTracking</key>\s*<false\s*/>""").containsMatchIn(m)) null else "NSPrivacyTracking is not false",
            if (Regex("""<key>NSPrivacyTrackingDomains</key>$empty""").containsMatchIn(m)) null else "NSPrivacyTrackingDomains is not empty",
            if (Regex("""<key>NSPrivacyCollectedDataTypes</key>$empty""").containsMatchIn(m)) null else "NSPrivacyCollectedDataTypes is not empty",
        )
    }

    private fun noXmlComments(xml: String) = xml.replace(Regex("""<!--[\s\S]*?-->"""), "")

    @Test
    fun `the iOS project adds no package or entitlement, asks for no permission, and its privacy manifest collects nothing - issue 179`() {
        val yml = File("../iosApp/project.yml").readText()
        assertTrue("found project.yml", "INFOPLIST_FILE: Byrdman/Info.plist" in yml)
        assertEquals("Swift packages or entitlements in iosApp/project.yml", emptyList<String>(), projectProblems(yml))
        val plist = File("../iosApp/Byrdman/Info.plist").readText()
        assertTrue("found Info.plist", "CFBundleIdentifier" in plist)
        assertEquals("permission prompts in Info.plist", emptyList<String>(), infoPlistProblems(plist))
        val manifest = File("../iosApp/Byrdman/PrivacyInfo.xcprivacy").readText()
        assertTrue("found the privacy manifest", "NSPrivacyAccessedAPITypes" in manifest)
        assertEquals("the privacy manifest", emptyList<String>(), manifestProblems(manifest))
    }

    @Test
    fun `the project, Info-plist and manifest checks catch each kind of change`() {
        assertEquals(1, projectProblems("packages:\n  Firebase:\n    url: https://example.com/firebase").size)
        assertEquals(1, projectProblems("    dependencies:\n      - package: Firebase").size)
        assertEquals("the key and its file", 2, projectProblems("    entitlements:\n      path: Byrdman/Byrdman.entitlements").size)
        assertEquals(1, projectProblems("        CODE_SIGN_ENTITLEMENTS: Byrdman/Byrdman.entitlements").size)
        assertEquals("a comment", 0, projectProblems("# no packages: and no entitlements here").size)
        assertEquals(0, projectProblems("    dependencies:\n      - target: Byrdman").size)
        assertEquals(1, projectProblems("localPackages:\n  - ../Analytics").size)
        assertEquals(1, projectProblems("    dependencies:\n      - framework: Vendor/Analytics.xcframework").size)
        assertEquals(1, projectProblems("    dependencies:\n      - carthage: Analytics").size)
        assertEquals(1, projectProblems("        INFOPLIST_KEY_NSCameraUsageDescription: To take a picture").size)
        assertEquals(1, projectProblems("        INFOPLIST_KEY_UIStatusBarHidden: YES").size)
        assertEquals(1, projectProblems("    info:\n      path: Byrdman/Info.plist").size)
        assertEquals(1, projectProblems("          NSMicrophoneUsageDescription: To hear you").size)
        assertEquals("the build settings the project has", 0, projectProblems(
            "        FRAMEWORK_SEARCH_PATHS[sdk=iphoneos*]: \"x\"\n        INFOPLIST_FILE: Byrdman/Info.plist\n" +
                "        OTHER_LDFLAGS: [\"-framework\", \"ByrdmanEngine\", \"-lc++\"]",
        ).size)

        assertEquals(listOf("NSCameraUsageDescription"), infoPlistProblems("<key>NSCameraUsageDescription</key>\n<string>To take a picture</string>"))
        assertEquals(listOf("NSUserTrackingUsageDescription"), infoPlistProblems("\t<key>NSUserTrackingUsageDescription</key>"))
        assertEquals("a comment", 0, infoPlistProblems("<!-- <key>NSMicrophoneUsageDescription</key> -->").size)
        assertEquals(0, infoPlistProblems("<key>UIStatusBarHidden</key>\n<true/>").size)

        val clean = "<key>NSPrivacyTracking</key>\n\t<false/>\n\t<key>NSPrivacyTrackingDomains</key>\n\t<array/>\n" +
            "\t<key>NSPrivacyCollectedDataTypes</key>\n\t<array/>"
        assertEquals(emptyList<String>(), manifestProblems(clean))
        assertEquals(emptyList<String>(), manifestProblems(clean.replace("<array/>", "<array>\n\t</array>")))
        assertEquals(listOf("NSPrivacyTracking is not false"), manifestProblems(clean.replace("<false/>", "<true/>")))
        assertEquals(
            listOf("NSPrivacyTrackingDomains is not empty"),
            manifestProblems(clean.replaceFirst("<array/>", "<array>\n\t\t<string>example.com</string>\n\t</array>")),
        )
        val collected = "<array>\n\t\t<dict>\n\t\t\t<key>NSPrivacyCollectedDataType</key>\n" +
            "\t\t\t<string>NSPrivacyCollectedDataTypeGameplayContent</string>\n\t\t</dict>\n\t</array>"
        val i = clean.lastIndexOf("<array/>")
        assertEquals(listOf("NSPrivacyCollectedDataTypes is not empty"), manifestProblems(clean.substring(0, i) + collected))
        assertEquals("a key only in a comment", 3, manifestProblems("<!-- <key>NSPrivacyTracking</key><false/> -->").size)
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

    @Test
    fun `the check catches iCloud, Game Center, MetricKit, notifications and the app-transaction ID - issue 179`() {
        assertEquals(1, offending("let t = try await AppTransaction.shared").size)
        assertEquals(1, offending("let id = app.appTransactionID").size)
        assertEquals(1, offending("import CloudKit").size)
        assertEquals(1, offending("val db = platform.CloudKit.CKContainer.defaultContainer()").size)
        assertEquals(1, offending("let c = CKContainer.default()").size)
        assertEquals(1, offending("NSUbiquitousKeyValueStore.default.set(best, forKey: \"best\")").size)
        assertEquals(1, offending("let token = FileManager.default.ubiquityIdentityToken").size)
        assertEquals(1, offending("let box = FileManager.default.url(forUbiquityContainerIdentifier: nil)").size)
        assertEquals(1, offending("val box = NSFileManager.defaultManager.URLForUbiquityContainerIdentifier(null)").size)
        assertEquals(1, offending("import GameKit").size)
        assertEquals(1, offending("GKLocalPlayer.local.authenticateHandler = { vc, error in }").size)
        assertEquals(1, offending("GKLeaderboard.submitScore(s, context: 0, player: p, leaderboardIDs: ids) { _ in }").size)
        assertEquals(1, offending("import MetricKit").size)
        assertEquals(1, offending("MXMetricManager.shared.add(self)").size)
        assertEquals(1, offending("import UserNotifications").size)
        assertEquals(1, offending("UNUserNotificationCenter.current().requestAuthorization(options: [.alert]) { _, _ in }").size)
        assertEquals(1, offending("UIApplication.shared.registerForRemoteNotifications()").size)
        // StoreKit's own purchases, and our own names, are not these.
        assertEquals(0, offending("for await result in StoreKit.Transaction.updates {").size)
        assertEquals(0, offending("@MainActor func storePurchases(from result: VerificationResult<StoreKit.Transaction>) async -> [StorePurchase] {").size)
        assertEquals(0, offending("if let latest = await StoreKit.Transaction.latest(for: id), case .verified(let t) = latest {").size)
        assertEquals(0, offending("let id = t.originalID").size)
        assertEquals(0, offending("val unlock = BackupExcludedFiles.open(UNLOCK_FILE)").size)
        assertEquals(0, offending("val CKSUM = 1").size)
    }
}
