package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.KeyValue

/**
 * A [KeyValue] kept as a small text file (#33): the iOS app's grown-up check and unlock files, which
 * are marked to stay out of backups (so they can't live in NSUserDefaults, which is backed up). One
 * entry a line, `key=value`, booleans as `true`/`false`; `\`, `=` and line breaks are escaped. Every put
 * writes the whole file through [write] (they are a few lines, written rarely).
 */
class KeyValueText(text: String?, private val write: (String) -> Boolean) : KeyValue {
    private val map = LinkedHashMap<String, String>()
    private var lastWriteOk = true

    init {
        if (text != null) for (line in text.split('\n')) {
            if (line.isEmpty()) continue
            val eq = indexOfUnescaped(line, '=')
            if (eq < 0) continue
            map[unescape(line.substring(0, eq))] = unescape(line.substring(eq + 1))
        }
    }

    override fun getBoolean(key: String, default: Boolean): Boolean = when (map[key]) {
        "true" -> true
        "false" -> false
        else -> default
    }

    override fun putBoolean(key: String, value: Boolean) = put(key, value.toString())

    override fun getString(key: String): String? = map[key]

    override fun putString(key: String, value: String?) {
        if (value == null) {
            if (map.remove(key) != null) save()
        } else {
            put(key, value)
        }
    }

    private fun put(key: String, value: String) {
        if (map[key] == value) return
        map[key] = value
        save()
    }

    private fun save() {
        lastWriteOk = write(text())
    }

    /** Each put already wrote the file (atomically): durable if the last write worked. */
    override fun flush(): Boolean = lastWriteOk

    /** The file's text now. */
    fun text(): String = buildString {
        for ((k, v) in map) {
            append(escape(k)).append('=').append(escape(v)).append('\n')
        }
    }

    private companion object {
        fun escape(s: String): String = buildString {
            for (c in s) when (c) {
                '\\' -> append("\\\\")
                '=' -> append("\\e")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(c)
            }
        }

        fun unescape(s: String): String = buildString {
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        'e' -> append('=')
                        'n' -> append('\n')
                        'r' -> append('\r')
                        else -> append(s[i + 1])
                    }
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }

        fun indexOfUnescaped(s: String, ch: Char): Int {
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\') i += 2
                else if (s[i] == ch) return i
                else i++
            }
            return -1
        }
    }
}
