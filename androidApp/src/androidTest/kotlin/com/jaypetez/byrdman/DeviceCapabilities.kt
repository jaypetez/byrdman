package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Picture
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue

/**
 * What a test emulator can do, asked of the device itself (never its model name), so a test that
 * needs a capability skips with a reason on a device without it instead of failing (#43). The
 * `aosp_atd` AVDs (`byrdman_test*`) are slimmed images: no SystemUI and no GPU readback. Run the
 * skipped tests on `byrdman_render` (emulator-5570, a Google Play image).
 */
object DeviceCapabilities {
    /** A picture played into a bitmap the way the GPU draws the game view, or null where the device can't. */
    fun gpuFrame(picture: Picture): Bitmap? = Bitmap.createBitmap(picture)?.copy(Bitmap.Config.ARGB_8888, false)

    /** Skips the test unless a red picture comes back from the GPU path as red (ATD images return null or black). */
    fun assumeGpuScreenshots() {
        val p = Picture()
        p.beginRecording(8, 8).drawColor(Color.RED)
        p.endRecording()
        val probe = runCatching { gpuFrame(p)?.getPixel(4, 4) }
        val px = probe.getOrNull()
        assumeTrue("this device can't read back a GPU frame (got ${probe.exceptionOrNull() ?: px?.let { Integer.toHexString(it) }}; an aosp_atd image?); run on byrdman_render (emulator-5570)", px == Color.RED)
    }

    /** Skips the test unless the device has a SystemUI (the notification shade). */
    fun assumeSystemUi() {
        val out = shell("pm path com.android.systemui")
        assumeTrue("this device has no com.android.systemui (an aosp_atd image?), so there is no notification shade; run on byrdman_render (emulator-5570)", out.contains("package:"))
    }

    fun shell(cmd: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
