package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
/**
 * Where things go on the shop screen (pure Kotlin, so tests can check that everything fits on
 * 16:9 and 4:3 screens): BACK, the SKINS / HATS tabs, a preview panel on the left with the
 * BUY or EQUIP button under it, and a grid of items on the right.
 *
 * Birds (batch 32) are a page of the shop, not a fifth tab: four tabs only just fit a 4:3 screen.
 * A BIRDS button sits in the header beside BACK ([birdsButton]) and opens the birds page, laid
 * out like a shelf ([birdButtons]): the same preview, action button and grid, with no tabs.
 */
object ShopLayout {
    /** A shelf's tab name's key in the string table (#17): `shop_tab_<tab>`, a hyphen as `_` ("power-ups"). */
    private fun tabKey(tab: String) = "shop_tab_" + tab.replace('-', '_')

    val TABS = ShopKind.entries.map { it.tab }

    /** The tabs' bottom (units of h/100): the power-up preview's name stays under it (#169). */
    const val TABS_BOTTOM = 30f

    /** Items per row of the grid. */
    const val COLUMNS = 3

    /** The SHOP button on the title screen: bottom right, just above the wallet. */
    fun titleButton(w: Float, u: Float) = Button("shop", w - 30 * u, 74 * u, w - 4 * u, 86 * u, label = Text["shop_title"])

    /** The left and right of everything below the tabs, centred, at most 170 units wide. */
    private fun content(w: Float, u: Float): Pair<Float, Float> {
        val width = minOf(170 * u, w - 8 * u)
        return (w / 2 - width / 2) to (w / 2 + width / 2)
    }

    /** The preview panel (a label, not a button): the bird wearing the item looked at, its name and price. */
    fun preview(w: Float, h: Float): Button {
        val u = h / 100f
        val (left, _) = content(w, u)
        return Button("preview", left, 34 * u, left + 44 * u, 80 * u, enabled = false)
    }

    /**
     * The birds page preview's lines (#175): the name's, the blurb's and the state's baselines below
     * the card's top, and the state's size. The last one's descenders stay inside the 46u card.
     */
    const val BIRD_NAME_Y = 35f
    const val BIRD_BLURB_Y = 39.5f
    const val BIRD_STATE_Y = 43.5f
    const val BIRD_STATE_SIZE = 3.4f

    /** The blurb's size (units of h/100): every bird's blurb fits the preview at it (CopyPassTest). */
    const val BIRD_BLURB_SIZE = 3.2f

    /** The tappable buttons: back, the tabs, [tab]'s item cards on [page], MORE when it has pages, and the action button ([action] is its label, null for none). */
    fun buttons(
        tab: String, action: String?, actionEnabled: Boolean, w: Float, h: Float, shelves: List<String> = TABS,
        shown: List<ShopItem> = forSale(tab),
        page: Int = 0,
    ): List<Button> {
        val u = h / 100f
        val tabGap = 3 * u
        // Narrower tabs when the shelves don't fit at full width (a 4:3 screen, or every shelf showing).
        val tabW = minOf(34 * u, (w - 8 * u - (shelves.size - 1) * tabGap) / shelves.size)
        val tabsLeft = w / 2 - (shelves.size * tabW + (shelves.size - 1) * tabGap) / 2
        val tabs = shelves.mapIndexed { i, t ->
            val x = tabsLeft + i * (tabW + tabGap)
            Button("shop:$t", x, 20 * u, x + tabW, TABS_BOTTOM * u, label = Text[tabKey(t)])
        }
        val p = preview(w, h)
        val act = action?.let { Button("shopAction", p.left, 83 * u, p.right, 95 * u, enabled = actionEnabled, label = it) }
        val kind = ShopKind.ofTab(tab)
        val count = shown.count { it.kind == kind }
        val pager = if (pages(count) > 1) {
            val (left, right) = content(w, u)
            val at = page.mod(pages(count))
            Button("shopPage", left + 48 * u, PAGER_TOP * u, right, PAGER_BOTTOM * u, label = Words.pager(at, pages(count)))
        } else {
            null
        }
        return listOf(Button("back", 4 * u, 4 * u, 22 * u, 16 * u), birdsButton(w, h)) + tabs + items(tab, w, h, shown, page) + listOfNotNull(pager, act)
    }

    /** The shop header's BIRDS button: beside BACK, clear of the SHOP title in the middle and the wallet on the right. */
    fun birdsButton(w: Float, h: Float): Button {
        val u = h / 100f
        // On a near-square foldable (#136) it narrows a little to stay clear of the title.
        return Button("birds", 25 * u, 4 * u, minOf(47 * u, w / 2 - 14 * u), 16 * u, label = Text["birds_title"])
    }

    /** The birds page: back (to the shop), a card per bird ("bird:<id>"), and the action button ([action] its label). */
    fun birdButtons(ids: List<String>, action: String?, actionEnabled: Boolean, w: Float, h: Float): List<Button> {
        val u = h / 100f
        val p = preview(w, h)
        val act = action?.let { Button("birdAction", p.left, 83 * u, p.right, 95 * u, enabled = actionEnabled, label = it) }
        return listOf(Button("back", 4 * u, 4 * u, 22 * u, 16 * u)) + grid(ids.map { "bird:$it" }, 95f, w, h) + listOfNotNull(act)
    }

    /** Cards on one page of a shelf: two rows. A shelf with more (the Supporter Pack's items added) gets pages. */
    const val PAGE = 2 * COLUMNS

    /**
     * The default shelf for [tab] when a caller passes none: what any player may see whatever they
     * own. Never the Supporter Pack's items, nor the gold Byrdman (earned, never sold: it would show
     * as a locked card priced 0). The menu passes its own shelf ([Wardrobe.shelf]) with owned ones.
     */
    fun forSale(tab: String): List<ShopItem> = ShopKind.ofTab(tab)?.items.orEmpty().filter { !it.supporter && !it.golden }

    /** How many pages [count] items take. */
    fun pages(count: Int) = maxOf(1, (count + PAGE - 1) / PAGE)

    /** The page [index] (of the shelf's [shown] items) is on. */
    fun pageOf(index: Int) = maxOf(0, index) / PAGE

    /** The fewest rows a grid's cards are sized for (issue #101). */
    const val MIN_ROWS = 2

    /**
     * Where a card's art ends (its bottom, the bird's feet or the power-up ring's foot): just above
     * its label, so the art and the label sit together at the card's foot (issue #101). A power-up
     * card ([power]) has a row of level pips between its label and its price.
     */
    fun artBottom(card: Button, h: Float, power: Boolean): Float = card.bottom - (if (power) POWER_ART_FOOT else ART_FOOT) * h / 100f

    /** The label's baseline above a card's foot (units of h/100), and its text size. */
    fun labelBaseline(card: Button, h: Float, power: Boolean): Float = card.bottom - (if (power) POWER_LABEL_FOOT else LABEL_FOOT) * h / 100f
    const val LABEL_SIZE = 3.2f
    private const val ART_FOOT = 10f
    private const val LABEL_FOOT = 5.5f
    private const val POWER_ART_FOOT = 13f
    private const val POWER_LABEL_FOOT = 9f

    /** A paged grid's bottom, and its MORE button under it (units of h/100). */
    const val PAGED_BOTTOM = 87.5f
    const val PAGER_TOP = 89f
    const val PAGER_BOTTOM = 97f

    /**
     * The item cards of [tab] ([shown]: the ones the shop shows) on [page]: "item:<id>", in shop
     * order, [COLUMNS] to a row. Up to [PAGE] fill the grid; more go on pages of [PAGE], always two
     * rows, so every card keeps the size the coin shelves have.
     */
    fun items(
        tab: String, w: Float, h: Float,
        shown: List<ShopItem> = forSale(tab),
        page: Int = 0,
    ): List<Button> {
        val kind = ShopKind.ofTab(tab) ?: return emptyList()
        val all = shown.filter { it.kind == kind }
        val paged = pages(all.size) > 1
        val at = page.mod(pages(all.size))
        val list = if (paged) all.drop(at * PAGE).take(PAGE) else all
        return grid(list.map { "item:${it.id}" }, if (paged) PAGED_BOTTOM else 95f, w, h, rowCount = if (paged) 2 else null)
    }

    /** Cards with these [ids], in order, [COLUMNS] to a row (in [rowCount] rows, or as many as they need), right of the preview, down to [bottomUnits]. */
    private fun grid(ids: List<String>, bottomUnits: Float, w: Float, h: Float, rowCount: Int? = null): List<Button> {
        val u = h / 100f
        val (left, right) = content(w, u)
        val gridLeft = left + 48 * u
        val gap = 3 * u
        val top = 34 * u
        val bottom = bottomUnits * u
        val list = ids
        val needed = (list.size + COLUMNS - 1) / COLUMNS
        // Issue #101: never fewer than two rows' height, so a short shelf (POWER-UPS, FEATHERS: one
        // row of three) has the same cards as SKINS and HATS, centred in the grid's height.
        val rows = rowCount ?: maxOf(MIN_ROWS, needed)
        val cellW = (right - gridLeft - (COLUMNS - 1) * gap) / COLUMNS
        val cellH = (bottom - top - (rows - 1) * gap) / rows
        val shift = if (rowCount == null) (rows - maxOf(1, needed)) * (cellH + gap) / 2 else 0f
        return list.mapIndexed { i, item ->
            val x = gridLeft + (i % COLUMNS) * (cellW + gap)
            val y = top + shift + (i / COLUMNS) * (cellH + gap)
            Button(item, x, y, x + cellW, y + cellH)
        }
    }
}
