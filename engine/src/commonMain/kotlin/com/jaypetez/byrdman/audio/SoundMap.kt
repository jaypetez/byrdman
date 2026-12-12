package com.jaypetez.byrdman.audio

import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings

/** A looping music track, and its file under `assets/`. */
enum class Track(val file: String) {
    TITLE("audio/music/title.ogg"),
    MEADOW("audio/music/meadow.ogg"),
    FOREST("audio/music/forest.ogg"),
    BOSS("audio/music/boss.ogg"),
    ENDLESS("audio/music/endless.ogg"),
    SNOW("audio/music/snow.ogg"),
    DESERT("audio/music/desert.ogg"),
    VOLCANO("audio/music/volcano.ogg"),
    SKY("audio/music/sky.ogg"),
    NIGHT("audio/music/night.ogg"),
    /** The giant bat's fight (7-5): its own track, not the other bosses'. */
    BOSS_BAT("audio/music/boss_bat.ogg"),
    /** The coral reef (batch 37): its stages' own track. The crab is fought to the shared [BOSS] track. */
    REEF("audio/music/reef.ogg"),
    /** The Moon (batch 38): its stages' own track (the looping section of emanresU's theme). */
    MOON("audio/music/moon.ogg"),
    /** The giant UFO's fight: its own track (nene's "Boss Battle #6"). */
    BOSS_UFO("audio/music/boss_ufo.ogg"),
    /** The Clockwork Tower (batch 39): its stages' own track (HydroGene's "8-bit Mechanical Complex"). */
    CLOCKWORK("audio/music/clockwork.ogg"),
    /** The Mecha Crow King's phases 1 and 2 (nene's "Boss Battle #8", its loop). */
    BOSS_KING("audio/music/boss_final.ogg"),
    /** His phase 3: the same piece's second version, faster. It takes over at the phase-3 stagger. */
    BOSS_KING_FINAL("audio/music/boss_final2.ogg"),
    ;

    /** The file's name without its folder or extension ("boss_final"): iOS plays `audio/music/<stem>.caf` (#36). */
    val stem: String get() = file.substringAfterLast('/').substringBeforeLast('.')
}

/**
 * What the game sounds like, as pure Kotlin: which effect each [GameEvent] plays, which music
 * goes with each screen, and how loud both are for given [Settings]. [AudioPlayer] only plays
 * what this decides, so all of it is tested on the JVM.
 */
object SoundMap {
    const val CLICK = "click"
    const val STAGE_CLEAR = "stage_clear"
    const val GAME_OVER = "game_over"

    /** The effect for each event. Events not listed (landing, enemy shots, ...) are silent. */
    val EVENT_SOUNDS: Map<GameEvent, String> = mapOf(
        GameEvent.JUMP to "jump",
        GameEvent.DOUBLE_JUMP to "double_jump",
        GameEvent.SLIDE to "slide",
        GameEvent.THROW to "throw",
        GameEvent.BREAK to "break",
        GameEvent.COIN to "coin",
        GameEvent.BIG_COIN to "big_coin",
        // A hidden feather (batch 27): the big coin's chime, the other prize worth hunting.
        GameEvent.FEATHER to "big_coin",
        GameEvent.SEEDS to "seeds",
        GameEvent.HURT to "hurt",
        GameEvent.DIED to "death",
        GameEvent.CHECKPOINT to "checkpoint",
        GameEvent.FINISHED to STAGE_CLEAR,
        GameEvent.SPRING to "spring",
        GameEvent.BOOST to "boost",
        GameEvent.CRUMBLE to "crumble",
        GameEvent.DEFEAT to "defeat",
        GameEvent.SHIELD to "shield",
        GameEvent.SHIELD_BREAK to "shield_break",
        GameEvent.MAGNET to "magnet",
        // Batch 30: mega and the rocket reuse effects already in the pack (no new files). Running out
        // plays the soft give-way scratch (crumble.ogg), a sound no pickup makes, for all three.
        GameEvent.MEGA to "shield",
        GameEvent.ROCKET to "boost",
        GameEvent.POWER_END to "crumble",
        GameEvent.MAGNET_END to "crumble",
        GameEvent.RAPID to "rapid",
        GameEvent.HEART to "heart",
        GameEvent.BOSS_START to "boss_start",
        GameEvent.BOSS_HIT to "boss_hit",
        GameEvent.BOSS_DEFEATED to "boss_defeated",
        // Rides (batch 31) reuse sounds that fit: on with a whoosh, a flip like a double jump, landed
        // flips pay coins, a bubble dodge like a slide. Stepping off is quiet (it is a landing).
        GameEvent.MOUNT to "boost",
        GameEvent.FLIP to "double_jump",
        GameEvent.TRICK to "coin",
        GameEvent.DODGE to "slide",
        // The coral reef (batch 37) reuses the pack too: into the water with a whoosh, a stroke like a
        // jump, and an air bubble's lift like a double jump.
        GameEvent.SPLASH to "slide",
        GameEvent.SWIM to "jump",
        GameEvent.AIR_BUBBLE to "double_jump",
        // The Moon (batch 38) reuses the pack too: a fuel can's jet like a spring, a meteor landing like a block breaking.
        GameEvent.FUEL to "spring",
        GameEvent.METEOR to "break",
        // The Clockwork Tower (batch 39) too: a rung bell chimes like a checkpoint flag, and a beaten phase of the
        // Crow King sounds like a boss waking (his next phase starting).
        GameEvent.BELL to "checkpoint",
        GameEvent.BOSS_PHASE to "boss_start",
    )

    /** Every effect id the game can play: the player preloads all of them. */
    val ALL_SFX: Set<String> = EVENT_SOUNDS.values.toSet() + setOf(CLICK, GAME_OVER)

    fun sfxFile(id: String) = "audio/sfx/$id.ogg"

    /**
     * The effects for one tick's [events], each at most once (three coins in one tick are one
     * ding). A death plays alone, without the hit that caused it; a death that ends the run
     * ([phase] is [Phase.GAME_OVER]: Endless, the daily, a remix, an Iron stage) is the game-over
     * jingle alone (#228). A Zen or stage death respawns: the death effect.
     */
    fun sfxFor(events: List<GameEvent>, phase: Phase): List<String> = ArrayList<String>().also { sfxInto(events, phase, it) }

    /**
     * [sfxFor] written into [out] (cleared first), in the same order: GameView asks every tick, so
     * this makes no set, list or iterator (#61). [out] holds a handful of ids at most, so a linear
     * "already there?" is cheaper than a set.
     */
    fun sfxInto(events: List<GameEvent>, phase: Phase, out: MutableList<String>) {
        out.clear()
        if (events.isEmpty()) return
        var died = false
        for (i in 0 until events.size) {
            val e = events[i]
            if (e == GameEvent.DIED) died = true
            val id = EVENT_SOUNDS[e] ?: continue
            if (!out.contains(id)) out.add(id)
        }
        if (died) {
            out.remove(EVENT_SOUNDS.getValue(GameEvent.HURT))
            if (phase == Phase.GAME_OVER) {
                out.remove(EVENT_SOUNDS.getValue(GameEvent.DIED))
                if (!out.contains(GAME_OVER)) out.add(GAME_OVER)
            }
        }
    }

    /**
     * The music for a [screen] (null: no menus, the view just plays the game). Menus play the
     * title track; a stage plays its world's track, or the boss track while a boss is being
     * fought; Endless (and the daily) has its own. Any run that is over (Endless, or an Iron stage: #228)
     * goes quiet under its banner, so the game-over jingle is heard on its own. The results screen is
     * quiet so the stage-clear jingle is heard on its own, and settings opened from a paused
     * stage keep that stage's music (it isn't restarted, and its volume is what you set).
     */
    fun musicFor(screen: Screen?, mode: Mode, stageId: String, bossFight: Boolean, phase: Phase, finalPhase: Boolean = false): Track? = when (screen) {
        null, is Screen.Playing -> when {
            // The run is over (Endless, or an Iron stage's one life gone): quiet under the banner.
            phase == Phase.GAME_OVER -> null
            // Endless, the daily and a remix (it mixes every world): the Endless track.
            mode != Mode.STAGE -> Track.ENDLESS
            // The Crow King's last phase (batch 39): its own track from the phase-3 stagger on, through a
            // respawn in it too; a retry of the stage starts the run afresh, so it is the stage's track again.
            finalPhase -> Track.BOSS_KING_FINAL
            // The credits flight (batch 40): the meadow's calm track, where the journey began (no new track: the audio budget).
            com.jaypetez.byrdman.core.Credits.isCredits(stageId) -> Track.MEADOW
            bossFight -> when (Progress.worldOf(stageId)) {
                7 -> Track.BOSS_BAT
                9 -> Track.BOSS_UFO
                10 -> Track.BOSS_KING
                else -> Track.BOSS
            }
            Progress.worldOf(stageId) == 2 -> Track.FOREST
            Progress.worldOf(stageId) == 3 -> Track.SNOW
            Progress.worldOf(stageId) == 4 -> Track.DESERT
            Progress.worldOf(stageId) == 5 -> Track.VOLCANO
            Progress.worldOf(stageId) == 6 -> Track.SKY
            Progress.worldOf(stageId) == 7 -> Track.NIGHT
            Progress.worldOf(stageId) == 8 -> Track.REEF
            Progress.worldOf(stageId) == 9 -> Track.MOON
            Progress.worldOf(stageId) == 10 -> Track.CLOCKWORK
            else -> Track.MEADOW
        }
        is Screen.Settings -> if (screen.from is Screen.Playing) musicFor(screen.from, mode, stageId, bossFight, phase, finalPhase) else Track.TITLE
        is Screen.Results -> null
        // The licences (#137): whatever the screen they were opened from plays (Settings', or the quiet credits results).
        is Screen.Licences -> musicFor(screen.back, mode, stageId, bossFight, phase, finalPhase)
        // The ending's panels (batch 40): the same calm track as the credits flight they lead into.
        is Screen.Ending -> Track.MEADOW
        Screen.Title, is Screen.WorldMap, is Screen.PracticeStart, is Screen.Goals, is Screen.Shop, is Screen.Birds, is Screen.RemixMenu,
        is Screen.Paywall, is Screen.ParentGate, is Screen.Support, is Screen.Glimpse -> Track.TITLE
    }

    fun musicFor(screen: Screen?, game: Game): Track? =
        musicFor(screen, game.mode, game.stageId, game.boss != null, game.phase, finalPhase(game))

    /** Whether [game] has reached the Crow King's last phase ([Track.BOSS_KING_FINAL]'s cue). */
    fun finalPhase(game: Game): Boolean = game.phaseReached > 0 && game.phaseReached == Motion.CROW_KING.phases.size - 1

    /** Music volume, 0..1: zero when music is off, or the phone is on silent and that should quiet us. */
    fun musicVolume(s: Settings, phoneSilent: Boolean): Float = volume(s.music, s.musicVolume, s, phoneSilent)

    /** Effects volume, 0..1, by the same rules as [musicVolume]. */
    fun sfxVolume(s: Settings, phoneSilent: Boolean): Float = volume(s.sfx, s.sfxVolume, s, phoneSilent)

    private fun volume(on: Boolean, percent: Int, s: Settings, phoneSilent: Boolean): Float =
        if (!on || (s.quietOnSilent && phoneSilent)) 0f else percent.coerceIn(0, 100) / 100f
}
