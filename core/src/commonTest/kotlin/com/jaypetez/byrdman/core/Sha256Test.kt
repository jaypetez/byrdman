package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** The common [Sha256] the golden-hash tests use, against the FIPS 180-4 test vectors. */
class Sha256Test {
    private fun hex(text: String) = Sha256().apply { update(text) }.hex(32)

    @Test
    fun `it gives the standard digests`() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", hex(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hex("abc"))
        assertEquals("248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1", hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"))
        assertEquals("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0", hex("a".repeat(1_000_000)))
        val split = Sha256().apply { update("ab"); update(""); update("c") }.hex(32)
        assertEquals(hex("abc"), split)
    }
}
