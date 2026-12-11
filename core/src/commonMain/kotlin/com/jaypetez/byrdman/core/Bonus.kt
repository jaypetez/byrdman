package com.jaypetez.byrdman.core

/**
 * Secret bonus stages (batch 28): one per world, short and full of coins, each with its own
 * layout in the world's look (its tiles, a backdrop and weather of its own, and its gimmick).
 * They are listed in `levels/bonus.txt` (the same format as `stages.txt`), never in the stage
 * list, so world unlocking, stars, feathers, remix pieces, target times and every count of "a
 * world's stages" leave them out.
 *
 * A bonus stage's id is its world and `B`: "1-B" to "8-B". It plays as a stage ([Mode.STAGE]:
 * checkpoints, hearts, a finish), with these rules, all kept in `:core`:
 * - **No power-ups** ([Game.powerUpsAllowed]): no slots and no upgrades, so its coin best means
 *   the same for everyone (a placed mega or rocket would be left alone; none is placed).
 * - **No Iron, practice or feathers**: [Game] refuses them. No stars (it has no big coins), no
 *   target time ([TargetTimes] has none), so no time star.
 * - **No rides**, and none of its chunks are in Endless, the daily or remix (they are tagged for
 *   nothing and used by no world stage).
 *
 * Unlocking is the app's (every tier-1 feather of the world found), as are its coin best, ghosts
 * (none) and goals (coins are paid; missions and badges don't count it).
 */
object Bonus {
    /** The letter after the dash in a bonus stage's id. */
    const val LETTER = "B"

    private val ID = Regex("""(\d+)-B""")

    /** The bonus stage id of [world]: "1-B". */
    fun id(world: Int) = "$world-$LETTER"

    /**
     * Is [stageId] a bonus stage's id ("3-B")? The same answer as matching [ID] (digits, then "-B"),
     * worked out by hand: [Game.bonus] asks it every tick (#58), and a regex match allocates.
     */
    fun isBonus(stageId: String?): Boolean {
        if (stageId == null || stageId.length < 3 || !stageId.endsWith("-B")) return false
        for (i in 0 until stageId.length - 2) if (stageId[i] !in '0'..'9') return false
        return true
    }

    /** The world of bonus stage [stageId], or null when it isn't one. */
    fun worldOf(stageId: String): Int? = ID.matchEntire(stageId)?.groupValues?.get(1)?.toIntOrNull()

    /** The coins a level holds (a bonus stage's are all reachable: `BonusTest`). */
    fun coins(level: Level): Int = level.entities.count { it.kind == EntityKind.COIN }
}
