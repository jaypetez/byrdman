package com.jaypetez.byrdman.billing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

/** The local purchase-signature check, with a key pair made here standing in for Play's. */
class PurchaseSignatureTest {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val publicKey = Base64.getEncoder().encodeToString(pair.public.encoded)
    private val json = """{"productId":"full_flight","purchaseState":0,"purchaseToken":"abc"}"""

    private fun sign(data: String): String = Base64.getEncoder().encodeToString(
        Signature.getInstance("SHA1withRSA").apply { initSign(pair.private); update(data.toByteArray()) }.sign(),
    )

    @Test
    fun `a purchase signed with the licence key passes, a forged or edited one doesn't`() {
        assertTrue(PurchaseSignature.verify(publicKey, json, sign(json)))
        assertFalse("edited after signing", PurchaseSignature.verify(publicKey, json.replace("abc", "xyz"), sign(json)))
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val forged = Base64.getEncoder().encodeToString(
            Signature.getInstance("SHA1withRSA").apply { initSign(other.private); update(json.toByteArray()) }.sign(),
        )
        assertFalse("signed by someone else", PurchaseSignature.verify(publicKey, json, forged))
        assertFalse("no signature", PurchaseSignature.verify(publicKey, json, ""))
        assertFalse("garbage key", PurchaseSignature.verify("not a key", json, sign(json)))
    }

    @Test
    fun `no key configured turns the check off`() {
        assertFalse(PurchaseSignature.enabled(""))
        assertTrue(PurchaseSignature.enabled(publicKey))
    }
}
