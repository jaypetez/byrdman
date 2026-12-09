package com.jaypetez.byrdman.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The shipped audio files themselves: real Ogg streams, small, and credited. */
class AudioAssetsTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets"), File("android-game/app/src/main/assets"))
        .first { File(it, "audio").isDirectory }
    private val files = File(assets, "audio").walk().filter { it.isFile }.toList()

    @Test
    fun `every audio file is an Ogg stream`() {
        assertTrue("audio files found", files.size >= Track.entries.size + SoundMap.ALL_SFX.size)
        for (f in files) {
            assertTrue("${f.name} is .ogg", f.name.endsWith(".ogg"))
            val head = f.inputStream().use { it.readNBytes(4) }
            assertArrayEquals("${f.name} starts with OggS", "OggS".toByteArray(), head)
            // A Vorbis stream names its codec in the first page.
            val first = f.inputStream().use { it.readNBytes(64) }.toString(Charsets.ISO_8859_1)
            assertTrue("${f.name} is Vorbis", "vorbis" in first)
        }
    }

    @Test
    fun `every music track was re-encoded like the others - stereo 44,1 kHz at 90 to 200 kbps`() {
        // A track shipped as downloaded (louder, about 350 kbps) skipped the levelling pass; the
        // levelled ones all came out of the same encoder at 100 to 160 kbps.
        for (f in files.filter { it.parentFile.name == "music" }) {
            val b = f.readBytes()
            // The identification header: "\u0001vorbis", version (4), channels (1), rate (4).
            val id = String(b, Charsets.ISO_8859_1).indexOf("\u0001vorbis")
            assertTrue("${f.name} has a Vorbis header", id >= 0)
            val channels = b[id + 11].toInt()
            val rate = le(b, id + 12, 4)
            // The last page's granule position is the stream's length in samples.
            val last = String(b, Charsets.ISO_8859_1).lastIndexOf("OggS")
            val seconds = le(b, last + 6, 8).toDouble() / rate
            val kbps = b.size * 8 / seconds / 1000
            assertTrue("${f.name}: $channels channels", channels == 2)
            assertTrue("${f.name}: $rate Hz", rate == 44_100L)
            assertTrue("${f.name}: ${kbps.toInt()} kbps over ${seconds.toInt()} s", kbps in 90.0..200.0)
        }
    }

    @Test
    fun `every music track has its file, the desert's, the volcano's and the sky's included, and none is shared`() {
        for (t in Track.entries) assertTrue("${t.name}: ${t.file}", File(assets, t.file).isFile)
        assertTrue("World 4 has its own track", Track.DESERT.file.endsWith("desert.ogg"))
        assertTrue(Track.entries.map { it.file }.distinct().size == Track.entries.size)
        // Levelled like the others (the levelled tracks come out of the encoder at 100-160 kbps; see above).
        assertTrue(File(assets, Track.DESERT.file).length() in 300_000L..1_500_000L)
        assertTrue("World 5 has its own track", Track.VOLCANO.file.endsWith("volcano.ogg"))
        assertTrue(File(assets, Track.VOLCANO.file).length() in 300_000L..1_500_000L)
        assertTrue("World 6 has its own track", Track.SKY.file.endsWith("sky.ogg"))
        assertTrue(File(assets, Track.SKY.file).length() in 300_000L..1_500_000L)
        assertTrue("World 7 has its own track", Track.NIGHT.file.endsWith("night.ogg"))
        assertTrue(File(assets, Track.NIGHT.file).length() in 300_000L..1_500_000L)
        assertTrue("the bat has its own boss track", Track.BOSS_BAT.file.endsWith("boss_bat.ogg") && Track.BOSS_BAT.file != Track.BOSS.file)
        assertTrue(File(assets, Track.BOSS_BAT.file).length() in 300_000L..1_500_000L)
        assertTrue(File(assets, Track.REEF.file).length() in 300_000L..1_500_000L)
        // The Moon (batch 38): its stages' track, and the UFO's own boss track (a longer piece).
        assertTrue(File(assets, Track.MOON.file).length() in 300_000L..1_500_000L)
        assertTrue("the UFO has its own boss track", Track.BOSS_UFO.file.endsWith("boss_ufo.ogg") && Track.BOSS_UFO.file != Track.BOSS.file)
        assertTrue(File(assets, Track.BOSS_UFO.file).length() in 300_000L..1_800_000L)
        // The Clockwork Tower (batch 39): its stages' track (a long seamless loop), and the Crow King's two.
        assertTrue("World 10 has its own track", Track.CLOCKWORK.file.endsWith("clockwork.ogg"))
        assertTrue(File(assets, Track.CLOCKWORK.file).length() in 300_000L..2_400_000L)
        for (t in listOf(Track.BOSS_KING, Track.BOSS_KING_FINAL)) {
            assertTrue("the Crow King has his own tracks: $t", t.file != Track.BOSS.file && t.file.startsWith("audio/music/boss_final"))
            assertTrue(File(assets, t.file).length() in 300_000L..1_000_000L)
        }
    }

    @Test
    fun `the night city's and the coral reef's tracks have their CC0 licences recorded from their source pages`() {
        val record = listOf(File(assets, "../../../../research/AUDIO-LICENCES.md"), File("research/AUDIO-LICENCES.md"), File("../research/AUDIO-LICENCES.md"))
            .first { it.isFile }.readText()
        for (file in listOf("music/boss_bat.ogg", "music/night.ogg", "music/reef.ogg", "music/moon.ogg", "music/boss_ufo.ogg")) {
            val section = record.substringAfter("`$file`", "").substringBefore("\n## ")
            assertTrue("$file has a licence record", section.isNotEmpty())
            assertTrue("$file: the source page's licence wording", "CC0" in section && "https://opengameart.org/" in section)
            assertTrue("$file: a decision", "**Decision:** CC0 confirmed" in section)
        }
    }

    @Test
    fun `no two worlds play the same music, whatever their files are called`() {
        // Each track's length in samples (from its last Ogg page) and its loudness-matched bytes: the
        // same source tune encoded twice has the same length to the sample.
        fun samples(f: File): Long {
            val b = f.readBytes()
            val last = String(b, Charsets.ISO_8859_1).lastIndexOf("OggS")
            return le(b, last + 6, 8)
        }
        val lengths = Track.entries.associateWith { samples(File(assets, it.file)) }
        assertTrue("tracks share a tune: $lengths", lengths.values.toSet().size == lengths.size)
    }

    @Test
    fun `no music track carries ANDROID_LOOP, so each one ends and the next player in the chain takes over - 158`() {
        // The tag makes Android's player loop the file itself (a seek to 0 at the end, the same stop and
        // restart as isLooping), and it never reports the end: setNextMediaPlayer's hand-over would
        // never happen. Gapless looping is the chain's job (AudioPlayer.Voice), so no file may have it.
        for (t in Track.entries) {
            val b = File(assets, t.file).readBytes()
            val comments = vorbisComments(b)
            assertTrue("${t.file}: no ANDROID_LOOP in its Vorbis comments ($comments)", comments.none { it.uppercase().startsWith("ANDROID_LOOP") })
        }
    }

    /** The Vorbis comment header's user comments ("\u0003vorbis", vendor length + vendor, count, then length + text each). */
    private fun vorbisComments(b: ByteArray): List<String> {
        val at = String(b, Charsets.ISO_8859_1).indexOf("\u0003vorbis")
        assertTrue("a comment header", at >= 0)
        var p = at + 7
        p += 4 + le(b, p, 4).toInt()
        val count = le(b, p, 4).toInt()
        p += 4
        return (0 until count).map {
            val n = le(b, p, 4).toInt()
            String(b, p + 4, n, Charsets.UTF_8).also { p += 4 + n }
        }
    }

    private fun le(b: ByteArray, at: Int, n: Int) = (0 until n).fold(0L) { acc, i -> acc or ((b[at + i].toLong() and 0xff) shl (8 * i)) }

    @Test
    fun `audio stays within its size budget`() {
        val total = files.sumOf { it.length() }
        assertTrue("all audio is $total bytes, budget $BUDGET", total <= BUDGET)
        for (f in files.filter { it.parentFile.name == "sfx" }) assertTrue("${f.name} is a short effect", f.length() <= 64 * 1024)
    }

    @Test
    fun `every audio file is credited`() {
        val credits = listOf(File(assets, "../../../../CREDITS.md"), File("CREDITS.md"), File("../CREDITS.md")).first { it.isFile }.readText()
        for (f in files) assertTrue("${f.parentFile.name}/${f.name} in CREDITS.md", "${f.parentFile.name}/${f.name}" in credits)
    }

    private companion object {
        /**
         * 18 MiB (batch 39): raised from 14 (the Moon's, batch 38) only as far as World 10's three
         * tracks need (the Clockwork Tower's, and the Crow King's two: 3.73 MiB together), rounded up
         * to a whole MiB: 18,590,747 bytes in all, 283,621 to spare. World 10 is the last world.
         */
        const val BUDGET = 18L * 1024 * 1024
    }
}
