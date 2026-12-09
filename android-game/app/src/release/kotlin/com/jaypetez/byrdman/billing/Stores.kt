package com.jaypetez.byrdman.billing

import android.app.Activity
import android.content.Context

/**
 * Release builds: Google Play Billing, nothing else. The fake store's classes exist only in the
 * debug source set (`checkReleaseHasNoFakeStore` fails a release build that contains one).
 */
object Stores {
    fun create(context: Context, activity: () -> Activity?): Store = PlayStore(context, activity)

    /** Release builds have no debug switches. */
    @Suppress("UNUSED_PARAMETER")
    fun debug(store: Store): StoreDebug? = null
}
