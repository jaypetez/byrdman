@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.jaypetez.byrdman.ios

import com.jaypetez.byrdman.host.HostGhosts
import com.jaypetez.byrdman.ui.GhostDir
import com.jaypetez.byrdman.ui.GhostKeeper
import com.jaypetez.byrdman.ui.GhostStore
import com.jaypetez.byrdman.ui.JobQueue
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

/**
 * The iOS app's [GhostDir] (#110): one text file per key in [dir], as Android's `FileGhostDir`, and in the
 * device's backup as there.
 *
 * Which was saved last is kept in a list of our own ([ORDER]), not read from the files' dates: those are a
 * required-reason API, and the app's privacy manifest says it uses none of them.
 */
internal class IosGhostDir(private val dir: String) : GhostDir {
    private val files get() = NSFileManager.defaultManager

    private fun file(key: String) = "$dir/$key.txt"

    private fun text(path: String): String? = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)

    /** Whole or not at all: an atomic write goes to a file beside it that then takes its place. */
    private fun put(path: String, text: String): Boolean =
        NSString.create(string = text).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)

    override fun size(key: String): Long? = NSData.dataWithContentsOfFile(file(key))?.length?.toLong()

    override fun read(key: String): String? = text(file(key))

    override fun write(key: String, text: String): Boolean {
        files.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        if (!put(file(key), text)) return false
        putOrder(order().filter { it != key } + key)
        return true
    }

    override fun delete(key: String) {
        files.removeItemAtPath(file(key), error = null)
        // Not left in the list: each day's ghost has a key of its own, and they would pile up.
        val order = order()
        if (key in order) putOrder(order - key)
    }

    /** The keys saved, oldest first. */
    private fun order(): List<String> = text("$dir/$ORDER")?.lines()?.filter { it.isNotEmpty() } ?: emptyList()

    private fun putOrder(keys: List<String>) = put("$dir/$ORDER", keys.joinToString("\n"))

    /** A key's place in the order stands for when it was saved (-1, the oldest, for one not listed). */
    override fun saved(): List<Pair<String, Long>> {
        val order = order()
        return files.contentsOfDirectoryAtPath(dir, error = null).orEmpty().mapNotNull { it as? String }
            .filter { it.endsWith(".txt") }.map { it.removeSuffix(".txt") }
            .map { it to order.indexOf(it).toLong() }
    }

    override fun clear() {
        files.removeItemAtPath(dir, error = null)
    }

    private companion object {
        const val ORDER = "order"
    }
}

/** The app's ghosts: files in Application Support, read and written on one background queue, handed back on the main one. */
internal object IosGhosts {
    private val dir get() = IosGhostDir(BackupExcludedFiles.folder + "/ghosts")

    /** One job at a time, in order. Shared by every game made in this process, so a reset follows the saves before it. */
    private val queue = dispatch_queue_create("byrdman.ghosts", null)

    fun forHost() = HostGhosts(
        GhostKeeper(GhostStore(dir), JobQueue { job -> dispatch_async(queue) { job() } }),
        onHost = JobQueue { job -> dispatch_async(dispatch_get_main_queue()) { job() } },
    )

    /** Tests: a fresh install's state. */
    fun clear() = dir.clear()
}
