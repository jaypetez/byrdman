package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import java.io.File
import java.io.IOException

/**
 * Android's [GhostDir] (#29): one text file per key in [dir] (`ghosts/1-2.txt` in the app's files,
 * backed up with the save; see res/xml). Written beside the target (`1-2.tmp`) and renamed, so a
 * crash mid-write never leaves half a ghost.
 */
class FileGhostDir(private val dir: File) : GhostDir {
    private fun file(key: String) = File(dir, "$key.txt")

    override fun size(key: String): Long? = file(key).takeIf { it.isFile }?.length()

    override fun read(key: String): String? = try { file(key).readText() } catch (_: IOException) { null }

    override fun write(key: String, text: String): Boolean {
        dir.mkdirs()
        val tmp = File(dir, "$key.tmp")
        tmp.writeText(text)
        val target = file(key)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) return false.also { tmp.delete() }
        }
        return true
    }

    override fun delete(key: String) {
        file(key).delete()
    }

    override fun saved(): List<Pair<String, Long>> =
        dir.listFiles { f -> f.name.endsWith(".txt") }?.map { it.name.removeSuffix(".txt") to it.lastModified() } ?: emptyList()

    override fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }
}

/** A [GhostStore] over the ghost files in [dir] (the app's `ghosts` folder; tests pass a temporary one). */
fun GhostStore(dir: File, content: Content = Content.default): GhostStore = GhostStore(FileGhostDir(dir), content)
