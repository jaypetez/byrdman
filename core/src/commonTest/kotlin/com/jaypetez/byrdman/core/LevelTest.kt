package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** [Level]'s edges: what lies outside the level, and where a run stands at its start. */
class LevelTest {
    private val t = Config.TILE

    @Test
    fun `left of the level is a solid floor and everywhere else outside it is empty`() {
        val level = Level.fromRows("....", "....", "....")
        // So a run can't start over a pit: the floor (rows 0 and 1) goes on to the left, nothing above it.
        for (col in listOf(-1, -40)) {
            assertEquals(Tile.SOLID, level.tile(col, 0), "col $col row 0")
            assertEquals(Tile.SOLID, level.tile(col, 1), "col $col row 1")
            assertEquals(Tile.EMPTY, level.tile(col, 2), "col $col row 2")
            assertEquals(Tile.EMPTY, level.tile(col, Config.VIEW_ROWS - 1), "col $col top row")
        }
        // Above or below the level, and past the end of a fixed level, there is nothing.
        assertEquals(Tile.EMPTY, level.tile(0, -1))
        assertEquals(Tile.EMPTY, level.tile(0, Config.VIEW_ROWS))
        assertEquals(Tile.EMPTY, level.tile(-1, -1))
        assertEquals(Tile.EMPTY, level.tile(10, 0))
        assertEquals(Tile.EMPTY, level.tile(10, 1))
    }

    @Test
    fun `a run stands on the highest floor of its start column and at ground height over a pit`() {
        // Column 2 is where every run starts (Game.startRun).
        val pit = Level.fromRows("##.######", "##.######")
        assertEquals(2 * t, pit.standingY(2), "no floor in the column: the usual ground height")
        assertEquals(2 * t, pit.standingY(-1), "the floor left of the level")
        assertEquals(2 * t, Game.custom(pit).player.y, "the run starts at ground height, not in the pit")

        val ledge = Level.fromRows("..=......", ".........", "..#......", "#########", "#########")
        assertEquals(5 * t, ledge.standingY(2), "a one-way ledge above a block is the highest thing to stand on")
        assertEquals(2 * t, ledge.standingY(3), "the next column is plain ground")
        assertEquals(5 * t, Game.custom(ledge).player.y)
    }
}
