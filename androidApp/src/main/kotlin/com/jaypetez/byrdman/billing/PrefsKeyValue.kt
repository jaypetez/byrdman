package com.jaypetez.byrdman.billing

import android.content.SharedPreferences

/**
 * A [KeyValue] over one SharedPreferences file. Puts use `apply()` (memory at once, disk later on
 * a background thread); [flush] is the durable path (#52).
 */
class PrefsKeyValue(private val prefs: SharedPreferences) : KeyValue {
    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) {
        val e = prefs.edit()
        if (value == null) e.remove(key) else e.putString(key, value)
        e.apply()
    }

    /**
     * An empty `commit()`: it blocks until the file on disk holds the whole map as it is now, so
     * every earlier `apply()` with it (commit queues behind the pending apply writes, then writes
     * the current map unless it is already on disk). Synchronous, but run once per purchase, only
     * before an acknowledge.
     */
    override fun flush(): Boolean = prefs.edit().commit()
}
