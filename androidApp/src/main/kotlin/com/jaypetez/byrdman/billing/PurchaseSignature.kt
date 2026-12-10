package com.jaypetez.byrdman.billing

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Checks a purchase's signature on the phone, against the app's Google Play licence key
 * (Play Console > Monetization setup; supplied to the build as `BYRDMAN_PLAY_LICENSE_KEY`).
 *
 * This only raises the bar: a client-side check can be patched out of a modified APK. For a
 * one-time $4.99 unlock with no server that risk is accepted (see PUBLISHING.md).
 */
object PurchaseSignature {
    /** No key configured: purchases are taken as Play reports them (the caller logs it). */
    fun enabled(base64Key: String) = base64Key.isNotBlank()

    /** [signedData] (the purchase's original JSON) was signed by Play with [base64Key]'s private key. */
    fun verify(base64Key: String, signedData: String, signature: String): Boolean {
        if (signedData.isEmpty() || signature.isBlank()) return false
        return try {
            val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(base64Key.trim())))
            val sig = Signature.getInstance("SHA1withRSA")
            sig.initVerify(key)
            sig.update(signedData.toByteArray(Charsets.UTF_8))
            sig.verify(Base64.getDecoder().decode(signature.trim()))
        } catch (_: Exception) {
            false
        }
    }
}
