package com.jaypetez.byrdman.billing

/** A [KeyValue] in memory (tests). */
class MemoryKeyValue : KeyValue {
    val map = HashMap<String, Any>()
    override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
    override fun putBoolean(key: String, value: Boolean) {
        map[key] = value
    }
    override fun getString(key: String) = map[key] as? String
    override fun putString(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }

    /** Memory is all there is: every put is already as durable as it gets. */
    override fun flush() = true
}
