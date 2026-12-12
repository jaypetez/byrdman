package com.jaypetez.byrdman.audio

import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlin.test.Test

class SoundMapTest {
    /** Events that make no sound on purpose (too frequent, or the event itself is silent). */
    private val silent = setOf(
        GameEvent.STARTED, GameEvent.LANDED, GameEvent.RESPAWNED,
        GameEvent.ROCK_FALL, GameEvent.SHOT, GameEvent.DIVE, GameEvent.DISMOUNT,
    )

    @Test
    fun `power-ups sound as they start and as they run out each start unlike the other`() {
        val mega = SoundMap.EVENT_SOUNDS.getValue(GameEvent.MEGA)
        val rocket = SoundMap.EVENT_SOUNDS.getValue(GameEvent.ROCKET)
        val end = SoundMap.EVENT_SOUNDS.getValue(GameEvent.POWER_END)
        assertEquals("magnet, mega, rocket and the end each sound different", 4, setOf(mega, rocket, end, SoundMap.EVENT_SOUNDS.getValue(GameEvent.MAGNET)).size)
        assertTrue(mega in SoundMap.ALL_SFX && rocket in SoundMap.ALL_SFX && end in SoundMap.ALL_SFX)
        assertEquals(listOf(rocket, end), SoundMap.sfxFor(listOf(GameEvent.ROCKET, GameEvent.POWER_END), Phase.RUNNING))
        // Running out is its own cue: not a move's (the slide), not any pickup's; a magnet's end sounds the same.
        assertEquals(end, SoundMap.EVENT_SOUNDS.getValue(GameEvent.MAGNET_END))
        val moves = listOf(GameEvent.SLIDE, GameEvent.JUMP, GameEvent.DOUBLE_JUMP, GameEvent.THROW, GameEvent.COIN, GameEvent.SEEDS, GameEvent.SHIELD, GameEvent.RAPID, GameEvent.HEART, GameEvent.BOOST)
        for (e in moves) assertTrue("$e doesn't share the run-out cue", SoundMap.EVENT_SOUNDS[e] != end)
    }

    @Test
    fun `every game event either has a sound or is silent on purpose`() {
        for (e in GameEvent.entries) {
            assertTrue("$e is mapped or listed as silent", e in SoundMap.EVENT_SOUNDS || e in silent)
            assertTrue("$e is not both", !(e in SoundMap.EVENT_SOUNDS && e in silent))
        }
    }

    @Test
    fun `the events the roadmap names each have their own sound`() {
        val named = listOf(
            GameEvent.JUMP, GameEvent.DOUBLE_JUMP, GameEvent.COIN, GameEvent.BIG_COIN, GameEvent.SEEDS,
            GameEvent.HURT, GameEvent.DIED, GameEvent.SLIDE, GameEvent.THROW, GameEvent.DEFEAT,
            GameEvent.SPRING, GameEvent.BOOST, GameEvent.SHIELD, GameEvent.MAGNET, GameEvent.RAPID,
            GameEvent.HEART, GameEvent.SHIELD_BREAK, GameEvent.CHECKPOINT, GameEvent.CRUMBLE,
            GameEvent.BOSS_START, GameEvent.BOSS_HIT, GameEvent.BOSS_DEFEATED, GameEvent.FINISHED,
        )
        val ids = named.map { SoundMap.EVENT_SOUNDS.getValue(it) }
        assertEquals("no two share a sound", ids.size, ids.toSet().size)
        assertEquals(SoundMap.STAGE_CLEAR, SoundMap.EVENT_SOUNDS[GameEvent.FINISHED])
    }

    @Test
    fun `a tick's events play each sound once and a death plays alone`() {
        assertEquals(emptyList<String>(), SoundMap.sfxFor(emptyList(), Phase.RUNNING))
        assertEquals(listOf("coin", "jump"), SoundMap.sfxFor(listOf(GameEvent.COIN, GameEvent.COIN, GameEvent.JUMP, GameEvent.LANDED), Phase.RUNNING))
        assertEquals(listOf("death"), SoundMap.sfxFor(listOf(GameEvent.DIED), Phase.RESPAWNING))
        // The last heart lost: the death, not the hit as well. In Endless the game-over jingle alone.
        assertEquals(listOf("death"), SoundMap.sfxFor(listOf(GameEvent.HURT, GameEvent.DIED), Phase.RESPAWNING))
        assertEquals(listOf(SoundMap.GAME_OVER), SoundMap.sfxFor(listOf(GameEvent.HURT, GameEvent.DIED), Phase.GAME_OVER))
        assertEquals(listOf(SoundMap.GAME_OVER), SoundMap.sfxFor(listOf(GameEvent.DIED), Phase.GAME_OVER))
        assertEquals(listOf("hurt"), SoundMap.sfxFor(listOf(GameEvent.HURT), Phase.RUNNING))
        assertEquals(listOf(SoundMap.STAGE_CLEAR), SoundMap.sfxFor(listOf(GameEvent.FINISHED), Phase.RUNNING))
        assertEquals(emptyList<String>(), SoundMap.sfxFor(listOf(GameEvent.SHOT, GameEvent.DIVE), Phase.RUNNING))
    }

    @Test
    fun `the Moon plays sounds the game already has`() {
        assertEquals(listOf("spring"), SoundMap.sfxFor(listOf(GameEvent.FUEL), Phase.RUNNING))
        assertEquals(listOf("break"), SoundMap.sfxFor(listOf(GameEvent.METEOR), Phase.RUNNING))
        // No new effect files: every Moon sound is one an older event already plays.
        val older = SoundMap.EVENT_SOUNDS.filterKeys { it.ordinal < GameEvent.FUEL.ordinal }.values.toSet()
        for (e in listOf(GameEvent.FUEL, GameEvent.METEOR)) assertTrue("$e", SoundMap.EVENT_SOUNDS.getValue(e) in older)
    }

    @Test
    fun `the Clockwork Tower plays sounds the game already has`() {
        assertEquals(listOf("checkpoint"), SoundMap.sfxFor(listOf(GameEvent.BELL), Phase.RUNNING))
        assertEquals(listOf("boss_hit", "boss_start"), SoundMap.sfxFor(listOf(GameEvent.BOSS_HIT, GameEvent.BOSS_PHASE), Phase.RUNNING))
        // No new effect files: every Clockwork sound is one an older event already plays.
        val older = SoundMap.EVENT_SOUNDS.filterKeys { it.ordinal < GameEvent.BELL.ordinal }.values.toSet()
        for (e in listOf(GameEvent.BELL, GameEvent.BOSS_PHASE)) assertTrue("$e", SoundMap.EVENT_SOUNDS.getValue(e) in older)
    }

    @Test
    fun `the Crow King's fight has its own track its last phase another kept through a respawn in it and a retry is the stage's`() {
        fun stage(id: String, boss: Boolean = false) = SoundMap.musicFor(Screen.Playing(id), Mode.STAGE, id, boss, Phase.RUNNING)
        assertEquals(Track.CLOCKWORK, stage("10-1"))
        assertEquals(Track.CLOCKWORK, stage("10-4"))
        assertEquals("before the Crow King wakes, the tower's own track", Track.CLOCKWORK, stage("10-5"))
        assertEquals("phases 1 and 2", Track.BOSS_KING, stage("10-5", boss = true))
        assertEquals("phase 3", Track.BOSS_KING_FINAL, SoundMap.musicFor(Screen.Playing("10-5"), Mode.STAGE, "10-5", true, Phase.RUNNING, finalPhase = true))
        assertEquals("phase 3, between a death and his waking again", Track.BOSS_KING_FINAL, SoundMap.musicFor(Screen.Playing("10-5"), Mode.STAGE, "10-5", false, Phase.RESPAWNING, finalPhase = true))
        // From a real game: the phase reached decides it. The fight is played by the autopilot up to the phase-3 stagger.
        val g = com.jaypetez.byrdman.core.Game.practice("10-5", 2)
        val bot = com.jaypetez.byrdman.core.Autopilot()
        var n = 0
        while (g.phaseReached < 2 && n++ < 60 * 120) {
            g.step(bot.decide(g))
            if (g.phaseReached < 2) assertTrue("${SoundMap.musicFor(null, g)} before phase 3", SoundMap.musicFor(null, g) != Track.BOSS_KING_FINAL)
        }
        assertTrue("the autopilot reached phase 3", g.phaseReached == 2)
        assertTrue("the stagger into phase 3 began", g.bossStaggering)
        assertEquals("the phase-3 track takes over at its stagger", Track.BOSS_KING_FINAL, SoundMap.musicFor(null, g))
        // A death in phase 3 (standing still under his attacks) keeps it: while respawning, and on the walk
        // back until he wakes again (he waits at his spot again, the fight's phase back to 0).
        n = 0
        while (g.phase != Phase.RESPAWNING && n++ < 60 * 120) g.step(com.jaypetez.byrdman.core.Input.NONE)
        assertEquals("he died in phase 3", Phase.RESPAWNING, g.phase)
        var respawning = 0
        var walking = 0
        n = 0
        while ((g.phase == Phase.RESPAWNING || g.boss == null) && n++ < 60 * 60) {
            if (g.phase == Phase.RESPAWNING) respawning++ else walking++
            assertEquals("after a death in phase 3, ${g.phase}, boss ${g.boss != null}", Track.BOSS_KING_FINAL, SoundMap.musicFor(null, g))
            g.step(com.jaypetez.byrdman.core.Input.NONE)
        }
        assertTrue("checked $respawning ticks respawning and $walking walking back", respawning > 0 && walking > 0)
        // A retry is a new run: the stage's track until he wakes, then phases 1-2's.
        val retry = com.jaypetez.byrdman.core.Game.practice("10-5", 2)
        assertEquals(Track.CLOCKWORK, SoundMap.musicFor(null, retry))
    }

    @Test
    fun `the coral reef plays sounds the game already has`() {
        assertEquals(listOf("slide"), SoundMap.sfxFor(listOf(GameEvent.SPLASH), Phase.RUNNING))
        assertEquals(listOf("jump"), SoundMap.sfxFor(listOf(GameEvent.SWIM), Phase.RUNNING))
        assertEquals(listOf("double_jump"), SoundMap.sfxFor(listOf(GameEvent.AIR_BUBBLE), Phase.RUNNING))
        // No new effect files: every reef sound is one an older event already plays.
        val older = SoundMap.EVENT_SOUNDS.filterKeys { it.ordinal < GameEvent.SPLASH.ordinal }.values.toSet()
        for (e in listOf(GameEvent.SPLASH, GameEvent.SWIM, GameEvent.AIR_BUBBLE)) assertTrue("$e", SoundMap.EVENT_SOUNDS.getValue(e) in older)
    }

    @Test
    fun `menus play the title track`() {
        val result = StageResult("1-1", ticks = 1, coins = 0, bigCoins = 0, totalBigCoins = 0, heartsLost = 0, deaths = 0, score = 10)
        for (s in listOf(Screen.Title, Screen.WorldMap(1), Screen.WorldMap(2), Screen.Settings("audio", Screen.Title))) {
            assertEquals("$s", Track.TITLE, SoundMap.musicFor(s, Mode.STAGE, "2-1", bossFight = false, phase = Phase.RUNNING))
        }
        // The results screen is quiet, so the stage-clear jingle is heard on its own.
        assertEquals(null, SoundMap.musicFor(Screen.Results(result, true), Mode.STAGE, "2-1", false, Phase.FINISHED))
        // Settings opened from a paused stage keep that stage's music, boss fight included.
        assertEquals(Track.FOREST, SoundMap.musicFor(Screen.Settings("audio", Screen.Playing("2-1", paused = true)), Mode.STAGE, "2-1", false, Phase.RUNNING))
        assertEquals(Track.BOSS, SoundMap.musicFor(Screen.Settings("audio", Screen.Playing("2-5", paused = true)), Mode.STAGE, "2-5", true, Phase.RUNNING))
    }

    @Test
    fun `a stage plays its world's track and the boss track while a boss is fought`() {
        fun stage(id: String, boss: Boolean = false) = SoundMap.musicFor(Screen.Playing(id), Mode.STAGE, id, boss, Phase.RUNNING)
        assertEquals(Track.MEADOW, stage("0-1"))
        assertEquals(Track.MEADOW, stage("1-3"))
        assertEquals(Track.FOREST, stage("2-1"))
        assertEquals(Track.SNOW, stage("3-2"))
        assertEquals("the hawk fight has the boss track", Track.BOSS, stage("3-5", boss = true))
        assertEquals(Track.DESERT, stage("4-1"))
        assertEquals("before the vulture wakes, the desert's own track", Track.DESERT, stage("4-5"))
        assertEquals("the vulture fight has the boss track", Track.BOSS, stage("4-5", boss = true))
        assertEquals(Track.VOLCANO, stage("5-1"))
        assertEquals(Track.VOLCANO, stage("5-3"))
        assertEquals("before the phoenix wakes, the volcano's own track", Track.VOLCANO, stage("5-5"))
        assertEquals(Track.SKY, stage("6-1"))
        assertEquals(Track.SKY, stage("6-4"))
        assertEquals("before the eagle wakes, the sky's own track", Track.SKY, stage("6-5"))
        assertEquals("the storm eagle fight has the boss track", Track.BOSS, stage("6-5", boss = true))
        assertEquals("the phoenix fight has the boss track", Track.BOSS, stage("5-5", boss = true))
        assertEquals(Track.NIGHT, stage("7-1"))
        assertEquals(Track.NIGHT, stage("7-4"))
        assertEquals("before the bat wakes, the night city's own track", Track.NIGHT, stage("7-5"))
        assertEquals("the bat has its own track", Track.BOSS_BAT, stage("7-5", boss = true))
        assertEquals(Track.REEF, stage("8-1"))
        assertEquals(Track.REEF, stage("8-3"))
        assertEquals("before the crab wakes, the reef's own track", Track.REEF, stage("8-5"))
        assertEquals("the crab fight has the shared boss track", Track.BOSS, stage("8-5", boss = true))
        // The Moon (batch 38): its own track, and the UFO's own fight.
        assertEquals(Track.MOON, stage("9-1"))
        assertEquals(Track.MOON, stage("9-4"))
        assertEquals("before the UFO wakes, the Moon's own track", Track.MOON, stage("9-5"))
        assertEquals("the UFO fight has its own track", Track.BOSS_UFO, stage("9-5", boss = true))
        assertEquals(Track.BOSS, stage("1-4", boss = true))
        assertEquals(Track.BOSS, stage("2-4", boss = true))
        assertEquals("paused keeps the stage's track", Track.FOREST, SoundMap.musicFor(Screen.Playing("2-2", paused = true), Mode.STAGE, "2-2", false, Phase.RUNNING))
        assertEquals("no menus: the game alone", Track.FOREST, SoundMap.musicFor(null, Mode.STAGE, "2-2", false, Phase.READY))
    }

    @Test
    fun `Endless has its own track and goes quiet when the run is over`() {
        assertEquals(Track.ENDLESS, SoundMap.musicFor(Screen.Playing(null), Mode.ENDLESS, "endless", false, Phase.RUNNING))
        assertNull(SoundMap.musicFor(Screen.Playing(null), Mode.ENDLESS, "endless", false, Phase.GAME_OVER))
    }

    @Test
    fun `music follows a real game`() {
        assertEquals(Track.ENDLESS, SoundMap.musicFor(Screen.Playing(null), Game.endless(1)))
        assertEquals(Track.MEADOW, SoundMap.musicFor(Screen.Playing("1-1"), Game.stage("1-1")))
        assertEquals(Track.FOREST, SoundMap.musicFor(Screen.Playing("2-1"), Game.stage("2-1")))
        assertEquals(Track.TITLE, SoundMap.musicFor(Screen.Title, Game.stage("2-1")))
    }

    @Test
    fun `volumes follow the settings and are zero when off or quieted by silent mode`() {
        val d = Settings()
        assertEquals(0.8f, SoundMap.musicVolume(d, phoneSilent = false), 1e-6f)
        assertEquals(1f, SoundMap.sfxVolume(d, phoneSilent = false), 1e-6f)
        for (v in Settings.VOLUMES) {
            assertEquals(v / 100f, SoundMap.musicVolume(d.copy(musicVolume = v), false), 1e-6f)
            assertEquals(v / 100f, SoundMap.sfxVolume(d.copy(sfxVolume = v), false), 1e-6f)
        }
        assertEquals(0f, SoundMap.musicVolume(d.copy(music = false), false), 0f)
        assertEquals("effects stay on", 1f, SoundMap.sfxVolume(d.copy(music = false), false), 0f)
        assertEquals(0f, SoundMap.sfxVolume(d.copy(sfx = false), false), 0f)
        assertEquals("music stays on", 0.8f, SoundMap.musicVolume(d.copy(sfx = false), false), 1e-6f)
        // Silent phone: quiet only when the setting asks for it.
        val quiet = d.copy(quietOnSilent = true)
        assertEquals(0f, SoundMap.musicVolume(quiet, phoneSilent = true), 0f)
        assertEquals(0f, SoundMap.sfxVolume(quiet, phoneSilent = true), 0f)
        val loud = d.copy(quietOnSilent = false)
        assertEquals(0.8f, SoundMap.musicVolume(loud, phoneSilent = true), 1e-6f)
        assertEquals(1f, SoundMap.sfxVolume(loud, phoneSilent = true), 1e-6f)
        assertEquals("off beats everything", 0f, SoundMap.musicVolume(loud.copy(music = false), phoneSilent = true), 0f)
    }

    @Test
    fun `by default a phone on vibrate or silent still plays at the media volume - 212`() {
        // The owner's call (#212): game sound follows the media volume; QUIET ON SILENT is opt-in.
        val d = Settings()
        assertEquals(0.8f, SoundMap.musicVolume(d, phoneSilent = true), 1e-6f)
        assertEquals(1f, SoundMap.sfxVolume(d, phoneSilent = true), 1e-6f)
    }

    @Test
    fun `an Iron run over sounds like an Endless one - jingle then quiet - 228`() {
        // The death that ends an Iron run plays the game-over jingle alone, and the music stops.
        assertEquals(listOf(SoundMap.GAME_OVER), SoundMap.sfxFor(listOf(GameEvent.HURT, GameEvent.DIED), Phase.GAME_OVER))
        assertNull(SoundMap.musicFor(Screen.Playing("3-2", iron = true), Mode.STAGE, "3-2", false, Phase.GAME_OVER))
        assertNull("a boss stage too", SoundMap.musicFor(Screen.Playing("3-5", iron = true), Mode.STAGE, "3-5", true, Phase.GAME_OVER))
        // A Zen death respawns: the death effect, not the run-over jingle.
        assertEquals(listOf("death"), SoundMap.sfxFor(listOf(GameEvent.DIED), Phase.RESPAWNING))
    }

    @Test
    fun `rides play sounds the game already has`() {
        assertEquals(listOf("boost"), SoundMap.sfxFor(listOf(GameEvent.MOUNT), Phase.RUNNING))
        assertEquals(listOf("double_jump"), SoundMap.sfxFor(listOf(GameEvent.FLIP), Phase.RUNNING))
        assertEquals(listOf("coin"), SoundMap.sfxFor(listOf(GameEvent.TRICK, GameEvent.LANDED), Phase.RUNNING))
        assertEquals(listOf("slide"), SoundMap.sfxFor(listOf(GameEvent.DODGE), Phase.RUNNING))
        assertEquals("stepping off is a landing: quiet", emptyList<String>(), SoundMap.sfxFor(listOf(GameEvent.DISMOUNT), Phase.RUNNING))
        // No new assets: every ride sound is one an older event already plays.
        val older = SoundMap.EVENT_SOUNDS.filterKeys { it.ordinal < GameEvent.MOUNT.ordinal }.values.toSet()
        for (e in listOf(GameEvent.MOUNT, GameEvent.FLIP, GameEvent.TRICK, GameEvent.DODGE)) assertTrue("$e", SoundMap.EVENT_SOUNDS.getValue(e) in older)
    }

    @Test
    fun `the effects come out as the set they were worked out with gave them - 61`() {
        // The old way: a set kept in order of first sound, the hit's dropped on a death, and a run's end the jingle alone.
        fun viaSet(events: List<GameEvent>, phase: Phase): List<String> {
            if (events.isEmpty()) return emptyList()
            val out = LinkedHashSet<String>()
            for (e in events) SoundMap.EVENT_SOUNDS[e]?.let(out::add)
            if (GameEvent.DIED in events) {
                out -= SoundMap.EVENT_SOUNDS.getValue(GameEvent.HURT)
                if (phase == Phase.GAME_OVER) {
                    out -= SoundMap.EVENT_SOUNDS.getValue(GameEvent.DIED)
                    out += SoundMap.GAME_OVER
                }
            }
            return out.toList()
        }
        val r = kotlin.random.Random(61)
        val all = GameEvent.entries
        val into = ArrayList<String>()
        for (n in 0 until 3000) {
            val events = List(r.nextInt(0, 7)) { all[r.nextInt(all.size)] }
            for (phase in Phase.entries) {
                val want = viaSet(events, phase)
                assertEquals("$events $phase", want, SoundMap.sfxFor(events, phase))
                into += "left over"
                SoundMap.sfxInto(events, phase, into)
                assertEquals("$events $phase, into a list", want, into)
            }
        }
    }
}
