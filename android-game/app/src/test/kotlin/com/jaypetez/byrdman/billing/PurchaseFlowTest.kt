package com.jaypetez.byrdman.billing

import com.android.billingclient.api.BillingFlowParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Issue #123: a purchase sends Play the product and nothing about the player. No obfuscated
 * account id or profile id goes with it: either would be a persistent identifier sent off a
 * child's device with every purchase.
 */
class PurchaseFlowTest {
    /** The String fields a [BillingFlowParams.Builder] holds (the account id and profile id), by value. */
    private fun strings(b: BillingFlowParams.Builder): List<String?> =
        BillingFlowParams.Builder::class.java.declaredFields
            .filter { it.type == String::class.java }
            .map { it.isAccessible = true; it.get(b) as String? }

    @Test
    fun `the purchase flow's builder carries no account or profile id`() {
        val b = PlayStore.purchaseFlow(BillingFlowParams.newBuilder(), emptyList())
        assertEquals("every id field is unset", listOf<String?>(), strings(b).filterNotNull())
    }

    @Test
    fun `the id check would see an account or a profile id`() {
        // Without this, a Play Billing update that stored the ids elsewhere would pass the test above.
        assertTrue(strings(BillingFlowParams.newBuilder()).isNotEmpty())
        assertTrue("x" in strings(BillingFlowParams.newBuilder().setObfuscatedAccountId("x")))
        assertTrue("y" in strings(BillingFlowParams.newBuilder().setObfuscatedProfileId("y")))
    }

    /** The app module's `src`, from wherever Gradle or an IDE runs the test. */
    private val src: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .flatMap { sequenceOf(File(it, "src"), File(it, "app/src"), File(it, "android-game/app/src")) }
        .firstOrNull { File(it, "main/kotlin").isDirectory && File(it, "release/kotlin").isDirectory }
        ?: error("app/src not found from ${System.getProperty("user.dir")}")

    @Test
    fun `no code a release build compiles sets an obfuscated id, and purchases go through purchaseFlow`() {
        val files = listOf("main", "release").flatMap { set ->
            File(src, "$set/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }
        assertTrue(files.any { it.name == "PlayStore.kt" })
        for (f in files) {
            // Comments stripped: the KDoc may name the calls it rules out.
            val code = f.readText()
                .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
                .replace(Regex("//[^\n]*"), " ")
            assertFalse("${f.name} sets an obfuscated id", Regex("""setObfuscated(Account|Profile)Id""").containsMatchIn(code))
            if (f.name == "PlayStore.kt") {
                assertEquals("one purchase sheet, built by purchaseFlow", 1, Regex("""BillingFlowParams\.newBuilder\(\)""").findAll(code).count())
                assertTrue(code.contains("purchaseFlow(BillingFlowParams.newBuilder()"))
            }
        }
    }
}
