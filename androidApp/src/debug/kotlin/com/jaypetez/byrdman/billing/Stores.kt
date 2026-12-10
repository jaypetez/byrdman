package com.jaypetez.byrdman.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Debug builds: the fake store ([FakeStore]), with everything unlocked until its switch in the
 * Settings debug tab is turned off. Release builds have their own `Stores` (Google Play only),
 * and the fake's classes (engine/src/fakes) are compiled into debug builds only, so a release build can't contain them.
 */
object Stores {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context, activity: () -> Activity?): Store {
        val main = Handler(Looper.getMainLooper())
        val kv = PrefsKeyValue(context.getSharedPreferences(FakeStore.PREFS, Context.MODE_PRIVATE))
        return FakeStore(kv) { main.post(it) }
    }

    /** The debug tab's switches for [store], when it is the fake. */
    fun debug(store: Store): StoreDebug? {
        val fake = store as? FakeStore ?: return null
        return object : StoreDebug {
            override val rows = FakeStoreRows.ROWS
            override fun label(id: String) = FakeStoreRows.label(fake, id)
            override fun press(id: String, products: List<OneTimeProduct>) = FakeStoreRows.press(fake, id, *products.toTypedArray())
        }
    }
}
