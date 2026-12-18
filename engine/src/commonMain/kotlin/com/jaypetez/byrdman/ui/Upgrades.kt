package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.PowerUps

/** A power-up the shop can upgrade: its save and shop [id], its shop [label], and its pickup [kind]. */
enum class Upgrade(val id: String, val kind: EntityKind) {
    MAGNET("magnet", EntityKind.MAGNET),
    MEGA("mega", EntityKind.MEGA),
    ROCKET("rocket", EntityKind.ROCKET);

    /** Its name's and its line's keys in the string table (#17): `upgrade_<id>` and `upgrade_<id>_blurb`. */
    val labelKey = "upgrade_$id"
    private val blurbKey = "upgrade_${id}_blurb"
    val label get() = Text[labelKey]
    val blurb get() = Text[blurbKey]

    /** How long it lasts at upgrade [level], in ticks (the core's rule, from [PowerUps]). */
    fun ticksAt(level: Int): Int = at(level).let {
        when (this) {
            MAGNET -> it.magnetTicks
            MEGA -> it.megaTicks
            ROCKET -> it.rocketTicks
        }
    }

    /** How far a magnet reaches at [level], in tiles (0 for the others). */
    fun reachAt(level: Int): Int = if (this == MAGNET) (at(level).magnetRadius / Config.TILE).toInt() else 0

    private fun at(level: Int) = when (this) {
        MAGNET -> PowerUps(on = true, magnet = level)
        MEGA -> PowerUps(on = true, mega = level)
        ROCKET -> PowerUps(on = true, rocket = level)
    }

    companion object {
        fun of(id: String?): Upgrade? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The power-up upgrades bought in the shop: a level from 0 to [PowerUps.MAX_LEVEL] for each
 * [Upgrade]. Pure Kotlin, saved in the progress line (version 8). Coins only, and only coins
 * earned in play: nothing here is ever sold for money (Families policy: research/MONETIZATION.md).
 *
 * The rules: one level at a time, in order, each at its [price]; only with enough coins in the
 * wallet; never past the top level. A damaged save can't break them: unknown ids are dropped and
 * a level out of range is clamped.
 */
class Upgrades {
    private val levels = IntArray(Upgrade.entries.size)

    fun level(u: Upgrade): Int = levels[u.ordinal]

    fun maxed(u: Upgrade) = level(u) >= PowerUps.MAX_LEVEL

    /** The price of [u]'s next level, or null at the top. */
    fun nextPrice(u: Upgrade): Int? = if (maxed(u)) null else PRICES[level(u)]

    /** True when [u]'s next level can be bought now with the wallet in [goals]. */
    fun canBuy(u: Upgrade, goals: Goals): Boolean = nextPrice(u)?.let { it <= goals.wallet } == true

    /** Buys [u]'s next level with coins from [goals]' wallet. Returns false (and changes nothing) if it can't. */
    fun buy(u: Upgrade, goals: Goals): Boolean {
        val price = nextPrice(u) ?: return false
        if (!canBuy(u, goals) || !goals.spend(price)) return false
        levels[u.ordinal]++
        return true
    }

    /** The game option these levels make: power-ups on, at these levels (see [PowerUps]). */
    fun powerUps(): PowerUps = PowerUps(on = true, magnet = level(Upgrade.MAGNET), mega = level(Upgrade.MEGA), rocket = level(Upgrade.ROCKET))

    /** Back to the start: every power-up at level 0 (reset progress). */
    fun clear() = levels.fill(0)

    /** Save keys, added to [Progress.encode]: `up.magnet=1;up.mega=0;up.rocket=3`. */
    fun encode(): List<String> = Upgrade.entries.map { "$KEY${it.id}=${level(it)}" }

    /** Reads one save key. Returns false if it isn't one of ours; an unknown power-up is skipped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        if (!key.startsWith(KEY)) return false
        val u = Upgrade.of(key.removePrefix(KEY)) ?: return true
        val v = raw.toIntOrNull() ?: return true
        levels[u.ordinal] = v.coerceIn(0, PowerUps.MAX_LEVEL)
        return true
    }

    companion object {
        private const val KEY = "up."

        /** Coins for level 1, 2 and 3 of any power-up: 1050 to max one out, about a Sunbeam skin's worth. */
        val PRICES = listOf(150, 300, 600)
    }
}
