package com.jaypetez.byrdman

import java.io.File

/**
 * A SharedPreferences file's text as it is on disk now, or null when it isn't there to read.
 * SharedPreferencesImpl renames the file to `.bak` while it rewrites it (after any apply()), so
 * between a check that it exists and the read it can vanish: that is "not written yet", for a
 * test's waitFor to ask again, never an exception that fails the test (issue #81).
 */
internal fun storedText(file: File): String? = try {
    file.readText()
} catch (_: java.io.IOException) {
    null
}
