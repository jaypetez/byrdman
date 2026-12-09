package com.jaypetez.byrdman.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The release build can't contain the fake store: its classes live only in `src/debug`, and no
 * code a release build compiles (`src/main`, `src/release`) names them or declares any store but
 * Google Play's. The `checkReleaseHasNoFakeStore` Gradle task checks the compiled release classes
 * too, before any release APK or bundle; the routing both products share is tested on its own
 * (StoreRouterTest).
 */
class ReleaseStoreTest {
    /** The app module's `src`, from wherever Gradle or an IDE runs the test. */
    private val src: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(File(it, "src"), File(it, "app/src"), File(it, "android-game/app/src")) }
        .firstOrNull { File(it, "main/kotlin").isDirectory && File(it, "release/kotlin").isDirectory }
        ?: error("app/src not found from ${System.getProperty("user.dir")}")

    private fun kotlin(set: String) = File(src, "$set/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** [text] without its comments (block, KDoc and line comments) or string literals' contents. */
    private fun code(text: String): String = text
        .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
        .replace(Regex("\"(?:\\\\.|[^\"\\\\])*\""), "\"\"")
        .replace(Regex("//[^\n]*"), " ")

    @Test
    fun `comments and strings don't count as code`() {
        assertFalse(code("/* FakeStore */ val x = 1 // FakeStore\nval y = \"FakeStore\"").contains("FakeStore"))
        assertTrue(code("val s = FakeStore(kv) // the fake").contains("FakeStore"))
    }

    @Test
    fun `the fake store and its debug rows exist only in the debug source set`() {
        val fakes = listOf("main", "release", "debug").associateWith { set -> kotlin(set).filter { it.name.contains("Fake") }.map { it.name } }
        assertEquals(listOf("FakeStore.kt", "FakeStoreRows.kt"), fakes.getValue("debug").sorted())
        assertEquals(emptyList<String>(), fakes.getValue("main"))
        assertEquals(emptyList<String>(), fakes.getValue("release"))
    }

    @Test
    fun `nothing a release build compiles names the fake`() {
        for (f in kotlin("main") + kotlin("release")) {
            assertFalse("${f.name} names the fake store", code(f.readText()).contains("FakeStore"))
        }
    }

    @Test
    fun `the only store class a release build compiles is Google Play's`() {
        // Every named class implementing Store, in main and release (the router's per-product
        // views are anonymous wrappers around the one real store).
        val declared = (kotlin("main") + kotlin("release")).flatMap { f -> storeClasses(code(f.readText())) }
        assertEquals(listOf("PlayStore"), declared)
    }

    @Test
    fun `the store-class finder reads constructors with lambdas and ignores Store listeners`() {
        val sample = """
            class A(private val f: () -> Int, val s: Store) : Store.Listener { }
            class B(val g: (Int) -> Unit = {}) : Base(1), Store { }
            class C : Store { }
        """
        assertEquals(listOf("B", "C"), storeClasses(sample))
    }

    /** The named classes in [code] whose supertypes include `Store` itself. */
    private fun storeClasses(code: String): List<String> = Regex("""\bclass\s+(\w+)""").findAll(code).mapNotNull { m ->
        var i = m.range.last + 1
        while (i < code.length && code[i].isWhitespace()) i++
        // Skip the primary constructor, parentheses balanced (lambda types have their own).
        if (i < code.length && code[i] == '(') {
            var depth = 0
            while (i < code.length) {
                if (code[i] == '(') depth++
                if (code[i] == ')' && --depth == 0) break
                i++
            }
            i++
        }
        val rest = code.substring(minOf(i, code.length)).trimStart()
        if (!rest.startsWith(":")) return@mapNotNull null
        val supers = rest.drop(1).substringBefore('{').split(',').map { it.trim().substringBefore('(').trim() }
        m.groupValues[1].takeIf { "Store" in supers }
    }.toList()
}
