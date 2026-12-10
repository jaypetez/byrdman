package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.core.Replay
import com.jaypetez.byrdman.core.ResumePoint
import com.jaypetez.byrdman.core.StageResult

/**
 * Fixed, rich save states for [SaveGoldenTest] (issue #29, R3): every field away from its default,
 * several worlds and stages, and edge values (a two-digit world, a negative ghost stamp, an empty
 * list beside a full one). Built through the records' own methods, so the goldens pin what the
 * encoders write for a state the game can reach, not what they read back.
 *
 * Built the same way every time: no clock, no randomness, no files. Pure Kotlin (no `java.*`), so
 * it can move to `commonTest` with the encoders.
 */
object SaveFixtures {

    /** A finished stage run worth [stars] stars (1: hurt, no big coins; 2: every big coin, hurt; 3: every big coin, unhurt). */
    fun clear(
        id: String,
        stars: Int,
        ticks: Int = 1800,
        iron: Boolean = false,
        target: Int = 0,
        tier: Int = 0,
        feathers: Int = 0,
        coins: Int = 20,
    ) = StageResult(
        stageId = id, ticks = ticks, coins = coins, bigCoins = if (stars >= 2) 3 else 0, totalBigCoins = 3,
        heartsLost = if (stars == 3) 0 else 1, deaths = 0, score = 1000 + ticks, iron = iron, targetTicks = target,
        featherTier = tier, feathers = feathers, totalFeathers = if (tier > 0) 5 else 0,
    )

    /** A Progress with something in every key [Progress.encode] writes (except `run.m`, which only a live run sets). */
    fun richProgress(): Progress {
        val p = Progress()
        // Stars in worlds 0, 1, 2, 4 and 10 (a two-digit world sorts as text: "10-1" before "2-3").
        // Every sorted collection gets its entries out of sorted order (2-3's badge and time star
        // before 1-1's, the 10-piece remix before the 5, bonus world 3 before 1, the glider before
        // the hopper, Summer's event after Halloween's), so an encoder that kept insertion order
        // would write a different line.
        p.record(clear("0-1", 1))
        p.record(clear("0-3", 2))
        p.record(clear("2-3", 3, iron = true)) // 3 stars and the badge in one run
        p.record(clear("2-3", 3, ticks = 900, target = 1000))
        p.record(clear("1-1", 3, target = 2000)) // a time star
        p.record(clear("1-1", 3, iron = true)) // an Iron badge
        p.record(clear("1-2", 3))
        p.record(clear("1-3", 2))
        p.record(clear("4-5", 1))
        p.record(clear("10-1", 2))
        p.record(clear("10-5", 3)) // the last boss: the gold Byrdman is earned
        // Feathers: 1-1's first tier complete and two of its second; two of 2-3's first.
        p.record(clear("2-3", 3, tier = 1, feathers = 0b10010))
        p.record(clear("1-1", 3, tier = 1, feathers = 0b11111))
        p.record(clear("1-1", 3, tier = 2, feathers = 0b00101))
        // Endless: the power-up best and the classic one, kept apart.
        p.recordEndless(4321)
        p.keepClassicBest(1234)

        val g = p.goals
        check(g.decodeKey("wallet", "100000")) // no public setter: coins come from play
        // Shop: two skins and two hats bought, the gold Byrdman (earned) and the crown worn.
        val w = p.wardrobe
        for (id in listOf("robin", "raven")) check(w.buy(ShopKind.SKIN.item(id)!!, g))
        for (id in listOf("cap", "crown")) check(w.buy(ShopKind.HAT.item(id)!!, g))
        check(w.equip(ShopKind.SKIN.item("goldbyrd")!!))
        check(w.equip(ShopKind.HAT.item("crown")!!))
        // Birds: two bought, the glider chosen.
        check(p.birds.buy(Bird.GLIDER, g))
        check(p.birds.buy(Bird.HOPPER, g))
        check(p.birds.choose(Bird.GLIDER))
        // Upgrades: magnet 1, mega 2, rocket 3 (maxed).
        check(p.upgrades.buy(Upgrade.MAGNET, g))
        repeat(2) { check(p.upgrades.buy(Upgrade.MEGA, g)) }
        repeat(3) { check(p.upgrades.buy(Upgrade.ROCKET, g)) }

        // Daily (days since 1970; 20790 is 2026-12-03, after the daily began): two days in a row (a streak of 2), then a gap (a streak of 1, longest 2).
        p.daily.record(20790, StageResult("daily", 2400, 30, 2, 3, 0, 0, 2140))
        p.daily.record(20791, StageResult("daily", 2500, 25, 1, 3, 1, 0, 1900))
        p.daily.record(20797, StageResult("daily", 2300, 40, 3, 3, 0, 0, 3000))

        // Remix bests, one per length.
        p.remix.record(Remix.Course.of(77, 10, listOf(1, 10)), StageResult(Remix.STAGE_ID, 9900, 90, 4, 8, 1, 0, 4100))
        p.remix.record(Remix.Course.of(482913, 5, listOf(1, 2, 3)), StageResult(Remix.STAGE_ID, 5400, 60, 2, 4, 0, 0, 2600))

        // Bonus stages: world 3 twice on different days (its coins clamped to the stage's); world 1 once.
        p.bonus.record(StageResult("3-B", 1500, 999, 0, 0, 0, 0, 999), 20791)
        p.bonus.record(StageResult("3-B", 1500, 50, 0, 0, 0, 0, 50), 20792)
        p.bonus.record(StageResult("1-B", 1500, 121, 0, 0, 0, 0, 121), 20790)

        // Events: Halloween 2026 done (its hat earned); then the clock set back to Summer 2026, done
        // too (its hat); Winter 2026 part done and the latest. Saved in date order (Summer,
        // Halloween, Winter), which is neither their text order nor the order they were played.
        val halloween = EventKey(SeasonEvent.HALLOWEEN, 2026)
        val summer = EventKey(SeasonEvent.SUMMER, 2026)
        val winter = EventKey(SeasonEvent.WINTER, 2026)
        p.events.observe(halloween)
        p.events.bump(halloween, MissionKind.COINS, 150)
        p.events.bump(halloween, MissionKind.DEFEATS, 15)
        p.events.bump(halloween, MissionKind.STAGES, 3)
        p.events.observe(summer) // a wrong clock: the phone shows Summer again, so it counts
        p.events.bump(summer, MissionKind.SLIDES, 30)
        p.events.bump(summer, MissionKind.THROWS, 40)
        p.events.bump(summer, MissionKind.DISTANCE, 2000)
        p.events.observe(winter)
        p.events.bump(winter, MissionKind.STAGES, 2)
        p.events.bump(winter, MissionKind.DISTANCE, 750)

        // Goals: badges, the deal's seed, a reroll used, lifetime stats and mission progress. The wallet, badges, stats
        // and progress have no setter outside a played run, so they go in through the save keys.
        check(g.decodeKey("ach", "${0b1011_0101}"))
        g.seedDeal(633_000L)
        check(g.reroll(1, 20792))
        for ((i, stat) in Stat.entries.withIndex()) check(g.decodeKey("s.${stat.key}", "${(i + 1) * 37}"))
        check(g.decodeKey("mp0", "2"))
        check(g.decodeKey("mp2", "1"))
        check(g.decodeKey("wallet", "1234"))

        p.creditsPaid = true
        p.resume = ResumePoint(
            "2-3", start = 2, entities = 412, coins = 24, bigCoins = 1, heartsLost = 0, deaths = 1, enemies = 3,
            featherTier = 1, feathers = 5, slowed = true, taken = listOf(4, 9, 12), defeated = listOf(31),
            paidRides = emptyList(), reached = 3104,
        )
        return p
    }

    /** Every setting away from its default. */
    val RICH_SETTINGS = Settings(
        music = false, musicVolume = 40, sfx = false, sfxVolume = 20, quietOnSilent = true, haptics = false,
        screenShake = false, reducedMotion = true, gameSpeed = 85, extraHearts = 2, leftHanded = true,
        sensitivity = Sensitivity.HIGH, tutorialDone = true, ghost = false, eventDecor = false, textSize = TextSize.LARGEST,
    )

    /** Ghosts of each kind a [GhostStore] keeps. Hand-made replays: the encoder doesn't play them. */
    val STAGE_GHOST = Ghost(
        score = 1234, ticks = 3456, stamp = -0x340d631b7bdddcdbL,
        replay = Replay(Mode.STAGE, 0, "2-3", List(20) { 0 } + List(3000) { 1 } + List(436) { 4 } + List(50) { 2 }, powerUps = PowerUps(on = true, magnet = 1, mega = 0, rocket = 3), bird = Bird.HOPPER),
    )
    val DAILY_GHOST = Ghost(
        score = 0, ticks = 1, stamp = 0x7fffffffffffffffL,
        replay = Replay(Mode.DAILY, 20261126L, Daily.STAGE_ID,listOf(0, 0, 5, 5, 5, 7, 6, 3)),
    )
    val REMIX_GHOST = Ghost(
        score = 4100, ticks = 9900, stamp = 1L,
        replay = Replay(Mode.REMIX, 77, Remix.STAGE_ID, List(9900) { if (it < 4950) 0 else 1 }, course = Remix.Course.of(77, 10, listOf(1, 10))),
    )
}
