package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Bird

/** A bird on the shop's BIRDS page: its [name], its [price] in coins (0: owned from the start) and what it does. */
data class BirdCard(val bird: Bird, val price: Int) {
    val id get() = bird.id

    // Its name's and its line's keys in the string table (#17): `bird_<id>` and `bird_<id>_blurb`.
    private val nameKey = "bird_${bird.id}"
    private val blurbKey = "bird_${bird.id}_blurb"
    val name get() = Text[nameKey]
    val blurb get() = Text[blurbKey]
}

/**
 * The birds bought in the shop (batch 32) and the one chosen to play. Pure Kotlin, saved in the
 * progress line (version 10). Coins only, and only coins earned in play: nothing here is ever sold
 * for money (Families policy: research/MONETIZATION.md).
 *
 * The rules: the standard bird is always owned; a bird is bought once, only with enough coins in
 * the wallet; only an owned bird can be chosen. Ranked runs (Endless, the daily, Iron, remixes)
 * play the standard bird whatever is chosen (the core's [com.jaypetez.byrdman.core.Game.birdAllowed]).
 * A damaged save can't break them: unknown ids are dropped, and a chosen bird not owned falls back
 * to the standard one.
 */
class Birds {
    private val owned = SortedSet<Bird>()

    /** The bird stages, practice and Zen play. */
    var chosen = Bird.STANDARD
        private set

    init {
        clear()
    }

    fun owns(b: Bird) = b in owned

    fun canBuy(b: Bird, goals: Goals) = !owns(b) && card(b).price in 1..goals.wallet

    /** Buys [b] with coins from [goals]' wallet. Returns false (and changes nothing) if it can't. */
    fun buy(b: Bird, goals: Goals): Boolean {
        if (!canBuy(b, goals) || !goals.spend(card(b).price)) return false
        owned += b
        return true
    }

    /** Chooses [b] to play. Returns false (and changes nothing) unless it is owned. */
    fun choose(b: Bird): Boolean {
        if (!owns(b)) return false
        chosen = b
        return true
    }

    /** Back to the start: only the standard bird, chosen (reset progress). */
    fun clear() {
        owned.clear()
        owned += Bird.STANDARD
        chosen = Bird.STANDARD
    }

    /** Save keys, added to [Progress.encode]: `birds=standard,hopper;bird=hopper`. */
    fun encode(): List<String> = listOf("birds=" + owned.joinToString(",") { it.id }, "bird=${chosen.id}")

    /** Reads one save key. Returns false if it isn't one of ours. Unknown birds are skipped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        when (key) {
            "birds" -> raw.split(',').mapNotNullTo(owned) { Bird.of(it) }
            "bird" -> chosen = Bird.of(raw) ?: Bird.STANDARD
            else -> return false
        }
        return true
    }

    /** After decoding: the chosen bird must be owned, or the standard one plays. */
    internal fun repair() {
        owned += Bird.STANDARD
        if (chosen !in owned) chosen = Bird.STANDARD
    }

    companion object {
        /** Every bird, in shop order. Prices are about a skin's (earned coins only). */
        val CARDS = listOf(
            BirdCard(Bird.STANDARD, 0),
            BirdCard(Bird.HOPPER, 600),
            BirdCard(Bird.DASHER, 800),
            BirdCard(Bird.GLIDER, 800),
            BirdCard(Bird.TOUGH, 1000),
        )

        fun card(b: Bird): BirdCard = CARDS.first { it.bird == b }
    }
}
