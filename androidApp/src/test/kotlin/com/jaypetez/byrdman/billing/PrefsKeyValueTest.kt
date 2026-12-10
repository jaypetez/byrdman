package com.jaypetez.byrdman.billing

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #52: [PrefsKeyValue.flush], the path the unlock takes before Play is told, is a synchronous
 * `commit()`; ordinary puts stay `apply()`. A fake SharedPreferences records which one ran
 * (no Robolectric here: SharedPreferences and its Editor are interfaces).
 */
class PrefsKeyValueTest {
    private class Prefs : SharedPreferences {
        val map = HashMap<String, Any?>()
        val calls = ArrayList<String>()
        var commitResult = true

        inner class Ed : SharedPreferences.Editor {
            private val edits = HashMap<String, Any?>()
            private val removes = HashSet<String>()
            private fun land() {
                removes.forEach { map.remove(it) }
                map.putAll(edits)
            }
            override fun putString(key: String, value: String?) = apply { edits[key] = value }
            override fun putStringSet(key: String, values: MutableSet<String>?) = apply { edits[key] = values }
            override fun putInt(key: String, value: Int) = apply { edits[key] = value }
            override fun putLong(key: String, value: Long) = apply { edits[key] = value }
            override fun putFloat(key: String, value: Float) = apply { edits[key] = value }
            override fun putBoolean(key: String, value: Boolean) = apply { edits[key] = value }
            override fun remove(key: String) = apply { removes += key }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean {
                calls += "commit"
                land()
                return commitResult
            }
            override fun apply() {
                calls += "apply"
                land()
            }
        }

        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String, defValue: String?) = map[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: MutableSet<String>?) = map[key] as? MutableSet<String> ?: defValues
        override fun getInt(key: String, defValue: Int) = map[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long) = map[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float) = map[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean) = map[key] as? Boolean ?: defValue
        override fun contains(key: String) = key in map
        override fun edit(): SharedPreferences.Editor = Ed()
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    private val prefs = Prefs()
    private val kv = PrefsKeyValue(prefs)

    @Test
    fun `flush is a synchronous commit`() {
        assertTrue(kv.flush())
        assertEquals(listOf("commit"), prefs.calls)
    }

    @Test
    fun `a failed commit is a failed flush`() {
        prefs.commitResult = false
        assertFalse("the grant isn't durable, so it must not be acknowledged", kv.flush())
    }

    @Test
    fun `puts stay apply, so only the grant before an acknowledge blocks`() {
        kv.putBoolean("owned", true)
        kv.putString("misses", "1")
        kv.putString("misses", null)
        assertEquals(listOf("apply", "apply", "apply"), prefs.calls)
        assertTrue(kv.getBoolean("owned", false))
        assertEquals(null, kv.getString("misses"))
    }

    @Test
    fun `a purchase commits its grant before Play is told`() {
        val order = ArrayList<String>()
        val store = object : Store {
            var listener: Store.Listener? = null
            override fun connect(listener: Store.Listener) {
                this.listener = listener
            }
            override fun queryPrice(productId: String, done: (String?) -> Unit) = done(null)
            override fun launchPurchase(productId: String) = false
            override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = done(emptyList())
            override fun acknowledge(token: String, done: (Boolean) -> Unit) {
                order += prefs.calls
                order += "acknowledge"
                done(true)
            }
            override fun end() {}
        }
        FullFlight(store, kv).start()
        store.listener!!.onPurchasesUpdated(
            StoreAnswer.OK,
            listOf(StorePurchase(FullFlight.PRODUCT_ID, "t", PurchaseState.PURCHASED, acknowledged = false)),
        )
        assertEquals("commit", order[order.indexOf("acknowledge") - 1])
    }
}
