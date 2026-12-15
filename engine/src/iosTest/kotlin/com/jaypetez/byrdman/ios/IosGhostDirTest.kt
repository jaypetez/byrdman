@file:OptIn(ExperimentalForeignApi::class)

package com.jaypetez.byrdman.ios

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iOS app's ghost files (#110), on a real folder. What goes in them is GhostsTest's and GameHostGhostTest's. */
class IosGhostDirTest {
    private val path = NSTemporaryDirectory() + "/ghosts-" + Random.nextInt(0, Int.MAX_VALUE)
    private val dir = IosGhostDir(path)

    @AfterTest
    fun cleanUp() = dir.clear()

    @Test
    fun aGhostIsReadBackByAnotherLaunchAndDeleted() {
        assertNull(dir.size("1-2"))
        assertNull(dir.read("1-2"))
        assertEquals(emptyList(), dir.saved())
        assertTrue(dir.write("1-2", "first\n"))
        assertTrue(dir.write("1-2", "second one\n"), "written over")
        val next = IosGhostDir(path)
        assertEquals("second one\n", next.read("1-2"))
        assertEquals(11L, next.size("1-2"))
        next.delete("1-2")
        assertNull(dir.read("1-2"))
        assertEquals(emptyList(), dir.saved())
    }

    @Test
    fun savedKeepsTheOrderTheGhostsWereWrittenIn() {
        for (key in listOf("daily-20261203", "1-2.hopper", "daily-20261201", "daily-20261202")) dir.write(key, key)
        dir.write("daily-20261203", "again") // the oldest becomes the newest
        val newestFirst = IosGhostDir(path).saved().sortedByDescending { (_, at) -> at }.map { (key, _) -> key }
        assertEquals(listOf("daily-20261203", "daily-20261202", "daily-20261201", "1-2.hopper"), newestFirst)
    }

    @Test
    fun aDeletedGhostLeavesTheListOfTheirOrderToo() {
        for (key in listOf("daily-20261201", "1-1", "daily-20261202")) dir.write(key, key)
        dir.delete("daily-20261201")
        dir.delete("never-saved")
        val list = NSString.stringWithContentsOfFile("$path/order", NSUTF8StringEncoding, null)
        assertEquals(listOf("1-1", "daily-20261202"), list?.lines())
    }

    @Test
    fun clearingRemovesEveryGhostAndAnotherCanBeSaved() {
        dir.write("1-1", "a")
        dir.write("remix-5", "b")
        dir.clear()
        assertEquals(emptyList(), dir.saved())
        assertNull(dir.read("1-1"))
        assertTrue(dir.write("1-1", "c"))
        assertEquals(listOf("1-1"), dir.saved().map { (key, _) -> key })
    }
}
