package com.jaypetez.byrdman.billing

import android.content.SharedPreferences

/** A [KeyValue] over one SharedPreferences file. */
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
}
