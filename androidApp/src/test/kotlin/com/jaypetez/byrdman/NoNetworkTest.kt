package com.jaypetez.byrdman

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Issue #266: our own code never uses the network or reads a device identifier. The Data safety
 * answer (research/DATA-SAFETY.md) says only the Play Billing Library's diagnostics are collected,
 * and the Families policy forbids sending a child's device identifiers. The release permission
 * check (`checkReleasePermissions`) can't see this: billing needs INTERNET, so a new
 * `HttpURLConnection` or `Settings.Secure.ANDROID_ID` in our sources would still pass it.
 *
 * This scans every Kotlin and Java source that ships (`androidApp/src/main`, `androidApp/src/release`,
 * `core/src/commonMain` and `jvmMain`, and `:engine`'s the same) for network, identifier, reflection and link-out APIs, and the shipped
 * resources and build scripts for web addresses. Comments are skipped, so a line explaining why we
 * don't use one is fine. Each allowed use is one pattern on one line of one file ([allowed]): the
 * privacy policy's address and its gated browser opener ([com.jaypetez.byrdman.ui.PrivacyLink],
 * pinned by LicencesTest), and the animator scale read for Remove animations. Any new network use
 * is a review trigger (`/kids-compliance`), never a quiet addition to [allowed].
 */
class NoNetworkTest {
    private class Rule(pattern: String, val what: String) {
        val regex = Regex(pattern)
    }

    /** The forbidden patterns, each with what it is. Matched against code, comments removed. */
    private val forbidden = listOf(
        Rule("java\\.net\\.", "java.net (URL, sockets, HTTP)"),
        Rule("javax\\.net\\.", "javax.net (TLS sockets)"),
        Rule("URLConnection", "an HTTP connection"),
        Rule("\\bSocket\\b|DatagramSocket|ServerSocket", "a socket"),
        Rule("(?i)okhttp", "OkHttp"),
        Rule("(?i)retrofit", "Retrofit"),
        Rule("io\\.ktor", "Ktor"),
        Rule("com\\.android\\.volley", "Volley"),
        Rule("android\\.net\\.http|HttpEngine|UrlRequest|org\\.chromium\\.net|DownloadManager|org\\.apache\\.http|AndroidHttpClient", HTTP_STACK),
        // Already on the classpath (Play Billing's uploader): needs no new SDK or permission.
        Rule("com\\.google\\.android\\.datatransport|TransportRuntime|CCTDestination", TRANSPORT),
        Rule("\\bWebView\\b", "a WebView"),
        Rule("Settings\\.Secure", "Settings.Secure (ANDROID_ID)"),
        // DEVICE_NAME is often a child's name.
        Rule("Settings\\.(Global|System)", SETTINGS),
        Rule("ANDROID_ID", "the Android ID"),
        Rule("AdvertisingIdClient|advertisingId|AdvertisingId", "the advertising ID"),
        Rule("getSerial\\b|Build\\.SERIAL", "the device serial"),
        Rule("TelephonyManager|getImei|getDeviceId|getSubscriberId|getLine1Number", "phone identifiers"),
        Rule("WifiManager|getMacAddress|BluetoothAdapter", "network hardware identifiers"),
        Rule("MediaDrm", MEDIA_DRM),
        // A per-install ID needs no permission (the #123 class).
        Rule("randomUUID", UUID),
        Rule("AccountManager", "the phone's accounts"),
        Rule("setObfuscated(Account|Profile)Id", "an account ID sent to Play"),
        Rule("(?i)firebase|(?i)crashlytics", "Firebase or Crashlytics"),
        Rule("(?i)analytics", "analytics"),
        Rule("Class\\.forName|loadClass", REFLECTION),
        // A "Share" or "Rate us" button, or anything else that sends the player out of the app.
        Rule("ACTION_VIEW|ACTION_SEND|ACTION_SENDTO|mailto:|market:|PendingIntent|sendBroadcast|startActivityForResult|registerForActivityResult", LINK_OUT),
        Rule("https?://", WEB),
    )

    /** One allowed match: the file (relative to the repo root), the one rule it excuses, and a part of the line. */
    private data class Allowed(val path: String, val what: String, val part: String)

    private val allowed = listOf(
        // The privacy policy's address, opened in the browser after the grown-up check.
        Allowed("engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/PrivacyLink.kt", WEB, "const val URL = \"https://"),
        // "NO BROWSER. VISIT <the address without https://>": shown, not opened.
        Allowed("engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/Menu.kt", WEB, "PrivacyLink.URL.removePrefix(\"https://\")"),
        // The gated opener for that address (LicencesTest pins it: one ACTION_VIEW, BROWSABLE only).
        Allowed("androidApp/src/main/kotlin/com/jaypetez/byrdman/MainActivity.kt", LINK_OUT, "Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))"),
        // Remove animations (#208): reads the animator scale, never sends it.
        Allowed("androidApp/src/main/kotlin/com/jaypetez/byrdman/MainActivity.kt", SETTINGS, "Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE"),
    )

    /** The repo root: Gradle runs the app's unit tests from androidApp/. */
    private fun moduleRoot(): File =
        listOf(File(".."), File(".")).map { it.absoluteFile.normalize() }
            .first { File(it, "androidApp/src/main").isDirectory && File(it, "core/src/commonMain").isDirectory }

    /**
     * Every source file that ships: app main and release, and core's and engine's commonMain and jvmMain. A root that is missing or
     * holds no sources fails, so a renamed source set can't drop out of the scan unnoticed.
     */
    internal fun sources(root: File): List<File> =
        SOURCE_ROOTS.flatMap { path ->
            val dir = File(root, path)
            val found = if (dir.isDirectory) dir.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.toList() else emptyList()
            if (found.isEmpty()) throw AssertionError("$path is missing or has no Kotlin or Java sources: the no-network scan would skip it")
            found
        }

    /** The shipped resources and the build scripts: where a web address could hide outside code. */
    private fun nonCodeFiles(root: File): List<File> =
        listOf("androidApp/src/main/res", "androidApp/src/release/res").map { File(root, it) }.filter { it.isDirectory }
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "xml" }.toList() } +
            listOf("androidApp/src/main/AndroidManifest.xml", "androidApp/build.gradle.kts", "core/build.gradle.kts", "engine/build.gradle.kts", "build.gradle.kts", "settings.gradle.kts")
                .map { File(root, it) }.filter { it.isFile }

    /** [text] with its comments blanked out (line and block comments, not inside strings). */
    internal fun code(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        var inString = false
        // Open `${...}` templates, innermost last: each one's count of unclosed braces inside it.
        val templates = ArrayDeque<Int>()
        while (i < text.length) {
            val c = text[i]
            val next = if (i + 1 < text.length) text[i + 1] else ' '
            when {
                !inString && text.startsWith("\"\"\"", i) -> {
                    // A raw string: copied as it is, up to its closing quotes. The closing run can be
                    // longer than three (`"""a""""` ends in a quote), so it takes the whole run.
                    var end = text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 3 }
                    while (end < text.length && text[end] == '"') end++
                    out.append(text, i, end)
                    i = end
                    continue
                }
                !inString && c == '\'' -> {
                    // A char literal ('"', '/', '\''): copied as it is.
                    val end = if (next == '\\') text.indexOf('\'', i + 3) else text.indexOf('\'', i + 2)
                    val stop = if (end < 0 || end - i > 8) i + 1 else end + 1
                    out.append(text, i, stop)
                    i = stop
                    continue
                }
                inString -> {
                    out.append(c)
                    if (c == '\\' && i + 1 < text.length) {
                        out.append(next)
                        i++
                    } else if (c == '$' && next == '{') {
                        // A template: code again (it may hold strings of its own) up to its closing brace.
                        out.append(next)
                        i++
                        templates.addLast(0)
                        inString = false
                    } else if (c == '"') inString = false
                }
                c == '{' && templates.isNotEmpty() -> {
                    templates.addLast(templates.removeLast() + 1)
                    out.append(c)
                }
                c == '}' && templates.isNotEmpty() -> {
                    val depth = templates.removeLast()
                    if (depth == 0) inString = true else templates.addLast(depth - 1)
                    out.append(c)
                }
                c == '"' -> {
                    inString = true
                    out.append(c)
                }
                c == '/' && next == '/' -> {
                    while (i < text.length && text[i] != '\n') i++
                    continue
                }
                c == '/' && next == '*' -> {
                    val end = text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
                    // Keep the line breaks, so line numbers still match.
                    for (k in i until end) if (text[k] == '\n') out.append('\n')
                    i = end
                    continue
                }
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private fun File.under(root: File): String = relativeTo(root).invariantSeparatorsPath

    /** Every forbidden use in [files] (under [root]) that isn't [allowed], as "path:line: what: the line". */
    internal fun findings(files: List<File>, root: File): List<String> {
        val out = ArrayList<String>()
        for (f in files) {
            val path = f.under(root)
            code(f.readText()).lines().forEachIndexed { n, line ->
                for (rule in forbidden) {
                    if (!rule.regex.containsMatchIn(line)) continue
                    if (allowed.any { it.path == path && it.what == rule.what && it.part in line }) continue
                    out += "$path:${n + 1}: ${rule.what}: ${line.trim()}"
                }
            }
        }
        return out
    }

    /** Every web address in [files] (resources, manifest, build scripts) but the XML namespaces, as "path:line: address". */
    internal fun webAddresses(files: List<File>, root: File): List<String> =
        files.flatMap { f ->
            f.readLines().flatMapIndexed { n, line ->
                ADDRESS.findAll(line).map { it.value }.filterNot { it.substringAfter("://").startsWith("schemas.android.com/") }
                    .map { "${f.under(root)}:${n + 1}: $it" }.toList()
            }
        }

    @Test
    fun `our own code uses no network or identifier API`() {
        val root = moduleRoot()
        val files = sources(root)
        assertTrue("sources found (${files.size})", files.size > 50)
        val found = findings(files, root)
        assertTrue("network or identifier use in our code (issue #266; a review trigger, see /kids-compliance):\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun `no web address in the shipped resources or the build scripts`() {
        val root = moduleRoot()
        val files = nonCodeFiles(root)
        assertTrue("resources and build scripts found (${files.size})", files.size > 5 && files.any { it.name == "build.gradle.kts" })
        val found = webAddresses(files, root)
        assertTrue("web address outside code (issue #266; a review trigger, see /kids-compliance):\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun `the scan covers every module`() {
        val settings = code(File(moduleRoot(), "settings.gradle.kts").readText())
        val modules = Regex("include\\(([^)]*)\\)").findAll(settings)
            .flatMap { Regex("\"([^\"]+)\"").findAll(it.groupValues[1]).map { m -> m.groupValues[1] } }.toSet()
        assertEquals("a new module must be added to SOURCE_ROOTS (and this set)", setOf(":core", ":engine", ":androidApp"), modules)
    }

    @Test
    fun `a missing or empty source root fails the scan`() {
        val dir = java.nio.file.Files.createTempDirectory("no-network-roots").toFile()
        try {
            for (path in SOURCE_ROOTS) File(dir, "$path/kotlin/A.kt").apply { parentFile.mkdirs() }.writeText("package a\n")
            assertEquals(SOURCE_ROOTS.size, sources(dir).size)
            File(dir, "androidApp/src/release").deleteRecursively()
            val error = runCatching { sources(dir) }.exceptionOrNull()
            if (error == null) fail("androidApp/src/release is gone, but the scan passed without it")
            assertTrue(error.toString(), error is AssertionError && "androidApp/src/release is missing" in error.message.orEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `the allowlist is used, so it can't go stale`() {
        val root = moduleRoot()
        for (a in allowed) {
            val f = File(root, a.path)
            assertTrue("${a.path} is scanned", f in sources(root))
            val rule = forbidden.single { it.what == a.what }
            val lines = code(f.readText()).lines().filter { a.part in it }
            assertTrue("${a.path} still has the allowed line \"${a.part}\"", lines.isNotEmpty())
            assertTrue("${a.path}: the allowed line still needs its excuse (${a.what})", lines.all { rule.regex.containsMatchIn(it) })
        }
    }

    @Test
    fun `it catches a planted use, and ignores one in a comment`() {
        val dir = java.nio.file.Files.createTempDirectory("no-network").toFile()
        try {
            val planted = File(dir, "Planted.kt").apply {
                writeText(
                    listOf(
                        "package x", // 1
                        "// We never call java.net.URL or read ANDROID_ID: this comment is fine.", // 2
                        "/* Nor Settings.Secure in a block comment. */", // 3
                        "val s = \"no // comment here\"", // 4
                        "val q = '\"' // a quote character, then java.net in a comment: fine", // 5
                        "fun leak() = java.net.URL(\"https://x\").openConnection()", // 6
                        "fun id(c: android.content.Context) = android.provider.Settings.Secure.getString(c.contentResolver, \"android_id\")", // 7
                        "fun visit(u: String) = \"VISIT \${u.removePrefix(\"https://\")}\" + java.net.InetAddress.getLocalHost()", // 8
                        // A raw string whose closing run is four quotes: the address after it is code, not a comment.
                        "val raw = \"\"\"a\"\"\"\" + \"https://z\"", // 9
                        "val t = com.google.android.datatransport.runtime.TransportRuntime.getInstance()", // 10
                        "val u = java.util.UUID.randomUUID()", // 11
                        "val d = android.media.MediaDrm(java.util.UUID(0, 0))", // 12
                        "fun name(c: android.content.Context) = android.provider.Settings.Global.getString(c.contentResolver, \"device_name\")", // 13
                        "val h = android.net.http.HttpEngine.Builder(ctx)", // 14
                        "val k = Class.forName(\"x.Y\")", // 15
                        "val v = android.content.Intent(android.content.Intent.ACTION_SEND)", // 16
                        "val m = \"mailto:grown-up@example.org\"", // 17
                        "// java.util.UUID.randomUUID(), Class.forName and PendingIntent in a comment: fine", // 18
                    ).joinToString("\n"),
                )
            }
            // The allowlist is keyed by path and rule: the same line elsewhere, or another rule on the allowed line, is caught.
            val privacy = File(dir, "engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/PrivacyLink.kt").apply { parentFile.mkdirs() }
            privacy.writeText("const val URL = \"https://a\"; val j = java.net.URL(URL)\n")
            val copy = File(dir, "other/PrivacyLink.kt").apply { parentFile.mkdirs() }
            copy.writeText("const val URL = \"https://b\"\n")

            val found = findings(listOf(planted), dir)
            val lines = found.map { it.substringAfter("Planted.kt:").substringBefore(':').toInt() }.toSet()
            assertEquals("each planted use, by line: $found", (6..17).toSet(), lines)
            for ((line, what) in listOf(9 to WEB, 10 to TRANSPORT, 11 to UUID, 12 to MEDIA_DRM, 13 to SETTINGS, 14 to HTTP_STACK, 15 to REFLECTION, 16 to LINK_OUT, 17 to LINK_OUT)) {
                assertTrue("line $line: $what in $found", found.any { it.startsWith("Planted.kt:$line: $what:") })
            }
            assertTrue(found.toString(), found.any { "java.net" in it } && found.any { "Settings.Secure" in it })

            val keyed = findings(listOf(privacy, copy), dir)
            assertEquals(
                "java.net on the allowed line, and the address in a PrivacyLink.kt elsewhere: $keyed",
                listOf("engine/src/commonMain/kotlin/com/jaypetez/byrdman/ui/PrivacyLink.kt:1: java.net (URL, sockets, HTTP)", "other/PrivacyLink.kt:1: $WEB"),
                keyed.map { it.substringBeforeLast(": const") },
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `it catches a planted address in a resource or build script, not the XML namespace`() {
        val dir = java.nio.file.Files.createTempDirectory("no-network-res").toFile()
        try {
            val strings = File(dir, "androidApp/src/main/res/values/strings.xml").apply { parentFile.mkdirs() }
            strings.writeText(
                "<resources xmlns:android=\"http://schemas.android.com/apk/res/android\">\n" +
                    "    <string name=\"rate\">https://play.example/rate</string>\n</resources>\n",
            )
            val script = File(dir, "androidApp/build.gradle.kts").apply { parentFile.mkdirs() }
            script.writeText("android {\n    buildConfigField(\"String\", \"API\", \"\\\"http://api.example\\\"\")\n}\n")
            val found = webAddresses(nonCodeFiles(dir), dir)
            assertEquals(
                listOf("androidApp/src/main/res/values/strings.xml:2: https://play.example/rate", "androidApp/build.gradle.kts:2: http://api.example"),
                found,
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        val SOURCE_ROOTS = listOf("androidApp/src/main", "androidApp/src/release", "core/src/commonMain", "core/src/jvmMain", "engine/src/commonMain", "engine/src/jvmMain")
        val ADDRESS = Regex("https?://[^\\s\"'<>\\\\]*")
        const val WEB = "a web address"
        const val LINK_OUT = "a link-out or off-app send (intent, share, mail, store)"
        const val SETTINGS = "Settings.Global or Settings.System (DEVICE_NAME)"
        const val TRANSPORT = "Google's data transport (Play's uploader)"
        const val UUID = "a generated ID (UUID.randomUUID)"
        const val MEDIA_DRM = "the DRM device ID (MediaDrm)"
        const val HTTP_STACK = "an HTTP stack (HttpEngine, Cronet, DownloadManager, Apache)"
        const val REFLECTION = "reflection (Class.forName, loadClass)"
    }
}
