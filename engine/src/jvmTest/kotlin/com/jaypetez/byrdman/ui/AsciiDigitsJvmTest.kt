package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import java.util.Locale
import kotlin.test.Test

/**
 * The remix best time and the daily ghost's file name print ASCII digits on every phone (#29). Before
 * the move both used `String.format`, which follows the phone's locale: on one that writes its own
 * digits (Arabic here) they came out as Arabic-Indic digits. `padStart` always writes ASCII.
 */
class AsciiDigitsJvmTest {
    @Test
    fun `remix times and daily ghost names are ASCII even where the locale writes other digits`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
            // The old code's way would not have been ASCII here, so this test means something.
            assertTrue("this locale formats its own digits", "%d".format(5) != "5")
            assertEquals("1:23.4", RemixRecord.format(5004))
            assertEquals("daily-20261126", GhostStore.dailyKey(kotlinx.datetime.LocalDate(2026, 11, 26)))
        } finally {
            Locale.setDefault(before)
        }
    }
}
