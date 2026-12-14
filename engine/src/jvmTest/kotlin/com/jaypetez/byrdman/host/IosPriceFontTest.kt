package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.FakeStore
import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.billing.MemoryKeyValue
import com.jaypetez.byrdman.billing.Store
import com.jaypetez.byrdman.billing.StoreBrand
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.draw.PixelFont
import com.jaypetez.byrdman.ui.FullFlightRules
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * BH-2026-12-14-2: the iOS paywall's price. StoreKitStore.queryPrice (iosApp/Byrdman/StoreKitStore.swift:75)
 * hands Product.displayPrice to Kotlin as is; IosGame wires that store into HostBilling unchanged.
 * Android's PlayStore runs Play's price through PriceText.forFont first. Here the store answers as
 * StoreKit does in India and Saudi Arabia, through IosGame's wiring, and the price the paywall draws
 * must be one the pixel font can draw (no '?' glyphs).
 */
class IosPriceFontTest {
    private class Mem : KeyValue {
        val map = HashMap<String, Any>()
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getString(key: String) = map[key] as? String
        override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
        override fun flush() = true
    }

    private val brand = StoreBrand.current

    @AfterTest
    fun restore() {
        StoreBrand.current = brand
    }

    /** A StoreKit-like store: its price is Product.displayPrice, passed through as StoreKitStore does. */
    private fun storeKit(displayPrice: String): Store {
        val fake = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
        return object : Store by fake {
            override fun queryPrice(productId: String, done: (String?) -> Unit) = done(displayPrice)
        }
    }

    private fun paywallPrice(displayPrice: String): Pair<String, String> {
        StoreBrand.current = StoreBrand.APP_STORE
        val unlock = MemoryKeyValue()
        val h = HostSetup.create(JvmImages, HostSaves(Mem(), Mem(), unlock) { 0L }, nanoTime = { 0L })
        h.layout(2556, 1179, 3f)
        val billing = HostBilling(storeKit(displayPrice), unlock, h) { 1_800_000_000_000L }.also { it.start() }
        billing.request("paywall") // the paywall opening asks for the price
        val price = h.menu.price
        return FullFlightRules.priceLine(price) to FullFlightRules.buyButton(price, h.menu.purchase).first
    }

    private fun assertDrawable(displayPrice: String) {
        val (line, button) = paywallPrice(displayPrice)
        for (s in listOf(line, button)) {
            val missing = s.filter { !PixelFont.covers(it) }
            assertTrue(missing.isEmpty(), "\"$s\" draws '${PixelFont.FALLBACK}' for: \"$missing\" (StoreKit gave \"$displayPrice\")")
        }
    }

    @Test
    fun indiasRupeePriceIsDrawableOnThePaywall() = assertDrawable("₹499.00")

    @Test
    fun anArabicDigitPriceIsDrawableOnThePaywall() = assertDrawable("١٨٫٩٩ ر.س.")

    @Test
    fun aMissingSignShowsAsItsCodeAndOtherDigitsAsASCII() {
        // DESIGN.md: a currency sign the font lacks shows as its ISO code.
        assertTrue(paywallPrice("₹499.00").first.startsWith("INR 499.00"), paywallPrice("₹499.00").first)
        assertTrue(paywallPrice("١٨٫٩٩ ر.س.").first.startsWith("18.99 SAR"), paywallPrice("١٨٫٩٩ ر.س.").first)
    }

    @Test
    fun aPriceTheFontCoversIsShownAsTheStoreWroteIt() {
        // Play's prices arrive already made drawable (PlayStore), and the App Store's own "$4.99": both unchanged.
        for (p in listOf("$4.99", "4,99 €", "INR 420.00", "4,99\u202FPLN", "SAR 18.99")) {
            val line = paywallPrice(p).first
            assertTrue(line.startsWith("$p,"), "\"$line\" should start with \"$p,\"")
        }
    }
}
