package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text

/** How far a finger must move before a touch counts as a swipe. */
enum class Sensitivity(val slopFactor: Float) {
    LOW(1.5f),
    NORMAL(1f),
    HIGH(0.65f),
    ;

    /** Its name as Settings says it (#17): `sensitivity_<name>` in the string table. */
    private val labelKey = "sensitivity_${name.lowercase()}"
    val label get() = Text[labelKey]
}

/**
 * How big menu text is (#146): a multiplier on every menu line's size. The in-play HUD keeps its
 * own size (it is sized for the thumb and the screen's density, #195). [TextFit] still shrinks a
 * line to its room, never below [TextFit.MIN_UNITS], and wraps it when even that won't fit.
 */
enum class TextSize(val scale: Float) {
    NORMAL(1f),
    LARGE(1.15f),
    LARGEST(1.3f);

    /** Its name as Settings says it (#17): `text_size_<name>` in the string table. */
    private val labelKey = "text_size_${name.lowercase()}"
    val label get() = Text[labelKey]

    companion object {
        /** A first launch's text size from the phone's font size ([fontScale], 1 = default). */
        fun forFontScale(fontScale: Float): TextSize = when {
            fontScale >= 1.3f -> LARGEST
            fontScale >= 1.15f -> LARGE
            else -> NORMAL
        }
    }
}

/**
 * What the phone's own accessibility settings say, read once at launch (#146, #208): the defaults a
 * player who never chose gets. [noAnimations]: Accessibility > Remove animations (the animator
 * duration scale is 0). [fontScale]: the phone's font size.
 */
data class PhoneAccess(val noAnimations: Boolean = false, val fontScale: Float = 1f) {
    companion object {
        val DEFAULT = PhoneAccess()
    }
}

/**
 * Everything the player can change. Pure Kotlin, saved as one line of text (see [encode]) next
 * to [Progress]. Unknown or broken values fall back to the defaults one by one, so an old or
 * damaged save never loses the rest.
 *
 * Every setting exists here from the start so the save format stays stable. Which ones are
 * shown is up to [Menu.settingRows]: a setting appears once the batch that makes it work lands.
 */
data class Settings(
    val music: Boolean = true,
    val musicVolume: Int = 80,
    val sfx: Boolean = true,
    val sfxVolume: Int = 100,
    /**
     * Stay quiet while the phone is on silent or vibrate. Off by default (#212): game sound follows
     * the media volume, as in other Android games; this is an extra switch for those who want it.
     */
    val quietOnSilent: Boolean = false,
    val haptics: Boolean = true,
    val screenShake: Boolean = true,
    val reducedMotion: Boolean = false,
    /** Percent of normal game speed: one of [SPEEDS]. */
    val gameSpeed: Int = 100,
    /** Hearts added to the usual three: 0, 1 or 2. */
    val extraHearts: Int = 0,
    /** Swipe left (not right) to throw, for a left thumb. */
    val leftHanded: Boolean = false,
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val tutorialDone: Boolean = false,
    /** Show the see-through ghost of your best run on a stage or the daily. */
    val ghost: Boolean = true,
    /** Seasonal event decorations on tiles, backdrops and menus (batch 34). Looks only. */
    val eventDecor: Boolean = true,
    /** Menu text size (#146). */
    val textSize: TextSize = TextSize.NORMAL,
) {
    /** Any setting that makes the game easier: such a clear can't earn the no-damage star. */
    val assisted get() = gameSpeed < 100 || extraHearts > 0

    /**
     * Motion is reduced (#208): the player's REDUCED MOTION, or the phone's Remove animations
     * ([phoneNoAnimations]) whatever the switch says. The menu's row and the renderer both use it.
     */
    fun motionReduced(phoneNoAnimations: Boolean) = reducedMotion || phoneNoAnimations

    /** `v=1;music=1;musicVolume=80;...` */
    fun encode(): String = listOf(
        "v" to VERSION,
        "music" to music.bit, "musicVolume" to musicVolume,
        "sfx" to sfx.bit, "sfxVolume" to sfxVolume,
        "quietOnSilent" to quietOnSilent.bit,
        "haptics" to haptics.bit, "screenShake" to screenShake.bit, "reducedMotion" to reducedMotion.bit,
        "gameSpeed" to gameSpeed, "extraHearts" to extraHearts,
        "leftHanded" to leftHanded.bit, "sensitivity" to sensitivity.name,
        "tutorialDone" to tutorialDone.bit,
        "ghost" to ghost.bit,
        "eventDecor" to eventDecor.bit,
        "textSize" to textSize.name,
    ).joinToString(";") { (k, v) -> "$k=$v" }

    companion object {
        /**
         * 2: the tutorial shipped, so from here on `tutorialDone=0` really means "show it".
         * 3: QUIET ON SILENT defaults to off (#212). Every older line wrote `quietOnSilent=1` whether
         * or not the player chose it, so an older line's value is read as the new default (off).
         * 4: TEXT SIZE (#146). An older line has no size: it takes the phone's font size ([PhoneAccess]).
         */
        const val VERSION = 4
        val VOLUMES = listOf(0, 20, 40, 60, 80, 100)
        val SPEEDS = listOf(70, 85, 100)
        val EXTRA_HEARTS = listOf(0, 1, 2)

        private val Boolean.bit get() = if (this) 1 else 0

        /**
         * Reads [encode]'s text. Each value that can't be read keeps its default.
         *
         * [hasProgress]: the player already has stars. The tutorial is for new players, so it
         * counts as done for anyone who played before it existed: with progress and no settings
         * yet, or with settings saved before version 2 (without the key, or with progress).
         * From version 2 on the saved flag is kept as is, so "replay tutorial" sticks.
         *
         * [phone]: the phone's accessibility settings. A first launch (no line yet) starts with
         * reduced motion on when the phone removes animations (#208), and every line without a text
         * size (a first launch, or one saved before version 4) takes the phone's font size (#146).
         */
        fun decode(text: String?, hasProgress: Boolean = false, phone: PhoneAccess = PhoneAccess.DEFAULT): Settings {
            val d = Settings(textSize = TextSize.forFontScale(phone.fontScale))
            if (text.isNullOrBlank()) return d.copy(tutorialDone = hasProgress, reducedMotion = phone.noAnimations)
            val map = text.split(';').associate { it.substringBefore('=', "") to it.substringAfter('=', "") }
            val version = map["v"]?.toIntOrNull() ?: 0
            fun flag(key: String, default: Boolean) = when (map[key]) { "1" -> true; "0" -> false; else -> default }
            fun pick(key: String, allowed: List<Int>, default: Int) = map[key]?.toIntOrNull()?.takeIf { it in allowed } ?: default
            return Settings(
                music = flag("music", d.music),
                musicVolume = pick("musicVolume", VOLUMES, d.musicVolume),
                sfx = flag("sfx", d.sfx),
                sfxVolume = pick("sfxVolume", VOLUMES, d.sfxVolume),
                // Before version 3 the switch was on unless turned off, and a line can't tell the two
                // apart: everyone gets the new default (off). Those who had turned it off keep it off.
                quietOnSilent = if (version >= 3) flag("quietOnSilent", d.quietOnSilent) else d.quietOnSilent,
                haptics = flag("haptics", d.haptics),
                screenShake = flag("screenShake", d.screenShake),
                reducedMotion = flag("reducedMotion", d.reducedMotion),
                gameSpeed = pick("gameSpeed", SPEEDS, d.gameSpeed),
                extraHearts = pick("extraHearts", EXTRA_HEARTS, d.extraHearts),
                leftHanded = flag("leftHanded", d.leftHanded),
                sensitivity = Sensitivity.entries.firstOrNull { it.name == map["sensitivity"] } ?: d.sensitivity,
                tutorialDone = if (version >= 2) {
                    flag("tutorialDone", d.tutorialDone)
                } else {
                    "tutorialDone" !in map || flag("tutorialDone", false) || hasProgress
                },
                ghost = flag("ghost", d.ghost),
                eventDecor = flag("eventDecor", d.eventDecor),
                textSize = TextSize.entries.firstOrNull { it.name == map["textSize"] } ?: d.textSize,
            )
        }

        /**
         * The value [by] steps from [current] in [values] (+1 up, -1 down), stopping at the ends
         * rather than wrapping round (#225). A value not in the list steps from the nearest end.
         */
        fun <T> step(values: List<T>, current: T, by: Int): T {
            val i = values.indexOf(current)
            val from = if (i >= 0) i else if (by > 0) -1 else values.size
            return values[(from + by).coerceIn(0, values.size - 1)]
        }
    }
}
