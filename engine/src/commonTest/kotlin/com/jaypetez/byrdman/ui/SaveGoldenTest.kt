package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.core.Replay
import com.jaypetez.byrdman.core.ResumePoint
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * Save-format goldens (issue #29, R3: the encoders move to a shared `:engine` module and must
 * write exactly what they write now). Each test encodes a fixed state ([SaveFixtures]) and compares
 * it with text captured from main before the move, then reads that text back. The "Play build"
 * tests read lines in the format the builds on Play write: Progress version 16 is 1.0.0,
 * version 17 is 1.0.1 (both uploaded to Play; 17 is today's main); Settings version 4 and the
 * grown-up check's and ghosts' formats are the same in both. Those lines are not copied from a
 * phone: each is made by hand from the encoders at that version (see each test).
 *
 * The goldens are literals, captured once by running the encoders: never compute them here. A
 * golden that fails means a save format changed: that needs a version bump and a migration test,
 * not a new golden. Two exceptions come from `:core`'s level content and physics, not the
 * encoders: the `r.` keys' par and stamp (`863/cfa63a3e`) and the `fe.` keys' stamps
 * (`@d9212503`). A change to the levels or remix pieces moves those; then re-capture them (the
 * saved values are re-checked against the content when read), with no version bump.
 *
 * No `java.*` here: it is in `commonTest` with the encoders (R3), so it runs on the iOS simulator too.
 * [ghostKeys] took a `java.time.LocalDate` until R3 moved [GhostStore] to `kotlinx-datetime`.
 */
class SaveGoldenTest {

    // ---- Progress (SharedPreferences `byrdman`, key `progress`) ----

    /** [SaveFixtures.richProgress] as `Progress.encode` writes it (save version 17). */
    private val progressGolden = listOf(
        "v=17", "endless=1234", "endless.pu=4321",
        "0-1=1", "0-3=2", "1-1=3", "1-2=3", "1-3=2", "10-1=2", "10-5=3", "2-3=3", "4-5=1",
        "iron=1-1,2-3", "time=1-1,2-3",
        "wallet=1234", "ach=181", "mseq=4", "pool=59", "mseed=633000", "mroll=20792",
        "m0=0", "mp0=2", "m1=28", "mp1=0", "m2=2", "mp2=1",
        "s.earned=37", "s.runs=74", "s.stages=111", "s.jumps=148", "s.doubles=185", "s.slides=222", "s.throws=259",
        "s.coins=296", "s.big=333", "s.defeats=370", "s.bosses=407", "s.deaths=444", "s.checkpoints=481",
        "s.powerups=518", "s.dist=555", "s.ticks=592", "s.missions=629", "s.dailies=666", "s.feathers=703",
        "skins=classic,robin,raven", "hats=none,cap,crown", "skin=goldbyrd", "hat=crown",
        "d.last=20797", "d.streak=1", "d.top=2", "d.bday=20797", "d.best=3000", "d.paid=20790,20791,20797",
        "r.5=5400/2600/5_123_482913/863/cfa63a3e", "r.10=9900/4100/10_10_77/2715/b72183cd",
        "ev.summer.2026=30,40,2000", "ev.halloween.2026=150,15,3", "ev.winter.2026=750,0,2", "ev.hats=shades,witch", "ev.latest=winter.2026",
        "up.magnet=1", "up.mega=2", "up.rocket=3",
        "fe.1-1=31,5,0@d9212503", "fe.2-3=18,0,0@c38e7e6",
        "birds=standard,hopper,glider", "bird=glider",
        "bn.1=121", "bn.3=126", "bd.1=20790/20790", "bd.3=20792/20791,20792",
        "credits=1",
        "run=2-3,2,412,24,1,0,1,3,1,5,1,4.9.12,31,,3104",
    ).joinToString(";")

    /** A new player's save (nothing done yet). */
    private val emptyProgressGolden = "v=17;endless=0;endless.pu=0;iron=;time=;wallet=0;ach=0;mseq=3;pool=59;" +
        "m0=0;mp0=0;m1=1;mp1=0;m2=2;mp2=0;s.earned=0;s.runs=0;s.stages=0;s.jumps=0;s.doubles=0;s.slides=0;" +
        "s.throws=0;s.coins=0;s.big=0;s.defeats=0;s.bosses=0;s.deaths=0;s.checkpoints=0;s.powerups=0;s.dist=0;" +
        "s.ticks=0;s.missions=0;s.dailies=0;s.feathers=0;skins=classic;hats=none;skin=classic;hat=none;d.last=-1;" +
        "d.streak=0;d.top=0;d.bday=-1;d.best=0;d.paid=;ev.hats=;up.magnet=0;up.mega=0;up.rocket=0;birds=standard;bird=standard"

    @Test
    fun `progress encodes a rich state exactly as before`() {
        assertEquals(17, Progress.VERSION)
        assertEquals(progressGolden, SaveFixtures.richProgress().encode())
    }

    @Test
    fun `progress encodes a new player's save exactly as before`() {
        assertEquals(emptyProgressGolden, Progress().encode())
        assertEquals(emptyProgressGolden, Progress.decode(emptyProgressGolden).encode())
    }

    @Test
    fun `progress golden reads back to the same state`() {
        val p = Progress.decode(progressGolden)
        assertEquals(progressGolden, p.encode())
        assertRich(p)
    }

    /** Each part of the line, from its own record: a failure here names the encoder that changed. */
    @Test
    fun `each progress record encodes exactly as before`() {
        val p = SaveFixtures.richProgress()
        assertEquals(listOf("birds=standard,hopper,glider", "bird=glider"), p.birds.encode())
        assertEquals(listOf("ev.summer.2026=30,40,2000", "ev.halloween.2026=150,15,3", "ev.winter.2026=750,0,2", "ev.hats=shades,witch", "ev.latest=winter.2026"), p.events.encode())
        assertEquals(listOf("r.5=5400/2600/5_123_482913/863/cfa63a3e", "r.10=9900/4100/10_10_77/2715/b72183cd"), p.remix.encode())
        assertEquals(listOf("fe.1-1=31,5,0@d9212503", "fe.2-3=18,0,0@c38e7e6"), p.feathers.encode())
        assertEquals(listOf("bn.1=121", "bn.3=126", "bd.1=20790/20790", "bd.3=20792/20791,20792"), p.bonus.encode())
        assertEquals(listOf("d.last=20797", "d.streak=1", "d.top=2", "d.bday=20797", "d.best=3000", "d.paid=20790,20791,20797"), p.daily.encode())
        assertEquals(listOf("up.magnet=1", "up.mega=2", "up.rocket=3"), p.upgrades.encode())
        assertEquals(listOf("skins=classic,robin,raven", "hats=none,cap,crown", "skin=goldbyrd", "hat=crown"), p.wardrobe.encode())
        assertEquals("2-3,2,412,24,1,0,1,3,1,5,1,4.9.12,31,,3104", p.resume!!.encode())
        assertEquals(
            listOf("wallet=1234", "ach=181", "mseq=4", "pool=59", "mseed=633000", "mroll=20792", "m0=0", "mp0=2", "m1=28", "mp1=0", "m2=2", "mp2=1"),
            p.goals.encode().take(12),
        )
    }

    /**
     * `ev.floor` (event-years forgotten to keep the save small) is set only by trimming past
     * [EventRecord.MEMORY] event-years, so it is pinned from a saved line: where it goes (after
     * `ev.hats`, before `ev.latest`), and that progress at or before it is dropped when read.
     */
    @Test
    fun `event floor encodes exactly as before`() {
        val line = emptyProgressGolden.replace(
            "ev.hats=;",
            "ev.halloween.2026=150,15,3;ev.winter.2026=750,0,2;ev.hats=witch;ev.floor=halloween.2026;ev.latest=winter.2026;",
        )
        val p = Progress.decode(line)
        assertEquals(listOf("ev.winter.2026=750,0,2", "ev.hats=witch", "ev.floor=halloween.2026", "ev.latest=winter.2026"), p.events.encode())
        assertEquals(line.replace("ev.halloween.2026=150,15,3;", ""), p.encode())
    }

    /** What [SaveFixtures.richProgress] holds, field by field. */
    private fun assertRich(p: Progress) {
        assertEquals(
            mapOf("0-1" to 1, "0-3" to 2, "1-1" to 3, "1-2" to 3, "1-3" to 2, "10-1" to 2, "10-5" to 3, "2-3" to 3, "4-5" to 1),
            p.stars,
        )
        assertEquals(setOf("1-1", "2-3"), p.ironBadges)
        assertEquals(setOf("1-1", "2-3"), p.timeStars)
        assertEquals(1234, p.endlessBest)
        assertEquals(4321, p.endlessPowerBest)
        assertTrue(p.goldEarned())
        assertTrue(p.creditsPaid)
        val g = p.goals
        assertEquals(1234, g.wallet)
        assertEquals(181L, g.achievements)
        assertEquals(633_000L, g.dealSeed)
        assertEquals(20792L, g.rerollDay)
        assertEquals(listOf(0 to 2, 28 to 0, 2 to 1), g.missions.map { it.seq to it.progress })
        for ((i, stat) in Stat.entries.withIndex()) assertEquals(stat.key, (i + 1) * 37L, g[stat])
        assertEquals(Outfit("goldbyrd", "crown"), p.wardrobe.outfit)
        assertTrue(p.wardrobe.owns(ShopKind.SKIN, "robin") && p.wardrobe.owns(ShopKind.SKIN, "raven"))
        assertFalse(p.wardrobe.owns(ShopKind.SKIN, "bluebird"))
        assertTrue(p.wardrobe.owns(ShopKind.HAT, "cap") && p.wardrobe.owns(ShopKind.HAT, "crown"))
        assertEquals(20797L, p.daily.lastDay)
        assertEquals(1, p.daily.streak)
        assertEquals(2, p.daily.longest)
        assertEquals(3000, p.daily.bestOn(20797))
        assertEquals(2600, p.remix.best(5)!!.score)
        assertEquals(9900, p.remix.best(10)!!.ticks)
        val halloween = EventKey(SeasonEvent.HALLOWEEN, 2026)
        val winter = EventKey(SeasonEvent.WINTER, 2026)
        assertEquals(3, p.events.doneCount(halloween))
        assertEquals(3, p.events.doneCount(EventKey(SeasonEvent.SUMMER, 2026)))
        assertEquals(listOf(750, 0, 2), (0..2).map { p.events.progress(winter, it) })
        assertEquals(setOf("shades", "witch"), p.events.hats)
        assertEquals(winter, p.events.latest)
        assertEquals(listOf(1, 2, 3), Upgrade.entries.map { p.upgrades.level(it) })
        assertEquals(31, p.feathers.mask("1-1", 1))
        assertEquals(5, p.feathers.mask("1-1", 2))
        assertEquals(18, p.feathers.mask("2-3", 1))
        assertTrue(p.birds.owns(Bird.HOPPER) && p.birds.owns(Bird.GLIDER))
        assertFalse(p.birds.owns(Bird.DASHER))
        assertEquals(Bird.GLIDER, p.birds.chosen)
        assertEquals(121, p.bonus.best(1))
        assertEquals(126, p.bonus.best(3))
        assertEquals(setOf(20791L, 20792L), p.bonus.paidDays(3))
        assertEquals(20792L, p.bonus.lastFullDay(3))
        assertEquals(
            ResumePoint("2-3", 2, 412, 24, 1, 0, 1, 3, 1, 5, true, listOf(4, 9, 12), listOf(31), emptyList(), 3104),
            p.resume,
        )
    }

    /**
     * A save in the format 1.0.1 writes (save version 17, today's main): the rich golden, which is
     * today's encoder output, plus `run.m=5`, which 1.0.1 writes when missions were handed out
     * during the run on hold (#292).
     */
    @Test
    fun `progress written by the 1_0_1 build - version 17 - loads unchanged`() {
        val p = Progress.decode("$progressGolden;run.m=5")
        assertRich(p)
        assertEquals(5, p.goals.dealtOnHold)
        // `run.m` is written from the run being followed, not from what was read: with no game yet the line has none.
        assertEquals(progressGolden, p.encode())
    }

    /**
     * A save in the format 1.0.0 writes (save version 16). Made by hand, not copied from a phone:
     * today's key order with `v=16` and none of version 17's keys (`run.m`, the only 16 to 17
     * change, see [Progress.VERSION]). A mid-game player with a run on hold.
     */
    private val playV16 = listOf(
        "v=16", "endless=0", "endless.pu=880",
        "0-1=3", "0-2=3", "0-3=2", "1-1=3", "1-2=2", "1-3=1",
        "iron=1-1", "time=",
        "wallet=415", "ach=3", "mseq=7", "pool=59", "mseed=20790",
        "m0=5", "mp0=12", "m1=3", "mp1=1", "m2=6", "mp2=0",
        "s.earned=640", "s.runs=31", "s.stages=12", "s.jumps=1502", "s.doubles=210", "s.slides=88", "s.throws=45",
        "s.coins=702", "s.big=17", "s.defeats=40", "s.bosses=1", "s.deaths=9", "s.checkpoints=33",
        "s.powerups=6", "s.dist=5120", "s.ticks=91000", "s.missions=4", "s.dailies=2", "s.feathers=3",
        "skins=classic,robin", "hats=none,cap", "skin=robin", "hat=cap",
        "d.last=20791", "d.streak=2", "d.top=2", "d.bday=20791", "d.best=1500", "d.paid=20790,20791",
        "ev.hats=", "up.magnet=1", "up.mega=0", "up.rocket=0",
        "fe.1-1=7,0,0@d9212503",
        "birds=standard", "bird=standard",
        "run=1-3,1,300,12,0,1,0,2,0,0,0,3.5,,,1450",
    ).joinToString(";")

    @Test
    fun `progress written by the 1_0_0 build - version 16 - loads unchanged`() {
        val p = Progress.decode(playV16)
        assertEquals(mapOf("0-1" to 3, "0-2" to 3, "0-3" to 2, "1-1" to 3, "1-2" to 2, "1-3" to 1), p.stars)
        assertEquals(setOf("1-1"), p.ironBadges)
        assertEquals(emptySet<String>(), p.timeStars)
        assertEquals(0, p.endlessBest)
        assertEquals(880, p.endlessPowerBest)
        assertEquals(415, p.goals.wallet)
        assertEquals(3L, p.goals.achievements)
        assertEquals(20790L, p.goals.dealSeed)
        assertEquals(listOf(5 to 12, 3 to 1, 6 to 0), p.goals.missions.map { it.seq to it.progress })
        assertEquals(1502L, p.goals[Stat.JUMPS])
        assertEquals(91000L, p.goals[Stat.TICKS])
        assertEquals(Outfit("robin", "cap"), p.wardrobe.outfit)
        assertEquals(2, p.daily.streak)
        assertEquals(1500, p.daily.bestOn(20791))
        assertEquals(listOf(1, 0, 0), Upgrade.entries.map { p.upgrades.level(it) })
        assertEquals(7, p.feathers.mask("1-1", 1))
        assertEquals(Bird.STANDARD, p.birds.chosen)
        assertFalse(p.creditsPaid)
        assertEquals(ResumePoint("1-3", 1, 300, 12, 0, 1, 0, 2, 0, 0, false, listOf(3, 5), emptyList(), emptyList(), 1450), p.resume)
        // Nothing held back from the run on hold (version 17's `run.m` is new).
        assertEquals(0, p.goals.dealtOnHold)
        // Saved again, it is the same line at today's version.
        assertEquals(playV16.replaceFirst("v=16", "v=17"), p.encode())
    }

    // ---- Settings (SharedPreferences `byrdman`, key `settings`) ----

    private val settingsGolden = "v=4;music=0;musicVolume=40;sfx=0;sfxVolume=20;quietOnSilent=1;haptics=0;screenShake=0;" +
        "reducedMotion=1;gameSpeed=85;extraHearts=2;leftHanded=1;sensitivity=HIGH;tutorialDone=1;ghost=0;eventDecor=0;textSize=LARGEST"

    private val defaultSettingsGolden = "v=4;music=1;musicVolume=80;sfx=1;sfxVolume=100;quietOnSilent=0;haptics=1;screenShake=1;" +
        "reducedMotion=0;gameSpeed=100;extraHearts=0;leftHanded=0;sensitivity=NORMAL;tutorialDone=0;ghost=1;eventDecor=1;textSize=NORMAL"

    @Test
    fun `settings encode exactly as before and read back`() {
        assertEquals(4, Settings.VERSION)
        assertEquals(settingsGolden, SaveFixtures.RICH_SETTINGS.encode())
        assertEquals(defaultSettingsGolden, Settings().encode())
        assertEquals(SaveFixtures.RICH_SETTINGS, Settings.decode(settingsGolden))
        assertEquals(Settings(), Settings.decode(defaultSettingsGolden))
    }

    @Test
    fun `settings written by the Play builds - version 4 - load unchanged`() {
        val line = "v=4;music=1;musicVolume=60;sfx=1;sfxVolume=80;quietOnSilent=0;haptics=0;screenShake=1;" +
            "reducedMotion=0;gameSpeed=100;extraHearts=1;leftHanded=0;sensitivity=LOW;tutorialDone=1;ghost=1;eventDecor=0;textSize=LARGE"
        val s = Settings.decode(line, hasProgress = true, phone = PhoneAccess(noAnimations = true, fontScale = 1.3f))
        assertEquals(
            Settings(
                musicVolume = 60, sfxVolume = 80, haptics = false, extraHearts = 1, sensitivity = Sensitivity.LOW,
                tutorialDone = true, eventDecor = false, textSize = TextSize.LARGE,
            ),
            s,
        )
        assertEquals(line, s.encode())
    }

    // ---- The grown-up check's open question (SharedPreferences `grown_up_check`, key `question`) ----

    @Test
    fun `grown-up check questions encode exactly as before and read back`() {
        val sum = ParentGate.Question(59, 11, times = false)
        val times = ParentGate.Question(4, 9, times = true)
        assertEquals("59,11,+", ParentGate.encode(sum))
        assertEquals("4,9,x", ParentGate.encode(times))
        assertEquals(sum, ParentGate.decode("59,11,+"))
        assertEquals(times, ParentGate.decode("4,9,x"))
    }

    @Test
    fun `grown-up check questions written by the Play builds load unchanged`() {
        assertEquals(ParentGate.Question(37, 24, times = false), ParentGate.decode("37,24,+"))
        assertEquals(ParentGate.Question(8, 7, times = true), ParentGate.decode("8,7,x"))
        assertNull(ParentGate.decode(null))
    }

    // ---- Ghosts (files `ghosts/<key>.txt` in the app's files dir) ----

    private val stageGhostGolden = "ghost2;score=1234;ticks=3456;end=cbf29ce484222325\nbyrdman2:stage:2-3:a20b3000e436c50:p103:bhopper\n"
    private val dailyGhostGolden = "ghost2;score=0;ticks=1;end=7fffffffffffffff\nbyrdman2:daily:20261126:a2f3h1g1d1\n"
    private val remixGhostGolden = "ghost2;score=4100;ticks=9900;end=1\nbyrdman2:remix:10_10_77:a4950b4950\n"

    @Test
    fun `ghosts encode exactly as before and read back`() {
        assertEquals(stageGhostGolden, SaveFixtures.STAGE_GHOST.encode())
        assertEquals(dailyGhostGolden, SaveFixtures.DAILY_GHOST.encode())
        assertEquals(remixGhostGolden, SaveFixtures.REMIX_GHOST.encode())
        assertEquals(SaveFixtures.STAGE_GHOST, Ghost.decode(stageGhostGolden))
        assertEquals(SaveFixtures.DAILY_GHOST, Ghost.decode(dailyGhostGolden))
        assertEquals(SaveFixtures.REMIX_GHOST, Ghost.decode(remixGhostGolden))
    }

    @Test
    fun `a ghost file written by the Play builds loads unchanged`() {
        // A standard-bird stage ghost with power-ups off, a stamp with the top bit set, and no trailing newline lost or added.
        val file = "ghost2;score=2210;ticks=6;end=8000000000000000\nbyrdman2:stage:1-1:a4b2c1e1\n"
        val g = Ghost.decode(file)!!
        assertEquals(Ghost(2210, 6, Long.MIN_VALUE, Replay(Mode.STAGE, 0, "1-1", listOf(0, 0, 0, 0, 1, 1, 2, 4))), g)
        assertEquals(PowerUps.NONE, g.replay.powerUps)
        assertEquals(file, g.encode())
    }

    /** The ghost files' names. A kotlinx-datetime `LocalDate` since R3 (java.time before): the same names. */
    @Test
    fun ghostKeys() {
        assertEquals("1-2", GhostStore.stageKey("1-2"))
        assertEquals("10-5.hopper", GhostStore.stageKey("10-5", Bird.HOPPER))
        assertEquals("remix-5", GhostStore.remixKey(5))
        assertEquals("remix-10", GhostStore.remixKey(10))
        assertEquals("daily-20261126", GhostStore.dailyKey(LocalDate(2026, 11, 26)))
        assertEquals("daily-20270107", GhostStore.dailyKey(LocalDate(2027, 1, 7)))
    }
}
