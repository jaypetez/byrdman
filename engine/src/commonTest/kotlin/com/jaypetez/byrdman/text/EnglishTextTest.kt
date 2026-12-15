package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.ui.FullFlightRules
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.Stat
import com.jaypetez.byrdman.ui.Words
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * The string seam (#17, stage 1): the UI rules' words come from [Text], every key they ask for has
 * English, and English says exactly what the rules said before the text moved (zero visible change).
 */
class EnglishTextTest {
    /** Runs [block] with [table] as the game's strings, then puts English back. */
    private fun <T> speaking(table: Strings, block: () -> T): T {
        val before = Text.strings
        Text.strings = table
        try {
            return block()
        } finally {
            Text.strings = before
        }
    }

    private fun row(id: String, s: Settings = Settings()) = Menu.ROWS.single { it.id == id }.label(s)

    @Test
    fun `English says the settings rows as they were`() {
        assertEquals("MUSIC: ON", row("music"))
        assertEquals("MUSIC: OFF", row("music", Settings(music = false)))
        assertEquals("MUSIC VOLUME: 80%", row("musicVolume"))
        assertEquals("EFFECTS VOLUME: 100%", row("sfxVolume"))
        assertEquals("MUTE WHEN PHONE IS SILENT: OFF", row("quietOnSilent"))
        assertEquals("EXTRA HEARTS: NONE", row("extraHearts"))
        assertEquals("EXTRA HEARTS: +2", row("extraHearts", Settings(extraHearts = 2)))
        assertEquals("THROW: SWIPE LEFT", row("leftHanded", Settings(leftHanded = true)))
        assertEquals("RESET PROGRESS", row("reset"))
        assertEquals("OPEN-SOURCE LICENCES", row("licences"))
        assertEquals("WE DON'T ASK WHO YOU ARE. YOUR GAME IS SAVED ON THIS PHONE.", row("privacyNote"))
        assertEquals("TUTORIAL ON: GO TO TRAINING", row("replayTutorial", Settings(tutorialDone = false)))
        assertEquals(" (PHONE ON SILENT)", Menu.MUTED_BY_PHONE)
        assertEquals("NOT OPENED: IT NEEDS A GROWN-UP", Menu.NOT_OPENED)
        assertEquals("GAME", Words.settingsTab("data"))
        assertEquals("AUDIO", Words.settingsTab("audio"))
    }

    @Test
    fun `English says the Full Flight rules as they were`() {
        assertEquals("$4.99, one time. Real money, through Google Play.", FullFlightRules.priceLine("$4.99"))
        assertEquals("Real money. Google Play shows the price when you're online.", FullFlightRules.priceLine(null))
        assertEquals("Real money. Google Play shows the price when you're online.", FullFlightRules.PRICE_FALLBACK)
        assertEquals("BUY FOR $4.99" to true, FullFlightRules.buyButton("$4.99", Entitlement.NONE))
        assertEquals("GOOGLE PLAY UNAVAILABLE" to false, FullFlightRules.buyButton(null, Entitlement.NONE))
        assertEquals("MORE WORLDS: ASK A GROWN-UP", FullFlightRules.settingsLine(Entitlement.NONE, false))
        assertEquals("Worlds 1 to 4", FullFlightRules.freeWorlds(5))
        assertEquals(
            "Worlds 1 and 2, the first stage of Snowy Peaks, Training, Endless, Zen, the daily and events stay free, and you keep everything you've earned.",
            FullFlightRules.freeLine(),
        )
        assertEquals("DONE  +30", FullFlightRules.achievementReward(30, true))
    }

    @Test
    fun `English says the badges and stats as they were`() {
        val first = Goals.ACHIEVEMENTS.single { it.id == "first" }
        assertEquals("First Flight", first.name)
        assertEquals("Finish a stage", first.text)
        val reef = Goals.ACHIEVEMENTS.single { it.id == "reef8" }
        assertEquals("Reef Diver", reef.name)
        assertEquals("3 stars on all of Bubble${Words.NO_BREAK}Reef", reef.text)
        assertEquals("Untouchable", Goals.ACHIEVEMENTS.single { it.id == "bossFlawless" }.name)
        assertEquals("Distance run (m)", Stat.DISTANCE.label)
    }

    @Test
    fun `every badge and stat and settings tab has English`() {
        for (a in Goals.ACHIEVEMENTS) {
            assertTrue("${a.id} name", "${a.textKey}_name" in English.keys)
            assertTrue("${a.id} text", "${a.textKey}_text" in English.keys)
        }
        for (s in Stat.entries) assertTrue("stat ${s.key}", "stat_${s.key}" in English.keys)
        for (t in Menu.TABS + Menu.DEBUG_TAB) assertTrue("tab $t", "settings_tab_$t" in English.keys)
    }

    @Test
    fun `keys are legal Android resource names`() {
        val legal = Regex("[a-z][a-z0-9_]*")
        for (k in English.keys) assertTrue(k, legal.matches(k))
    }

    @Test
    fun `placeholders fill in order and percent signs and dollars stay as they are`() {
        assertEquals("b a 50%", Text.fill("%2\$s %1\$s %3\$d%%", "a", "b", 50))
        assertEquals("$4.99, one time", Text.fill("%1\$s, one time", "$4.99"))
        assertEquals("left %1\$s", Text.fill("left %1\$s"))
    }

    @Test
    fun `the rules speak from the table set and fall back to English`() {
        val pseudo = Strings { key -> if (key.startsWith("achievement_first")) null else "[$key]" }
        speaking(pseudo) {
            assertEquals("[settings_music]", row("music"))
            assertEquals("[full_flight_price_fallback]", FullFlightRules.priceLine(null))
            assertEquals("[full_flight_buy]" to true, FullFlightRules.buyButton("$1", Entitlement.NONE))
            assertEquals("[stat_jumps]", Stat.JUMPS.label)
            assertEquals("[achievement_crow_name]", Goals.ACHIEVEMENTS.single { it.id == "crow" }.name)
            assertEquals("[settings_tab_data]", Words.settingsTab("data"))
            // A key the table lacks is said in English.
            assertEquals("First Flight", Goals.ACHIEVEMENTS.single { it.id == "first" }.name)
        }
        assertEquals("MUSIC: ON", row("music"))
    }
}
