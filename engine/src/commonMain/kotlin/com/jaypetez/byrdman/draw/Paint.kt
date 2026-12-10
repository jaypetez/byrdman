package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.JvmSynchronized

/**
 * How a shape, a sprite or a line of text is drawn: colour, fill or stroke, text size, tint, gradient
 * and blend mode, with Android `Paint`'s names and defaults. Recording a draw copies the paint's state
 * into the [DrawList] (once per change, not per draw), so a paint can change between draws freely.
 *
 * Flags and enums a renderer never set stay "unset", so a backend leaves its platform's own default
 * in place: replayed on Android, an untouched paint is exactly a new `android.graphics.Paint`.
 */
class Paint(flags: Int = 0) : Resource() {
    enum class Style { FILL, STROKE, FILL_AND_STROKE }
    enum class Cap { BUTT, ROUND, SQUARE }
    enum class Join { MITER, ROUND, BEVEL }
    enum class Align { LEFT, CENTER, RIGHT }

    /** The flags it was made with ([ANTI_ALIAS_FLAG]): a backend makes its own paint with the same. */
    var constructorFlags: Int = flags
        private set

    /** This paint, for a backend to keep one platform paint per paint. */
    val id: Int = nextId()

    /** Where [DrawList] last copied this paint, so an unchanged paint is copied once a frame. */
    internal var recordedIn: DrawList? = null
    internal var recordedFrame = -1
    internal var recordedIndex = -1
    internal var recordedVersion = -1
    internal var recordedShaderVersion = -1

    /** Bumped by every change, so recording knows when to copy the state again. */
    var version: Int = 0
        private set

    constructor(other: Paint) : this(other.constructorFlags) {
        set(other)
    }

    /** Copies everything from [other] (Android's `Paint.set`). */
    fun set(other: Paint) {
        constructorFlags = other.constructorFlags
        color = other.color
        triFlags = other.triFlags
        styleSet = other.styleSet
        capSet = other.capSet
        joinSet = other.joinSet
        alignSet = other.alignSet
        strokeWidthSet = other.strokeWidthSet
        textSizeSet = other.textSizeSet
        strokeMiterSet = other.strokeMiterSet
        shader = other.shader
        colorFilter = other.colorFilter
        xfermode = other.xfermode
        pathEffect = other.pathEffect
        shadowRadius = other.shadowRadius
        shadowDx = other.shadowDx
        shadowDy = other.shadowDy
        shadowColor = other.shadowColor
        version++
    }

    var color: Int = Color.BLACK
        set(value) {
            field = value
            version++
        }

    /** The colour's alpha, as Android sets it (out-of-range values wrap the way its packing does). */
    var alpha: Int
        get() = color ushr 24
        set(value) {
            val a = ((value / 255.0f) * 255.0f + 0.5f).toInt()
            color = (color and 0xFFFFFF) or (a shl 24)
        }

    /** Two bits a flag: 0 unset (the platform's default), 1 false, 2 true. */
    var triFlags: Int = 0
        private set

    private fun flag(shift: Int, default: Boolean): Boolean = when ((triFlags shr shift) and 3) {
        1 -> false
        2 -> true
        else -> default
    }

    private fun setFlag(shift: Int, on: Boolean) {
        triFlags = (triFlags and (3 shl shift).inv()) or ((if (on) 2 else 1) shl shift)
        version++
    }

    var isAntiAlias: Boolean
        get() = flag(AA_SHIFT, constructorFlags and ANTI_ALIAS_FLAG != 0)
        set(value) = setFlag(AA_SHIFT, value)
    var isFilterBitmap: Boolean
        get() = flag(FILTER_SHIFT, constructorFlags and FILTER_BITMAP_FLAG != 0)
        set(value) = setFlag(FILTER_SHIFT, value)
    var isFakeBoldText: Boolean
        get() = flag(BOLD_SHIFT, constructorFlags and FAKE_BOLD_TEXT_FLAG != 0)
        set(value) = setFlag(BOLD_SHIFT, value)
    var isDither: Boolean
        get() = flag(DITHER_SHIFT, constructorFlags and DITHER_FLAG != 0)
        set(value) = setFlag(DITHER_SHIFT, value)

    /** -1: unset; else the enum's ordinal. */
    var styleSet = -1
        private set
    var capSet = -1
        private set
    var joinSet = -1
        private set
    var alignSet = -1
        private set

    var style: Style
        get() = if (styleSet < 0) Style.FILL else Style.entries[styleSet]
        set(value) {
            styleSet = value.ordinal
            version++
        }
    var strokeCap: Cap
        get() = if (capSet < 0) Cap.BUTT else Cap.entries[capSet]
        set(value) {
            capSet = value.ordinal
            version++
        }
    var strokeJoin: Join
        get() = if (joinSet < 0) Join.MITER else Join.entries[joinSet]
        set(value) {
            joinSet = value.ordinal
            version++
        }
    var textAlign: Align
        get() = if (alignSet < 0) Align.LEFT else Align.entries[alignSet]
        set(value) {
            alignSet = value.ordinal
            version++
        }

    /** NaN: unset. */
    var strokeWidthSet = Float.NaN
        private set
    var textSizeSet = Float.NaN
        private set
    var strokeMiterSet = Float.NaN
        private set

    var strokeWidth: Float
        get() = if (strokeWidthSet.isNaN()) 0f else strokeWidthSet
        set(value) {
            strokeWidthSet = value
            version++
        }
    var textSize: Float
        get() = if (textSizeSet.isNaN()) DEFAULT_TEXT_SIZE else textSizeSet
        set(value) {
            textSizeSet = value
            version++
        }
    var strokeMiter: Float
        get() = if (strokeMiterSet.isNaN()) 4f else strokeMiterSet
        set(value) {
            strokeMiterSet = value
            version++
        }

    var shader: Shader? = null
        set(value) {
            field = value
            version++
        }
    var colorFilter: ColorFilter? = null
        set(value) {
            field = value
            version++
        }
    var xfermode: PorterDuffXfermode? = null
        set(value) {
            field = value
            version++
        }
    var pathEffect: PathEffect? = null
        set(value) {
            field = value
            version++
        }

    /** The shadow under what this paint draws: radius 0 is none. */
    var shadowRadius = 0f
        private set
    var shadowDx = 0f
        private set
    var shadowDy = 0f
        private set
    var shadowColor = 0
        private set

    fun setShadowLayer(radius: Float, dx: Float, dy: Float, shadowColor: Int) {
        shadowRadius = radius
        shadowDx = dx
        shadowDy = dy
        this.shadowColor = shadowColor
        version++
    }

    fun clearShadowLayer() = setShadowLayer(0f, 0f, 0f, 0)

    /** How wide [text] is drawn with this paint, measured by the platform's fonts ([DrawPlatform.text]). */
    fun measureText(text: String): Float = DrawPlatform.text.measure(this, text, 0, text.length)

    /** How wide [count] characters of [text] from [start] are drawn with this paint. */
    fun measureText(text: CharArray, start: Int, count: Int): Float = DrawPlatform.text.measure(this, text, start, count)

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
        const val DITHER_FLAG = 4
        const val FAKE_BOLD_TEXT_FLAG = 32

        const val AA_SHIFT = 0
        const val FILTER_SHIFT = 2
        const val BOLD_SHIFT = 4
        const val DITHER_SHIFT = 6

        /** Android's default text size, used only where a paint is measured or drawn without one set. */
        const val DEFAULT_TEXT_SIZE = 12f

        private var ids = 0

        @JvmSynchronized
        private fun nextId(): Int = ids++
    }
}
