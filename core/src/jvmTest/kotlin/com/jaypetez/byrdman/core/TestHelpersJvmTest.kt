package com.jaypetez.byrdman.core

import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The common test helpers against the JVM classes they replace (#28). */
class TestHelpersJvmTest {
    @Test
    fun `Sha256 matches MessageDigest`() {
        val r = java.util.Random(5)
        repeat(300) {
            val bytes = ByteArray(r.nextInt(300)).also(r::nextBytes)
            val md = MessageDigest.getInstance("SHA-256").digest(bytes)
            assertEquals(md.toList(), Sha256().apply { update(bytes) }.digest().toList())
        }
    }

    @Test
    fun `JavaRandom matches java util Random`() {
        for (seed in listOf(0L, 39L, -7L, Long.MAX_VALUE)) {
            val a = java.util.Random(seed)
            val b = JavaRandom(seed)
            repeat(10_000) { i -> val bound = 1 + (i % 97) * (if (i % 5 == 0) 1 shl 20 else 1); assertEquals(a.nextInt(bound), b.nextInt(bound)) }
        }
    }
}
