package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.FixedTextMeasurer
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.RectF
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The atlas's contract with a backend (#33): who owns a picture's place, and when an upload is done. */
class GpuAtlasTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private fun picture(color: Int, n: Int = 8): Bitmap = Bitmap.createBitmap(IntArray(n * n) { color }, n, n, Bitmap.Config.ARGB_8888)

    @Test
    fun twoAtlasesOverTheSamePicturesEachUploadThem() {
        val pic = picture(Color.RED)
        val a = GpuAtlas()
        val b = GpuAtlas()
        a.locate(pic)
        assertEquals(1, a.uploadCount)
        // The place a set on the picture is a's, not b's: b places and uploads it too.
        b.locate(pic)
        assertEquals(1, b.uploadCount, "a second atlas took the first one's place for the picture")
    }

    @Test
    fun aFrameTheBackendNeverTookKeepsItsUploadsForTheNext() {
        val pic = picture(Color.rgb(250, 40, 40))
        val canvas = Canvas()
        canvas.begin(64, 64)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(pic, null, RectF(16f, 16f, 48f, 48f), Paint())
        val atlas = GpuAtlas()
        val b = GpuBuilder(atlas)
        b.build(canvas.list)
        // That frame never reached the GPU (no drawable): nothing was copied or acknowledged.
        b.build(canvas.list)
        val sw = GpuSoftware(64, 64, atlas)
        sw.upload()
        sw.run(b.frame)
        val px = sw.image().getRGB(32, 32)
        assertEquals(Color.rgb(250, 40, 40), px or (0xFF shl 24), "the sprite is blank: its upload was dropped with the skipped frame")
        assertEquals(0, atlas.uploadCount, "the backend acknowledged them")
    }

    @Test
    fun uploadsMayReuseRoomOnlyAfterAClearOrAnEmptiedPage() {
        val atlas = GpuAtlas()
        val p = picture(Color.GREEN)
        atlas.locate(p)
        assertFalse(atlas.uploadsReuseRoom, "fresh room is never sampled by an earlier frame")
        atlas.acknowledgeUploads()
        atlas.release(p.platform!!)
        assertTrue(atlas.uploadsReuseRoom, "an emptied page is handed out again")
        atlas.acknowledgeUploads()
        assertFalse(atlas.uploadsReuseRoom)
        atlas.clear()
        atlas.locate(p)
        assertTrue(atlas.uploadsReuseRoom, "after a clear every room may have been drawn from")
    }

    @Test
    fun aPictureLetGoBeforeItsUploadIsNotCopied() {
        val atlas = GpuAtlas()
        val p = picture(Color.BLUE)
        val q = picture(Color.YELLOW)
        atlas.locate(p)
        atlas.locate(q)
        atlas.release(p.platform!!)
        assertEquals(1, atlas.uploadCount)
        assertEquals(q.width + 2, atlas.uploadWidth(0))
    }
}
