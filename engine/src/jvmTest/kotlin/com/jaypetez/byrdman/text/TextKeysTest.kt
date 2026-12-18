package com.jaypetez.byrdman.text

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.ui.Birds
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.RidePrompt
import com.jaypetez.byrdman.ui.SeasonEvent
import com.jaypetez.byrdman.ui.Sensitivity
import com.jaypetez.byrdman.ui.ShopKind
import com.jaypetez.byrdman.ui.TextSize
import com.jaypetez.byrdman.ui.Tutorial
import com.jaypetez.byrdman.ui.Upgrade
import java.io.File
import kotlin.test.Test

/**
 * Every key the shared code asks [Text] for has an English entry (#17), so no screen can show a bare
 * key, and every English entry is asked for, so the table doesn't fill with dead words. Reads the
 * sources: a key is a string literal inside `Text[...]` or a `Text.format(...)`'s first argument.
 * Keys built at run time (badges, stats, settings tabs) are checked by `EnglishTextTest`.
 */
class TextKeysTest {
    private val sources = File("src/commonMain/kotlin").walkTopDown()
        .filter { it.isFile && it.extension == "kt" && it.name != "English.kt" }
        .associate { it.name to it.readText() }

    /** The literal keys asked for in [text]. */
    private fun keysIn(text: String): List<String> {
        val calls = Regex("""Text\[([^\]]*)]""").findAll(text).map { it.groupValues[1] } +
            Regex("""Text\.format\(\s*(if \([^)]*\) "[^"]*" else "[^"]*"|"[^"]*")""").findAll(text).map { it.groupValues[1] }
        return calls.flatMap { Regex(""""([a-z0-9_]+)"""").findAll(it).map { m -> m.groupValues[1] } }.toList()
    }

    /** The keys made at run time from ids, by prefix, that `EnglishTextTest` checks: badges, stats and settings tabs. */
    private val built = listOf("achievement_", "stat_", "settings_tab_")

    /**
     * Every other key made at run time (#17 stage 2), each spelled out from the catalogue it names: a
     * new hat, bird or event with no English fails [every key made at run time has English], and an
     * entry none of them makes still fails [every English entry is asked for].
     */
    private val builtKeys: Set<String> by lazy {
        buildSet {
            for (s in Cosmetics.SKINS + Cosmetics.SUPPORTER_SKINS + Cosmetics.GOLD_BYRDMAN) add(s.nameKey)
            for (h in Cosmetics.HATS + Cosmetics.SUPPORTER_HATS + Cosmetics.EVENT_HATS + Cosmetics.FEATHER_HATS) add(h.nameKey)
            for (u in Upgrade.entries) { add(u.labelKey); add("upgrade_${u.id}_blurb") }
            for (b in Birds.CARDS) { add("bird_${b.id}"); add("bird_${b.id}_blurb") }
            for (t in Tutorial.TRAINING) { add(t.textKey); add(t.hintKey) }
            for (r in RideKind.entries) RidePrompt.of(r).let { add(it.titleKey); add(it.hintKey) }
            for (e in SeasonEvent.entries) { add("event_title_${e.id}"); add("event_card_${e.id}") }
            for (t in GoalsLayout.TABS) add("goals_tab_$t")
            for (k in ShopKind.entries) add("shop_tab_" + k.tab.replace('-', '_'))
            for (x in Sensitivity.entries) add("sensitivity_${x.name.lowercase()}")
            for (x in TextSize.entries) add("text_size_${x.name.lowercase()}")
            for (w in 0..10) add("world_$w")
            for (m in 1..12) add("month_short_$m")
            for (d in 1..7) add("day_short_$d")
            for (n in listOf("stars", "coins", "days", "tiles")) { add("count_${n}_one"); add("count_${n}_other") }
            for (l in listOf("play", "endless", "zen", "back", "resume", "restart", "quit", "again", "continue", "settings")) add("button_$l")
            for (d in Goals.POOL + SeasonEvent.entries.flatMap { it.missions }) add(d.textKey)
            for (k in listOf("mission_flawless", "mission_feather_set")) { add("${k}_short"); add("${k}_note") }
            for (p in listOf("ff", "sp")) for (l in listOf("name", "thanks", "pending", "offline", "not_found", "kept")) add("store_${p}_$l")
        }
    }

    @Test
    fun `every key made at run time has English`() {
        val missing = builtKeys.filter { it !in English.keys }
        assertEquals("keys made at run time with no English", emptyList<String>(), missing)
    }

    @Test
    fun `every key asked for has English`() {
        val asked = sources.flatMap { (name, text) -> keysIn(text).map { name to it } }
        assertTrue("the scan finds the keys", asked.size > 100)
        val missing = asked.filter { (_, key) -> key !in English.keys }
        assertEquals("keys with no English", emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun `every English entry is asked for`() {
        val asked = sources.values.flatMap(::keysIn).toSet()
        val unused = English.keys.filter { it !in asked && it !in builtKeys && built.none(it::startsWith) }
        assertEquals("English entries nothing asks for", emptyList<String>(), unused)
    }
}
