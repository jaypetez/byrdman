package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.ui.FullFlightRules
import kotlin.test.Test

/**
 * The lines about buying name the store the app sells through (#35): Google Play on Android, as they
 * always have, and the App Store with the Apple Account on iOS, where naming another platform is
 * against App Review 2.3.10.
 */
class StoreBrandTest {
    /** Every line the player can read about buying, as [StoreBrand.current] makes them now. */
    private fun lines(): List<String> = listOf(
        OneTimeProduct.UNAVAILABLE, OneTimeProduct.CONFIRMING, OneTimeProduct.DROPPED, OneTimeProduct.OFFLINE,
        OneTimeProduct.CHECKING, FullFlight.NOT_FOUND, FullFlight.INFO.offline, FullFlight.INFO.notFound,
        SupporterPack.INFO.offline, SupporterPack.INFO.notFound, FullFlightRules.PRICE_FALLBACK,
        FullFlightRules.priceLine("$4.99"), FullFlightRules.buyButton(null, Entitlement.NONE).first,
    )

    private fun <T> on(brand: StoreBrand, block: () -> T): T {
        val was = StoreBrand.current
        StoreBrand.current = brand
        try {
            return block()
        } finally {
            StoreBrand.current = was
        }
    }

    @Test
    fun `Android keeps its Google Play lines word for word`() {
        assertEquals("the default is Play's", StoreBrand.PLAY, StoreBrand.current)
        assertEquals("Google Play isn't available right now.", OneTimeProduct.UNAVAILABLE)
        assertEquals("Couldn't confirm with Google Play. Checking again...", OneTimeProduct.CONFIRMING)
        assertEquals("The payment didn't go through, so nothing was unlocked. Google Play has the details.", OneTimeProduct.DROPPED)
        assertEquals("Couldn't reach Google Play. Try again online.", OneTimeProduct.OFFLINE)
        assertEquals("Checking Google Play...", OneTimeProduct.CHECKING)
        assertEquals("The extra worlds weren't found on this Google account.", FullFlight.NOT_FOUND)
        assertEquals("Couldn't reach Google Play. Your unlock is kept; try again online.", FullFlight.INFO.offline)
        assertEquals("Couldn't reach Google Play. Your Supporter Pack is kept; try again online.", SupporterPack.INFO.offline)
        assertEquals("The supporter looks weren't found on this Google account.", SupporterPack.INFO.notFound)
        assertEquals("Real money. Google Play shows the price when you're online.", FullFlightRules.PRICE_FALLBACK)
        assertEquals("$4.99, one time. Real money, through Google Play.", FullFlightRules.priceLine("$4.99"))
        assertEquals("GOOGLE PLAY UNAVAILABLE" to false, FullFlightRules.buyButton(null, Entitlement.NONE))
    }

    @Test
    fun `on iOS no line names Google and each names the App Store or the Apple Account`() {
        val ios = on(StoreBrand.APP_STORE) { lines() }
        for (line in ios) {
            assertFalse("names Google: $line", line.contains("Google", ignoreCase = true))
            assertTrue("names the App Store or the Apple Account: $line",
                line.contains("App Store", ignoreCase = true) || line.contains("Apple Account"))
        }
        on(StoreBrand.APP_STORE) {
            assertEquals("The App Store isn't available right now.", OneTimeProduct.UNAVAILABLE)
            assertEquals("The extra worlds weren't found on this Apple Account.", FullFlight.NOT_FOUND)
            assertEquals("$4.99, one time. Real money, through the App Store.", FullFlightRules.priceLine("$4.99"))
            assertEquals("APP STORE UNAVAILABLE" to false, FullFlightRules.buyButton(null, Entitlement.NONE))
        }
    }

    @Test
    fun `the lines that last only one try stay transient under either store`() {
        for (brand in listOf(StoreBrand.PLAY, StoreBrand.APP_STORE)) on(brand) {
            for (n in listOf(OneTimeProduct.CANCELLED, OneTimeProduct.UNAVAILABLE, OneTimeProduct.CONFIRMING, OneTimeProduct.NOT_THROUGH)) {
                assertTrue("$n is transient", OneTimeProduct.isTransient(n))
            }
            assertFalse(OneTimeProduct.isTransient(FullFlight.NOT_FOUND))
        }
    }
}
