package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.art.Cosmetics

/** What Byrdman wears: a skin id and a hat id from [Cosmetics]. */
data class Outfit(val skin: String = Cosmetics.DEFAULT_SKIN.id, val hat: String = Cosmetics.NO_HAT.id)

/**
 * The shelves of the shop: skins and hats to wear (looks only), power-up upgrades ([POWER],
 * see [Upgrades]: bought a level at a time, never worn), and the event hats ([EVENT]) and feather
 * hats ([FEATHER], batch 27): earned by play, never sold.
 */
enum class ShopKind(val tab: String) {
    SKIN("skins"), HAT("hats"), POWER("power-ups"), EVENT("event"), FEATHER("feathers");

    /** A shelf of things to wear (kept by the [Wardrobe]); [POWER] isn't one. */
    val cosmetic get() = this != POWER

    /** Every item on this shelf, in shop order (built once). A power-up's [ShopItem.price] is its first level's. */
    val items: List<ShopItem> by lazy {
        when (this) {
            // The Supporter Pack's skins and hats sit at the end of their shelves, shown only once owned.
            // The gold Byrdman (batch 40) last of all: shown only once earned, never sold.
            SKIN -> (Cosmetics.SKINS + Cosmetics.SUPPORTER_SKINS).map { ShopItem(this, it.id, it.nameKey, it.price, it.supporter) } +
                ShopItem(this, Cosmetics.GOLD_BYRDMAN.id, Cosmetics.GOLD_BYRDMAN.nameKey, 0, golden = true)
            HAT -> (Cosmetics.HATS + Cosmetics.SUPPORTER_HATS).map { ShopItem(this, it.id, it.nameKey, it.price, it.supporter) }
            POWER -> Upgrade.entries.map { ShopItem(this, it.id, it.labelKey, Upgrades.PRICES.first()) }
            EVENT -> Cosmetics.EVENT_HATS.map { ShopItem(this, it.id, it.nameKey, 0) }
            FEATHER -> Cosmetics.FEATHER_HATS.map { ShopItem(this, it.id, it.nameKey, 0, featherTier = Cosmetics.featherHatTier(it.id)) }
        }
    }

    fun item(id: String?): ShopItem? = items.firstOrNull { it.id == id }

    companion object {
        fun ofTab(tab: String): ShopKind? = entries.firstOrNull { it.tab == tab }
    }
}

/**
 * One thing in the shop. Free items ([price] 0) are owned from the start; event hats and feather
 * hats ([featherTier] 1..3) are earned, never free or sold; [supporter] items come with the
 * Supporter Pack (bought with real money in Support Byrdman, never here), and are never free or
 * sold for coins.
 */
data class ShopItem(
    val kind: ShopKind,
    val id: String,
    /** Its name's key in the string table (#17). */
    val nameKey: String,
    val price: Int,
    val supporter: Boolean = false,
    val featherTier: Int = 0,
    /** The gold Byrdman (batch 40): granted with the ending, the last boss beaten once (`Progress.goldEarned`), never sold. */
    val golden: Boolean = false,
) {
    val name get() = Text[nameKey]

    val free get() = price == 0 && kind != ShopKind.EVENT && !supporter && featherTier == 0 && !golden
    val earned get() = kind == ShopKind.EVENT || featherTier > 0 || golden

    /** For an event hat, the event that earns it. */
    val event: SeasonEvent? get() = if (kind == ShopKind.EVENT) SeasonEvent.entries.firstOrNull { it.hat == id } else null
}

/**
 * The skins and hats the player owns and which ones are on. Pure Kotlin, saved in the progress
 * line. The rules: free items are always owned; an item is bought once, only with enough coins
 * in the wallet; only an owned item can be put on. A damaged save can't break them: unknown ids
 * are dropped and an unowned item that is "on" falls back to the free one.
 *
 * Supporter Pack items are owned exactly while [supporter] is (set from the purchase, never
 * saved here). One chosen while owned stays chosen in the save, but is worn ([outfit]) only while
 * the pack is owned: until the store's answer, or after a refund, the free look shows instead, and
 * a restore brings the choice back.
 */
class Wardrobe(
    /** Where event hats are owned: earned there by finishing an event's missions, never bought. */
    private val events: EventRecord = EventRecord(),
    /** Where feather hats are owned: earned there by finding a tier's feathers across a world (batch 27). */
    private val feathers: FeatherRecord = FeatherRecord(),
) {
    private val owned = ShopKind.entries.associateWith { HashSet<String>() }

    /** The player owns the Supporter Pack (set from the purchase; looks only). */
    var supporter = false

    /**
     * The gold Byrdman is earned (batch 40): set by [Progress] (the last boss beaten). Worked out,
     * never saved here, so it can't disagree with the stars.
     */
    var goldEarned: () -> Boolean = { false }

    /** What the player picked last (saved), Supporter Pack items included. */
    private var chosen = Outfit()

    /** What Byrdman wears: what was chosen, with a Supporter Pack item not owned now swapped for the free one. */
    val outfit: Outfit get() {
        val c = chosen
        val skin = if (ownsChosen(ShopKind.SKIN, c.skin)) c.skin else Outfit().skin
        val hat = if (ownsChosen(ShopKind.HAT, c.hat) || ownsChosen(ShopKind.EVENT, c.hat) || ownsChosen(ShopKind.FEATHER, c.hat)) c.hat else Outfit().hat
        return if (skin == c.skin && hat == c.hat) c else Outfit(skin, hat)
    }

    private fun ownsChosen(kind: ShopKind, id: String) = kind.item(id)?.let { owns(it) } == true

    /**
     * [item] is shown in the shop: anything but a Supporter Pack item or the gold Byrdman the player
     * doesn't own. The gold Byrdman is never a locked item on a shelf (nothing to want, nothing to buy).
     */
    fun shown(item: ShopItem) = !(item.supporter || item.golden) || owns(item)

    /** The items of [kind]'s shelf the shop shows, in shop order. */
    fun shelf(kind: ShopKind): List<ShopItem> = kind.items.filter(::shown)

    init {
        clear()
    }

    fun owns(kind: ShopKind, id: String): Boolean = when {
        kind == ShopKind.EVENT -> events.hasHat(id)
        kind == ShopKind.FEATHER -> Cosmetics.featherHatTier(id).let { it > 0 && feathers.hatEarned(it) }
        kind == ShopKind.SKIN && id == Cosmetics.GOLD_BYRDMAN.id -> goldEarned()
        kind.item(id)?.supporter == true -> supporter
        else -> id in owned.getValue(kind)
    }
    fun owns(item: ShopItem) = owns(item.kind, item.id)

    /** The id worn on [kind]'s shelf (either hat shelf's is the hat; "" for power-ups: nothing there is worn). */
    fun equipped(kind: ShopKind): String = when (kind) {
        ShopKind.SKIN -> outfit.skin
        ShopKind.HAT, ShopKind.EVENT, ShopKind.FEATHER -> outfit.hat
        ShopKind.POWER -> ""
    }
    fun isEquipped(item: ShopItem) = equipped(item.kind) == item.id

    /** True when [item] can be bought now: not owned yet and the wallet in [goals] holds its price. */
    fun canBuy(item: ShopItem, goals: Goals) = item.kind.cosmetic && !item.earned && !item.supporter && !owns(item) && item.price in 1..goals.wallet

    /** Buys [item] with coins from [goals]' wallet. Returns false (and changes nothing) if it can't. */
    fun buy(item: ShopItem, goals: Goals): Boolean {
        // Only the shop's own items, at the shop's price.
        if (item.kind.item(item.id) != item) return false
        if (!canBuy(item, goals) || !goals.spend(item.price)) return false
        owned.getValue(item.kind) += item.id
        return true
    }

    /** Puts [item] on. Returns false (and changes nothing) unless it is owned. */
    fun equip(item: ShopItem): Boolean {
        if (!item.kind.cosmetic || item.kind.item(item.id) == null || !owns(item)) return false
        // A hat from either hat shelf goes on the head.
        // The other shelf's choice is kept, even a Supporter Pack one not worn now (a restore brings it back).
        chosen = if (item.kind == ShopKind.SKIN) chosen.copy(skin = item.id) else chosen.copy(hat = item.id)
        return true
    }

    /** Back to the start: only the free items, and those on (reset progress). */
    fun clear() {
        for (kind in ShopKind.entries.filter { it.cosmetic }) {
            val set = owned.getValue(kind)
            set.clear()
            set += kind.items.filter { it.free }.map { it.id }
        }
        chosen = Outfit()
    }

    /** Save keys, added to [Progress.encode]: `skins=classic,robin;hats=none,cap;skin=robin;hat=cap`. */
    fun encode(): List<String> = listOf(
        // Supporter Pack items are owned through the purchase, never through the save.
        // So is the gold Byrdman: granted with the ending, the last boss beaten once (`Progress.goldEarned`).
        "skins=" + ShopKind.SKIN.items.filter { owns(it) && !it.supporter && !it.golden }.joinToString(",") { it.id },
        "hats=" + ShopKind.HAT.items.filter { owns(it) && !it.supporter }.joinToString(",") { it.id },
        "skin=${chosen.skin}",
        "hat=${chosen.hat}",
    )

    /** Reads one save key. Returns false if it isn't one of ours. Unknown ids are skipped. */
    internal fun decodeKey(key: String, raw: String): Boolean {
        when (key) {
            "skins", "hats" -> {
                val kind = if (key == "skins") ShopKind.SKIN else ShopKind.HAT
                for (id in raw.split(',')) if (kind.item(id)?.let { !it.supporter && !it.earned } == true) owned.getValue(kind) += id
            }
            "skin" -> chosen = chosen.copy(skin = raw)
            "hat" -> chosen = chosen.copy(hat = raw)
            else -> return false
        }
        return true
    }

    /**
     * After decoding: whatever is on must be owned (and exist), or the free one goes back on. A
     * Supporter Pack item is kept as chosen (the purchase may not be known yet); [outfit] shows it
     * only while the pack is owned.
     */
    internal fun repair() {
        val skin = ShopKind.SKIN.item(chosen.skin)?.takeIf { it.supporter || owns(it) }?.id ?: Outfit().skin
        val hat = (ShopKind.HAT.item(chosen.hat) ?: ShopKind.EVENT.item(chosen.hat) ?: ShopKind.FEATHER.item(chosen.hat))
            ?.takeIf { it.supporter || owns(it) }?.id ?: Outfit().hat
        chosen = Outfit(skin, hat)
    }
}
