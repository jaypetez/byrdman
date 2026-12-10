package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.ui.Gesture
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class ControlIconsTest {
    private val all = listOf(ControlIcons.TAP, ControlIcons.HOLD, ControlIcons.DOUBLE_TAP, ControlIcons.DOWN, ControlIcons.RIGHT, ControlIcons.LEFT)

    @Test
    fun everyIconIsSquareWithKnownColours() {
        for (icon in all) {
            assertEquals(ControlIcons.SIZE, icon.size)
            for (row in icon) {
                assertEquals(ControlIcons.SIZE, row.length)
                assertTrue(row, row.all { it in ".kswno" })
            }
        }
        assertEquals("all different", all.size, all.toSet().size)
    }

    /** The column (0..15) holding the most orange: the arrowhead's base is the widest part. */
    private fun widestColumn(icon: List<String>) = (0 until ControlIcons.SIZE).maxBy { c -> icon.count { it[c] == 'o' } }

    /** Likewise for rows. */
    private fun widestRow(icon: List<String>) = icon.indices.maxBy { r -> icon[r].count { it == 'o' } }

    @Test
    fun arrowsPointTheRightWay() {
        assertTrue("down: head at the bottom", widestRow(ControlIcons.DOWN) > ControlIcons.SIZE / 2)
        assertTrue("right: head on the right", widestColumn(ControlIcons.RIGHT) > ControlIcons.SIZE / 2)
        assertTrue("left: head on the left", widestColumn(ControlIcons.LEFT) < ControlIcons.SIZE / 2)
    }

    @Test
    fun leftHandedMirrorsOnlyTheThrow() {
        assertEquals(ControlIcons.RIGHT, ControlIcons.of(Gesture.SWIPE_FORWARD, leftHanded = false))
        assertEquals(ControlIcons.LEFT, ControlIcons.of(Gesture.SWIPE_FORWARD, leftHanded = true))
        for (g in Gesture.entries - Gesture.SWIPE_FORWARD) assertEquals(ControlIcons.of(g, false), ControlIcons.of(g, true))
        assertNotEquals(ControlIcons.of(Gesture.TAP, false), ControlIcons.of(Gesture.DOUBLE_TAP, false))
    }

    @Test
    fun fingersShowTheirMarks() {
        assertTrue("tap: white rays", ControlIcons.TAP.any { 'w' in it })
        assertTrue("hold: an orange ring", ControlIcons.HOLD.any { 'o' in it })
        assertTrue("double tap: rays and a 2", ControlIcons.DOUBLE_TAP.take(5).sumOf { r -> r.count { it == 'w' } } > ControlIcons.TAP.take(5).sumOf { r -> r.count { it == 'w' } })
        for (icon in listOf(ControlIcons.TAP, ControlIcons.HOLD, ControlIcons.DOUBLE_TAP)) assertTrue("a fingernail", icon.any { 'n' in it })
    }
}
