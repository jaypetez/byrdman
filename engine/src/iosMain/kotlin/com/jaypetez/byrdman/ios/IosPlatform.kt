@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.jaypetez.byrdman.ios

import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.ImageLoader
import com.jaypetez.byrdman.host.KeyValueText
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.addressOf
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorRenderingIntent
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGDataProviderCreateWithFilename
import platform.CoreGraphics.CGDataProviderRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreateWithPNGDataProvider
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.darwin.mach_continuous_time
import platform.darwin.mach_timebase_info
import platform.darwin.mach_timebase_info_data_t

/** The clocks the iOS app uses (#33): time since boot, counting sleep (`mach_continuous_time`). */
internal object IosClock {
    private val numer: Long
    private val denom: Long

    init {
        val (n, d) = memScoped {
            val info = alloc<mach_timebase_info_data_t>()
            mach_timebase_info(info.ptr)
            info.numer.toLong() to info.denom.toLong()
        }
        numer = n
        denom = if (d == 0L) 1L else d
    }

    /** Nanoseconds since boot, counting sleep: monotonic, and not moved by changing the date. */
    fun nanos(): Long = mach_continuous_time().toLong() * numer / denom

    /** Milliseconds since boot (the grown-up check's wait, as Android's `elapsedRealtime`). */
    fun millis(): Long = nanos() / 1_000_000L
}

/** Pictures from the app bundle's `assets/` folder (the same files as Android's assets), decoded by Core Graphics. */
internal object IosImages : ImageLoader {
    private val root: String = (NSBundle.mainBundle.resourcePath ?: "") + "/assets/"

    override fun load(path: String): Bitmap {
        val (px, w, h) = readPng(root + path) ?: error("can't read $path")
        return Bitmap.asset(path, px, w, h)
    }

    /** A PNG file's pixels as straight-alpha ARGB, with its size; null when it can't be read. */
    fun readPng(file: String): Triple<IntArray, Int, Int>? {
        val provider = CGDataProviderCreateWithFilename(file) ?: return null
        val image = CGImageCreateWithPNGDataProvider(provider, null, false, CGColorRenderingIntent.kCGRenderingIntentDefault)
        CGDataProviderRelease(provider)
        if (image == null) return null
        val w = CGImageGetWidth(image).toInt()
        val h = CGImageGetHeight(image).toInt()
        val px = IntArray(w * h)
        val space = CGColorSpaceCreateDeviceRGB()
        px.usePinned { pin ->
            // Premultiplied BGRA in memory: read as little-endian ints, each pixel is 0xAARRGGBB.
            val ctx = CGBitmapContextCreate(
                pin.addressOf(0), w.convert(), h.convert(), 8u, (w * 4).convert(), space,
                CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little,
            )
            CGContextDrawImage(ctx, CGRectMake(0.0, 0.0, w.toDouble(), h.toDouble()), image)
            CGContextRelease(ctx)
        }
        CGColorSpaceRelease(space)
        CGImageRelease(image)
        for (i in px.indices) px[i] = unpremultiply(px[i])
        return Triple(px, w, h)
    }

    fun unpremultiply(p: Int): Int {
        val a = p ushr 24
        if (a == 255 || a == 0) return if (a == 0) 0 else p
        fun ch(v: Int) = ((v * 255 + a / 2) / a).coerceAtMost(255)
        return (a shl 24) or (ch((p shr 16) and 0xFF) shl 16) or (ch((p shr 8) and 0xFF) shl 8) or ch(p and 0xFF)
    }

    /** A text file from `assets/` (the licences), or "" when it isn't there. */
    fun text(path: String): String = NSString.stringWithContentsOfFile(root + path, NSUTF8StringEncoding, null) ?: ""
}

/** The main save (progress, settings): NSUserDefaults, backed up with the device as Android's `byrdman.xml` is. */
internal class DefaultsKeyValue : KeyValue {
    private val d = NSUserDefaults.standardUserDefaults

    override fun getBoolean(key: String, default: Boolean): Boolean = if (d.objectForKey(key) == null) default else d.boolForKey(key)
    override fun putBoolean(key: String, value: Boolean) = d.setBool(value, forKey = key)
    override fun getString(key: String): String? = d.stringForKey(key)
    override fun putString(key: String, value: String?) {
        if (value == null) d.removeObjectForKey(key) else d.setObject(value, forKey = key)
    }

    override fun flush(): Boolean = d.synchronize()
}

/** A small file in Application Support marked isExcludedFromBackup (the grown-up check, the unlock). */
internal object BackupExcludedFiles {
    private val dir: String by lazy {
        val base = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: ""
        NSFileManager.defaultManager.createDirectoryAtPath(base, withIntermediateDirectories = true, attributes = null, error = null)
        base
    }

    fun path(name: String) = "$dir/$name.txt"

    fun open(name: String): KeyValue {
        val file = path(name)
        val text = NSString.stringWithContentsOfFile(file, NSUTF8StringEncoding, null)
        return KeyValueText(text) { content ->
            val ok = NSString.create(string = content).writeToFile(file, atomically = true, encoding = NSUTF8StringEncoding, error = null)
            // An atomic write replaces the file: mark the new one again.
            if (ok) NSURL.fileURLWithPath(file).setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = null)
            ok
        }
    }

    /** Tests: removes the file (a fresh install's state). */
    fun delete(name: String) {
        NSFileManager.defaultManager.removeItemAtPath(path(name), error = null)
    }
}
