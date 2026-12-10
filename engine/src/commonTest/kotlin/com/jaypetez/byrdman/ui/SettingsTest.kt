package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class SettingsTest {
    private val w = 1920f
    private val h = 1080f

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun Menu.label(id: String) = buttons(w, h).single { it.id == id }.label

    /** Taps a value row's left half (a step down) or right half (a step up), as a finger would. */
    private fun Menu.tapHalf(id: String, down: Boolean): String? {
        val b = buttons(w, h).single { it.id == id }
        val x = if (down) b.left + (b.right - b.left) / 4 else b.right - (b.right - b.left) / 4
        return tap(x, (b.top + b.bottom) / 2, w, h)
    }

    @Test
    fun `every setting survives a save and load`() {
        val s = Settings(
            music = false, musicVolume = 40, sfx = false, sfxVolume = 20, quietOnSilent = false,
            haptics = false, screenShake = false, reducedMotion = true, gameSpeed = 70, extraHearts = 2,
            leftHanded = true, sensitivity = Sensitivity.HIGH, tutorialDone = true, ghost = false, textSize = TextSize.LARGEST,
        )
        assertEquals(s, Settings.decode(s.encode()))
        assertTrue(s.encode().startsWith("v=${Settings.VERSION};"))
    }

    @Test
    fun `a missing or damaged save gives the defaults value by value`() {
        assertEquals(Settings(), Settings.decode(null))
        assertEquals(Settings(), Settings.decode(""))
        // A line with no version (and no tutorial key) was saved before the tutorial: it counts as done.
        assertEquals(Settings(tutorialDone = true), Settings.decode("garbage;;==;music=maybe;gameSpeed=55;sensitivity=WILD;extraHearts=9"))
        val partly = Settings.decode("haptics=0;musicVolume=60;volume=999")
        assertEquals(Settings(haptics = false, musicVolume = 60, tutorialDone = true), partly)
    }

    @Test
    fun `players from before the tutorial are not treated as new fresh installs and replays are`() {
        // Fresh install: no settings, no stars.
        assertFalse(Settings.decode(null, hasProgress = false).tutorialDone)
        // Stars but no settings line yet: has played, knows the moves.
        assertTrue(Settings.decode(null, hasProgress = true).tutorialDone)
        // A settings line from before the key existed.
        assertTrue(Settings.decode("v=1;music=1;musicVolume=80", hasProgress = false).tutorialDone)
        // Batches 8-10 always wrote tutorialDone=0 before the tutorial existed: with stars, that's an old player.
        assertTrue(Settings.decode("v=1;leftHanded=1;tutorialDone=0", hasProgress = true).tutorialDone)
        assertTrue("other settings kept", Settings.decode("v=1;leftHanded=1;tutorialDone=0", hasProgress = true).leftHanded)
        // ...without stars it's someone who never played: still new.
        assertFalse(Settings.decode("v=1;tutorialDone=0", hasProgress = false).tutorialDone)
        // From version 2 the saved flag is the truth: "replay tutorial" with stars sticks.
        val replay = Settings(tutorialDone = false).encode()
        assertTrue(replay.startsWith("v=${Settings.VERSION};"))
        assertFalse(Settings.decode(replay, hasProgress = true).tutorialDone)
        assertTrue(Settings.decode(Settings(tutorialDone = true).encode(), hasProgress = false).tutorialDone)
    }

    @Test
    fun `only a slower game or extra hearts count as assisted`() {
        assertFalse(Settings().assisted)
        assertFalse(Settings(screenShake = false, leftHanded = true).assisted)
        assertTrue(Settings(gameSpeed = 85).assisted)
        assertTrue(Settings(extraHearts = 1).assisted)
    }

    @Test
    fun `progress saves carry a version and old saves without one still load`() {
        val p = Progress(mapOf("1-1" to 3, "1-2" to 1), endlessBest = 77)
        val text = p.encode()
        assertTrue(text.startsWith("v=${Progress.VERSION};"))
        val back = Progress.decode(text)
        assertEquals(p.stars, back.stars)
        assertEquals(77, back.endlessBest)
        assertFalse("the version is not a stage", "v" in back.stars)
        val newer = Progress.decode("v=8;endless=5;coins=2;missions=1;1-1=3")
        assertEquals("keys from a newer save are skipped, not read as stars", mapOf("1-1" to 3), newer.stars)
        val old = Progress.decode("endless=5;0-1=2")
        assertEquals(mapOf("0-1" to 2), old.stars)
        assertEquals(5, old.endlessBest)
    }

    @Test
    fun `settings open from the title and from pause and back returns there`() {
        val m = Menu(Content.default, Progress())
        m.tapButton("settings")
        val s = m.screen as Screen.Settings
        assertEquals(Screen.Title, s.from)
        assertEquals(m.settingTabs.first(), s.tab)
        m.tapButton("back")
        assertEquals(Screen.Title, m.screen)

        m.press("stage:1-1")
        m.press("pause")
        m.tapButton("settings")
        assertTrue(m.screen is Screen.Settings)
        m.back() // the Android back button too
        assertEquals(Screen.Playing("1-1", paused = true), m.screen)
    }

    @Test
    fun `tapping a setting changes it and shows the new value`() {
        val m = Menu(Content.default, Progress())
        m.tapButton("settings")
        m.tapButton("tab:controls")
        assertEquals("THROW: SWIPE RIGHT", m.label("set:leftHanded"))
        m.tapButton("set:leftHanded")
        assertTrue(m.settings.leftHanded)
        assertEquals("THROW: SWIPE LEFT", m.label("set:leftHanded"))

        assertEquals(Sensitivity.NORMAL, m.settings.sensitivity)
        m.tapButton("set:sensitivity")
        assertEquals(Sensitivity.HIGH, m.settings.sensitivity)
        m.tapButton("set:sensitivity")
        assertEquals("stops at the top", Sensitivity.HIGH, m.settings.sensitivity)
        m.tapHalf("set:sensitivity", down = true)
        m.tapHalf("set:sensitivity", down = true)
        m.tapHalf("set:sensitivity", down = true)
        assertEquals("and at the bottom", Sensitivity.LOW, m.settings.sensitivity)

        m.tapButton("tab:feel")
        m.tapButton("set:screenShake")
        assertFalse(m.settings.screenShake)
    }

    @Test
    fun `the audio tab turns music and effects on and off cycles volumes and quiets on silent`() {
        val m = Menu(Content.default, Progress())
        m.tapButton("settings")
        assertEquals("audio comes first", Screen.Settings("audio", Screen.Title), m.screen)
        assertEquals(
            listOf("set:music", "set:musicVolume", "set:sfx", "set:sfxVolume", "set:quietOnSilent"),
            m.buttons(w, h).filter { it.id.startsWith("set:") }.map { it.id },
        )
        assertEquals("MUSIC: ON", m.label("set:music"))
        m.tapButton("set:music")
        assertFalse(m.settings.music)
        assertEquals("MUSIC: OFF", m.label("set:music"))

        assertEquals("MUSIC VOLUME: 80%", m.label("set:musicVolume"))
        m.tapButton("set:musicVolume")
        assertEquals(100, m.settings.musicVolume)
        m.tapButton("set:musicVolume")
        assertEquals("stops at full, no wrap to silent", 100, m.settings.musicVolume)
        assertEquals("MUSIC VOLUME: 100%", m.label("set:musicVolume"))

        m.tapButton("set:sfx")
        assertFalse(m.settings.sfx)
        assertEquals("EFFECTS: OFF", m.label("set:sfx"))
        m.tapButton("set:sfxVolume")
        assertEquals(100, m.settings.sfxVolume)
        assertEquals("EFFECTS VOLUME: 100%", m.label("set:sfxVolume"))

        assertFalse("off by default: sound follows the media volume (#212)", m.settings.quietOnSilent)
        assertEquals("MUTE WHEN PHONE IS SILENT: OFF", m.label("set:quietOnSilent"))
        m.tapButton("set:quietOnSilent")
        assertTrue(m.settings.quietOnSilent)
        assertEquals("MUTE WHEN PHONE IS SILENT: ON", m.label("set:quietOnSilent"))
        assertEquals("saved like any setting", m.settings, Settings.decode(m.settings.encode()))
    }

    @Test
    fun `value rows step down on their left half and up on their right and stop at the ends - 225`() {
        val m = Menu(Content.default, Progress())
        m.tapButton("settings")
        assertEquals("set:musicVolume:down", m.tapHalf("set:musicVolume", down = true))
        assertEquals("80% down one step is 60%", 60, m.settings.musicVolume)
        m.tapHalf("set:musicVolume", down = false)
        m.tapHalf("set:musicVolume", down = false)
        m.tapHalf("set:musicVolume", down = false)
        assertEquals("100% up stays 100%", 100, m.settings.musicVolume)
        repeat(8) { m.tapHalf("set:sfxVolume", down = true) }
        assertEquals("0% down stays 0%", 0, m.settings.sfxVolume)
        // Every value row steps both ways and stops at both ends.
        val rows = mapOf("assist" to listOf("set:gameSpeed", "set:extraHearts"), "controls" to listOf("set:sensitivity"), "audio" to listOf("set:musicVolume", "set:sfxVolume"))
        for ((tab, ids) in rows) {
            m.tapButton("tab:$tab")
            for (id in ids) {
                assertTrue("$id is drawn as a stepper", m.buttons(w, h).single { it.id == id }.stepper)
                repeat(8) { m.tapHalf(id, down = true) }
                val bottom = m.label(id)
                m.tapHalf(id, down = true)
                assertEquals("$id stops at the bottom", bottom, m.label(id))
                m.tapHalf(id, down = false)
                assertNotEquals("$id steps up", bottom, m.label(id))
                repeat(8) { m.tapHalf(id, down = false) }
                val top = m.label(id)
                m.tapHalf(id, down = false)
                assertEquals("$id stops at the top", top, m.label(id))
            }
        }
        m.tapButton("tab:controls")
        assertFalse("a toggle row is no stepper", m.buttons(w, h).single { it.id == "set:leftHanded" }.stepper)
    }

    @Test
    fun `the audio tab says when the phone's silent mode is muting the game - 212`() {
        var silent = true
        val m = Menu(Content.default, Progress())
        m.phoneSilent = { silent }
        m.tapButton("settings")
        assertEquals("the switch is off: the phone's mode changes nothing", "MUSIC: ON", m.label("set:music"))
        m.tapButton("set:quietOnSilent")
        assertEquals("MUSIC: ON${Menu.MUTED_BY_PHONE}", m.label("set:music"))
        assertEquals("EFFECTS: ON${Menu.MUTED_BY_PHONE}", m.label("set:sfx"))
        silent = false
        assertEquals("ringer back on", "MUSIC: ON", m.label("set:music"))
        silent = true
        m.tapButton("set:music")
        assertEquals("off says off", "MUSIC: OFF", m.label("set:music"))
    }

    @Test
    fun `saves from before version 3 get QUIET ON SILENT off the new default and later saves keep the choice - 212`() {
        // Every older line wrote quietOnSilent=1 whether or not the player chose it.
        val old = Settings.decode("v=2;music=1;musicVolume=60;quietOnSilent=1;tutorialDone=1")
        assertFalse(old.quietOnSilent)
        assertEquals("the rest of the line is kept", 60, old.musicVolume)
        assertFalse(Settings.decode("v=1;quietOnSilent=1").quietOnSilent)
        assertFalse(Settings.decode("v=2;quietOnSilent=0").quietOnSilent)
        // From version 3 on, a player who turns it on keeps it on.
        val on = Settings(quietOnSilent = true).encode()
        assertTrue(on.startsWith("v=${Settings.VERSION};"))
        assertTrue(Settings.decode(on).quietOnSilent)
        assertFalse(Settings.decode(Settings().encode()).quietOnSilent)
    }

    @Test
    fun `every tab shown has settings and every setting row fits on the screen`() {
        val m = Menu(Content.default, Progress())
        m.tapButton("settings")
        assertTrue(m.settingTabs.isNotEmpty())
        for (tab in m.settingTabs) {
            m.tapButton("tab:$tab")
            val rows = m.buttons(w, h).filter { it.id.startsWith("set:") }
            assertTrue("$tab has rows", rows.isNotEmpty())
            for (b in m.buttons(w, h)) assertTrue("${b.id} on screen", b.bottom <= h && b.left >= 0 && b.right <= w)
            val all = m.buttons(w, h)
            for (i in all.indices) for (j in i + 1 until all.size) {
                val b = all[i]
                val o = all[j]
                assertFalse("${b.id} overlaps ${o.id}", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
            }
        }
    }

    @Test
    fun `the assist note is a label - tapping it does nothing`() {
        val m = Menu(Content.default, Progress())
        m.tapButton("settings")
        m.tapButton("tab:assist")
        val note = m.buttons(w, h).single { it.id == "set:assistNote" }
        assertFalse(note.enabled)
        assertEquals(null, m.tap((note.left + note.right) / 2, (note.top + note.bottom) / 2, w, h))
    }

    @Test
    fun `reset progress asks a grown-up first then erases stars and the Endless best and says so - issue 180`() {
        val p = Progress(mapOf("1-1" to 3), endlessBest = 50)
        val m = Menu(Content.default, p)
        m.tapButton("settings")
        m.tapButton("tab:data")
        val settings = m.screen
        m.tapButton("set:reset")
        val gate = m.screen as Screen.ParentGate
        assertEquals(ParentGate.For.ERASE, gate.gateFor)
        assertEquals(settings, gate.back)
        assertEquals("nothing erased yet", 3, p.starsFor("1-1"))

        // Back, or a wrong answer, erases nothing; a wrong one says so on the row.
        m.tapButton("back")
        assertEquals(settings, m.screen)
        m.tapButton("set:reset")
        m.answerGate(right = false)
        assertEquals(settings, m.screen)
        assertEquals(3, p.starsFor("1-1"))
        assertEquals(Menu.NOT_ERASED, m.label("set:reset"))
        assertFalse(m.takeErased())

        m.tapButton("set:reset")
        m.answerGate()
        assertEquals(settings, m.screen)
        assertEquals(0, p.totalStars())
        assertEquals(0, p.endlessBest)
        assertTrue("the view is told once (it saves and forgets ghosts)", m.takeErased())
        assertFalse(m.takeErased())
        assertEquals("a note that it happened", Menu.ERASED, m.label("set:reset"))
        m.tapButton("back")
        m.tapButton("settings")
        m.tapButton("tab:data")
        assertEquals("the note is gone once Settings is left", "RESET PROGRESS", m.label("set:reset"))
    }

    @Test
    fun `reset progress keeps the once-ever Full Flight offer as shown - owner decision 2026-12-04 DESIGN`() {
        val p = Progress(mapOf("1-1" to 3))
        val m = Menu(Content.default, p)
        m.bossPaywallShown = true
        m.tapButton("settings")
        m.tapButton("tab:data")
        m.tapButton("set:reset")
        m.answerGate()
        assertEquals("erased", 0, p.totalStars())
        assertTrue("fewer offers is the kid-safe choice: it isn't shown again", m.bossPaywallShown)
    }

    @Test
    fun `a double tap on RESET PROGRESS erases nothing - issue 180`() {
        val p = Progress(mapOf("1-1" to 3), endlessBest = 50)
        val m = Menu(Content.default, p)
        m.tapButton("settings")
        m.tapButton("tab:data")
        val b = m.buttons(w, h).single { it.id == "set:reset" }
        m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)
        m.tick(4)
        m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h)
        assertEquals(3, p.starsFor("1-1"))
        assertEquals(50, p.endlessBest)
        assertFalse(m.takeErased())
    }

    @Test
    fun `reset progress starts over like a first launch - the tutorial is armed and the map opens on Training - issue 201`() {
        val p = Progress(mapOf("1-1" to 3, "1-2" to 2))
        val m = Menu(Content.default, p, Settings(tutorialDone = true, music = false))
        m.press("play")
        assertNotEquals("before: the map opens past Training", Screen.WorldMap(0), m.screen)
        m.back()
        m.tapButton("settings")
        m.tapButton("tab:data")
        m.tapButton("set:reset")
        m.answerGate()
        assertFalse("the tutorial runs again", m.settings.tutorialDone)
        assertFalse("other settings are kept", m.settings.music)
        m.tapButton("back")
        m.press("play")
        assertEquals("PLAY opens on Training, where 0-1 is", Screen.WorldMap(0), m.screen)
    }
}
