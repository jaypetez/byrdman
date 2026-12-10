package com.jaypetez.byrdman.audio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SoundMapTest's checks against the sound files in the app's assets (file reads, so JVM only). */
class SoundMapFilesTest {
    /** The app module's assets, from wherever Gradle (or an IDE) runs the test. */
    private val assets = listOf(File("src/main/assets"), File("androidApp/src/main/assets"))
        .first { File(it, "audio").isDirectory }
    @Test
    fun `every sound the game can play is a file in the assets`() {
        for (id in SoundMap.ALL_SFX) assertTrue("${SoundMap.sfxFile(id)} exists", File(assets, SoundMap.sfxFile(id)).isFile)
        for (t in Track.entries) assertTrue("${t.file} exists", File(assets, t.file).isFile)
        assertTrue(SoundMap.CLICK in SoundMap.ALL_SFX)
        assertTrue(SoundMap.GAME_OVER in SoundMap.ALL_SFX)
    }

    @Test
    fun `no audio file is shipped that nothing plays`() {
        val used = SoundMap.ALL_SFX.map { SoundMap.sfxFile(it) } + Track.entries.map { it.file }
        val shipped = File(assets, "audio").walk().filter { it.isFile }.map { it.relativeTo(assets).invariantSeparatorsPath }.toSet()
        assertEquals(used.toSet(), shipped)
    }
}
