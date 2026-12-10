package com.jaypetez.byrdman

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The version policy (PUBLISHING.md, "Versions"; #143): versionName is MAJOR.MINOR.PATCH, and
 * versionCode = MAJOR * 1_000_000 + MINOR * 10_000 + PATCH * 100 + UPLOAD (0-99).
 */
class VersionPolicyTest {
    private val parts = Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""").matchEntire(BuildConfig.VERSION_NAME)
        ?.groupValues?.drop(1)?.map { it.toInt() }

    @Test
    fun `versionName is MAJOR MINOR PATCH and at least 1 0 0`() {
        val (major, minor, patch) = parts ?: error("versionName ${BuildConfig.VERSION_NAME} is not MAJOR.MINOR.PATCH")
        assertTrue("launch is 1.0.0 or later", major >= 1)
        assertTrue(minor in 0..99 && patch in 0..99)
    }

    @Test
    fun `versionCode follows the policy`() {
        val (major, minor, patch) = parts ?: error("versionName ${BuildConfig.VERSION_NAME} is not MAJOR.MINOR.PATCH")
        val base = major * 1_000_000 + minor * 10_000 + patch * 100
        val upload = BuildConfig.VERSION_CODE - base
        assertTrue("versionCode ${BuildConfig.VERSION_CODE} is $base plus an upload count 0-99", upload in 0..99)
    }
}
