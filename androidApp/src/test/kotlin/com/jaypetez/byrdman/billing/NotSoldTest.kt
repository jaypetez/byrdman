package com.jaypetez.byrdman.billing

import com.android.billingclient.api.UnfetchedProduct.StatusCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #203: which of Play's reasons for not returning a product mean it isn't sold, so that BUY goes off. */
class NotSoldTest {
    @Test
    fun `only a product not found or with no offer is not sold`() {
        assertTrue(PlayStore.notSold(StatusCode.PRODUCT_NOT_FOUND))
        assertTrue(PlayStore.notSold(StatusCode.NO_ELIGIBLE_OFFER))
        assertFalse("no reason known: keep the price", PlayStore.notSold(StatusCode.UNKNOWN))
        assertFalse(PlayStore.notSold(StatusCode.INVALID_PRODUCT_ID_FORMAT))
        assertFalse("no reason given", PlayStore.notSold(null))
    }
}
