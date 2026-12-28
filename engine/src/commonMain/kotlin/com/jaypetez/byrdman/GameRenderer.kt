package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.ImageLoader
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.LightingColorFilter
import com.jaypetez.byrdman.draw.LinearGradient
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.PixelFont
import com.jaypetez.byrdman.draw.Rect
import com.jaypetez.byrdman.text.Names
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.draw.Shader
import com.jaypetez.byrdman.art.BackdropArt
import com.jaypetez.byrdman.art.BossLooks
import com.jaypetez.byrdman.art.StarArt
import com.jaypetez.byrdman.art.ByrdmanSprites
import com.jaypetez.byrdman.art.ClockSprites
import com.jaypetez.byrdman.art.CritterCoat
import com.jaypetez.byrdman.art.ControlIcons
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.art.DesertSprites
import com.jaypetez.byrdman.art.FeatherArt
import com.jaypetez.byrdman.art.MoonSprites
import com.jaypetez.byrdman.art.Flashes
import com.jaypetez.byrdman.art.RidePose
import com.jaypetez.byrdman.art.StageLooks
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageBackdrop
import com.jaypetez.byrdman.core.StageLook
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.core.TargetTimes
import com.jaypetez.byrdman.ui.BonusOutcome
import com.jaypetez.byrdman.ui.BossBanner
import com.jaypetez.byrdman.ui.TextMeasure
import com.jaypetez.byrdman.ui.epochDay
import com.jaypetez.byrdman.ui.BonusRules
import com.jaypetez.byrdman.ui.Button
import com.jaypetez.byrdman.ui.ButtonText
import com.jaypetez.byrdman.ui.Counts
import com.jaypetez.byrdman.ui.Cues
import com.jaypetez.byrdman.ui.Licences
import com.jaypetez.byrdman.ui.DailyLayout
import com.jaypetez.byrdman.ui.DailyRecord
import com.jaypetez.byrdman.ui.EndingRules
import com.jaypetez.byrdman.ui.FullFlightRules
import com.jaypetez.byrdman.ui.Upsell
import com.jaypetez.byrdman.ui.SupporterRules
import com.jaypetez.byrdman.ui.StageCard
import com.jaypetez.byrdman.ui.Words
import com.jaypetez.byrdman.ui.EventKey
import com.jaypetez.byrdman.ui.Events
import com.jaypetez.byrdman.ui.SeasonEvent
import com.jaypetez.byrdman.ui.MonthDay
import com.jaypetez.byrdman.ui.Dates
import com.jaypetez.byrdman.art.EventDecor
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.GoalsLayout
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.SafeArea
import com.jaypetez.byrdman.ui.TextFit
import com.jaypetez.byrdman.ui.TitleLayout
import com.jaypetez.byrdman.ui.WorldMapLook
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Move
import com.jaypetez.byrdman.ui.Outfit
import com.jaypetez.byrdman.ui.PowerRings
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.ReadyLayout
import com.jaypetez.byrdman.ui.RidePrompt
import com.jaypetez.byrdman.ui.RemixLayout
import com.jaypetez.byrdman.ui.LockedTag
import com.jaypetez.byrdman.ui.RemixRecord
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.ShopItem
import com.jaypetez.byrdman.ui.Birds
import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.ui.ShopKind
import com.jaypetez.byrdman.ui.ShopLayout
import com.jaypetez.byrdman.ui.Stat
import com.jaypetez.byrdman.ui.Tutorial
import com.jaypetez.byrdman.ui.TutorialStep
import com.jaypetez.byrdman.ui.Upgrade
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws a [Game] with the Kenney Pixel Platformer art (CC0, `assets/kenney/`) and Byrdman's
 * own pixel sprites, plus parallax backgrounds, particles and screen shake.
 *
 * One world unit is one pixel of the art. The view is [Config.VIEW_ROWS] tiles tall and is
 * scaled up with nearest-neighbour filtering, so pixels stay crisp. Particles and shake are
 * looks only: they live here, never in the game, so they can't affect play or replays.
 */
class GameRenderer(images: ImageLoader) {
    /** The platform backend's own state for this renderer (Android: its draw list and Canvas backend), kept here so a frame finds it with nothing allocated. */
    var backendState: Any? = null

    /** The boss's box, filled in each frame it is drawn (nothing allocated, #30). */
    private val bossScratch = com.jaypetez.byrdman.core.MutableBox()

    /** The world of the stage last drawn, and its id (worked out once per stage). */
    private var worldFor: String? = null
    private var worldNow = -1

    private val tiles = images.load("kenney/tiles.png")
    private val chars = images.load("kenney/characters.png")
    private val backgrounds = images.load("kenney/backgrounds.png")
    /** World 4's own art (scorpion, tumbleweed, cactus, vulture, bone, quicksand), made once. */
    private val desertNames: List<String> = DesertSprites.ALL.keys.toList()
    private val desertIndex: Map<String, Int> = desertNames.withIndex().associate { (i, n) -> n to i }
    private val desert: Array<Bitmap> = Array(desertNames.size) { i ->
        val rows = DesertSprites.ALL.getValue(desertNames[i])
        Bitmap.createBitmap(DesertSprites.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    /** Which desert pictures the last frame drew, by index (a flag each: nothing allocated per frame). */
    private val desertFlags = BooleanArray(desertNames.size)
    /** Falling rocks and icicles, and landed ones ([com.jaypetez.byrdman.art.RockArt], #229), made once. */
    private val rockNames: List<String> = com.jaypetez.byrdman.art.RockArt.ALL.keys.toList()
    private val rockArt: Array<Bitmap> = Array(rockNames.size) { i ->
        val rows = com.jaypetez.byrdman.art.RockArt.ALL.getValue(rockNames[i])
        Bitmap.createBitmap(com.jaypetez.byrdman.art.RockArt.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
    }
    private val rockFlags = BooleanArray(rockNames.size)

    /** Tests (#229): the rock pictures the last frame drew, by name. */
    val rocksDrawn: Set<String> get() = rockNames.filterIndexed { i, _ -> rockFlags[i] }.toSet()
    /**
     * Byrdman's frames per bird (its chest mark) and outfit (skin and hat), built the first time each
     * is drawn. Looked up by bird, then outfit, so a frame allocates no key.
     */
    private val looks = HashMap<Bird, HashMap<Outfit, Map<String, Bitmap>>>()

    private fun byrdman(outfit: Outfit, bird: Bird = Bird.STANDARD): Map<String, Bitmap> = looks.getOrPut(bird) { HashMap() }.getOrPut(outfit) {
        val skin = Cosmetics.skin(outfit.skin) ?: Cosmetics.DEFAULT_SKIN
        val hat = Cosmetics.hat(outfit.hat) ?: Cosmetics.NO_HAT
        val palette = ByrdmanSprites.palette(skin, hat, bird)
        ByrdmanSprites.ALL.mapValues { (_, all) ->
            val rows = ByrdmanSprites.dress(ByrdmanSprites.mark(ByrdmanSprites.trim(all), bird), hat)
            Bitmap.createBitmap(ByrdmanSprites.pixels(rows, palette), rows[0].length, rows.size, Bitmap.Config.ARGB_8888)
        }
    }

    /** What Byrdman wears in game (the view sets it from the saved wardrobe). Looks only. */
    @Volatile var outfit = Outfit()

    /** The outfit the player was last drawn in during a game (tests check the shop's pick reached the game). */
    @Volatile var lastDrawnOutfit: Outfit? = null
        private set

    /** The bird the player was last drawn as during a game (tests check the birds page's pick reached the game). */
    @Volatile var lastDrawnBird: Bird? = null
        private set

    /** The world's look. The content batch picks one per world. */
    var theme: TileArt.Theme = TileArt.MEADOW
        set(value) {
            field = value
            fillColor = backgroundColor(value.bgFill)
            updateGround()
        }
    private var fillColor = backgroundColor(theme.bgFill)

    /**
     * The stage's time of day and weather (see [StageLooks]). [draw] sets it from the game; the
     * menus use the default. Looks only.
     */
    var look: StageLook = StageLook.DEFAULT
        private set(value) {
            if (field == value && skyLook != null) return
            field = value
            val sky = StageLooks.sky(value.time)
            skyLook = sky
            backdropPaint.colorFilter = filter(sky.backdrop)
            terrainPaint.colorFilter = filter(sky.tiles)
            updateGround()
            skyShaderFor = -1f
        }
    private var skyLook: StageLooks.Sky? = null
    private val sky get() = skyLook ?: StageLooks.sky(look.time)
    private var lookStage: String? = null
    private var lookSeed = 0L

    private fun filter(t: StageLooks.Tint) = if (t.none) null else LightingColorFilter(t.mul, t.add)

    /**
     * The ground tiles' paint: the time of day's tint, after the theme's own [TileArt.Theme.ground]
     * colour matrix when it has one (the volcano's basalt). Rebuilt only when the theme or the time
     * of day changes, never per frame.
     */
    /** How many times the ground paint was rebuilt (tests: never per frame, on a map or in a stage). */
    @Volatile var groundBuilds = 0
        private set

    private fun updateGround() {
        groundBuilds++
        val m = theme.ground
        if (m == null) {
            groundPaint.colorFilter = terrainPaint.colorFilter
            return
        }
        val t = StageLooks.sky(look.time).tiles
        val matrix = com.jaypetez.byrdman.draw.ColorMatrix(m)
        if (!t.none) {
            fun ch(c: Int, shift: Int) = (c shr shift and 255).toFloat()
            matrix.postConcat(
                com.jaypetez.byrdman.draw.ColorMatrix(
                    floatArrayOf(
                        ch(t.mul, 16) / 255f, 0f, 0f, 0f, ch(t.add, 16),
                        0f, ch(t.mul, 8) / 255f, 0f, 0f, ch(t.add, 8),
                        0f, 0f, ch(t.mul, 0) / 255f, 0f, ch(t.add, 0),
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        groundPaint.colorFilter = com.jaypetez.byrdman.draw.ColorMatrixColorFilter(matrix)
    }

    /** The look of [g]'s stage (Endless and the daily challenge by seed), worked out once per stage and seed. */
    private fun lookOf(g: Game): StageLook {
        if (g.stageId != lookStage || g.seed != lookSeed) {
            lookStage = g.stageId
            lookSeed = g.seed
            gameLook = Content.default.lookFor(g.stageId, g.seed)
            gameBackdrop = Content.default.backdropFor(g.stageId, g.seed)
        }
        return gameLook
    }
    private var gameLook = StageLook.DEFAULT
    private var gameBackdrop = StageBackdrop.DEFAULT

    /** The parallax scenery set behind the game being drawn ([BackdropArt]); [draw] sets it from the game. Looks only. */
    @Volatile var backdrop: String = StageBackdrop.DEFAULT
        private set

    /** Tests: draw every game in front of this set instead of its stage's own. */
    @Volatile var backdropOverride: String? = null

    /** Draws the backdrop sets (tests read what it drew). */
    val backdrops = BackdropRenderer()

    /**
     * Builds [g]'s backdrop for a screen [height] pixels tall ahead of time, so its first frame
     * only draws. Cheap when it's already built. Call it on the thread that draws.
     */
    fun warm(g: Game, height: Int) {
        if (height <= 0) return
        val time = (lookOverride ?: lookOf(g)).time
        backdrops.prepared(backdropOverride ?: gameBackdrop, height, time)
    }

    /**
     * Tests turn this off to see exactly where the player's sprite is drawn. Only the sprite goes:
     * the shield bubble around him stays, so comparing the two frames finds the sprite alone.
     */
    var drawPlayer = true

    /** Tests turn this off to see exactly where a boss's sprite is drawn (its hearts stay). */
    @Volatile var drawBoss = true

    /** Tests turn this off to see the backdrop behind the HUD (issue #96 measures the big-coin slots against it). */
    @Volatile var showHud = true

    /**
     * Tests turn this off to see the backdrop behind the ground and flying critters (scorpions,
     * squirrels, cannons, flyers, hoverers, divers): issue #99 measures them against it.
     */
    @Volatile var drawCritters = true

    /**
     * Tests turn this off to draw a just-hit boss opaque on the very same frame (same pose, place
     * and background), to measure its hit fade against.
     */
    @Volatile var fadeHitBoss = true

    /** The screen-shake setting. */
    @Volatile var screenShake = true

    /**
     * Reduced motion: no shake, a still background and fewer particles. (Nothing blinks either
     * way: a player who can't be hit, or a boss that was just hit, is drawn faded; see [Flashes].)
     */
    @Volatile var reducedMotion = false

    /** Left-handed controls: the start screen says to swipe left to throw. */
    @Volatile var leftHanded = false

    /** The EVENT DECORATIONS setting (batch 34). Off: no event decorations anywhere. */
    @Volatile var eventDecor = true

    /** The seasonal event a game is drawn for (the view sets it when a run starts), or null. Looks only. */
    @Volatile var event: SeasonEvent? = null

    /** Decoration pieces the last frame drew (tests). */
    @Volatile var decorDrawn = 0
        private set

    /** Every decoration piece as a bitmap, made once (nothing allocated per frame). */
    private val decorBitmaps: Map<String, Bitmap> = EventDecor.ALL.associate { p ->
        p.name to Bitmap.createBitmap(EventDecor.pixels(p), p.width, p.height, Bitmap.Config.ARGB_8888)
    }
    private val decorGround: Map<SeasonEvent, List<Bitmap>> =
        SeasonEvent.entries.associateWith { e -> EventDecor.ground(e).map { decorBitmaps.getValue(it.name) } }
    private val decorSky: Map<SeasonEvent, List<Bitmap>> =
        SeasonEvent.entries.associateWith { e -> EventDecor.sky(e).map { decorBitmaps.getValue(it.name) } }
    private val decorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = false; isAntiAlias = false }
    private val decorSpot = FloatArray(3)

    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }

    /**
     * Every boss's frames ([BossLooks], world order: the crow first, the King's suits last), made
     * once (batch 15): the first three worlds' bosses are drawn from these, and the ending's panels
     * draw every boss from them.
     */
    private val bossBitmaps: Array<Array<Bitmap>> = BossLooks.ALL.map { look ->
        look.frames.map { rows -> Bitmap.createBitmap(look.pixels(rows), rows[0].length, rows.size, Bitmap.Config.ARGB_8888) }.toTypedArray()
    }.toTypedArray()
    private val crowFrames = bossBitmaps[BossLooks.ALL.indexOfFirst { it.kind == EntityKind.CROW }]
    private val owlFrames = bossBitmaps[BossLooks.ALL.indexOfFirst { it.kind == EntityKind.OWL }]
    private val hawkFrames = bossBitmaps[BossLooks.ALL.indexOfFirst { it.kind == EntityKind.HAWK }]

    /** The little crow out of his suit and a gear from it, for the ending's first panel. */
    private val littleCrow: Array<Bitmap> = arrayOf(ClockSprites.CROW_1, ClockSprites.CROW_2).map {
        Bitmap.createBitmap(ClockSprites.pixels(it), it[0].length, it.size, Bitmap.Config.ARGB_8888)
    }.toTypedArray()
    private val suitPiece: Bitmap = Bitmap.createBitmap(ClockSprites.pixels(ClockSprites.PIECE), ClockSprites.PIECE[0].length, ClockSprites.PIECE.size, Bitmap.Config.ARGB_8888)

    /** Tests: the first three worlds' boss drawn in the last frame from [BossSprites] (null: none). */
    @Volatile var bossArtDrawn: EntityKind? = null
        private set

    /** The three tiers' feathers (batch 27), made once. */
    private val featherBitmaps: Array<Bitmap> = Array(3) { i ->
        Bitmap.createBitmap(FeatherArt.pixels(i + 1), FeatherArt.WIDTH, FeatherArt.HEIGHT, Bitmap.Config.ARGB_8888)
    }
    private val featherPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }

    /** Tests: the feathers drawn in the last game frame (not yet found, and already found). */
    @Volatile var feathersDrawn = 0
        private set
    @Volatile var foundFeathersDrawn = 0
        private set

    /** Tests: the target time drawn on each stage card in the last menu frame (#153), by stage id. */
    val cardTargets: MutableMap<String, String> = sharedMap()

    /** Target times as the cards show them ("1:23"), by their ticks (no boxing), each formatted once (#293). */
    private val targetTimeText = IntStrings()

    /** A stage card's target-time place ([StageCard.target]), set afresh for each card (#293). */
    private val cardTarget = FloatArray(4)

    /** Tests: the feather pips drawn on stage cards in the last menu frame, by stage id: the tier shown (4: all done) and the pips lit. */
    val cardFeathers: MutableMap<String, Pair<Int, Int>> = sharedMap()

    /** Tests: the bonus cards drawn in the last menu frame, by world: the lines on it (title, then hint or best). */
    val bonusCards: MutableMap<Int, List<String>> = sharedMap()

    /** Ice, wind, the flood, the chasing wall and the dark (stage gimmicks). Tests read what it drew. */
    val gimmicks = GimmickPainter()
    /** The far scenery, in the time of day's full tint. */
    private val backdropPaint = Paint(pixel)
    /** Ground tiles, in the gentler tint. Hazards, pickups, enemies and the bird are never tinted. */
    private val terrainPaint = Paint(pixel)
    /** The solid ground: [terrainPaint]'s tint, after the theme's own colours (the volcano's basalt). */
    private val groundPaint = Paint(pixel)
    /** Lava, spouts, crumbling basalt and fireballs (world 5). Tests read what it drew. */
    val volcano = VolcanoPainter()
    /** The rides' vehicles and the rail track (batch 31). Tests read what it drew. */
    val rides = RidePainter()
    /** Tests turn this off to compare a frame with and without the vehicle (the bird stays). */
    var drawRide = true
    private val fireBat1 = volcano.indexOf("fireBat1")
    private val fireBat2 = volcano.indexOf("fireBat2")
    private val phoenix1 = volcano.indexOf("phoenix1")
    private val phoenix2 = volcano.indexOf("phoenix2")
    /** Bouncy clouds, ramparts, lightning and the storm eagle's strikes (world 6). Tests read what it drew. */
    val skyCastle = SkyPainter()
    private val eagle1 = skyCastle.indexOf("eagle1")
    private val eagle2 = skyCastle.indexOf("eagle2")
    /** Rooftops, chimneys and smoke, lamps, neon signs and sonic rings (world 7). Tests read what it drew. */
    val night = NightPainter()
    /** The coral reef's water, critters and crab (batch 37). Tests read what it drew. */
    val reef = ReefPainter()
    /** The Moon's rovers, fuel, meteors, crystals and the giant UFO (batch 38). Tests read what it drew. */
    val moon = MoonPainter()
    /** The Clockwork Tower's belts, gears, pendulums, bells, critters, pistons and the Mecha Crow King (batch 39). Tests read what it drew. */
    val clock = ClockPainter()

    /** What Byrdman wears in the ending's panels (the menus set it each frame: a reference, nothing new). */
    private var endingOutfit = Outfit()

    /** The gold Byrdman's outfit (batch 40): made once, so drawing him allocates no key. */
    private val goldOutfit = Outfit(Cosmetics.GOLD_BYRDMAN.id, Cosmetics.NO_HAT.id)

    /** The ending's panels (batch 40). Tests read what it drew. */
    /** Where the ending's boss pictures go (reused: nothing per frame). */
    private val endingDst = RectF()
    private val endingPixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }

    val ending = EndingPainter(
        { c, kind, gold, cx, bottom, wide -> drawBird(c, if (gold) goldOutfit else endingOutfit, "jump", cx, bottom, wide, Bird.entries[kind]) },
        { c, which, frame, cx, bottom, wide, degrees, flip ->
            // The bosses as they are in their fights (#169), the little crow and a gear from the King's suit.
            val bmp = when (which) {
                EndingPainter.LITTLE_CROW -> littleCrow[frame % littleCrow.size]
                EndingPainter.SUIT_PIECE -> suitPiece
                else -> bossBitmaps[which].let { it[frame % it.size] }
            }
            val tall = wide * bmp.height / bmp.width
            endingDst.set(cx - wide / 2, bottom - tall, cx + wide / 2, bottom)
            val turned = degrees != 0f || flip
            if (turned) {
                c.save()
                if (degrees != 0f) c.rotate(degrees, endingDst.centerX(), endingDst.centerY())
                if (flip) c.scale(-1f, 1f, endingDst.centerX(), endingDst.centerY())
            }
            c.drawBitmap(bmp, null, endingDst, endingPixel)
            if (turned) c.restore()
        },
    )

    /** The credits flight's results on show, and what they draw (worked out once per screen). */
    private var creditsShown: Screen.Results? = null
    private var creditsOutfit = Outfit()
    private var creditsLine = ""
    private var creditsThanks = com.jaypetez.byrdman.ui.CreditsRoll.FINALE_LINE
    private var creditsThanksOwner = false

    /**
     * The credits line in lines filled word by word, when it is more than one line (#31: [fitText]'s two
     * halves were each cut short on 4:3, and with the Supporter Pack's thank-you on 16:9 too). Made again
     * only when its text, room or size change, not every frame.
     */
    private var thanksLines: List<String>? = null
    private var thanksSize = 0f
    private var thanksFor: String? = null
    private var thanksRoom = -1f
    private var thanksAsked = -1f
    /** #76: the credits line in the narrower Regular face, a unit from each side (Bold took more than its lines). */
    private var thanksLight = false

    /** The credits line at the bottom of those results, as last drawn, and how many times it was made (tests). */
    val creditsThanksDrawn: String get() = creditsThanks
    @Volatile var creditsThanksBuilt = 0

    /** The ending screen on show, the ticks since its panel came up, and the panel before it (-1: none). */
    private var endingShown: Screen.Ending? = null
    private var endingTicks = 0
    private var endingFrom = -1

    /** The birds owned (by ordinal), for the gold panel: read when an ending screen comes up. */
    private val endingBirds = BooleanArray(Bird.entries.size)

    /**
     * One frame of the ending screen [s] for [menu]'s player: the panel, cross-fading in from the one
     * before. Allocates nothing per frame (AllocationsTest).
     */
    fun drawEnding(c: Canvas, s: Screen.Ending, menu: Menu) {
        val shown = endingShown
        if (s !== shown) {
            endingFrom = if (shown != null && shown.step == s.step - 1) shown.panel else -1
            endingTicks = 0
            endingShown = s
            for (i in endingBirds.indices) endingBirds[i] = menu.progress.birds.owns(Bird.entries[i])
            // What he wears, read once per screen: the wardrobe's lookups walk its shelves (garbage every frame).
            endingOutfit = menu.progress.wardrobe.outfit
        }
        // The tap cue once the panel on show has been up a while (#189).
        val cue = menu.screen == s && EndingRules.cueShows(menu.endingPanelTicks)
        ending.draw(c, s.panel, endingFrom, endingTicks, c.width.toFloat(), c.height.toFloat(), reducedMotion, endingBirds, cue)
    }

    /** The credits flight's sections (batch 40): their looks from the content, made once. */
    private val creditsSections: List<com.jaypetez.byrdman.core.Credits.Section> by lazy { com.jaypetez.byrdman.core.Credits.sections(Content.default) }

    /** Where each section of the credits flight being drawn starts, worked out once per level. */
    private var creditsStarts = FloatArray(0)
    private var creditsLevel: Level? = null

    /** The section drawn last frame, and the ticks since it changed (the old sky fades off over [SECTION_FADE]). */
    private var creditsSection = -1
    private var creditsFadeTicks = SECTION_FADE
    private var creditsVeil = 0

    /** Tests: the credits flight's section the last frame drew (-1: not the credits). */
    @Volatile var creditsSectionDrawn = -1
        private set

    /**
     * The credits flight (batch 40): the look of the section the bird is in, worked out from where he
     * is (looks only, the sim knows nothing of it). Sets [theme], the look and [backdrop]; nothing new
     * per frame (a change of section rebuilds the ground paint once, as any change of look does).
     */
    private fun creditsLook(g: Game) {
        if (g.level !== creditsLevel) {
            creditsLevel = g.level
            creditsStarts = com.jaypetez.byrdman.core.Credits.sectionStarts(g.level)
            creditsSection = -1
        }
        val sections = creditsSections
        if (creditsStarts.isEmpty() || sections.isEmpty()) return
        val k = com.jaypetez.byrdman.core.Credits.sectionAt(creditsStarts, g.player.x).coerceAtMost(sections.size - 1)
        if (k != creditsSection) {
            // The old sky's colour, laid over the new scenery and fading off: no hard cut.
            creditsVeil = sky.bottom
            creditsFadeTicks = if (creditsSection < 0) SECTION_FADE else 0
            creditsSection = k
        }
        val sec = sections[k]
        val world = TileArt.forWorld(sec.world)
        if (theme !== world) theme = world
        look = lookOverride ?: sec.look
        backdrop = backdropOverride ?: sec.backdrop
        creditsSectionDrawn = k
    }

    /** Tests: the credits lines the last frame drew (0: none, or not the credits flight). */
    @Volatile var creditsLinesDrawn = 0
        private set

    /** The credits rising through the sky over the flight ([com.jaypetez.byrdman.ui.CreditsRoll]): constant lines, nothing new a frame. */
    private fun drawCreditsRoll(c: Canvas, g: Game, w: Float) {
        val u = height / 100f
        val done = g.player.x / (g.level.widthTiles * Config.TILE)
        val lines = com.jaypetez.byrdman.ui.CreditsRoll.LINES
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        var n = 0
        for (i in lines.indices) {
            val y = com.jaypetez.byrdman.ui.CreditsRoll.lineY(i, done)
            if (y < com.jaypetez.byrdman.ui.CreditsRoll.TOP || y > com.jaypetez.byrdman.ui.CreditsRoll.BOTTOM || lines[i].isEmpty()) continue
            text.textSize = (if (i == 0) 2f else 1f) * com.jaypetez.byrdman.ui.CreditsRoll.SIZE * u
            val wide = text.measureText(lines[i])
            text.textSize = PixelFont.fit(text.textSize, wide, w - 8 * u)
            outlined(c, lines[i], w / 2, y * u)
            n++
        }
        creditsLinesDrawn = n
    }

    private val pigeon1 = night.indexOf("pigeon1")
    private val pigeon2 = night.indexOf("pigeon2")
    private val pigeonFlap = night.indexOf("pigeonFlap")
    private val pigeonFly1 = night.indexOf("pigeonFly1")
    private val pigeonFly2 = night.indexOf("pigeonFly2")
    private val bat1 = night.indexOf("bat1")
    private val bat2 = night.indexOf("bat2")
    /** After dark: a pale rim behind the bird and the enemies (their shape, all one colour), so they stand out. */
    private val rimPaint = Paint(pixel).apply {
        colorFilter = com.jaypetez.byrdman.draw.PorterDuffColorFilter(StageLooks.RIM, com.jaypetez.byrdman.draw.PorterDuff.Mode.SRC_IN)
    }
    /**
     * By day: a near-black rim behind the ground critters (issue #99). Issue #206: darker than it was
     * (24, 20, 37), so with the brighter coat the outline alone still stands 3:1 off a dark pine.
     */
    private val darkRimPaint = Paint(pixel).apply {
        colorFilter = com.jaypetez.byrdman.draw.PorterDuffColorFilter(Color.rgb(10, 8, 16), com.jaypetez.byrdman.draw.PorterDuff.Mode.SRC_IN)
    }
    /**
     * By day, on a bright band: the ground critters' darker coat (issue #99), their own colours times
     * [coatMul] / 255. Issue #206: as bright as 3:1 against the band allows ([CritterCoat]), so a cannon
     * on snow keeps its barrel and face; set again only when the band changes ([darkCoat]).
     */
    private val darkCoatPaint = Paint(pixel).apply {
        colorFilter = com.jaypetez.byrdman.draw.LightingColorFilter(Color.rgb(CritterCoat.DARKEST, CritterCoat.DARKEST, CritterCoat.DARKEST), 0)
    }

    /** The dark coat's multiply now (tests): [CritterCoat.DARKEST] up to [CritterCoat.BRIGHTEST]. */
    @Volatile var coatMul = CritterCoat.DARKEST
        private set

    /** Every ground critter's own pixels (squirrel and cannon frames, the scorpion's), for [CritterCoat.mul]. */
    private val critterPixels: IntArray = CritterCoat.critterPixels { cell ->
        IntArray(24 * 24).also { chars.getPixels(it, 0, 24, (cell % TileArt.CHAR_COLUMNS) * 24, (cell / TileArt.CHAR_COLUMNS) * 24, 24, 24) }
    }
    /** By day, on a dark band: their light coat, their own colours lifted towards white (issue #99). */
    private val lightCoatPaint = Paint(pixel).apply {
        colorFilter = com.jaypetez.byrdman.draw.LightingColorFilter(Color.rgb(CRITTER_LIGHT_MUL, CRITTER_LIGHT_MUL, CRITTER_LIGHT_MUL), Color.rgb(CRITTER_LIGHT_ADD, CRITTER_LIGHT_ADD, CRITTER_LIGHT_ADD))
    }
    private val skyPaint = Paint()
    private var skyShaderFor = -1f
    private val weatherPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spot = FloatArray(3)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        isFakeBoldText = true
        setShadowLayer(TEXT_SHADOW_R, 0f, TEXT_SHADOW_DY, Color.argb(TEXT_SHADOW_A, 30, 20, 30))
    }
    /** A dark rim drawn under [text], so words stay readable over a bright sky. */
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        isFakeBoldText = true
        color = Color.rgb(30, 20, 30)
    }
    /** Measures text the way [text] draws it, at size 1 (from size 100, for precision). */
    private val ruler = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true; textSize = PixelFont.sizeOf(8) }
    private val src = Rect()
    private val dst = RectF()

    private var scale = 1f
    private var height = 0f

    /** The screen's safe area (#135): menus, the HUD and tutorial prompts are drawn inside it. Set by the view. */
    @Volatile var safe: SafeArea = SafeArea.NONE

    /** The HUD's smallest pixels per unit (#195, from the density). Set by the view. */
    @Volatile var hudMinUnit = 0f
    private var camX = 0f

    /** The bird on the last two ticks, for drawing between them (#170). */
    private val blend = TickBlend()

    /** The ghost's bird on the last two ticks: it moves with the blended camera too (#170). */
    private val ghostBlend = TickBlend()

    /** Where the last frame drew the ghost's bird, blended between ticks (#170; tests). */
    @Volatile var drawnGhostX = 0f
        private set

    /** Where the last frame drew the bird, blended between ticks (#170; tests). */
    @Volatile var drawnPlayerX = 0f
        private set
    private var shakeX = 0f
    private var shakeY = 0f

    // ------------------------------------------------------------------ effects (looks only)

    /**
     * The particles, oldest first, in parallel arrays (#30): a burst fills slots, a dead one is closed
     * up behind in order, and nothing is made per particle. The arrays grow (doubling) only past the
     * busiest moment so far.
     */
    private var partX = FloatArray(256)
    private var partY = FloatArray(256)
    private var partVx = FloatArray(256)
    private var partVy = FloatArray(256)
    private var partLife = IntArray(256)
    private var partColor = IntArray(256)
    private var partSize = FloatArray(256)
    private var partCount = 0

    private fun addParticle(x: Float, y: Float, vx: Float, vy: Float, life: Int, color: Int, size: Float) {
        if (partCount == partX.size) {
            val n = partCount * 2
            partX = partX.copyOf(n)
            partY = partY.copyOf(n)
            partVx = partVx.copyOf(n)
            partVy = partVy.copyOf(n)
            partLife = partLife.copyOf(n)
            partColor = partColor.copyOf(n)
            partSize = partSize.copyOf(n)
        }
        val i = partCount++
        partX[i] = x
        partY[i] = y
        partVx[i] = vx
        partVy[i] = vy
        partLife[i] = life
        partColor[i] = color
        partSize[i] = size
    }
    private var shakeTicks = 0
    private val rnd = Random(7)

    /** Clears effects, for a new game or a new run. */
    fun reset() {
        blend.reset()
        ghostBlend.reset()
        partCount = 0
        clock.reset()
        gimmicks.reset()
        ridePrompt.clear()
        popLife.fill(0)
        shakeTicks = 0
        shakeX = 0f
        shakeY = 0f
    }

    /** Was the boss just beaten the Mecha Crow King (batch 39)? Asked only on a BOSS_DEFEATED tick. */
    private fun kingBeaten(g: Game): Boolean {
        for (e in g.level.entities) if (e.kind == EntityKind.CROW_KING && g.isDefeated(e)) return true
        return false
    }

    /**
     * Called once per game tick, after the game stepped: turns its events into effects. [ghost] is
     * the ghost running alongside, after it followed this tick (null: none).
     */
    fun onTick(g: Game, ghost: Game? = null) {
        val p = g.player
        if (creditsFadeTicks < SECTION_FADE) creditsFadeTicks++
        if (GameEvent.STARTED in g.events) reset()
        gimmicks.track(g)
        ridePrompt.update(g.events, g.ride, g.phase)
        // Indexed, not iterated: no iterator made a tick (#30).
        g.spots.fastEach { s -> when (s.event) {
            GameEvent.COIN, GameEvent.BIG_COIN -> burst(s.x, s.y, 8, Color.rgb(255, 214, 65), 2.2f)
            // A feather: a puff of its tier's colour (fewer with reduced motion, like every burst).
            GameEvent.FEATHER -> burst(s.x, s.y, 8, FeatherArt.colors(g.featherTier).fill, 1.6f, up = true)
            GameEvent.BREAK -> burst(s.x, s.y, 6, Color.rgb(176, 112, 64), 3f)
            GameEvent.DEFEAT -> burst(s.x, s.y, 12, Color.rgb(160, 110, 200), 2.6f)
            GameEvent.BOSS_HIT -> { burst(s.x, s.y, 10, Color.WHITE, 2.4f); shake(6) }
            // The Moon (batch 38): a fuel can's green puff, and the dust a meteor throws up as it lands (a small shake).
            GameEvent.FUEL -> burst(s.x, s.y, 10, Color.rgb(140, 240, 160), 2f, up = true)
            GameEvent.METEOR -> { burst(s.x, s.y + 2f, 8, Color.rgb(200, 196, 210), 1.8f, up = true); shake(4) }
            GameEvent.BOSS_DEFEATED -> {
                burst(s.x, s.y, 30, Color.rgb(255, 214, 65), 3.2f)
                shake(20)
                // The Mecha Crow King (batch 39): his suit falls apart and the little crow flaps away.
                // Batch 15 (#224): a second, bigger shower of brass for the last boss.
                if (kingBeaten(g)) {
                    clock.beaten(s.x, s.y, g.tick)
                    burst(s.x, s.y, 36, Color.rgb(224, 180, 90), 4.4f)
                }
            }
            // The Clockwork Tower (batch 39): a rung bell's soft gold chime (no flash), a phase of the King beaten (sparks).
            GameEvent.BELL -> burst(s.x, s.y, 10, Color.rgb(255, 226, 140), 1.4f, up = true)
            GameEvent.BOSS_PHASE -> { burst(s.x, s.y, 18, Color.rgb(255, 190, 80), 2.6f); shake(10) }
            // Landed flips: a little shower of coin gold and the coins they paid ("+N") rising off the board.
            GameEvent.TRICK -> {
                burst(s.x, s.y + 6f, 10, Color.rgb(255, 214, 65), 2.2f, up = true)
                popup(s.x, s.y + 26f, RidePose.trickCoins(flipsSeen, g.flips))
            }
            else -> Unit
        } }
        flipsSeen = g.flips
        g.events.fastEach { e -> when (e) {
            GameEvent.LANDED -> burst(p.centerX, p.y, 5, Color.rgb(230, 220, 200), 1.2f, up = true)
            GameEvent.JUMP, GameEvent.DOUBLE_JUMP -> burst(p.centerX, p.y, 4, Color.WHITE, 1.0f, up = true)
            GameEvent.BREAK -> shake(8)
            GameEvent.HURT, GameEvent.SHIELD_BREAK -> { burst(p.centerX, p.y + 10f, 10, Color.rgb(228, 59, 68), 2.5f); shake(12) }
            GameEvent.DIED -> shake(18)
            GameEvent.SPRING -> burst(p.centerX, p.y, 8, Color.WHITE, 2f, up = true)
            GameEvent.MOUNT, GameEvent.DISMOUNT -> burst(p.centerX, p.y, 6, Color.WHITE, 1.4f, up = true)
            // A dodge: a puff of bubbles left behind.
            GameEvent.DODGE -> burst(p.x - 10f, p.y + p.height / 2, 8, Color.rgb(170, 220, 255), 1.6f)
            GameEvent.SHIELD, GameEvent.MAGNET, GameEvent.RAPID, GameEvent.HEART ->
                burst(p.centerX, p.y + 12f, 12, Color.rgb(120, 200, 255), 2.4f)
            GameEvent.MEGA -> burst(p.centerX, p.y + 12f, 14, PowerRings.Ring.MEGA.color, 2.6f)
            GameEvent.ROCKET -> burst(p.centerX, p.y + 8f, 14, PowerRings.Ring.ROCKET.color, 2.6f)
            else -> Unit
        } }
        if (g.boostTicks > 0 && g.tick % 3 == 0) burst(p.x, p.y + 4f, 1, Color.rgb(255, 170, 60), 0.6f)
        // A rocket's exhaust: a few sparks behind him (none with reduced motion: the flame is drawn still).
        if (g.rocketTicks > 0 && !reducedMotion && g.tick % 2 == 0) burst(p.x - 2f, p.y + 6f, 1, Color.rgb(255, 150, 50), 0.8f)
        var kept = 0
        for (i in 0 until partCount) {
            partX[i] += partVx[i]
            partY[i] += partVy[i]
            partVy[i] -= 0.12f
            if (--partLife[i] <= 0) continue
            if (kept != i) {
                partX[kept] = partX[i]
                partY[kept] = partY[i]
                partVx[kept] = partVx[i]
                partVy[kept] = partVy[i]
                partLife[kept] = partLife[i]
                partColor[kept] = partColor[i]
                partSize[kept] = partSize[i]
            }
            kept++
        }
        partCount = kept
        for (i in popLife.indices) if (popLife[i] > 0) {
            popLife[i]--
            if (!reducedMotion) popY[i] += 0.5f // it rises as it fades (still with reduced motion)
        }
        blend.push(p.x, p.y, g.events)
        if (ghost == null) ghostBlend.reset() else ghostBlend.push(ghost.player.x, ghost.player.y, ghost.events)
        if (shakeTicks > 0) {
            shakeTicks--
            shakeX = (rnd.nextFloat() - 0.5f) * shakeTicks * 0.5f
            shakeY = (rnd.nextFloat() - 0.5f) * shakeTicks * 0.5f
        } else {
            shakeX = 0f
            shakeY = 0f
        }
    }

    private fun burst(x: Float, y: Float, n: Int, color: Int, speed: Float, up: Boolean = false) {
        repeat(if (reducedMotion) (n + 2) / 3 else n) {
            val vx = (rnd.nextFloat() - 0.5f) * 2 * speed
            val vy = if (up) rnd.nextFloat() * speed * 0.6f else (rnd.nextFloat() - 0.3f) * 2 * speed
            val life = 18 + rnd.nextInt(14)
            addParticle(x, y, vx, vy, life, color, 1.5f + rnd.nextFloat() * 1.5f)
        }
    }

    // "+N" popups for landed tricks: a few slots, reused (nothing allocated to show one).
    private val popX = FloatArray(4)
    private val popY = FloatArray(4)
    private val popN = IntArray(4)
    private val popLife = IntArray(4)
    /** The run's landed flips last tick (a trick pays for the ones since). */
    private var flipsSeen = 0

    private fun popup(x: Float, y: Float, n: Int) {
        if (n <= 0) return
        var slot = 0
        for (i in popLife.indices) if (popLife[i] < popLife[slot]) slot = i
        popX[slot] = x
        popY[slot] = y
        popN[slot] = n
        popLife[slot] = POP_TICKS
    }

    /** Tests: the coins a showing "+N" trick popup says (0: none showing). */
    val trickShown: Int get() = popLife.indices.filter { popLife[it] > 0 }.maxOfOrNull { popN[it] } ?: 0

    private fun drawPopups(c: Canvas) {
        text.textAlign = Paint.Align.CENTER
        text.textSize = 9f * scale
        text.color = Color.rgb(255, 214, 65)
        for (i in popLife.indices) if (popLife[i] > 0) outlined(c, RidePose.label(popN[i]), sx(popX[i]), sy(popY[i]))
        text.color = Color.WHITE
    }

    private fun shake(ticks: Int) {
        if (!screenShake || reducedMotion) return
        shakeTicks = maxOf(shakeTicks, ticks)
    }

    // ------------------------------------------------------------------ drawing

    private fun sx(x: Float) = (x - camX + shakeX) * scale
    private fun sy(y: Float) = height - (y + shakeY) * scale

    /**
     * The ghost's paint: every pixel of the classic bird turned a see-through white, so the ghost
     * reads as a ghost whatever the player wears. Made once.
     */
    private val ghostPaint = Paint().apply {
        isFilterBitmap = false
        colorFilter = com.jaypetez.byrdman.draw.PorterDuffColorFilter(Color.rgb(250, 252, 255), com.jaypetez.byrdman.draw.PorterDuff.Mode.SRC_IN)
        alpha = GHOST_ALPHA
    }

    /** True when the last game frame drew a ghost (tests). */
    @Volatile var ghostDrawn = false
        private set

    /**
     * Practice: where the dropped flag stands (world x, y), or null for none. The view sets it before
     * each frame through [showPracticeFlag] / [hidePracticeFlag], which keep it in plain floats so a
     * frame allocates nothing (#293); this Pair form is for tests.
     */
    var practiceFlag: Pair<Float, Float>?
        get() = if (practiceFlagShown) practiceFlagX to practiceFlagY else null
        set(value) {
            if (value == null) hidePracticeFlag() else showPracticeFlag(value.first, value.second)
        }
    private var practiceFlagShown = false
    private var practiceFlagX = 0f
    private var practiceFlagY = 0f

    /** Practice: the dropped flag stands at world ([x], [y]). */
    fun showPracticeFlag(x: Float, y: Float) {
        practiceFlagX = x
        practiceFlagY = y
        practiceFlagShown = true
    }

    /** Practice: no flag dropped. */
    fun hidePracticeFlag() {
        practiceFlagShown = false
    }

    /** The run on screen is paused (#183): the view sets it before each frame; no phase banner is drawn under the pause menu. */
    var paused = false

    /**
     * A keyboard or controller is being played with (#37, iOS): an unpaused run's touch buttons (pause,
     * skip, retry) aren't drawn. They still work if touched, and the host shows them again on the next
     * touch. Android never sets it.
     */
    var touchButtonsHidden = false

    /** How many buttons the last [drawMenu] drew (tests). */
    var buttonsDrawn = 0
        private set

    /**
     * True when the last game frame drew a phase banner (the start card, a clear, GAME OVER) in the
     * middle (tests, #183). Set only by the branches that draw one, so a banner drawn under the
     * pause menu shows here.
     */
    @Volatile var bannerDrawn = false
        private set

    /** The lines under GAME OVER the last game frame drew (tests, #185), or none. */
    @Volatile var gameOverLinesDrawn: List<String> = emptyList()
        private set

    /** How many info rows (#200) the last menu frame drew as plain text, not as buttons (tests). */
    @Volatile var infoRowsDrawn = 0
        private set
    private var infoRowsThisFrame = 0

    /** True when the last Goals EVENT frame drew the calendar as one panel (tests, #200). */
    @Volatile var eventCalendarDrawn = false
        private set

    /** Tests (#189): the calendar's panel as last drawn, within the safe area. */
    val eventCalendarPanel = RectF()

    /** True when the last game frame showed the PRACTICE badge (tests). */
    @Volatile var practiceBadgeDrawn = false
        private set

    /** The practice flag: a pole and an orange pennant where the flag was dropped. Nothing moves. */
    private fun drawPracticeFlag(c: Canvas) {
        if (!practiceFlagShown) return
        val x = practiceFlagX
        val y = practiceFlagY
        val px = sx(x + Config.PLAYER_W / 2f)
        val foot = sy(y)
        val top = sy(y + 30f)
        stroke.color = ink
        stroke.strokeWidth = 2f * scale
        c.drawLine(px, foot, px, top, stroke)
        val path = shapePath
        path.rewind()
        path.moveTo(px, top)
        path.lineTo(px + 12f * scale, top + 4.5f * scale)
        path.lineTo(px, top + 9f * scale)
        path.close()
        fill.color = orange
        c.drawPath(path, fill)
        stroke.strokeWidth = 1f * scale
        c.drawPath(path, stroke)
    }

    /** The practice badge's teal (its text and outline). */
    val practiceTeal = Color.rgb(104, 214, 200)

    /** Practice: a short note to show under the top bar ("Flag set"), or null. Set by the view before each frame. */
    var practiceNote: String? = null

    /** The stage [bannerFor]'s boss banner words (made once per stage, not per frame; "": none). */
    private var bannerFor = ""
    private var banner = ""

    /** Tests: the boss banner's words drawn in the last frame (null: none). */
    @Volatile var bossBannerDrawn: String? = null
        private set

    /**
     * As a boss wakes (batch 15, #207): its stage's name ("THE GIANT CROW") across the top, centred
     * on a screen [w] wide, fading in and out over [BossBanner.SHOW_TICKS].
     */
    private fun drawBossBanner(c: Canvas, g: Game, w: Float) {
        val a = if (g.boss == null) 0 else BossBanner.alpha(g.fightTick, reducedMotion)
        if (a == 0) {
            bossBannerDrawn = null
            return
        }
        if (bannerFor != g.stageId) {
            bannerFor = g.stageId
            banner = BossBanner.forStage(com.jaypetez.byrdman.core.Content.default, g.stageId)
        }
        if (banner.isEmpty()) {
            bossBannerDrawn = null
            return
        }
        val u = height / 100f
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        text.alpha = a
        rim.alpha = a
        // The text's drop shadow fades with it, so no dark ghost of the name hangs on after the words.
        text.setShadowLayer(TEXT_SHADOW_R, 0f, TEXT_SHADOW_DY, Color.argb(TEXT_SHADOW_A * a / 255, 30, 20, 30))
        fitText(c, banner, w / 2, BossBanner.BASELINE * u, w - 16 * u, BossBanner.SIZE * u, rimmed = true)
        text.setShadowLayer(TEXT_SHADOW_R, 0f, TEXT_SHADOW_DY, Color.argb(TEXT_SHADOW_A, 30, 20, 30))
        text.alpha = 255
        rim.alpha = 255
        bossBannerDrawn = banner
    }

    /**
     * The PRACTICE badge left of the pause button, on every practice frame: a label, not a button,
     * so no fill: teal text over a dark rim in a thin teal outline. (Taps on it do nothing: the
     * menu's disabled "badge" button sits under it.)
     */
    private fun drawPracticeBadge(c: Canvas, w: Float) {
        val u = height / 100f
        // Flat text, no outline (#200): a pill beside pause and RETRY looked like a third button.
        dst.set(w / 2 - 34 * u, 3.5f * u, w / 2 - 8 * u, 11.5f * u)
        text.textAlign = Paint.Align.CENTER
        text.textSize = 4.2f * u
        val room = dst.width() - 3 * u
        val wide = text.measureText(Text["button_practice"])
        text.textSize = PixelFont.fit(text.textSize, wide, room)
        text.color = practiceTeal
        outlined(c, Text["button_practice"], dst.centerX(), dst.centerY() + text.textSize * 0.35f)
        text.color = Color.WHITE
        val note = practiceNote ?: return
        text.textSize = 4.2f * u
        outlined(c, note, w / 2, 20 * u)
    }

    /** The level [bossStageOf] was worked out for, and its answer: the level has a boss (#215, #195). */
    private var bossStageOf: Level? = null
    private var bossStageWas = false

    /** True when [g]'s level has a boss: its HUD keeps the world's scale (see [HudLayout.unit]). */
    private fun bossStage(g: Game): Boolean {
        if (bossStageOf !== g.level) {
            bossStageOf = g.level
            bossStageWas = g.level.entities.any { it.kind.boss }
        }
        return bossStageWas
    }

    /**
     * Draws [g]. [fraction] is how far this frame is from the last tick to the next (#170): the bird
     * and the camera following him are drawn that far on from the tick before, so a slowed game or a
     * fast screen moves on every frame. 1 (tests, pauses) draws the last tick as it is.
     */
    fun draw(c: Canvas, g: Game, demo: Boolean, ghost: Game? = null, fraction: Float = 1f) {
        val w = c.width.toFloat()
        height = c.height.toFloat()
        scale = height / (Config.VIEW_ROWS * Config.TILE)
        starsCounted = 0
        val p = g.player
        // Only a blend of the ticks this renderer saw end at where the bird is now (not a new game).
        val blended = fraction < 1f && blend.matches(p.x, p.y)
        val px = if (blended) blend.x(fraction) else p.x
        val py = if (blended) blend.y(fraction) else p.y
        drawnPlayerX = px
        // Snap the camera to whole screen pixels so art pixels don't shimmer while scrolling.
        camX = floor((px - Config.PLAYER_SCREEN_X) * scale) / scale
        // The credits flight (batch 40): each world's section in that world's own look, set once (no theme
        // set twice a frame: each set rebuilds the ground paint).
        if (g.credits) {
            creditsLook(g)
        } else {
            creditsSectionDrawn = -1
            if (g.stageId != worldFor || worldNow < 0) {
                // Worked out once per stage: worldOf cuts the id into a new string (#30).
                worldFor = g.stageId
                worldNow = Progress.worldOf(g.stageId)
            }
            val look = TileArt.forWorld(worldNow)
            if (theme !== look) theme = look
            val ownLook = lookOf(g)
            this.look = lookOverride ?: ownLook
            backdrop = backdropOverride ?: gameBackdrop
        }
        // The critters' coat for this set and time, worked out as the look changes (a new stage), not when
        // the first critter comes into view mid-run: the band is measured over a whole strip (#30).
        darkCoat()
        drawTick = g.tick
        desertFlags.fill(false)
        bossArtDrawn = null
        rockFlags.fill(false)
        gimmicks.begin(scale, camX - shakeX, height, shakeY, w)
        volcano.begin(scale, camX - shakeX, height, shakeY)
        skyCastle.begin(scale, camX - shakeX, height, shakeY)
        night.begin(scale, camX - shakeX, height, shakeY)
        reef.begin(scale, camX - shakeX, height, shakeY)
        moon.begin(scale, camX - shakeX, height, shakeY)
        clock.begin(scale, camX - shakeX, height, shakeY)
        rides.begin(scale, camX - shakeX, height, shakeY, sky.rim)

        // Fog and weather go behind every tile, so spikes, springs and the ground stay clear.
        drawBackground(c, w, backdrop)
        // A new section of the credits flight: the sky it left fades off the scenery over SECTION_FADE (no flash, no hard cut).
        if (g.credits && creditsFadeTicks < SECTION_FADE) {
            fill.color = creditsVeil
            fill.alpha = 255 * (SECTION_FADE - creditsFadeTicks) / SECTION_FADE
            c.drawRect(0f, 0f, w, height, fill)
            fill.alpha = 255
        }
        decorDrawn = 0
        val ev = if (eventDecor) event else null
        // Event decorations: small sky pieces behind everything, ground pieces inside the ground.
        if (ev != null) drawEventSky(c, w, ev, g.tick)
        drawFog(c, w)
        drawWeather(c, w)
        // The reef's water (batch 37): over the scenery, behind the tiles and everything in it.
        if (g.level.wet) reef.water(c, g, w, this.look.time, reducedMotion)
        // The Clockwork Tower's (batch 39) pendulum rods, gear bodies and cuckoo clocks stand behind the play.
        clock.behind(c, g, camX - 8 * Config.TILE - g.level.widestEntity, camX + w / scale + 8 * Config.TILE, reducedMotion)
        // The rising flood sits behind the ground, in its basin, not over it (#231).
        gimmicks.flood(c, g, reducedMotion, lava = theme === TileArt.VOLCANO)
        drawTiles(c, g, w)
        if (ev != null) drawEventGround(c, g, w, ev)
        drawThings(c, g, w)
        if (g.practice) drawPracticeFlag(c)
        drawShots(c, g)
        // The King's bell hangs ahead of the bird, so it goes with him to his blended place.
        clock.kingBell(c, g, p.centerX + (px - p.x))
        clock.wreck(c, g, reducedMotion)
        ghostDrawn = ghost != null && drawGhost(c, ghost, fraction)
        // The bird is drawn at his blended place: the tick's position, moved by whole screen pixels.
        val bdx = round((px - p.x) * scale)
        val bdy = round((p.y - py) * scale)
        if (bdx != 0f || bdy != 0f) {
            c.save()
            c.translate(bdx, bdy)
            drawPlayer(c, g, bdx, bdy)
            c.restore()
        } else {
            drawPlayer(c, g, 0f, 0f)
        }
        clock.slowTint(c, g, w)
        drawParticles(c)
        drawPopups(c)
        // The chase's plate goes under the HUD where the HUD is drawn, at its size (#296).
        gimmicks.hudArea(safe.left, safe.top, HudLayout.unit(height, hudMinUnit, bossStage(g)))
        // The dark's lantern is round the bird where he is drawn.
        gimmicks.overlay(c, g, reducedMotion, theme === TileArt.SNOW, birdDx = px - p.x, birdDy = py - p.y)
        // Over the dark (and the flood), so a feather always reads; under the HUD.
        drawFeathers(c, g, w)
        if (g.phase != Phase.READY) readyOnScreen = null
        // The credits flight (batch 40): the credits rise through the sky as he flies.
        // Not while the flight waits for its first tap: the start card has the title (#222).
        // Not under the pause menu (#183): the roll's text would print through it.
        if (g.credits && g.phase != Phase.READY && !paused) drawCreditsRoll(c, g, w) else creditsLinesDrawn = 0
        // The ride prompt, the HUD and the practice badge sit in the safe area (#135), the HUD at
        // least [hudMinUnit] a unit (#195).
        val fullH = height
        val s = safe
        c.save()
        c.translate(s.left, s.top)
        height = s.height(fullH)
        try {
            val inner = s.width(w)
            val prompt = if (showHud) ridePrompt.showing else null
            if (prompt != null) drawRidePrompt(c, prompt, inner) else { ridePromptDrawn = null; ridePromptOnScreen = null }
            if (showHud) drawHud(c, g, inner, demo, HudLayout.unit(fullH, hudMinUnit, bossStage(g)))
            if (showHud) drawBossBanner(c, g, inner) else bossBannerDrawn = null
            practiceBadgeDrawn = g.practice
            if (g.practice) drawPracticeBadge(c, inner)
        } finally {
            height = fullH
            c.restore()
        }
    }

    private fun setSrc(index: Int, size: Int, cols: Int) {
        src.set((index % cols) * size, (index / cols) * size, (index % cols + 1) * size, (index / cols + 1) * size)
    }

    /** One cell of a sheet, its bottom-left at world ([x], [y]), [w] x [h] world units. With [rim], it gets the after-dark rim. */
    private fun sprite(
        c: Canvas, sheet: Bitmap, index: Int, size: Int, cols: Int, x: Float, y: Float,
        w: Float = size.toFloat(), h: Float = size.toFloat(), flipY: Boolean = false, paint: Paint = pixel, rim: Boolean = false,
    ) {
        if (index < 0) return
        setSrc(index, size, cols)
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        if (flipY) {
            c.save()
            c.scale(1f, -1f, dst.centerX(), dst.centerY())
            c.drawBitmap(sheet, src, dst, paint)
            c.restore()
        } else {
            if (rim) {
                // Issue #272 (a sibling of #191, #258): the rim's box is [dst] moved by a fraction of a
                // pixel, so a sheet cell drawn into it lets the GPU sample the next cell at its edge.
                // A characters-sheet cell is drawn from its own bitmap instead (the saws' [charCell]).
                val own = sheet === chars && size == 24 && cols == TileArt.CHAR_COLUMNS
                if (rim(c, if (own) charCell(index) else sheet, if (own) null else src, paint.alpha, rimLeft, rimRight) && own) rimCellDraws++
            }
            c.drawBitmap(sheet, src, dst, paint)
        }
    }

    /**
     * After dark, a sprite's shape in a pale colour one art pixel to its left, its right and above
     * it, drawn just before it (at [dst]): a rim of light, so the bird and the enemies read on a
     * dark sky. Never below, so feet stay where they are. A block inside a run (a crusher) leaves
     * out the sides that face its neighbours, so the run reads as one slab with no seams.
     */
    private fun rim(c: Canvas, sheet: Bitmap, from: Rect?, alpha: Int, left: Boolean = true, right: Boolean = true): Boolean {
        val paint = when {
            // Issue #99: a ground critter's rim matches its coat (see [critterContrast]): dark on a
            // bright band, pale on a dark one (a cavern at sunset, the volcano's rock, the night).
            critterContrast -> if (darkCoat()) darkRimPaint else rimPaint
            sky.rim -> rimPaint
            else -> return false
        }
        // #272: a rim from a source rect into a shared sheet can sample the next cell. Stays 0.
        if (from != null) rimSheetDraws++
        paint.alpha = if (paint === rimPaint) alpha * 3 / 4 else alpha
        for (k in RIM_DX.indices) {
            if (RIM_DX[k] < 0f && !left || RIM_DX[k] > 0f && !right) continue
            rimRect.set(dst.left + RIM_DX[k] * scale, dst.top + RIM_DY[k] * scale, dst.right + RIM_DX[k] * scale, dst.bottom + RIM_DY[k] * scale)
            c.drawBitmap(sheet, from, rimRect, paint)
        }
        return true
    }

    /**
     * Issue #272, for tests: rims drawn from a characters-sheet cell's own bitmap ([sprite]), and
     * rims drawn with a source rect into a shared sheet (the GPU can sample the next cell). A device
     * test draws rimmed critters and checks the first went up and the second stayed 0.
     */
    @Volatile var rimCellDraws = 0
    @Volatile var rimSheetDraws = 0

    /**
     * Issue #99: while true (drawing a ground critter: a scorpion, a squirrel or a cannon), a
     * daytime rim is dark, not absent, and the critter is drawn in its darker coat
     * ([critterPaint]), so it stands 3:1 or more off sand, snow and grass. After dark the pale rim
     * does that job.
     */
    private var critterContrast = false

    /**
     * Whether ground critters wear their dark coat (and a dark rim): by day, in front of a band that
     * is bright where they stand ([BackdropArt.critterBand], worked out once per set and time). On a
     * dark band (a cavern at sunset, the volcano's rock) they wear a light coat and the pale rim.
     */
    private fun darkCoat(): Boolean {
        val time = look.time
        val fog = look.weather == Weather.FOG
        if (backdrop != critterBandSet || time != critterBandTime || fog != critterBandFog) {
            critterBandSet = backdrop
            critterBandTime = time
            critterBandFog = fog
            // Fog's pale puffs drift through the band and lift it.
            val band = BackdropArt.critterBand(backdrop, time) + (if (fog) CritterCoat.FOG_LIFT else 0.0)
            critterBandBright = band >= CritterCoat.BRIGHT_BAND
            if (critterBandBright) {
                val m = CritterCoat.mul(band, critterPixels)
                if (m != coatMul) {
                    coatMul = m
                    darkCoatPaint.colorFilter = com.jaypetez.byrdman.draw.LightingColorFilter(Color.rgb(m, m, m), 0)
                }
            }
        }
        return critterBandBright
    }
    private var critterBandSet: String? = null
    private var critterBandTime: TimeOfDay? = null
    private var critterBandFog = false
    private var critterBandBright = true

    /** The paint a ground critter is drawn in: its dark coat on a bright band, its light coat on a dark one. */
    private fun critterPaint(): Paint = if (darkCoat()) darkCoatPaint else lightCoatPaint
    private val rimRect = RectF()
    /** Which sides the next rimmed [sprite] gets (only a crusher's inner blocks turn these off). */
    private var rimLeft = true
    private var rimRight = true

    /** Tests: draw every game in this look instead of its stage's own. */
    @Volatile var lookOverride: StageLook? = null

    /** Tests turn this off to compare a frame with and without its weather. */
    @Volatile var showWeather = true

    private val moonPath = com.jaypetez.byrdman.draw.Path()

    /** Ground and other terrain, in the time of day's gentle tint. */
    private fun tile(c: Canvas, index: Int, x: Float, y: Float, flipY: Boolean = false) =
        sprite(c, tiles, index, 18, TileArt.TILE_COLUMNS, x, y, flipY = flipY, paint = terrainPaint)

    /** Hazards, springs, pickups and flags: never tinted, so they read the same at any time of day. */
    private fun item(c: Canvas, index: Int, x: Float, y: Float, flipY: Boolean = false) =
        sprite(c, tiles, index, 18, TileArt.TILE_COLUMNS, x, y, flipY = flipY)

    /**
     * A [DesertSprites] picture [name], its bottom-left at world ([x], [y]) and [w] x [h] world
     * units, optionally mirrored ([flipX]) or turned [degrees] about its centre; rimmed after dark with [rim].
     */
    private fun desertSprite(
        c: Canvas, name: String, x: Float, y: Float, w: Float, h: Float,
        paint: Paint = pixel, flipX: Boolean = false, degrees: Float = 0f, rim: Boolean = false,
    ) {
        val i = desertIndex.getValue(name)
        val bmp = desert[i]
        desertFlags[i] = true
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        val turned = flipX || degrees != 0f
        if (turned) {
            c.save()
            if (degrees != 0f) c.rotate(degrees, dst.centerX(), dst.centerY())
            if (flipX) c.scale(-1f, 1f, dst.centerX(), dst.centerY())
        }
        if (rim) rim(c, bmp, null, paint.alpha)
        c.drawBitmap(bmp, null, dst, paint)
        if (turned) c.restore()
    }

    /** Tests: the desert pictures drawn in the last frame, by name (cleared each frame). */
    val desertDrawn: Set<String> get() = desertNames.filterIndexed { i, _ -> desertFlags[i] }.toSet()

    /**
     * A [VolcanoPainter] picture (index [i]), its bottom-left at world ([x], [y]) and [w] x [h] world
     * units, optionally mirrored ([flipX]); rimmed after dark like every critter.
     */
    private fun volcanoSprite(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float, flipX: Boolean = false) {
        val bmp = volcano.bitmaps[i]
        volcano.mark(i)
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        if (flipX) {
            c.save()
            c.scale(-1f, 1f, dst.centerX(), dst.centerY())
        }
        rim(c, bmp, null, pixel.alpha)
        c.drawBitmap(bmp, null, dst, pixel)
        if (flipX) c.restore()
    }

    /** A [SkyPainter] picture (index [i]), its bottom-left at world ([x], [y]), [w] x [h] world units; rimmed after dark. */
    private fun skySprite(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float) {
        val bmp = skyCastle.bitmaps[i]
        skyCastle.mark(i)
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        rim(c, bmp, null, pixel.alpha)
        c.drawBitmap(bmp, null, dst, pixel)
    }

    /**
     * A [NightPainter] picture (index [i]), its bottom-left at world ([x], [y]) and [w] x [h] world
     * units, optionally mirrored ([flipX]); rimmed after dark like every critter.
     */
    private fun nightSprite(c: Canvas, i: Int, x: Float, y: Float, w: Float, h: Float, flipX: Boolean = false) {
        val bmp = night.bitmaps[i]
        night.mark(i)
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        if (flipX) {
            c.save()
            c.scale(-1f, 1f, dst.centerX(), dst.centerY())
        }
        rim(c, bmp, null, pixel.alpha)
        c.drawBitmap(bmp, null, dst, pixel)
        if (flipX) c.restore()
    }

    /** A boss's frame [bmp] (batch 15), its bottom-left at world ([x], [y]) and [w] x [h] world units; rimmed after dark. */
    private fun bossSprite(c: Canvas, bmp: Bitmap, x: Float, y: Float, w: Float, h: Float) {
        dst.set(round(sx(x)), round(sy(y + h)), round(sx(x + w)), round(sy(y)))
        rim(c, bmp, null, pixel.alpha)
        c.drawBitmap(bmp, null, dst, pixel)
    }

    /** A character sprite, centred on [cx] with its bottom at [bottom]; rimmed after dark. */
    private fun character(c: Canvas, index: Int, cx: Float, bottom: Float, size: Float = 24f, paint: Paint = pixel) =
        sprite(c, chars, index, 24, TileArt.CHAR_COLUMNS, cx - size / 2, bottom, size, size, paint = paint, rim = true)

    /** The tick being drawn (the weather moves with it; reduced motion keeps it still). */
    private var drawTick = 0

    /**
     * The time of day's sky with its sun or moon (and stars), then the scenery: in a game, the
     * stage's parallax backdrop [set] (4-5 layers and far haze, each layer scrolling at its own
     * speed, none with reduced motion); on the menus ([set] null), the world's single far layer
     * scrolling at a third of the speed, in the time's tint, then the colour beneath it.
     */
    private fun drawBackground(c: Canvas, w: Float, set: String?) {
        val sky = sky
        val bgPx = 48f * scale
        val layerTop = height * 0.3f
        // On the Moon (batch 38) the sky is the black of space at every time of day, full of stars, with the Earth in it.
        val space = set != null && BackdropArt.SETS[set]?.space == true
        spaceDrawn = space
        if (space) {
            drawSpace(c, w, layerTop)
        } else {
            c.drawColor(sky.bottom)
            if (skyShaderFor != layerTop) {
                skyShaderFor = layerTop
                skyPaint.shader = LinearGradient(0f, 0f, 0f, layerTop + 1f, sky.top, sky.bottom, Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, w, layerTop + 1f, skyPaint)
            for (i in 0 until sky.stars) {
                StageLooks.star(i, spot)
                fill.color = StageLooks.RIM
                fill.alpha = (255 * spot[2]).toInt()
                val s = if (i % 7 == 0) 1.5f * scale else scale
                c.drawRect(spot[0] * w, spot[1] * height, spot[0] * w + s, spot[1] * height + s, fill)
            }
            fill.alpha = 255
            drawBody(c, sky.body, w)
        }
        if (set != null) {
            backdrops.draw(c, set, look.time, w, height.toInt(), camX * scale, reducedMotion)
            return
        }
        val parallax = if (reducedMotion) 0f else camX * 0.3f * scale
        val offset = ((parallax % bgPx) + bgPx) % bgPx
        var i = floor(parallax / bgPx).toInt()
        var x = -offset
        while (x < w) {
            // Issue #258 (a sibling of #191): each cell from its own bitmap, into a box on whole
            // pixels, so on the GPU no edge column samples the next cell (11's orange neighbour).
            dst.set(round(x), round(layerTop), round(x + bgPx), round(layerTop + bgPx))
            ownCell(c, bgCell(theme.bgFar[floorMod(i, theme.bgFar.size)]), backdropPaint, strip = true)
            x += bgPx
            i++
        }
        fill.color = sky.backdrop.apply(fillColor)
        c.drawRect(0f, layerTop + bgPx - 1f, w, height, fill)
    }

    /** Tests: the last frame's sky was the Moon's black of space. */
    @Volatile var spaceDrawn = false
        private set

    /** The Moon's sky: [MoonSprites.space]'s gradient (rebuilt only when the time of day or the size changes), stars, and the Earth. */
    private fun drawSpace(c: Canvas, w: Float, layerTop: Float) {
        val top = MoonSprites.spaceTop(look.time)
        val bottom = MoonSprites.spaceBottom(look.time)
        c.drawColor(bottom)
        val key = layerTop + look.time.ordinal * 100_000f
        if (spaceShaderFor != key) {
            spaceShaderFor = key
            spacePaint.shader = LinearGradient(0f, 0f, 0f, layerTop + 1f, top, bottom, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, layerTop + 1f, spacePaint)
        // Stars, never twinkling (fixed brightness: no flicker).
        for (i in 0 until SPACE_STARS) {
            StageLooks.star(i, spot)
            fill.color = StageLooks.RIM
            fill.alpha = (255 * spot[2]).toInt()
            val s = if (i % 7 == 0) 1.5f * scale else scale
            c.drawRect(spot[0] * w, spot[1] * height, spot[0] * w + s, spot[1] * height + s, fill)
        }
        fill.alpha = 255
        // The Earth: blue seas, green land and a white cloud band, lit from the side.
        val cx = 0.78f * w
        val cy = 0.12f * height
        val r = 0.06f * height
        fill.color = Color.argb(50, 120, 180, 255)
        c.drawCircle(cx, cy, r * 1.35f, fill)
        fill.color = Color.rgb(52, 112, 210)
        c.drawCircle(cx, cy, r, fill)
        fill.color = Color.rgb(84, 170, 96)
        c.drawCircle(cx - r * 0.3f, cy - r * 0.2f, r * 0.38f, fill)
        c.drawCircle(cx + r * 0.35f, cy + r * 0.3f, r * 0.3f, fill)
        fill.color = Color.argb(200, 240, 246, 255)
        c.drawRect(cx - r * 0.8f, cy - r * 0.05f, cx + r * 0.8f, cy + r * 0.12f, fill)
        // Night side.
        fill.color = Color.argb(110, 6, 8, 26)
        c.drawCircle(cx + r * 0.45f, cy, r * 0.8f, fill)
    }

    /** True while the menus' backdrop is drawn: the sun keeps clear of SETTINGS (#226). */
    private var menuSky = false

    private var spaceShaderFor = -1f
    private val spacePaint = Paint()

    /** The sun (with a soft glow) or the moon (a crescent: its shadow is the sky's own colour). */
    private fun drawBody(c: Canvas, b: StageLooks.Body, w: Float) {
        // On the menus it keeps clear of SETTINGS (#226), whatever the screen's shape.
        val cx = if (menuSky) com.jaypetez.byrdman.ui.MenuSky.bodyX(b.fx, w, safe.height(height) / 100f, safe.right) else b.fx * w
        val cy = b.fy * height
        val r = b.radius * height
        fill.color = b.color
        if (b.kind == StageLooks.BodyKind.SUN) {
            fill.alpha = 50
            c.drawCircle(cx, cy, r * 1.7f, fill)
            fill.alpha = 90
            c.drawCircle(cx, cy, r * 1.3f, fill)
            fill.alpha = 255
            c.drawCircle(cx, cy, r, fill)
        } else {
            fill.alpha = 40
            c.drawCircle(cx, cy, r * 1.6f, fill)
            fill.alpha = 255
            c.drawCircle(cx, cy, r, fill)
            // The shadow that makes the crescent stays inside the moon, so the glow round it is whole.
            moonPath.rewind()
            moonPath.addCircle(cx, cy, r, com.jaypetez.byrdman.draw.Path.Direction.CW)
            c.save()
            c.clipPath(moonPath)
            fill.color = StageLooks.skyAt(look.time, (cy - r * 0.25f) / (height * 0.3f))
            c.drawCircle(cx + r * 0.45f, cy - r * 0.25f, r * 0.85f, fill)
            c.restore()
        }
        fill.alpha = 255
    }

    /** Fog: a few soft, slowly drifting bands across the middle of the screen, behind the ground. */
    private fun drawFog(c: Canvas, w: Float) {
        if (look.weather == Weather.SANDSTORM && showWeather) {
            // A sandstorm hazes the far scenery and the air down to the ground a dusty orange; the
            // open sky above stays its own colour and the tiles, drawn after, stay clear.
            // It stops at the ground's top: below it are pits, and washed they read as sand (#221).
            fill.color = StageLooks.SANDSTORM_WASH
            c.drawRect(0f, height * 0.3f, w, StageLooks.washBottom(height), fill)
            fill.alpha = 255
        }
        if (look.weather != Weather.FOG || !showWeather) return
        val scroll = camX * scale / w
        weatherPaint.style = Paint.Style.FILL
        weatherPaint.color = sky.fog
        for (i in 0 until StageLooks.FOG_BANDS) {
            StageLooks.fogBand(i, drawTick, scroll, reducedMotion, spot)
            val cy = spot[1] * height
            val bandH = height * 0.07f
            weatherPaint.alpha = (spot[2] * 0.6f).toInt()
            c.drawRect(0f, cy - bandH / 2, w, cy + bandH / 2, weatherPaint)
            // Puffs along the band, drifting with it.
            weatherPaint.alpha = spot[2].toInt()
            val puffW = w / 3f
            for (k in -1..3) {
                val px = (spot[0] + k / 3f) * w
                rimRect.set(px - puffW * 0.45f, cy - bandH, px + puffW * 0.45f, cy + bandH)
                c.drawOval(rimRect, weatherPaint)
            }
        }
        weatherPaint.alpha = 255
    }

    /** Rain, snow, leaves, petals or fireflies: light, over the scenery, behind every tile and everything you meet. */
    private fun drawWeather(c: Canvas, w: Float) {
        val weather = look.weather
        val spec = StageLooks.spec(weather)
        if (spec.shape == StageLooks.Shape.NONE || !showWeather) return
        val scroll = camX * scale / w
        val n = StageLooks.count(weather, reducedMotion)
        val t = if (reducedMotion) 0 else drawTick
        for (i in 0 until n) {
            StageLooks.particle(weather, i, drawTick, scroll, reducedMotion, spot)
            val x = spot[0] * w
            val y = spot[1] * height
            weatherPaint.color = if (spec.shape == StageLooks.Shape.LEAF && i % 2 == 1) spec.altColor else spec.color
            val a = (255 * spot[2]).toInt().coerceIn(0, 255)
            val size = spec.size * scale
            when (spec.shape) {
                StageLooks.Shape.STREAK -> {
                    // Slanted the way it drifts.
                    weatherPaint.style = Paint.Style.STROKE
                    weatherPaint.strokeWidth = 0.6f * scale
                    weatherPaint.alpha = a
                    c.drawLine(x, y, x - 0.35f * size, y + size, weatherPaint)
                }
                StageLooks.Shape.FLAKE -> {
                    weatherPaint.style = Paint.Style.FILL
                    weatherPaint.alpha = a
                    c.drawRect(x, y, x + size, y + size, weatherPaint)
                }
                StageLooks.Shape.LEAF -> {
                    // A small oval that tumbles as it falls.
                    weatherPaint.style = Paint.Style.FILL
                    weatherPaint.alpha = a
                    c.save()
                    c.rotate(sin(t * 0.05f + i * 1.7f) * 50f, x, y)
                    rimRect.set(x - size, y - size * 0.45f, x + size, y + size * 0.45f)
                    c.drawOval(rimRect, weatherPaint)
                    c.restore()
                }
                StageLooks.Shape.GLOW -> {
                    weatherPaint.style = Paint.Style.FILL
                    weatherPaint.alpha = a / 4
                    c.drawCircle(x, y, size * 3f, weatherPaint)
                    weatherPaint.alpha = a
                    c.drawCircle(x, y, size, weatherPaint)
                }
                StageLooks.Shape.DUST -> {
                    // Sand streaming along the wind: a short line, nearly level.
                    weatherPaint.style = Paint.Style.STROKE
                    weatherPaint.strokeWidth = 0.7f * scale
                    weatherPaint.alpha = a
                    c.drawLine(x, y, x + size, y + 0.12f * size, weatherPaint)
                }
                StageLooks.Shape.SHIMMER -> {
                    // A faint ripple of hot air: three short strokes, up, down, up.
                    weatherPaint.style = Paint.Style.STROKE
                    weatherPaint.strokeWidth = 0.6f * scale
                    weatherPaint.alpha = a
                    val third = size / 3f
                    val dy = 0.6f * scale
                    c.drawLine(x, y, x + third, y - dy, weatherPaint)
                    c.drawLine(x + third, y - dy, x + 2 * third, y + dy, weatherPaint)
                    c.drawLine(x + 2 * third, y + dy, x + size, y, weatherPaint)
                }
                StageLooks.Shape.SPARK -> {
                    // An ember rising off the lava: a hot dot with a faint tail below it.
                    weatherPaint.style = Paint.Style.FILL
                    weatherPaint.alpha = a / 3
                    c.drawRect(x, y, x + size, y + size * 3f, weatherPaint)
                    weatherPaint.alpha = a
                    c.drawRect(x, y, x + size, y + size, weatherPaint)
                }
                StageLooks.Shape.WISP -> {
                    // A wisp of cloud: a long level streak, its middle brighter than its ends.
                    weatherPaint.style = Paint.Style.STROKE
                    weatherPaint.strokeWidth = 0.8f * scale
                    weatherPaint.alpha = a / 3
                    c.drawLine(x, y, x + size, y, weatherPaint)
                    weatherPaint.alpha = a
                    c.drawLine(x + size * 0.25f, y, x + size * 0.75f, y, weatherPaint)
                }
                StageLooks.Shape.BUBBLE -> {
                    // A small pale ring, rising.
                    weatherPaint.style = Paint.Style.STROKE
                    weatherPaint.strokeWidth = 0.5f * scale
                    weatherPaint.alpha = a
                    c.drawCircle(x, y, size, weatherPaint)
                }
                // The Moon's stardust (batch 38): a tiny pale speck, steady (never twinkling).
                StageLooks.Shape.SPECK -> {
                    weatherPaint.style = Paint.Style.FILL
                    weatherPaint.alpha = a
                    c.drawRect(x - size / 2, y - size / 2, x + size / 2, y + size / 2, weatherPaint)
                }
                StageLooks.Shape.MOTE -> {
                    weatherPaint.style = Paint.Style.FILL
                    weatherPaint.alpha = a
                    c.drawCircle(x, y, size, weatherPaint)
                }
                StageLooks.Shape.NONE -> Unit
            }
        }
        weatherPaint.alpha = 255
        weatherPaint.style = Paint.Style.FILL
    }

    private fun backgroundColor(index: Int): Int =
        backgrounds.getPixel((index % TileArt.BG_COLUMNS) * 24 + 12, (index / TileArt.BG_COLUMNS) * 24 + 12)

    /** The tile drawn at [col], [row]: the game's, with the ground carried on past a stage's end (#219). */
    private fun drawnTile(g: Game, col: Int, row: Int): Tile =
        TileArt.drawn(g.tileAt(col, row), col, row, g.level.widthTiles, g.level.endless)

    private fun drawTiles(c: Canvas, g: Game, w: Float) {
        val t = Config.TILE
        for (col in Level.col(camX) - 1..Level.col(camX + w / scale) + 1) {
            for (row in 0 until Config.VIEW_ROWS) {
                val tile = drawnTile(g, col, row)
                val x = col * t
                val y = row * t
                when (tile) {
                    Tile.EMPTY -> continue
                    Tile.SOLID -> {
                        val above = drawnTile(g, col, row + 1).solid
                        if (theme === TileArt.NIGHT) {
                            // The night city's roofs: slate over brick, nothing growing on them.
                            night.roof(c, col, row, above, drawnTile(g, col - 1, row).solid, drawnTile(g, col + 1, row).solid, groundPaint)
                            continue
                        }
                        // In the volcano the ground is drawn as basalt ([TileArt.Theme.ground]).
                        sprite(c, tiles, TileArt.solid(theme, above, drawnTile(g, col - 1, row).solid, drawnTile(g, col + 1, row).solid, col, row), 18, TileArt.TILE_COLUMNS, x, y, paint = groundPaint)
                        if (!above && drawnTile(g, col, row + 1) == Tile.EMPTY) tile(c, TileArt.decor(theme, col), x, y + t)
                    }
                    // A chimney: brick, capped on top (tinted like the ground: it is something to hop, like a wall).
                    Tile.CHIMNEY -> night.chimney(c, col, row, drawnTile(g, col, row + 1) != Tile.CHIMNEY, groundPaint)
                    Tile.SPIKE_DOWN -> when {
                        theme === TileArt.REEF -> reef.urchin(c, col, row)
                        theme === TileArt.MOON -> moon.crystalDown(c, col, row)
                        else -> item(c, TileArt.tile(tile), x, y, flipY = true)
                    }
                    Tile.CRUMBLE -> {
                        val crumbling = g.crumbleProgress(col, row) > 0f
                        val shake = com.jaypetez.byrdman.art.Bobbing.crumble(g.tick, crumbling, reducedMotion)
                        // In the volcano it is a slab of cracked basalt.
                        if (theme === TileArt.VOLCANO) volcano.basalt(c, col, row, shake, terrainPaint) else tile(c, TileArt.tile(tile), x + shake, y)
                        // Reduced motion (#208): no jitter, so the tile shows it is giving way with dark cracks instead.
                        if (crumbling && reducedMotion) crumbleCracks(c, x, y + t)
                    }
                    // Lava glows: never tinted, it shines at any time of day.
                    Tile.LAVA -> volcano.lava(c, g, col, row, reducedMotion)
                    // The sky castle's: bouncy clouds stand out untinted; ramparts are ground (gently tinted).
                    Tile.CLOUD -> skyCastle.cloud(c, col, row)
                    Tile.RAMPART -> skyCastle.rampart(c, g, col, row, terrainPaint)
                    Tile.UPDRAFT -> {
                        fill.color = Color.argb(40, 255, 255, 255)
                        c.drawRect(sx(x), sy(y + t), sx(x + t), sy(y), fill)
                        stroke.color = Color.argb(150, 255, 255, 255)
                        stroke.strokeWidth = scale
                        val drift = ((g.tick * 2 + col * 5) % 18).toFloat()
                        c.drawLine(sx(x + 9f), sy(y + drift), sx(x + 9f), sy(y + drift + 5f), stroke)
                    }
                    Tile.ICE, Tile.WIND_BACK, Tile.WIND_FORWARD -> gimmicks.tile(c, g, tile, col, row, reducedMotion)
                    // Quicksand is ground (gently tinted); a cactus is a hazard, never tinted.
                    Tile.QUICKSAND -> desertSprite(c, "quicksand", x, y, t, t, terrainPaint)
                    // Track: two rails on sleepers along the top of the cell (stood on like a plank).
                    Tile.RAIL -> rides.rail(c, col, row, terrainPaint)
                // The reef's currents: chevrons drifting the way they flow.
                    Tile.CURRENT_BACK, Tile.CURRENT_FORWARD -> reef.current(c, g, tile, col, row, reducedMotion)
                    // A conveyor belt (batch 39): the floor it is, with its moving band on top.
                    Tile.CONVEYOR_BACK, Tile.CONVEYOR_FORWARD -> {
                        sprite(c, tiles, TileArt.solid(theme, false, drawnTile(g, col - 1, row).solid, drawnTile(g, col + 1, row).solid, col, row), 18, TileArt.TILE_COLUMNS, x, y, paint = groundPaint)
                        clock.belt(c, g, tile, col, row, reducedMotion)
                    }
                    // Coral on the reef's sand is its spikes.
                    Tile.SPIKE_UP -> when {
                        theme === TileArt.REEF -> reef.coral(c, col, row)
                        // Moon crystals on the dust are its spikes.
                        theme === TileArt.MOON -> moon.crystal(c, col, row)
                        else -> item(c, TileArt.tile(tile), x, y)
                    }
                    Tile.CACTUS -> desertSprite(c, if (drawnTile(g, col, row + 1) == Tile.CACTUS) "cactusTrunk" else "cactusTop", x, y, t, t)
                    else -> if (tile == Tile.SPIKE_UP || tile == Tile.SPRING || tile == Tile.BOOST) item(c, TileArt.tile(tile), x, y) else tile(c, TileArt.tile(tile), x, y)
                }
            }
        }
    }

    // ------------------------------------------------------------------ seasonal event decorations (looks only)

    /** [event]'s sky pieces: small, see-through, in the top of the screen (see [EventDecor]). */
    private fun drawEventSky(c: Canvas, w: Float, event: SeasonEvent, tick: Int) {
        val frames = decorSky.getValue(event)
        decorPaint.alpha = EventDecor.SKY_ALPHA
        for (i in 0 until EventDecor.SKY_COUNT) {
            EventDecor.skySpot(i, tick, reducedMotion, decorSpot)
            val bmp = frames[decorSpot[2].toInt() % frames.size]
            val x = decorSpot[0] * w
            val y = decorSpot[1] * height
            dst.set(x, y, x + bmp.width * scale, y + bmp.height * scale)
            c.drawBitmap(bmp, null, dst, decorPaint)
            decorDrawn++
        }
        decorPaint.alpha = 255
    }

    /**
     * [event]'s ground pieces, each inside the top tile of plain solid ground (never in the air,
     * never on a gimmick tile); in winter, snow along the top edge and a string of lights.
     */
    private fun drawEventGround(c: Canvas, g: Game, w: Float, event: SeasonEvent) {
        val t = Config.TILE
        val pieces = decorGround.getValue(event)
        for (col in Level.col(camX) - 1..Level.col(camX + w / scale) + 1) {
            for (row in 0 until Config.VIEW_ROWS) {
                if (g.tileAt(col, row) != Tile.SOLID || g.tileAt(col, row + 1).solid) continue
                val x = col * t
                val top = (row + 1) * t
                if (event == SeasonEvent.WINTER) {
                    fill.color = EventDecor.SNOW
                    c.drawRect(sx(x), sy(top), sx(x + t), sy(top - 4f), fill)
                    fill.color = EventDecor.WIRE
                    c.drawRect(sx(x), sy(top - 7f), sx(x + t), sy(top - 8f), fill)
                    for (k in 0 until 3) {
                        fill.color = EventDecor.BULBS[floorMod(col * 3 + k, 3)]
                        if (!reducedMotion && (drawTick / 20 + col + k) % 3 == 0) fill.alpha = 150
                        val bx = x + 2f + k * 6f
                        c.drawRect(sx(bx), sy(top - 8f), sx(bx + 3f), sy(top - 11f), fill)
                        fill.alpha = 255
                    }
                    decorDrawn++
                    continue
                }
                val i = EventDecor.groundPieceAt(col, pieces.size)
                if (i < 0) continue
                val bmp = pieces[i]
                val left = x + (t - bmp.width) / 2f
                val pTop = top - EventDecor.INSET
                dst.set(sx(left), sy(pTop), sx(left + bmp.width), sy(pTop - bmp.height))
                c.drawBitmap(bmp, null, dst, decorPaint)
                decorDrawn++
            }
        }
    }

    /** The title's string of event pieces along the top edge, between GOALS and SETTINGS. */
    private fun drawEventGarland(c: Canvas, w: Float, u: Float, event: SeasonEvent) {
        val x0 = 33 * u
        val x1 = w - 33 * u
        if (x1 <= x0) return
        fill.color = EventDecor.WIRE
        c.drawRect(x0, 2.6f * u, x1, 3f * u, fill)
        val pieces = decorGround.getValue(event)
        val px = 0.7f * u
        var i = 0
        var x = x0 + 3 * u
        while (x < x1 - 3 * u) {
            if (pieces.isEmpty()) {
                fill.color = EventDecor.BULBS[i % 3]
                c.drawCircle(x, 4.2f * u, 1.1f * u, fill)
            } else {
                val bmp = pieces[i % pieces.size]
                dst.set(x - bmp.width * px / 2, 3f * u, x + bmp.width * px / 2, 3f * u + bmp.height * px)
                c.drawBitmap(bmp, null, dst, decorPaint)
            }
            decorDrawn++
            i++
            x += 9 * u
        }
    }

    /** Tests (#116): the tick after an earned hat's name on the title's event card, as last drawn, in screen pixels. */
    val hatTickDrawn = RectF()

    /** The title's event banner: which event, how far its missions are, and its hat. Calm words only. */
    private fun drawEventCard(c: Canvas, menu: Menu, key: EventKey, w: Float, u: Float) {
        val card = Menu.eventCard(w, height)
        dst.set(card.left, card.top, card.right, card.bottom)
        fill.color = Color.argb(215, 58, 42, 85)
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = Color.rgb(62, 39, 49)
        stroke.strokeWidth = 0.6f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        val x = dst.centerX()
        val room = dst.width() - 3 * u
        // The lines are worked out by the menu (cached); a free player's card only names the event.
        val lines = menu.eventCardLines(key)
        val hatDone = menu.eventMissionsShown && menu.progress.events.hasHat(key.event.hat)
        layoutEventCard(c, lines, dst.top, dst.bottom, room, u, hatDone)
        text.textAlign = Paint.Align.CENTER
        for ((i, line) in lines.withIndex()) {
            text.color = when {
                i == 0 -> orange
                i == CARD_HAT && menu.eventMissionsShown -> if (hatDone) Color.rgb(99, 199, 77) else Color.rgb(254, 231, 97)
                else -> Color.WHITE
            }
            if (cardSizes[i] == 0f) continue
            if (i == CARD_HAT && hatDone) drawEarnedHat(c, line, x, room, u)
            else fitText(c, line, x, cardCentres[i], room, cardSizes[i], rimmed = true, scaled = false)
        }
        text.color = Color.WHITE
    }

    /**
     * The earned hat's name with a tick after it, so it isn't told by green alone (#145). The two are centred on
     * [x] together; a name on two rows has the tick after its second, and makes way only as far as the tick needs.
     * The name is never cut shorter than without a tick: where the card has less room left, the tick is smaller (#116).
     */
    private fun drawEarnedHat(c: Canvas, name: String, x: Float, room: Float, u: Float) {
        val rows = fitText(c, name, 0f, 0f, room, cardSizes[CARD_HAT], scaled = false, draw = false)
        // The rows as they are drawn, wrapped or cut short ([fitText] leaves the text at their size, and them in [wrapped]).
        val fit = if (text.measureText(name) <= room * 1.001f) null else wrapped[name]?.fit
        val first = text.measureText(fit?.first ?: name)
        val last = fit?.second?.let { text.measureText(it) } ?: first
        val scale = PixelFont.scaleOf(fitSize)
        val across = room + CARD_TICK_ROOM * u
        val size = minOf((HAT_TICK * scale).toFloat(), across - maxOf(first, last) - HAT_TICK_GAP * scale)
        val after = HAT_TICK_GAP * scale + size
        val shift = if (rows == 1) after / 2 else maxOf(0f, last / 2 + after - across / 2)
        val base = cardCentres[CARD_HAT] + (rows - 1) * fitSize * TextFit.LINE_GAP / 2
        fitText(c, name, x - shift, cardCentres[CARD_HAT], room, cardSizes[CARD_HAT], rimmed = true, scaled = false)
        val right = x - shift + last / 2 + after
        // Centred on the capitals, inside the line's own height (its rim's).
        val top = base - (PixelFont.CAP * scale + size) / 2
        tick(c, right, top, size)
        hatTickDrawn.set(right - size + safe.left, top + safe.top, right + safe.left, top + size + safe.top)
    }

    /**
     * The size, up to [size], to draw an earned hat's [name] at (#116): the biggest that leaves its tick its full
     * width, but no smaller than the text floor. A name too long for one row even there is sized as any other line.
     */
    private fun hatSize(name: String, size: Float, room: Float, u: Float): Float {
        val floor = PixelFont.scaleOf(PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f))
        if (measureAt(name, PixelFont.sizeOf(floor)) > room) return size
        var scale = maxOf(floor, PixelFont.scaleOf(size))
        while (scale > floor && measureAt(name, PixelFont.sizeOf(scale)) > minOf(room, room + CARD_TICK_ROOM * u - (HAT_TICK_GAP + HAT_TICK) * scale)) scale--
        return PixelFont.sizeOf(scale)
    }

    /** The event card's line with the hat's name. */
    private val CARD_HAT = 3

    /** An earned hat's tick (#116): its full width, and the space before it, in font pixels: about a capital tall. */
    private val HAT_TICK = 10
    private val HAT_TICK_GAP = 1

    /** How much wider (units) than the card's other lines a name and its tick may be, together: to just inside the card's edge. */
    private val CARD_TICK_ROOM = 2.3f

    private val CARD_LINE_Y = floatArrayOf(5f, 9.8f, 15.5f, 21f, 26.2f)
    private val CARD_LINE_SIZE = floatArrayOf(3.4f, 3.2f, 3f, 3f, 2.6f)

    /** The card's lines that may be left out when all don't fit, first to go first: the hint (the whole card is a button), then "Event". */
    private val CARD_SPARE = intArrayOf(4, 1)

    /** Where [layoutEventCard] put each line: the y [fitText] centres it on, and its size in pixels (0: left out). */
    private val cardCentres = FloatArray(CARD_LINE_Y.size)
    private val cardSizes = FloatArray(CARD_LINE_Y.size)
    private val cardWants = FloatArray(CARD_LINE_Y.size)

    // What the layout above was worked out for: it is kept until one of these changes, so a frame allocates nothing.
    private var cardFor: List<String>? = null
    private var cardTop = 0f
    private var cardRoom = 0f
    private var cardScale = 0f
    private var cardTicked = false

    /**
     * Places the event card's [lines] (#115): each on its own baseline ([CARD_LINE_Y]), moved down only as far
     * as the line above needs, then up only as far as the card's [bottom] needs. At a bigger TEXT SIZE, or where
     * lines wrap, fixed baselines drew them over each other. Lines too tall for the card shrink, the biggest
     * first, to the text floor; if they still don't fit (under 720 pixels, or the
     * birthday's wrapped hat), [CARD_SPARE]'s lines are left out. [ticked]: the hat is earned, with a tick after its name.
     */
    private fun layoutEventCard(c: Canvas, lines: List<String>, top: Float, bottom: Float, room: Float, u: Float, ticked: Boolean) {
        if (lines === cardFor && top == cardTop && room == cardRoom && menuScale == cardScale && ticked == cardTicked) return
        cardFor = lines
        cardTop = top
        cardRoom = room
        cardScale = menuScale
        cardTicked = ticked
        // Inside the card's edge, which is drawn half in, half out.
        val first = top + 0.3f * u
        val last = bottom - 0.3f * u
        for (i in lines.indices) {
            cardWants[i] = top + CARD_LINE_Y[i] * u
            cardSizes[i] = menuSize(CARD_LINE_SIZE[i] * u)
        }
        var spare = 0
        while (true) {
            if (ticked) cardSizes[CARD_HAT] = hatSize(lines[CARD_HAT], cardSizes[CARD_HAT], room, u)
            if (stackLines(c, lines, cardWants, cardSizes, cardCentres, first, last, room)) return
            if (!shrinkBiggest(cardSizes, lines.size)) {
                while (spare < CARD_SPARE.size && CARD_SPARE[spare] >= lines.size) spare++
                if (spare == CARD_SPARE.size) return
                cardSizes[CARD_SPARE[spare++]] = 0f
            }
        }
    }

    /**
     * [lines], each centred on its own baseline in [wants] at its size in [sizes] (set to the size it is drawn at; 0: left
     * out), stacked between [first] and [last] by the first [centres]: each moves down only as far as the line above
     * needs, then up only as far as [last] needs. False when they are too tall. Baselines are whole pixels, as the
     * pixel font draws them. The event card (#115), the results and Settings' notes (#140).
     */
    private fun stackLines(c: Canvas, lines: List<String>, wants: FloatArray, sizes: FloatArray, centres: FloatArray, first: Float, last: Float, room: Float): Boolean {
        var foot = first // where the line above ends: its descenders, when it has any, and its rim
        for (i in lines.indices) {
            if (sizes[i] == 0f) continue
            val rows = fitText(c, lines[i], 0f, 0f, room, sizes[i], scaled = false, draw = false)
            sizes[i] = fitSize
            val scale = PixelFont.scaleOf(fitSize)
            val half = (rows - 1) * fitSize * TextFit.LINE_GAP / 2
            val base = maxOf(floor(wants[i] - half + 0.5f), ceil(foot) + above(lines[i], rows) * scale)
            centres[i] = base + half
            foot = floor(base + 2 * half + 0.5f) + below(lines[i], rows) * scale
        }
        // From the bottom up: what runs past [last] moves up, and what is above it makes way.
        var limit = last
        for (i in lines.indices.reversed()) {
            if (sizes[i] == 0f) continue
            val rows = fitText(c, lines[i], 0f, 0f, room, sizes[i], scaled = false, draw = false)
            val scale = PixelFont.scaleOf(sizes[i])
            val half = (rows - 1) * sizes[i] * TextFit.LINE_GAP / 2
            // The last row's baseline is rounded as in the first pass: lines that just fit are not a pixel too tall.
            val base = minOf(centres[i] - half, floor(limit) - below(lines[i], rows) * scale - floor(2 * half + 0.5f))
            centres[i] = base + half
            limit = base - above(lines[i], rows) * scale
        }
        return limit >= first
    }

    /** Takes the biggest of the first [n] of [sizes] down a step: false when all are at the text floor. */
    private fun shrinkBiggest(sizes: FloatArray, n: Int): Boolean {
        val floor = PixelFont.scaleOf(PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f))
        var biggest = 0
        for (i in 0 until n) if (sizes[i] > 0f) biggest = maxOf(biggest, PixelFont.scaleOf(sizes[i]))
        if (biggest <= floor) return false
        for (i in 0 until n) if (sizes[i] > 0f && PixelFont.scaleOf(sizes[i]) == biggest) sizes[i] = PixelFont.sizeOf(biggest - 1)
        return true
    }

    /**
     * A column of centred lines (#140), filled with [columnLine] and drawn by [drawColumn]: the results' lines and
     * Settings' notes. Each line's text, its baseline and asked size in pixels, and its colour.
     */
    private val columnText = ArrayList<String>()
    private val columnWants = FloatArray(COLUMN_LINES)
    private val columnAsked = FloatArray(COLUMN_LINES)
    private val columnColors = IntArray(COLUMN_LINES)

    /** Where [placeColumn] put each line, as [cardCentres] and [cardSizes]. */
    private val columnCentres = FloatArray(COLUMN_LINES)
    private val columnSizes = FloatArray(COLUMN_LINES)

    // What the column was last placed for, so one that stays the same is worked out once.
    private val placedText = ArrayList<String>()
    private val placedWants = FloatArray(COLUMN_LINES)
    private val placedAsked = FloatArray(COLUMN_LINES)
    private var placedFirst = 0f
    private var placedLast = 0f
    private var placedRoom = 0f
    private var placedScale = 0f
    private var placedHeight = 0f
    private var placedFits = false

    /** Adds [line] to the column: its baseline [y] and its size [size], in pixels, before the menus' text size. */
    private fun columnLine(line: String, y: Float, size: Float, color: Int = Color.WHITE) {
        val i = columnText.size
        columnText += line
        columnWants[i] = y
        columnAsked[i] = size
        columnColors[i] = color
    }

    private fun columnPlaced(first: Float, last: Float, room: Float): Boolean {
        if (first != placedFirst || last != placedLast || room != placedRoom || menuScale != placedScale || height != placedHeight) return false
        if (columnText.size != placedText.size) return false
        for (i in columnText.indices) if (columnText[i] != placedText[i] || columnWants[i] != placedWants[i] || columnAsked[i] != placedAsked[i]) return false
        return true
    }

    /** Places the column between [first] and [last], shrinking the biggest lines first: false when it is too tall even at the text floor. */
    private fun placeColumn(c: Canvas, first: Float, last: Float, room: Float): Boolean {
        if (columnPlaced(first, last, room)) return placedFits
        placedText.clear()
        placedText.addAll(columnText)
        placedFirst = first
        placedLast = last
        placedRoom = room
        placedScale = menuScale
        placedHeight = height
        for (i in columnText.indices) {
            placedWants[i] = columnWants[i]
            placedAsked[i] = columnAsked[i]
            columnSizes[i] = menuSize(columnAsked[i])
        }
        while (true) {
            placedFits = stackLines(c, columnText, columnWants, columnSizes, columnCentres, first, last, room)
            if (placedFits || !shrinkBiggest(columnSizes, columnText.size)) return placedFits
        }
    }

    /** Draws the column, centred on [x], as [placeColumn] placed it, and empties it. */
    private fun drawColumn(c: Canvas, x: Float, first: Float, last: Float, room: Float) {
        placeColumn(c, first, last, room)
        for (i in columnText.indices) {
            text.color = columnColors[i]
            fitText(c, columnText[i], x, columnCentres[i], room, columnSizes[i], rimmed = true, scaled = false)
        }
        text.color = Color.WHITE
        columnText.clear()
    }

    /** How far over its first row's baseline [line], drawn in [rows] rows, reaches, in font pixels: the rim, and "$" is taller than a capital. */
    private fun above(line: String, rows: Int): Int {
        val end = if (rows == 1) line.length else TextFit.splitAt(line)
        // #169: an accented capital reaches higher still (measured; in English only "$" passes a capital, as allowed here).
        val ink = PixelFont.above(PixelFont.faceOf(text), line, 0, maxOf(0, end)) + 1
        for (i in 0 until end) if (line[i] == '$') return maxOf(PixelFont.CAP + 3, ink)
        return maxOf(PixelFont.CAP + 1, ink)
    }

    /** How far under its last row's baseline [line], drawn in [rows] rows, reaches, in font pixels: the rim, and descenders when it has any. */
    private fun below(line: String, rows: Int): Int {
        val start = if (rows == 1) 0 else TextFit.splitAt(line) + 1
        // #169: and a cedilla ("ç", three font pixels down), measured. English ink hangs at most two ("g", "$", "_"),
        // which the rule below already decides, so English is as it was.
        val drop = PixelFont.below(PixelFont.faceOf(text), line, start, line.length)
        val ink = if (drop >= PixelFont.DESCENT) drop + 1 else 1
        for (i in start until line.length) if (line[i] in "gjpqy,;") return maxOf(PixelFont.DESCENT + 1, ink)
        return ink
    }

    /** The entities on screen this frame: one list, refilled every frame, so drawing them allocates nothing. */
    private val things = ArrayList<com.jaypetez.byrdman.core.Entity>()

    /**
     * The run's feathers (batch 27): its tier's sprite, bobbing slowly (still with reduced
     * motion); one already found is drawn faint. Nothing flashes.
     */
    private fun drawFeathers(c: Canvas, g: Game, w: Float) {
        var drawn = 0
        var found = 0
        if (g.featherTier > 0) {
            val bmp = featherBitmaps[g.featherTier - 1]
            val fw = FeatherArt.WIDTH.toFloat()
            val fh = FeatherArt.HEIGHT.toFloat()
            for (i in g.feathers.indices) {
                val f = g.feathers[i]
                val left = sx(f.x + (Config.TILE - fw) / 2)
                if (left > w || left + fw * scale < 0f) continue
                val bottom = f.y + (Config.TILE - fh) / 2 + FeatherArt.bob(g.tick, i, reducedMotion)
                dst.set(left, sy(bottom + fh), left + fw * scale, sy(bottom))
                val had = g.featherFound(i)
                featherPaint.alpha = if (had) FeatherArt.FOUND_ALPHA else 255
                c.drawBitmap(bmp, null, dst, featherPaint)
                if (had) found++ else drawn++
            }
        }
        featherPaint.alpha = 255
        feathersDrawn = drawn
        foundFeathersDrawn = found
    }

    /** A small feather of [tier] with its top-left at ([x], [y]), [h] pixels tall (HUD, cards). */
    private fun featherIcon(c: Canvas, tier: Int, x: Float, y: Float, h: Float, alpha: Int = 255) {
        val wide = h * FeatherArt.WIDTH / FeatherArt.HEIGHT
        dst.set(x, y, x + wide, y + h)
        featherPaint.alpha = alpha
        c.drawBitmap(featherBitmaps[tier - 1], null, dst, featherPaint)
        featherPaint.alpha = 255
    }

    private fun drawThings(c: Canvas, g: Game, w: Float) {
        val t = Config.TILE
        g.entitiesToDraw(camX - 8 * t - g.level.widestEntity, camX + w / scale + 8 * t, things)
        for (n in things.indices) {
            val e = things[n]
            when (e.kind) {
                EntityKind.COIN, EntityKind.BIG_COIN, EntityKind.SEEDS -> if (!g.isTaken(e)) {
                    val bob = com.jaypetez.byrdman.art.Bobbing.pickup(g.tick, e.id, reducedMotion)
                    item(c, TileArt.item(e.kind), e.x, e.y + bob)
                }
                // Iron and the daily have no megas or rockets: one placed there isn't drawn (a placed magnet works, so it is).
                EntityKind.MAGNET, EntityKind.MEGA, EntityKind.ROCKET -> if (!g.isTaken(e) && (e.kind == EntityKind.MAGNET || g.powerUpsAllowed)) {
                    val bob = com.jaypetez.byrdman.art.Bobbing.pickup(g.tick, e.id, reducedMotion)
                    val ring = when (e.kind) {
                        EntityKind.MEGA -> PowerRings.Ring.MEGA
                        EntityKind.ROCKET -> PowerRings.Ring.ROCKET
                        else -> PowerRings.Ring.MAGNET
                    }
                    // The same dark disc, icon and full ring the HUD shows while it runs.
                    drawRing(c, ring, sx(e.x + t / 2), sy(e.y + t / 2 + bob), 8f * scale, 1f)
                }
                EntityKind.SHIELD, EntityKind.RAPID, EntityKind.HEART -> if (!g.isTaken(e)) {
                    // A power-up is a bubble with an icon, so it reads as something to grab.
                    val bob = com.jaypetez.byrdman.art.Bobbing.pickup(g.tick, e.id, reducedMotion)
                    fill.color = Color.argb(150, 255, 255, 255)
                    c.drawCircle(sx(e.x + t / 2), sy(e.y + t / 2 + bob), 9f * scale, fill)
                    stroke.color = when (e.kind) {
                        EntityKind.SHIELD -> Color.rgb(70, 150, 240)
                        EntityKind.RAPID -> Color.rgb(247, 118, 34)
                        else -> Color.rgb(228, 59, 68)
                    }
                    stroke.strokeWidth = 1.5f * scale
                    c.drawCircle(sx(e.x + t / 2), sy(e.y + t / 2 + bob), 9f * scale, stroke)
                    item(c, TileArt.item(e.kind), e.x, e.y + bob)
                }
                EntityKind.CHECKPOINT -> {
                    // A flag that waves once you've reached it.
                    val index = if (g.isTaken(e)) TileArt.frame(TileArt.FLAG_FRAMES, g.tick, 10) else TileArt.FLAG_UP
                    item(c, index, e.x, e.y)
                }
                EntityKind.FINISH -> {
                    item(c, 150, e.x, e.y)
                    item(c, TileArt.item(e.kind), e.x, e.y + t)
                }
                EntityKind.MOVER_H, EntityKind.MOVER_V -> {
                    // Its box's edges from the helpers that build no Box (#299).
                    val bx = Motion.platformX(e, g.hazardTick)
                    val right = bx + Motion.platformW(e)
                    val top = Motion.platformY(e, g.hazardTick) + Config.PLATFORM_THICKNESS
                    var x = bx
                    var i = 0
                    // A thin plank, top-aligned with the (thin) platform it is.
                    while (x < right - 0.5f) {
                        tile(c, TileArt.tile(Tile.ONEWAY), x, top - t)
                        x += t
                        i++
                    }
                }
                EntityKind.SAW, EntityKind.SAW_MOVING -> {
                    // Motion.sawCenter's x and y, without its Pair (#299).
                    rotated(c, 8, e.x + t / 2, Motion.sawCenterY(e, g.hazardTick), 22f, g.tick * 12f)
                }
                EntityKind.MACE -> {
                    val px = e.x + t / 2
                    val py = e.y + t / 2
                    val bx = Motion.maceBallX(e, g.hazardTick)
                    val by = Motion.maceBallY(e, g.hazardTick)
                    stroke.color = Color.rgb(90, 70, 70)
                    stroke.strokeWidth = 1.5f * scale
                    c.drawLine(sx(px), sy(py), sx(bx), sy(by), stroke)
                    item(c, 70, e.x, e.y)
                    character(c, 8, bx, by - 9f, 18f)
                }
                EntityKind.CRUSHER -> {
                    // Motion.crusherBox's edges, without the Box (#299).
                    val by = Motion.crusherY(e, g.hazardTick)
                    val right = e.x + e.width
                    val angry = by < e.y + Config.CRUSHER_RISE - 1f
                    var x = e.x
                    // One slab: after dark only its outer ends (and every top) get the rim.
                    while (x < right - 0.5f) {
                        rimLeft = x == e.x
                        rimRight = x + t >= right - 0.5f
                        sprite(c, chars, if (angry) 12 else 11, 24, TileArt.CHAR_COLUMNS, x, by, t, t, rim = true)
                        x += t
                    }
                    rimLeft = true
                    rimRight = true
                }
                EntityKind.ROCK -> {
                    val rock = g.rock(e)
                    if (rock?.gone == true) continue
                    // Its own outlined boulder (an icicle in the snow), cracked and jagged once landed:
                    // never the ground's dirt square, which read as terrain (#229).
                    val k = rockNames.indexOf(com.jaypetez.byrdman.art.RockArt.name(theme, rock?.landed == true))
                    val ry = rock?.y ?: e.y
                    dst.set(round(sx(e.x)), round(sy(ry + Config.TILE)), round(sx(e.x + Config.TILE)), round(sy(ry)))
                    c.drawBitmap(rockArt[k], null, dst, pixel)
                    rockFlags[k] = true
                }
                EntityKind.TUMBLEWEED -> if (!g.tumbleGone(e)) {
                    // It turns as it rolls (left, so anticlockwise), one full turn per its own girth.
                    val start = g.rollStartTick(e)
                    val x = Motion.tumbleX(e, g.hazardTick, start)
                    val rolled = e.x + (t - Config.TUMBLE_SIZE) / 2 - x
                    val degrees = if (reducedMotion) 0f else -rolled / (Config.TUMBLE_SIZE / 2) * 57.3f
                    desertSprite(c, "tumbleweed", x, Motion.tumbleY(e, g.hazardTick, start), Config.TUMBLE_SIZE, Config.TUMBLE_SIZE, degrees = degrees, rim = true)
                }
                EntityKind.SCORPION -> if (!g.isDefeated(e) && drawCritters) {
                    // It faces the way it paces (the art faces left); its legs scuttle.
                    val x = Motion.scorpionX(e, g.hazardTick)
                    val frame = if ((g.tick / 6) % 2 == 0) "scorpion1" else "scorpion2"
                    critterContrast = true
                    desertSprite(c, frame, x + Config.SCORPION_W / 2 - 8f, e.y, 16f, 12f, paint = critterPaint(), flipX = Motion.scorpionFacing(e, g.hazardTick) > 0, rim = true)
                    critterContrast = false
                }
                EntityKind.FLYER, EntityKind.HOVERER, EntityKind.DIVER, EntityKind.SQUIRREL, EntityKind.CANNON -> if (!g.isDefeated(e) && drawCritters) {
                    val frame = TileArt.frame(TileArt.character(e.kind), g.tick, if (e.kind == EntityKind.FLYER) 6 else 10)
                    val onGround = e.kind == EntityKind.CANNON || e.kind == EntityKind.SQUIRREL
                    val size = if (onGround) 20f else 18f
                    // Ground enemies stand on the ground, in their darker daytime coat (issue #99); flyers are centred on their box.
                    // Their box's middle and foot from the helpers that build no Box (#299): a ground enemy's
                    // box is centred in its cell and stands on its floor.
                    critterContrast = onGround
                    character(c, frame, g.enemyCenterX(e), if (onGround) e.y else g.enemyCenterY(e) - size / 2, size, if (onGround) critterPaint() else pixel)
                    critterContrast = false
                }
                // Section markers are invisible: the flood, the chase and the dark are drawn by [gimmicks].
                EntityKind.FLOOD, EntityKind.CHASE, EntityKind.DARK, EntityKind.SECTION_END -> Unit
                // The coral reef's (batch 37): the water is drawn by [reef] behind the tiles; its critters here.
                EntityKind.WATER -> Unit
                EntityKind.AIR_BUBBLE -> if (!g.isTaken(e)) reef.airBubble(c, g, e, reducedMotion)
                EntityKind.JELLYFISH -> if (!g.isDefeated(e) && drawCritters) reef.jelly(c, g, e)
                EntityKind.PUFFER -> if (!g.isDefeated(e) && drawCritters) reef.puffer(c, g, e)
                EntityKind.CRAB -> if (!g.isDefeated(e)) {
                    // The giant crab: our own art at twice its pixels (redrawn bigger, batch 15), on the sand, its claw raised
                    // before each snap. Faded while it flashes from a hit (never blinking); hearts above it.
                    val b = g.bossBox(e, bossScratch)
                    if (drawBoss) reef.crab(c, g, e, b, if (g.boss === e) g.fightTick else -1, Flashes.bossAlpha(g.bossFlashing && fadeHitBoss))
                    if (g.boss === e) {
                        // Each dot rimmed dark (inside its radius), so it reads over the red shell it sits on.
                        val from = b.x + b.w / 2 - (g.bossHp - 1) * 3.2f / 2
                        for (i in 0 until g.bossHp) {
                            val dx = sx(from + i * 3.2f)
                            val dy = sy(b.top + BossLooks.CRAB_DOTS_UP)
                            fill.color = ink
                            c.drawCircle(dx, dy, BossLooks.CRAB_DOT_R * scale, fill)
                            fill.color = Color.rgb(228, 59, 68)
                            c.drawCircle(dx, dy, (BossLooks.CRAB_DOT_R - 0.4f) * scale, fill)
                        }
                    }
                }
                // The Moon's (batch 38): fuel cans, meteors (their shadows and impacts), rovers and the giant UFO.
                EntityKind.FUEL -> if (!g.isTaken(e)) moon.fuel(c, g, e, reducedMotion)
                EntityKind.METEOR -> moon.meteor(c, g, e)
                EntityKind.ROVER -> if (!g.isDefeated(e) && drawCritters) moon.rover(c, g, e)
                EntityKind.UFO -> if (!g.isDefeated(e)) {
                    // The giant UFO: our own art at twice its pixels, its hatch or eye glowing before
                    // each attack. Faded while it flashes from a hit (never blinking); hearts above it.
                    val b = g.bossBox(e, bossScratch)
                    if (drawBoss) moon.ufo(c, g, b, if (g.boss === e) g.fightTick else -1, reducedMotion, Flashes.bossAlpha(g.bossFlashing && fadeHitBoss))
                    if (g.boss === e) {
                        fill.color = Color.rgb(228, 59, 68)
                        val from = b.x + b.w / 2 - (g.bossHp - 1) * 3.2f / 2
                        for (i in 0 until g.bossHp) c.drawCircle(sx(from + i * 3.2f), sy(b.top + 8f), 1.5f * scale, fill)
                    }
                }
                // Ride markers are invisible too: the vehicle is drawn with the bird.
                EntityKind.RIDE_GLIDER, EntityKind.RIDE_CART, EntityKind.RIDE_BOARD, EntityKind.RIDE_BUBBLE, EntityKind.RIDE_END -> Unit
                // Feathers are no entities (a level keeps them apart): drawn by drawFeathers.
                EntityKind.FEATHER_1, EntityKind.FEATHER_2, EntityKind.FEATHER_3 -> Unit
                // The Clockwork Tower's (batch 39): gear teeth and pendulum bobs (their bodies and rods are behind), bells,
                // cuckoos (out of their clocks), beetles, pistons, drummers and the Mecha Crow King.
                EntityKind.GEAR -> clock.teeth(c, g, e)
                EntityKind.PENDULUM -> clock.bob(c, g, e)
                EntityKind.BELL -> clock.bell(c, g, e)
                EntityKind.CUCKOO -> if (drawCritters) clock.cuckoo(c, g, e)
                EntityKind.BEETLE -> if (!g.isDefeated(e) && drawCritters) clock.beetle(c, g, e, reducedMotion)
                EntityKind.PISTON -> clock.piston(c, g, e, reducedMotion)
                EntityKind.DRUMMER -> if (!g.isDefeated(e) && drawCritters) clock.drummer(c, g, e)
                EntityKind.CROW_KING -> if (!g.isDefeated(e)) {
                    val b = g.bossBox(e, bossScratch)
                    if (drawBoss) clock.king(c, g, e, b, Flashes.bossAlpha(g.bossFlashing && fadeHitBoss), reducedMotion)
                    if (g.boss === e) {
                        // Issue #198: a row of dots for each phase's hearts left, stacked (phases to come
                        // above, dimmed), so the display never refills between phases.
                        for (k in 0 until g.bossPhaseCount) {
                            val hp = g.bossPhaseHearts(k)
                            fill.color = if (k == g.bossPhase) Color.rgb(228, 59, 68) else Color.argb(120, 228, 59, 68)
                            val from = b.x + b.w / 2 - (hp - 1) * 3.2f / 2
                            for (i in 0 until hp) c.drawCircle(sx(from + i * 3.2f), sy(b.top + 8f + k * 3.4f), 1.5f * scale, fill)
                        }
                        fill.color = Color.WHITE
                    }
                }
                // The volcano's: the spout's vent, sputter and flame are drawn by [volcano].
                EntityKind.FIRE_SPOUT -> volcano.spout(c, g, e, reducedMotion)
                // The sky's lightning: its cloud, warning glow and bolt are drawn by [skyCastle].
                EntityKind.LIGHTNING -> skyCastle.lightning(c, g, e, reducedMotion)
                // The night city's: lamps, signs and smoke by [night]; pigeons and the bat here, rimmed.
                EntityKind.LAMP -> night.lamp(c, e)
                EntityKind.NEON -> night.neon(c, g, e, reducedMotion)
                EntityKind.SMOKE -> night.smoke(c, g, e, reducedMotion)
                EntityKind.PIGEON -> if (!g.isDefeated(e)) {
                    // On the roof it struts (wings up and flapping just before it takes off: the tell);
                    // in the air its wings beat. The art faces left; it faces the way it struts.
                    val x = Motion.pigeonX(e, g.hazardTick)
                    val lift = Motion.pigeonLift(e, g.hazardTick)
                    val facingRight = Motion.pigeonFacing(e, g.hazardTick) > 0
                    if (lift == 0f) {
                        val frame = when {
                            Motion.pigeonFlapping(e, g.hazardTick) -> if (reducedMotion || (g.hazardTick / 4) % 2 == 0) pigeonFlap else pigeon1
                            (g.tick / 8) % 2 == 0 -> pigeon1
                            else -> pigeon2
                        }
                        nightSprite(c, frame, x + Config.PIGEON_W / 2 - 7f, e.y, 14f, 12f, flipX = facingRight)
                    } else {
                        val frame = if ((g.tick / 5) % 2 == 0) pigeonFly1 else pigeonFly2
                        nightSprite(c, frame, x + Config.PIGEON_W / 2 - 8f, e.y + lift + Config.PIGEON_H / 2 - 5f, 16f, 10f, flipX = facingRight)
                    }
                }
                EntityKind.BAT -> if (!g.isDefeated(e)) {
                    // The giant bat: our own art at twice its pixels, wings beating. It is drawn
                    // faded while it flashes from a hit (never blinking: [Flashes]); its hearts float above it.
                    val b = g.bossBox(e, bossScratch)
                    pixel.alpha = Flashes.bossAlpha(g.bossFlashing && fadeHitBoss)
                    if (drawBoss) {
                        val frame = if ((g.tick / 8) % 2 == 0) bat1 else bat2
                        val look = BossLooks.of(EntityKind.BAT)
                        nightSprite(c, frame, look.left(b), look.bottom(b), look.width, look.height)
                    }
                    pixel.alpha = 255
                    if (g.boss === e) {
                        fill.color = Color.rgb(228, 59, 68)
                        val from = b.x + b.w / 2 - (g.bossHp - 1) * 3.4f / 2
                        for (i in 0 until g.bossHp) c.drawCircle(sx(from + i * 3.4f), sy(b.top + 10f), 1.6f * scale, fill)
                    }
                }
                EntityKind.FIRE_BAT -> if (!g.isDefeated(e)) {
                    // Our own art, centred on its box, wings beating; it faces the way it flies.
                    val frame = if ((g.tick / 6) % 2 == 0) fireBat1 else fireBat2
                    volcanoSprite(c, frame, g.enemyCenterX(e) - 8f, g.enemyCenterY(e) - 6f, 16f, 11f, flipX = Motion.fireBatFacing(e, g.hazardTick) > 0)
                }
                EntityKind.STORM_EAGLE -> if (!g.isDefeated(e)) {
                    // The storm eagle: our own art at twice its pixels, wings beating. It is drawn
                    // faded while it flashes from a hit (never blinking: [Flashes]); its hearts float above it.
                    val b = g.bossBox(e, bossScratch)
                    pixel.alpha = Flashes.bossAlpha(g.bossFlashing && fadeHitBoss)
                    if (drawBoss) {
                        val frame = if ((g.tick / 10) % 2 == 0) eagle1 else eagle2
                        val look = BossLooks.of(EntityKind.STORM_EAGLE)
                        skySprite(c, frame, look.left(b), look.bottom(b), look.width, look.height)
                    }
                    pixel.alpha = 255
                    if (g.boss === e) {
                        fill.color = Color.rgb(228, 59, 68)
                        for (i in 0 until g.bossHp) c.drawCircle(sx(b.x - 9f + i * 3.2f), sy(b.top + 14f), 1.5f * scale, fill)
                    }
                }
                EntityKind.PHOENIX -> if (!g.isDefeated(e)) {
                    // The phoenix: our own art at twice its pixels, wings beating. It is drawn faded
                    // while it flashes from a hit (never blinking: [Flashes]); its hearts float above it.
                    val b = g.bossBox(e, bossScratch)
                    pixel.alpha = Flashes.bossAlpha(g.bossFlashing && fadeHitBoss)
                    if (drawBoss) {
                        val frame = if ((g.tick / 10) % 2 == 0) phoenix1 else phoenix2
                        val look = BossLooks.of(EntityKind.PHOENIX)
                        volcanoSprite(c, frame, look.left(b), look.bottom(b), look.width, look.height)
                    }
                    pixel.alpha = 255
                    if (g.boss === e) {
                        fill.color = Color.rgb(228, 59, 68)
                        for (i in 0 until g.bossHp) c.drawCircle(sx(b.x - 6f + i * 3.4f), sy(b.top + 14f), 1.6f * scale, fill)
                    }
                }
                EntityKind.VULTURE -> if (!g.isDefeated(e)) {
                    // The vulture: our own art, drawn at twice its pixels, its wings beating slowly
                    // (it soars). Faded while it flashes from a hit (never blinking); hearts above it.
                    val b = g.bossBox(e, bossScratch)
                    pixel.alpha = Flashes.bossAlpha(g.bossFlashing && fadeHitBoss)
                    if (drawBoss) {
                        val frame = if ((g.tick / 12) % 2 == 0) "vulture1" else "vulture2"
                        val look = BossLooks.of(EntityKind.VULTURE)
                        desertSprite(c, frame, look.left(b), look.bottom(b), look.width, look.height, rim = true)
                    }
                    pixel.alpha = 255
                    if (g.boss === e) {
                        fill.color = Color.rgb(228, 59, 68)
                        for (i in 0 until g.bossHp) c.drawCircle(sx(b.x - 4f + i * 4f), sy(b.top + 14f), 1.8f * scale, fill)
                    }
                }
                EntityKind.CROW, EntityKind.OWL, EntityKind.HAWK -> if (!g.isDefeated(e)) {
                    // The Giant Crow, the Great Owl and the Snow Hawk: our own art (batch 15, #164) at
                    // twice its pixels, round its box ([BossLooks]), wings beating (the hawk fastest, the
                    // owl slowest). Drawn faded (never blinking) while it flashes from a hit. Hearts above it.
                    val b = g.bossBox(e, bossScratch)
                    val look = BossLooks.of(e.kind)
                    pixel.alpha = Flashes.bossAlpha(g.bossFlashing && fadeHitBoss)
                    if (drawBoss) {
                        val frames = when (e.kind) {
                            EntityKind.HAWK -> hawkFrames
                            EntityKind.OWL -> owlFrames
                            else -> crowFrames
                        }
                        val beat = when (e.kind) {
                            EntityKind.HAWK -> 8
                            EntityKind.OWL -> 12
                            else -> 10
                        }
                        bossSprite(c, frames[(g.tick / beat) % 2], look.left(b), look.bottom(b), look.width, look.height)
                        bossArtDrawn = e.kind
                    }
                    pixel.alpha = 255
                    if (g.boss === e) {
                        fill.color = Color.rgb(228, 59, 68)
                        for (i in 0 until g.bossHp) c.drawCircle(sx(b.x + 3f + i * 5f), sy(b.top + 8f), 2f * scale, fill)
                    }
                }
            }
        }
    }

    /**
     * A characters-sheet cell turned [degrees] about its centre (the saws). Issue #258 (a sibling of
     * #191): a turned box is never on whole pixels, so it is drawn from the cell's own bitmap: the
     * GPU has no neighbouring cell to sample at its edges, whatever the angle.
     */
    private fun rotated(c: Canvas, index: Int, cx: Float, cy: Float, size: Float, degrees: Float) {
        val cell = charCell(index)
        dst.set(sx(cx - size / 2), sy(cy + size / 2), sx(cx + size / 2), sy(cy - size / 2))
        c.save()
        c.rotate(degrees, dst.centerX(), dst.centerY())
        rim(c, cell, null, 255)
        ownCell(c, cell, pixel, strip = false)
        c.restore()
    }

    /**
     * Issue #258, for tests: the menu strip's cells and the turned saws drawn so far, each through
     * [ownCell]. A device test draws a frame and checks these went up and [sheetCellDraws] didn't.
     */
    @Volatile var stripCellDraws = 0
    @Volatile var sawCellDraws = 0

    /** Issue #258, for tests: [ownCell] draws that took a whole sheet or a box off whole pixels. Stays 0. */
    @Volatile var sheetCellDraws = 0

    /**
     * [bmp] whole (no source rect) into [dst]: the draw #258 needs, so the GPU has no neighbouring
     * cell to sample. The only place the menu strip ([strip]) and the saws draw their cells, and the
     * only place [stripCellDraws] and [sawCellDraws] count, so a draw that skips it counts nothing.
     * Counts a draw that isn't one cell's own bitmap, or a strip cell off whole pixels, in [sheetCellDraws].
     */
    private fun ownCell(c: Canvas, bmp: Bitmap, paint: Paint, strip: Boolean) {
        val cell = bmp.width == 24 && bmp.height == 24
        val whole = !strip || dst.left == round(dst.left) && dst.top == round(dst.top) && dst.right == round(dst.right) && dst.bottom == round(dst.bottom)
        if (!cell || !whole) sheetCellDraws++
        if (strip) stripCellDraws++ else sawCellDraws++
        c.drawBitmap(bmp, null, dst, paint)
    }

    /** A characters-sheet cell as its own bitmap, cut the first time it is drawn ([rotated], and the rims of [sprite], #272). */
    private fun charCell(index: Int): Bitmap = charCells[index]
        ?: Bitmap.createBitmap(chars, (index % TileArt.CHAR_COLUMNS) * 24, (index / TileArt.CHAR_COLUMNS) * 24, 24, 24).also { charCells[index] = it }
    private val charCells = arrayOfNulls<Bitmap>(TileArt.CHAR_COLUMNS * 3)

    /** A backgrounds-sheet cell as its own bitmap, cut the first time it is drawn (the menus' far strip). */
    private fun bgCell(index: Int): Bitmap = bgCells[index]
        ?: Bitmap.createBitmap(backgrounds, (index % TileArt.BG_COLUMNS) * 24, (index / TileArt.BG_COLUMNS) * 24, 24, 24).also { bgCells[index] = it }
    private val bgCells = arrayOfNulls<Bitmap>(TileArt.BG_COLUMNS * 3)

    private fun drawShots(c: Canvas, g: Game) {
        g.seedsInFlight.fastEach { s ->
            sprite(c, tiles, TileArt.item(EntityKind.SEEDS), 18, TileArt.TILE_COLUMNS, s.x - 2f, s.y - 2f, 10f, 10f)
        }
        g.enemyShots.fastEach { s ->
            if (s.strike) {
                // A storm eagle's strike: its mark, its bolt, then its crackle.
                skyCastle.strike(c, g, s, reducedMotion)
            } else if (s.kind == EntityKind.STORM_EAGLE) {
                // Its gust at head height.
                skyCastle.gust(c, s)
            } else if (s.kind == EntityKind.UFO) {
                // The UFO's tractor beam (its ring, then the beam), a probe, or its ray.
                moon.ufoShot(c, s)
            } else if (s.kind == EntityKind.CRAB) {
                // A claw snap, a bubble, or a coral chunk (tossed, or lying on the sand).
                reef.crabShot(c, s, reducedMotion, g.tick)
            } else if (s.kind == EntityKind.BAT) {
                // A sonic ring.
                night.ring(c, g, s, reducedMotion)
            } else if (s.kind == EntityKind.PHOENIX) {
                // A fireball, flying or burning where it landed.
                volcano.fireball(c, g, s, reducedMotion)
            } else if (s.kind == EntityKind.VULTURE && s.vx == 0f) {
                // A bone, falling or lying where it landed (wider than tall, centred on its box).
                desertSprite(c, "bone", s.x - 1f, s.y, s.size + 2f, (s.size + 2f) * 0.75f, rim = true)
            } else if (s.kind == EntityKind.DRUMMER) {
                // A toy-soldier drummer's cork (batch 39).
                clock.cork(c, s)
            } else if (clock.isKingGear(s)) {
                // The Mecha Crow King's own: a gear-saw rolling, or a gear spinning at head height.
                clock.kingShot(c, s, reducedMotion)
            } else if (s.kind == EntityKind.CANNON) {
                fill.color = Color.rgb(38, 43, 68)
                c.drawCircle(sx(s.x + s.size / 2), sy(s.y + s.size / 2), s.size / 2 * scale, fill)
                fill.color = Color.rgb(139, 155, 180)
                c.drawCircle(sx(s.x + s.size / 2 - 1.5f), sy(s.y + s.size / 2 + 1.5f), 1.5f * scale, fill)
            } else {
                sprite(c, tiles, 7, 18, TileArt.TILE_COLUMNS, s.x - 1f, s.y, s.size + 2f, s.size + 2f)
            }
        }
    }

    /**
     * The bird and what goes with him, drawn inside his between-ticks offset ([bdx], [bdy] screen
     * pixels, #170): anything here that belongs to the world, not to him, takes that offset off again.
     */
    private fun drawPlayer(c: Canvas, g: Game, bdx: Float, bdy: Float) {
        if (g.phase == Phase.RESPAWNING) return
        val p = g.player
        // Can't be hit: shown steadily faded, never blinking (issue #70, [Flashes]).
        pixel.alpha = Flashes.playerAlpha(g.invincibleTicks)
        if (g.ride != null) drawRiding(c, g) else if (drawPlayer) drawSprite(c, g)
        pixel.alpha = 255
        if (sunkIn(g)) {
            // Sinking: the sand he stands in is drawn again over his feet, so he is down in it. The
            // sand is the tiles, so it stays on them: the bird's offset is taken off it (#295).
            val moved = bdx != 0f || bdy != 0f
            if (moved) {
                c.save()
                c.translate(-bdx, -bdy)
            }
            val row = Level.row(p.y - 0.01f)
            for (col in Level.col(p.x) - 1..Level.col(p.x + Config.PLAYER_W) + 1) {
                if (g.tileAt(col, row) == Tile.QUICKSAND) desertSprite(c, "quicksand", col * Config.TILE, row * Config.TILE, Config.TILE, Config.TILE, terrainPaint)
            }
            if (moved) c.restore()
        }
        if (g.megaTicks > 0) {
            // Mega: a still golden glow around the big bird (nothing pulses).
            stroke.color = Color.argb(200, 255, 210, 70)
            stroke.strokeWidth = 1.5f * scale
            c.drawCircle(sx(p.centerX), sy(p.y + Config.PLAYER_H * Config.MEGA_SCALE / 2), Config.PLAYER_H * Config.MEGA_SCALE * 0.62f * scale, stroke)
        }
        if (g.shield) {
            fill.color = Color.argb(60, 120, 200, 255)
            c.drawCircle(sx(p.centerX), sy(p.y + p.height / 2), 15f * scale, fill)
            stroke.color = Color.argb(160, 160, 220, 255)
            stroke.strokeWidth = scale
            c.drawCircle(sx(p.centerX), sy(p.y + p.height / 2), 15f * scale, stroke)
        }
    }

    /**
     * The ghost's bird, behind the player and seen through: the classic look, all one pale colour
     * and see-through. Nothing else of the ghost's game is drawn. Returns true when it was drawn
     * (it hides while its own bird is respawning).
     */
    private fun drawGhost(c: Canvas, ghost: Game, fraction: Float): Boolean {
        if (ghost.phase == Phase.RESPAWNING) return false
        val p = ghost.player
        // Between ticks, like the bird and the camera (#170), when the ticks it blends end where the ghost is.
        val blended = fraction < 1f && ghostBlend.matches(p.x, p.y)
        val gx = if (blended) ghostBlend.x(fraction) else p.x
        val gy = if (blended) ghostBlend.y(fraction) else p.y
        drawnGhostX = gx
        val cx = gx + Config.PLAYER_W / 2f
        val bmp = byrdman(GHOST_LOOK).getValue(frameOf(ghost))
        val wpx = bmp.width.toFloat()
        val hpx = bmp.height.toFloat()
        dst.set(round(sx(cx - wpx / 2)), round(sy(gy + hpx)), round(sx(cx + wpx / 2)), round(sy(gy)))
        c.drawBitmap(bmp, null, dst, ghostPaint)
        return true
    }

    private fun frameOf(g: Game): String {
        val p = g.player
        g.ride?.let { return RidePose.frame(it) }
        return when {
            p.sliding -> "slide"
            !p.onGround && p.vy > 0f -> "jump"
            !p.onGround -> "fall"
            g.phase == Phase.RUNNING && (g.tick / 6) % 2 == 1 -> "run2"
            else -> "run1"
        }
    }

    private fun drawSprite(c: Canvas, g: Game) {
        val p = g.player
        val frame = frameOf(g)
        val worn = outfit
        // The bird playing (the standard one in ranked runs, whatever is chosen).
        val bmp = byrdman(worn, g.bird).getValue(frame)
        lastDrawnOutfit = worn
        lastDrawnBird = g.bird
        val wpx = bmp.width.toFloat()
        val hpx = bmp.height.toFloat()
        // Standing in quicksand he is drawn sunk in, deeper the longer he stays (looks only). In the
        // air, or on rock while the sink count runs down, he is drawn where he is.
        val y = if (sunkIn(g)) p.y - sunk(p.sink) else p.y
        // Mega: drawn MEGA_SCALE times as big, feet where they are (his body for walls stays the usual size).
        val k = if (g.megaTicks > 0) Config.MEGA_SCALE else 1f
        if (g.rocketTicks > 0) drawFlame(c, p.x, y + 4f)
        // A fuel can's jet burst (batch 38): a flame under his feet while it lasts.
        if (g.jetTicks > 0 && g.rocketTicks == 0) moon.jet(c, p.centerX, y)
        dst.set(round(sx(p.centerX - wpx * k / 2)), round(sy(y + hpx * k)), round(sx(p.centerX + wpx * k / 2)), round(sy(y)))
        rim(c, bmp, null, pixel.alpha)
        c.drawBitmap(bmp, null, dst, pixel)
        lastDrawnScale = k
    }

    /** How big the bird was last drawn (1, or [Config.MEGA_SCALE] in mega): tests read it. */
    @Volatile var lastDrawnScale = 1f
        private set

    /** A rocket's flame behind the bird at ([x], [y]) in the world: still, an orange cone with a yellow core. */
    private fun drawFlame(c: Canvas, x: Float, y: Float) {
        c.save()
        c.translate(sx(x), sy(y))
        c.scale(scale, scale)
        fill.color = Color.rgb(247, 118, 34)
        c.drawPath(flameOuter, fill)
        fill.color = Color.rgb(255, 220, 90)
        c.drawPath(flameInner, fill)
        c.restore()
    }

    // A flame cone pointing back (left) from the origin, and the icons for the rings, built once (unit sizes).
    private val flameOuter = com.jaypetez.byrdman.draw.Path().apply {
        moveTo(0f, -5f); lineTo(-11f, 0f); lineTo(0f, 5f); close()
    }
    private val flameInner = com.jaypetez.byrdman.draw.Path().apply {
        moveTo(0f, -2.5f); lineTo(-6f, 0f); lineTo(0f, 2.5f); close()
    }

    /** Icons in a box from -1 to 1 (y down): a horseshoe magnet, a star (mega), a rocket, and a seed burst (rapid fire). */
    private val ringIcons: Array<com.jaypetez.byrdman.draw.Path> = Array(PowerRings.RINGS.size) { i ->
        com.jaypetez.byrdman.draw.Path().apply {
            when (PowerRings.RINGS[i]) {
                PowerRings.Ring.MAGNET -> {
                    // A U: the outer arc less the inner one, with square tips.
                    addRect(-0.8f, -0.8f, -0.35f, 0.1f, com.jaypetez.byrdman.draw.Path.Direction.CW)
                    addRect(0.35f, -0.8f, 0.8f, 0.1f, com.jaypetez.byrdman.draw.Path.Direction.CW)
                    val outer = com.jaypetez.byrdman.draw.Path().apply { addArc(-0.8f, -0.7f, 0.8f, 0.9f, 0f, 180f); lineTo(-0.8f, 0.1f); lineTo(0.8f, 0.1f); close() }
                    val inner = com.jaypetez.byrdman.draw.Path().apply { addOval(-0.35f, -0.25f, 0.35f, 0.45f, com.jaypetez.byrdman.draw.Path.Direction.CW) }
                    outer.op(inner, com.jaypetez.byrdman.draw.Path.Op.DIFFERENCE)
                    op(outer, com.jaypetez.byrdman.draw.Path.Op.UNION)
                }
                PowerRings.Ring.MEGA -> {
                    for (k in 0 until 10) {
                        val r = if (k % 2 == 0) 0.9f else 0.4f
                        val a = toRadians(-90.0 + k * 36.0)
                        val px = (r * kotlin.math.cos(a)).toFloat()
                        val py = (r * kotlin.math.sin(a)).toFloat()
                        if (k == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                PowerRings.Ring.ROCKET -> {
                    // Pointing up and right: a nose, a body and two fins.
                    moveTo(0.85f, -0.85f); lineTo(0.55f, 0.15f); lineTo(-0.15f, 0.85f); lineTo(-0.85f, 0.15f); lineTo(-0.15f, -0.55f); close()
                    moveTo(-0.45f, 0.15f); lineTo(-0.95f, 0.05f); lineTo(-0.55f, -0.35f); close()
                    moveTo(-0.15f, 0.45f); lineTo(-0.05f, 0.95f); lineTo(0.35f, 0.55f); close()
                }
                PowerRings.Ring.RAPID -> {
                    addCircle(-0.45f, 0.35f, 0.3f, com.jaypetez.byrdman.draw.Path.Direction.CW)
                    addCircle(0.1f, -0.1f, 0.3f, com.jaypetez.byrdman.draw.Path.Direction.CW)
                    addCircle(0.6f, -0.55f, 0.3f, com.jaypetez.byrdman.draw.Path.Direction.CW)
                }
            }
        }
    }

    /**
     * One timer ring centred on ([cx], [cy]) in pixels, [r] across: the dark disc, the empty
     * track, the arc still left ([fraction] of a turn, from the top, clockwise) and the icon.
     */
    private fun drawRing(c: Canvas, ring: PowerRings.Ring, cx: Float, cy: Float, r: Float, fraction: Float) {
        fill.color = PowerRings.DISC
        c.drawCircle(cx, cy, r, fill)
        val inset = PowerRings.ARC / PowerRings.RADIUS * r
        ringBox.set(cx - r + inset, cy - r + inset, cx + r - inset, cy + r - inset)
        stroke.strokeWidth = inset * 0.9f
        stroke.color = PowerRings.TRACK
        c.drawOval(ringBox, stroke)
        stroke.color = ring.color
        stroke.strokeCap = Paint.Cap.ROUND
        if (fraction > 0f) c.drawArc(ringBox, -90f, 360f * fraction, false, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
        c.save()
        c.translate(cx, cy)
        val s = r * 0.5f
        c.scale(s, s)
        fill.color = PowerRings.ICON_COLOR
        c.drawPath(ringIcons[ring.ordinal], fill)
        c.restore()
    }

    private val ringBox = RectF()

    /** How many rings the HUD drew last frame (tests). */
    @Volatile var ringsDrawn = 0
        private set

    /** The last resume countdown number drawn (#165; tests). 0: none drawn yet. */
    @Volatile var resumeCountdownDrawn = 0
        private set

    /** The HUD's timer rings: one per power-up running, in a row under the coins (see [PowerRings]). */
    private fun drawRings(c: Canvas, g: Game, scale: Float) {
        var i = 0
        val cy = PowerRings.centerY(g.zen) * scale
        for (ring in PowerRings.RINGS) {
            val left = PowerRings.left(g, ring)
            if (left <= 0) continue
            drawRing(c, ring, PowerRings.centerX(i) * scale, cy, PowerRings.RADIUS * scale, PowerRings.fraction(left, PowerRings.total(g, ring)))
            i++
        }
        ringsDrawn = i
    }

    /**
     * The bird on his ride: the whole of it turned for a tilt or a flip (about his middle), the
     * glider's wing or the bubble behind him, the cart or the board in front. Reduced motion: a
     * flip is a still trick pose, and the bubble neither bobs nor streaks.
     */
    private fun drawRiding(c: Canvas, g: Game) {
        val kind = g.ride ?: return
        val p = g.player
        val bmp = byrdman(outfit, g.bird).getValue(RidePose.frame(kind))
        lastDrawnOutfit = outfit
        lastDrawnBird = g.bird
        val wpx = bmp.width.toFloat()
        val hpx = bmp.height.toFloat()
        val bob = if (kind == RideKind.BUBBLE) RidePose.bob(g.tick, reducedMotion) else 0f
        val y = p.y + RidePose.seat(kind) + bob
        val cx = p.centerX
        val cy = y + hpx / 2
        val degrees = RidePose.degrees(kind, p.vy, p.onGround, g.flipTicks, reducedMotion)
        c.save()
        if (degrees != 0f) c.rotate(degrees, sx(cx), sy(cy))
        rides.alpha = pixel.alpha // the ride fades with the bird (issue #70)
        if (drawRide) rides.behind(c, g, kind, cx, if (kind == RideKind.BUBBLE) cy else y + hpx * 0.55f, y + hpx, reducedMotion)
        if (drawPlayer) {
            dst.set(round(sx(cx - wpx / 2)), round(sy(y + hpx)), round(sx(cx + wpx / 2)), round(sy(y)))
            rim(c, bmp, null, pixel.alpha)
            c.drawBitmap(bmp, null, dst, pixel)
        }
        if (drawRide) rides.front(c, kind, cx, cy, p.y + bob)
        rides.alpha = 255
        c.restore()
    }

    /** Is he standing on quicksand (either foot), sunk some way in? Only then is he drawn sunk (never on a ride). */
    private fun sunkIn(g: Game): Boolean {
        val p = g.player
        if (p.sink <= 0 || !p.onGround || g.ride != null) return false
        val row = Level.row(p.y - 0.01f)
        return g.tileAt(Level.col(p.x + 0.01f), row) == Tile.QUICKSAND || g.tileAt(Level.col(p.x + Config.PLAYER_W - 0.01f), row) == Tile.QUICKSAND
    }

    /** How far down into quicksand the bird is drawn for a [sink] (world units): the whole depth when it swallows him. */
    private fun sunk(sink: Int) = Config.QUICKSAND_DEPTH * sink.coerceAtMost(Config.QUICKSAND_SINK_TICKS) / Config.QUICKSAND_SINK_TICKS

    private fun drawParticles(c: Canvas) {
        for (i in 0 until partCount) {
            val x = partX[i]
            val y = partY[i]
            val size = partSize[i]
            fill.color = partColor[i]
            fill.alpha = (255 * partLife[i] / 30).coerceIn(0, 255)
            c.drawRect(sx(x), sy(y + size), sx(x + size), sy(y), fill)
        }
        fill.alpha = 255
    }

    /**
     * A HUD or menu icon: sheet cell [index] in a [size] square at ([x], [y]). Issue #191: drawn from
     * its own bitmap (cut from the sheet once), into a box snapped to whole pixels, so at a scale that
     * isn't a whole number (a 1600 or 1440 high screen) no edge column samples the next cell's outline.
     */
    private fun hudIcon(c: Canvas, index: Int, x: Float, y: Float, size: Float) {
        val bmp = iconCells[index] ?: Bitmap.createBitmap(tiles, (index % TileArt.TILE_COLUMNS) * 18, (index / TileArt.TILE_COLUMNS) * 18, 18, 18)
            .also { iconCells[index] = it }
        HudLayout.iconBox(x, y, size, iconBox)
        dst.set(iconBox[0], iconBox[1], iconBox[2], iconBox[3])
        c.drawBitmap(bmp, null, dst, pixel)
    }

    /**
     * A star (issue #202) in a [size] square at ([x], [y]): gold with a dark outline when [lit], an
     * empty slot otherwise ([StarArt]). Never the big-coin gem.
     */
    private fun starIcon(c: Canvas, x: Float, y: Float, size: Float, lit: Boolean) {
        StarArt.corners(x, y, size, starCorners)
        starPath.reset()
        starPath.moveTo(starCorners[0], starCorners[1])
        for (k in 1 until 10) starPath.lineTo(starCorners[2 * k], starCorners[2 * k + 1])
        starPath.close()
        if (lit) {
            fill.color = StarArt.FILL
            c.drawPath(starPath, fill)
            // The lower half a shade warmer, so the star has some depth.
            c.save()
            c.clipRect(x, y + size * 0.58f, x + size, y + size)
            fill.color = StarArt.SHADE
            c.drawPath(starPath, fill)
            c.restore()
        } else {
            fill.color = StarArt.EMPTY_FILL
            c.drawPath(starPath, fill)
        }
        stroke.color = if (lit) StarArt.OUTLINE else StarArt.EMPTY_EDGE
        stroke.strokeWidth = size * StarArt.OUTLINE_W
        stroke.strokeJoin = Paint.Join.ROUND
        c.drawPath(starPath, stroke)
        stroke.strokeJoin = Paint.Join.MITER
        if (starsCounted < starBoxes.size / 3) {
            starBoxes[starsCounted * 3] = x + size / 2
            starBoxes[starsCounted * 3 + 1] = y + size / 2
            starBoxes[starsCounted * 3 + 2] = size
            starsCounted++
        }
    }

    private val starCorners = FloatArray(20)
    private val starPath = com.jaypetez.byrdman.draw.Path()

    /** Tests (#202): the stars the last frame drew, as centre x, centre y and size, three floats each. */
    val starBoxes = FloatArray(3 * 12)
    @Volatile var starsCounted = 0

    /** [hudIcon]'s cells, cut from the sheet the first time each is drawn (then nothing new per frame). */
    private val iconCells = arrayOfNulls<Bitmap>(TileArt.TILE_COLUMNS * 9)
    private val iconBox = FloatArray(4)

    /**
     * Issue #96: a big coin not found yet, as an empty slot: a near-black disc with a pale gold ring
     * inside it. The ring reads on a night sky, the disc on bright clouds (3:1 or more either way).
     */
    private fun bigCoinSlot(c: Canvas, x: Float, y: Float, size: Float) {
        val r = size / 2
        fill.color = HudLayout.SLOT_FILL
        c.drawCircle(x + r, y + r, r * 0.92f, fill)
        stroke.color = HudLayout.SLOT_RING
        stroke.strokeWidth = r * 0.3f
        c.drawCircle(x + r, y + r, r * 0.58f, stroke)
    }

    /**
     * The HUD on a [w] wide safe rectangle (the canvas moved to its corner; [height] is its height),
     * its corners at [hud] pixels a HUD unit. The messages in the middle keep the world's scale.
     */
    private fun drawHud(c: Canvas, g: Game, w: Float, demo: Boolean, hud: Float) {
        val pad = HudLayout.PAD * hud
        val icon = HudLayout.ICON * hud
        // Zen has no hearts to lose and no score: only the seeds show (walls still need them).
        // The credits flight (#222) has nothing to hurt and nothing to throw at: only its coins show.
        if (g.credits) {
            text.textSize = HudLayout.LABEL_SIZE * hud
            text.textAlign = Paint.Align.LEFT
            hudIcon(c, TileArt.item(EntityKind.COIN), pad, pad, icon)
            outlined(c, NumberText.of(g.coinsCollected), pad + icon + 3 * hud, pad + icon - 2 * hud)
        } else if (!g.zen) {
            for (i in 0 until g.maxHearts) {
                hudIcon(c, if (i < g.hearts) TileArt.HEART_FULL else TileArt.HEART_EMPTY, pad + i * (icon + 2 * hud), pad, icon)
            }
        }
        text.textSize = HudLayout.LABEL_SIZE * hud
        text.textAlign = Paint.Align.LEFT
        val seedsY = if (g.zen) pad else pad + icon + 3 * hud
        if (!g.credits) {
            hudIcon(c, TileArt.item(EntityKind.SEEDS), pad, seedsY, icon)
            outlined(c, NumberText.of(g.seeds), pad + icon + 3 * hud, seedsY + icon - 2 * hud)
        }
        if (!g.zen && !g.credits) {
            hudIcon(c, TileArt.item(EntityKind.COIN), pad, pad + 2 * (icon + 3 * hud), icon)
            outlined(c, NumberText.of(g.coinsCollected), pad + icon + 3 * hud, pad + 3 * icon + 4 * hud)
        }
        // Magnet, mega, rocket and rapid fire: a timer ring each, under the coins.
        drawRings(c, g, hud)

        text.textAlign = Paint.Align.RIGHT
        if (g.zen) {
            outlined(c, Text["hud_zen"], w - pad, pad + 9f * hud)
        } else if (g.mode == Mode.STAGE) {
            outlined(c, stageLabel(g), w - pad, pad + HudLayout.LABEL_BASELINE * hud)
            for (i in 0 until g.totalBigCoins) {
                val x = w - pad - (g.totalBigCoins - i) * (icon + 2 * hud)
                val y = pad + HudLayout.SLOTS_TOP * hud
                if (i < g.bigCoinsCollected) hudIcon(c, TileArt.item(EntityKind.BIG_COIN), x, y, icon) else bigCoinSlot(c, x, y, icon)
            }
            // The feathers of the tier this run looks for (batch 27): found so far, and how many.
            if (g.featherTier > 0) {
                var n = 0
                for (i in g.feathers.indices) if (g.featherFound(i)) n++
                val label = featherLabel(n, g.feathers.size)
                text.color = FeatherArt.colors(g.featherTier).fill
                outlined(c, label, w - pad, pad + HudLayout.FEATHERS_BASELINE * hud)
                text.color = Color.WHITE
                featherIcon(c, g.featherTier, w - pad - text.measureText(label) - 11f * hud, pad + 26f * hud, 13f * hud)
            }
        } else if (g.mode == Mode.REMIX) {
            val course = g.course!!
            val top = remixHud(course.pieces)
            outlined(c, top, w - pad, pad + 9f * hud)
            // "TIME 0:23.4" (RemixRecord.format), written into a reused buffer: it changes every tick (#30).
            val time = Text["hud_time"]
            var k = NumberText.write(time, hudChars, 0)
            k = writeRemixTime(g.tick, hudChars, k)
            val tag = if (g.assist.any) Text["hud_assisted_time"] else ""
            k = NumberText.write(tag, hudChars, k)
            outlined(c, hudChars, k, w - pad, hudSecondLine(top, pad + 9f * hud, time, tag, pad + 20f * hud))
        } else {
            val best = Text[if (g.mode == Mode.DAILY) "hud_daily_best" else "hud_best"]
            // Written into a reused buffer: the score changes all the time (#30).
            val score = Text["hud_score"]
            var k = NumberText.write(score, hudChars, 0)
            k = NumberText.write(g.score.toLong(), hudChars, k)
            outlined(c, hudChars, k, w - pad, pad + 9f * hud)
            k = NumberText.write(best, hudChars, 0)
            k = NumberText.write(" ", hudChars, k)
            k = NumberText.write(g.best.toLong(), hudChars, k)
            val tag = if (g.assist.any) Text["hud_assisted_score"] else ""
            k = NumberText.write(tag, hudChars, k)
            outlined(c, hudChars, k, w - pad, hudSecondLine(score, pad + 9f * hud, best, tag, pad + 20f * hud))
        }
        if (demo) outlined(c, Text["hud_demo"], w - pad, pad + if (g.featherTier > 0) 50f * hud else 32f * hud)

        text.textAlign = Paint.Align.CENTER
        val mid = height * 0.36f
        // Paused (#183): the pause menu owns the middle of the screen; no start card or banner under it.
        bannerDrawn = false
        gameOverLinesDrawn = emptyList()
        if (paused) return
        when (g.phase) {
            Phase.READY -> {
                drawReady(c, w, g.credits, readyNote(g))
                bannerDrawn = true
            }
            Phase.RESPAWNING -> {
                bannerDrawn = true
                text.textSize = 14f * scale
                outlined(c, Text[if (g.zen) "banner_zen_fall" else "banner_checkpoint"], w / 2, mid)
            }
            Phase.FINISHED -> if (g.mode == Mode.DAILY) {
                bannerDrawn = true
                overlay(c, w)
                text.textSize = 22f * scale
                outlined(c, Text["banner_daily_done"], w / 2, mid)
                text.textSize = 10f * scale
                outlined(c, Text.format("banner_daily_score", g.score, g.best), w / 2, mid + 16f * scale)
            } else if (g.bonus) {
                // A bonus stage (batch 28): no stars, just its coins.
                bannerDrawn = true
                overlay(c, w)
                text.textSize = 22f * scale
                outlined(c, Text["bonus_clear"], w / 2, mid)
                text.textSize = 10f * scale
                outlined(c, Text.format("banner_bonus_coins", g.result!!.coins), w / 2, mid + 16f * scale)
            } else if (g.mode == Mode.REMIX) {
                bannerDrawn = true
                overlay(c, w)
                text.textSize = 22f * scale
                outlined(c, Text["banner_remix_clear"], w / 2, mid)
                text.textSize = 10f * scale
                outlined(c, Text.format("banner_remix_time", RemixRecord.format(g.result!!.ticks), g.score), w / 2, mid + 16f * scale)
            } else {
                bannerDrawn = true
                overlay(c, w)
                val r = g.result!!
                text.textSize = 22f * scale
                outlined(c, Text["banner_stage_clear"], w / 2, mid - 12f * scale)
                val star = 22f * scale
                for (i in 0 until 3) {
                    // Each star lit for what earns it (#202), as the results' captions say.
                    starIcon(c, w / 2 + (i - 1.5f) * (star + 6 * scale) + 3 * scale, mid - 4f * scale, star, StarArt.earned(i, r))
                }
                text.textSize = 8f * scale
                outlined(c, Words.clearStats(r.coins, r.bigCoins, r.totalBigCoins, r.heartsLost), w / 2, mid + 32f * scale)
            }
            Phase.GAME_OVER -> {
                bannerDrawn = true
                overlay(c, w)
                text.textSize = 22f * scale
                outlined(c, Text[if (g.iron) "banner_iron_over" else "banner_game_over"], w / 2, mid)
                text.textSize = 10f * scale
                // An assisted run says why it set no best (#185), as the daily's and the remix's results do.
                val lines = if (g.iron) listOf(Text["banner_iron_line"]) else Words.endlessOver(g.score, g.best, g.assist.any)
                for ((i, line) in lines.withIndex()) outlined(c, line, w / 2, mid + (16f + 12f * i) * scale)
                gameOverLinesDrawn = lines
                if (g.phaseTicks >= Config.RESTART_DELAY_TICKS) outlined(c, Text[if (g.iron) "banner_tap_iron" else "banner_tap_endless"], w / 2, mid + (30f + 12f * (lines.size - 1)) * scale)
            }
            Phase.RUNNING -> Unit
        }
    }

    /**
     * One Path for the small shapes built afresh each frame (the practice flag's pennant, the Iron
     * badge, the tutorial arrow's head), rewound before each: drawing allocates nothing (#293).
     */
    private val shapePath = com.jaypetez.byrdman.draw.Path()

    /** The Iron badge: a small steel shield, bright when earned. */
    private fun ironBadge(c: Canvas, cx: Float, cy: Float, r: Float, earned: Boolean) {
        val path = shapePath
        path.rewind()
        path.moveTo(cx - r, cy - r)
        path.lineTo(cx + r, cy - r)
        path.lineTo(cx + r, cy + 0.1f * r)
        path.lineTo(cx, cy + r * 1.2f)
        path.lineTo(cx - r, cy + 0.1f * r)
        path.close()
        fill.color = if (earned) Color.rgb(139, 155, 180) else Color.argb(70, 139, 155, 180)
        c.drawPath(path, fill)
        stroke.color = if (earned) Color.rgb(38, 43, 68) else Color.argb(90, 38, 43, 68)
        stroke.strokeWidth = 0.22f * r
        c.drawPath(path, stroke)
    }

    /** The time star: a small clock face, bright when earned. */
    private fun clockBadge(c: Canvas, cx: Float, cy: Float, r: Float, earned: Boolean) {
        fill.color = if (earned) Color.rgb(254, 231, 97) else Color.argb(70, 254, 231, 97)
        c.drawCircle(cx, cy, r, fill)
        stroke.color = if (earned) Color.rgb(38, 43, 68) else Color.argb(90, 38, 43, 68)
        stroke.strokeWidth = 0.22f * r
        c.drawCircle(cx, cy, r, stroke)
        c.drawLine(cx, cy, cx, cy - 0.7f * r, stroke)
        c.drawLine(cx, cy, cx + 0.55f * r, cy, stroke)
    }

    /**
     * The baseline of the HUD's second line on the right (BEST, a remix's TIME): [want], or lower when the letters
     * need it (#169: a cedilla in [upper], on baseline [upperY], over an accented capital in [lower] or the ASSISTED [tag] after it). English
     * letters never do, so it is as it was. Measured in place: the frame allocates nothing (#30).
     */
    private fun hudSecondLine(upper: String, upperY: Float, lower: String, tag: String, want: Float): Float {
        val face = PixelFont.faceOf(text)
        val room = PixelFont.below(face, upper) + 1 + maxOf(PixelFont.above(face, lower), PixelFont.above(face, tag)) + 1
        return maxOf(want, floor(upperY + 0.5f) + room * PixelFont.scaleOf(text.textSize))
    }

    /** The HUD's text written in place (a score, a remix time): reused every frame (#30). */
    private val hudChars = CharArray(96)

    /** "n/total" for the feathers found, made once for every pair the HUD can show. */
    private val featherLabels = Array(16) { n -> Array(16) { t -> "$n/$t" } }

    private fun featherLabel(n: Int, total: Int): String = if (n in 0..15 && total in 0..15) featherLabels[n][total] else "$n/$total"

    /** The remix HUD's heading, made again only when a run of another length starts. */
    private var remixHudFor = -1
    private var remixHudText = ""

    private fun remixHud(pieces: Int): String {
        if (pieces != remixHudFor) {
            remixHudFor = pieces
            remixHudText = Words.remixHud(pieces)
        }
        return remixHudText
    }

    /** [RemixRecord.format]'s "0:23.4" for [ticks], written into [out] from [at]; returns where it ends. */
    private fun writeRemixTime(ticks: Int, out: CharArray, at: Int): Int {
        val tenths = (ticks.toLong() * 10 + Config.TICKS_PER_SECOND - 1) / Config.TICKS_PER_SECOND
        var k = NumberText.write(tenths / 600, out, at)
        out[k++] = ':'
        val secs = tenths / 10 % 60
        if (secs < 10) out[k++] = '0'
        k = NumberText.write(secs, out, k)
        out[k++] = '.'
        return NumberText.write(tenths % 10, out, k)
    }

    /** [outlined] for the first [count] characters of [chars]. */
    private fun outlined(c: Canvas, chars: CharArray, count: Int, x: Float, y: Float) {
        rim.textSize = text.textSize
        rim.textAlign = text.textAlign
        // The same face (#31: a few lines fall back to the narrower Regular).
        rim.isFakeBoldText = text.isFakeBoldText
        rim.strokeWidth = com.jaypetez.byrdman.ui.TextRim.width(text.textSize, height)
        c.drawText(chars, 0, count, x, y, rim)
        c.drawText(chars, 0, count, x, y, text)
    }

    /** Draws [s] with [text]'s size, colour and alignment, over a dark rim. */
    private fun outlined(c: Canvas, s: String, x: Float, y: Float) {
        rim.textSize = text.textSize
        rim.textAlign = text.textAlign
        // The same face (#31: a few lines fall back to the narrower Regular).
        rim.isFakeBoldText = text.isFakeBoldText
        // Thinner under small text, so letters and words keep their gaps (#160).
        rim.strokeWidth = com.jaypetez.byrdman.ui.TextRim.width(text.textSize, height)
        c.drawText(s, x, y, rim)
        c.drawText(s, x, y, text)
    }

    /** Where the start screen's title and controls panel go on a [w]×[h] screen (tests read it too). */
    fun readyLayout(w: Float, h: Float, leftHanded: Boolean = this.leftHanded, credits: Boolean = false, note: String? = null): ReadyLayout.Ready =
        readyCache.get(w, h, leftHanded, credits, note)

    /** The start card's line about this run (#153, #246): Iron's rules, or that it plays on from its checkpoint; null for none. */
    fun readyNote(g: Game): String? = when {
        g.iron && !g.practice -> Words.IRON_START
        g.resumed -> Words.RESUMED_START
        else -> null
    }

    /** Tests: the start card's note drawn in the last game frame (null: none, or no start card). */
    @Volatile var readyNoteDrawn: String? = null
        private set

    private val readyCache = ReadyLayout.Cache { ruler.measureText(it) / 100f }

    /** The start screen drawn in the last game frame (null when the stage isn't waiting): toasts keep clear of it. */
    private var readyOnScreen: ReadyLayout.Ready? = null

    /** Each control icon as a small bitmap, made the first time it is drawn. */
    private val iconBitmaps = HashMap<List<String>, Bitmap>()

    /** The panel's fill and the rows' text colours (tests check their contrast). */
    val readyPanelFill = Color.argb(215, 40, 28, 44)
    val readyFooterColor = Color.rgb(255, 230, 190)

    /**
     * The start screen over the waiting stage: the title, and a dark panel (the tutorial's look)
     * with an icon and a line for each gesture, and "tap anywhere to start". Nothing moves.
     */
    private fun drawReady(c: Canvas, w: Float, credits: Boolean, note: String?) {
        val r = readyLayout(w, height, credits = credits, note = note)
        readyOnScreen = r
        readyNoteDrawn = r.note
        text.textAlign = Paint.Align.CENTER
        text.textSize = PixelFont.atMost(r.titleSize)
        outlined(c, ReadyLayout.TITLE, (r.title.left + r.title.right) / 2, r.titleBaseline)

        dst.set(r.panel.left, r.panel.top, r.panel.right, r.panel.bottom)
        fill.color = readyPanelFill
        c.drawRoundRect(dst, r.corner, r.corner, fill)
        stroke.color = orange
        stroke.strokeWidth = r.outline
        c.drawRoundRect(dst, r.corner, r.corner, stroke)

        text.textAlign = Paint.Align.LEFT
        text.textSize = PixelFont.atMost(r.textSize)
        for (i in r.rows.indices) {
            val row = r.rows[i]
            controlIcon(c, ControlIcons.of(row.gesture, leftHanded), row.icon)
            c.drawText(row.label, row.textX, row.baseline, text)
        }
        text.textAlign = Paint.Align.CENTER
        text.textSize = PixelFont.atMost(r.footerSize)
        text.color = readyFooterColor
        c.drawText(ReadyLayout.FOOTER, (r.panel.left + r.panel.right) / 2, r.footerBaseline, text)
        r.note?.let { c.drawText(it, (r.panel.left + r.panel.right) / 2, r.noteBaseline, text) }
        text.color = Color.WHITE
    }

    /** Draws a [ControlIcons] grid scaled up to fill [box], crisp (one bitmap per icon, made once). */
    private fun controlIcon(c: Canvas, rows: List<String>, box: Button) = controlIcon(c, rows, box.left, box.top, box.right, box.bottom)

    private fun controlIcon(c: Canvas, rows: List<String>, left: Float, top: Float, right: Float, bottom: Float) {
        val bmp = iconBitmaps.getOrPut(rows) {
            val n = ControlIcons.SIZE
            val colours = IntArray(n * n)
            for (y in 0 until n) {
                val row = rows[y]
                for (x in 0 until n) {
                    colours[y * n + x] = when (row[x]) {
                        'k' -> ink
                        's' -> skin
                        'n' -> Color.rgb(255, 236, 214)
                        'w' -> Color.WHITE
                        'o' -> orange
                        else -> Color.TRANSPARENT
                    }
                }
            }
            Bitmap.createBitmap(colours, n, n, Bitmap.Config.ARGB_8888)
        }
        dst.set(left, top, right, bottom)
        c.drawBitmap(bmp, null, dst, pixel)
    }

    private fun overlay(c: Canvas, w: Float) {
        fill.color = Color.argb(120, 24, 20, 37)
        // The whole screen, also when drawn in the safe rectangle (#135).
        c.drawPaint(fill)
    }

    // ------------------------------------------------------------------ menus

    private var menuScroll = 0f

    /** Called every tick, playing or not: the menu background drifts by. */
    fun onMenuTick() {
        if (!reducedMotion) menuScroll += 1.2f
        // The ending's panels (batch 40) count their ticks for their slow pans and cross-fades.
        if (endingTicks < 1_000_000) endingTicks++
        promptTicks++
    }

    /** Draws the current menu screen (or, while playing, the pause button and pause menu) over everything. */
    fun drawMenu(c: Canvas, menu: Menu) {
        val fullW = c.width.toFloat()
        val fullH = c.height.toFloat()
        height = fullH
        scale = height / (Config.VIEW_ROWS * Config.TILE)
        starsCounted = 0
        val s = menu.screen
        // The backdrop and the ending's panels fill the whole screen; everything else is drawn in the
        // safe rectangle (#135), where [Menu.layout] puts the buttons.
        if (s is Screen.Ending) drawEnding(c, s, menu)
        if (s !is Screen.Playing && s !is Screen.Ending) drawMenuBackdrop(c, menu, s, fullW)
        val area = safe
        c.save()
        c.translate(area.left, area.top)
        infoRowsThisFrame = 0
        menuScale = TextFit.menuScale(s, textScale)
        selectedThisFrame = 0
        try {
            drawMenuIn(c, menu, s, area.width(fullW), area.height(fullH))
        } finally {
            menuScale = 1f
            selectedCardsDrawn = selectedThisFrame
            infoRowsDrawn = infoRowsThisFrame
            height = fullH
            scale = height / (Config.VIEW_ROWS * Config.TILE)
            c.restore()
        }
    }

    /** The menus' sky and scenery, full-bleed, drifting by. */
    private fun drawMenuBackdrop(c: Canvas, menu: Menu, s: Screen, w: Float) {
        val u = height / 100f
        run {
            camX = menuScroll
            shakeX = 0f
            shakeY = 0f
            // The menus are a clear noon, whatever was played last; a world's map is drawn in that
            // world's own scenery and time of day (Night City at night).
            // Only a change sets the theme: its setter rebuilds the ground paint (issue #103 review).
            // Every other menu goes back to the meadow, so no map's scenery stays behind it.
            // The glimpse (#277) is World 3's: its own parallax scenery, drifting unless motion is reduced.
            val mapWorld = when (s) {
                is Screen.WorldMap -> s.world
                is Screen.Glimpse -> Upsell.GLIMPSE_WORLD
                else -> -1
            }
            val menuTheme = if (mapWorld >= 0) TileArt.forWorld(mapWorld) else TileArt.MEADOW
            if (theme !== menuTheme) theme = menuTheme
            look = if (mapWorld >= 0) MAP_LOOKS[WorldMapLook.time(mapWorld).ordinal] else StageLook.DEFAULT
            menuSky = true
            try {
                drawBackground(c, w, if (s is Screen.Glimpse) worldBackdrop(Upsell.GLIMPSE_WORLD) else null)
            } finally {
                menuSky = false
            }
            decorDrawn = 0
            val ev = menu.eventNow()?.event?.takeIf { menu.settings.eventDecor }
            if (ev != null) {
                drawEventSky(c, w, ev, menuScroll.toInt())
                if (s == Screen.Title) drawEventGarland(c, w, u, ev)
            }
        }
    }

    /** The menu screen [s] on a [w] x [h] safe rectangle, the canvas moved to its top left corner. */
    private fun drawMenuIn(c: Canvas, menu: Menu, s: Screen, w: Float, h: Float) {
        height = h
        scale = height / (Config.VIEW_ROWS * Config.TILE)
        val u = height / 100f
        text.textAlign = Paint.Align.CENTER
        when (s) {
            Screen.Title -> {
                // Fitted between GOALS and SETTINGS on near-square screens (#136).
                text.textSize = TitleLayout.titleSize(w / u) * u
                outlined(c, "BYRDMAN", w / 2, TitleLayout.TITLE_BASELINE * u)
                // In what he wears, standing at the same place with or without a hat.
                drawBird(c, menu.progress.wardrobe.outfit, runFrame(), w / 2, 47 * u, 12 * u, menu.chosenBird)
                text.textSize = 3.5f * u
                val (bestLine, classicLine) = com.jaypetez.byrdman.ui.EndlessBests.titleLines(menu.progress)
                outlined(c, bestLine, w / 2, 95 * u)
                // The classic best (before power-ups), small, under it: kept, never beaten by a power-up run.
                if (classicLine != null) {
                    val size = text.textSize
                    text.textSize = size * 0.6f
                    outlined(c, classicLine, w / 2, 99 * u)
                    text.textSize = size
                }
                drawWallet(c, menu.progress.goals.wallet, w - 4 * u, 96 * u, u, Paint.Align.RIGHT)
                drawDailyCard(c, menu, w, u)
                // The event banner shows whether or not decorations are on: it is the way to its missions.
                menu.eventNow()?.let { drawEventCard(c, menu, it, w, u) }
            }
            is Screen.Goals -> drawGoals(c, menu, s, w, u)
            is Screen.Shop -> drawShop(c, menu, s, w, u)
            is Screen.Birds -> drawBirds(c, menu, s, w, u)
            is Screen.RemixMenu -> drawRemixMenu(c, menu, s, w, u)
            is Screen.WorldMap -> {
                // Clear of BACK (top left, 22 units wide) on both sides (#152): the longest names
                // ("BUTTERCUP MEADOWS") ran into it on a 4:3 tablet. They shrink a little there.
                val title = menu.worldName(s.world).uppercase()
                fitText(c, title, w / 2, 22 * u, w - 2 * WORLD_TITLE_CLEAR * u, 9 * u, rimmed = true)
                worldTitleWidth = text.measureText(title)
                worldTitleSize = text.textSize / u
                text.textSize = 3.5f * u
                Words.worldLine(s.world)?.let { outlined(c, it, w / 2, 29 * u) }
                // A new player: point at the guided first stage.
                // (Not when 0-1 is cleared and its PRACTICE button sits there: the tutorial was replayed.)
                if (!menu.settings.tutorialDone && menu.layout(w, height).none { it.id == "practice:${Tutorial.STAGE}" }) {
                    menu.layout(w, height).firstOrNull { it.id == "stage:${Tutorial.STAGE}" }?.let { b ->
                        text.textSize = 4 * u
                        text.color = orange
                        outlined(c, Text["map_start_here"], (b.left + b.right) / 2, b.bottom + 6 * u)
                        text.textSize = 3.2f * u
                        text.color = Color.WHITE
                        outlined(c, Words.TUTORIAL_HINT, (b.left + b.right) / 2, b.bottom + 10.5f * u)
                    }
                }
            }
            is Screen.Playing -> if (s.paused) {
                overlay(c, w)
                text.textSize = if (s.practice) 8 * u else 10 * u
                menuLine(c, Text[if (s.practice) "pause_title_practice" else "pause_title"], w / 2, if (s.practice) 26 * u else 28 * u, w)
            } else if (menu.resumeCountdown > 0) {
                // Resumed (#165): 3, 2, 1 in the middle while the run holds still.
                resumeCountdownDrawn = menu.resumeCountdown
                text.textSize = 24 * u
                outlined(c, menu.resumeCountdown.toString(), w / 2, 58 * u)
            }
            is Screen.PracticeStart -> {
                titleOver(
                    c, Text.format(if (s.iron) "practice_title_iron" else "practice_title", s.stageId), 22f, 9f,
                    Text["practice_blurb"], 30f, 3.6f, 38 * u, w, u,
                    titleRoom = w - 2 * WORLD_TITLE_CLEAR * u, // clear of BACK, as the world map's
                )
                fitText(c, Text["practice_flag_hint"], w / 2, 86 * u, w - 8 * u, 3.6f * u, rimmed = true)
            }
            is Screen.Settings -> {
                overlay(c, w)
                text.textSize = 9 * u
                menuLine(c, Text["settings_title"], w / 2, 14 * u, w)
                // The store's last words under the rows (e.g. after RESTORE PURCHASE), one line per product.
                if (s.tab == "data") {
                    columnText.clear()
                    for ((i, note) in menu.settingsNotes.withIndex()) columnLine(note, (Menu.NOTES_TOP + i * Menu.NOTE_PITCH) * u, 3.2f * u)
                    // Between the last row's foot (the fifth's, at most) and the screen's.
                    drawColumn(c, w / 2, (Menu.ROWS_TOP + 4 * Menu.ROW_PITCH + 10f) * u, 99.8f * u, w - 8 * u)
                }
            }
            is Screen.Licences -> drawLicences(c, menu, s, w, u)
            is Screen.Paywall -> drawPaywall(c, menu, w, u)
            is Screen.Glimpse -> drawGlimpse(c, w, u)
            // The ending's wordless panels (batch 40): the whole screen, SKIP over them.
            is Screen.Ending -> Unit // drawn full-screen by drawMenu, before the safe rectangle
            is Screen.Support -> drawSupport(c, menu, w, u)
            is Screen.ParentGate -> {
                overlay(c, w)
                overlay(c, w)
                // Clear of BACK's label (#169: a longer language's title ran into it); English fits as it was.
                fitText(c, Text["gate_title"], w / 2, 14 * u, titleRoomClearOfBack(menu, w, u), 9 * u, rimmed = true)
                // Its words come from the engine (#32: no price or product name before the check).
                drawGateWhy(c, com.jaypetez.byrdman.ui.ParentGate.why(s.gateFor), s.question.text, w, u)
                text.color = Color.rgb(255, 214, 92)
                fitText(c, s.question.text, w / 2, 36 * u, w - 8 * u, 7 * u, rimmed = true)
                // What has been typed, in a box above the keypad.
                val boxL = w / 2 - 16 * u
                val boxR = w / 2 + 16 * u
                fill.color = Color.argb(215, 62, 39, 49)
                c.drawRoundRect(boxL, 40 * u, boxR, 50 * u, 2 * u, 2 * u, fill)
                text.color = Color.WHITE
                fitText(c, s.entry.ifEmpty { "_" }, w / 2, 48 * u, boxR - boxL - 2 * u, 7 * u)
                val foot = Text[if (menu.gateWaiting) "gate_resting" else "gate_no_rush"]
                fitText(c, foot, w / 2, 88 * u, w - 8 * u, 3.4f * u, rimmed = true)
            }
            is Screen.Results -> if (s.daily != null) {
                drawDailyResults(c, menu, s, w, u)
            } else if (s.bonus != null) {
                drawBonusResults(c, menu, s, s.bonus!!, w, u)
            } else if (s.remix != null) {
                drawRemixResults(c, menu, s, w, u)
            } else if (s.credits != null) {
                // The credits flight's results (batch 40): THE END, the gold Byrdman jumping for joy, and the credits.
                overlay(c, w)
                finaleDrawn = true
                text.textSize = 12 * u
                outlined(c, Text["ending_title"], w / 2, 26 * u)
                // His outfit, the coin line and the credits line, made once per results screen (as drawEnding
                // does), not every frame. The credits line is made again only if the Supporter Pack arrives
                // (or goes) while the screen is on: a Supporter Pack owner gets a thank-you of their own in it.
                val owner = menu.supporter
                if (s !== creditsShown || owner != creditsThanksOwner) {
                    if (s !== creditsShown) {
                        creditsOutfit = if (menu.progress.goldEarned()) goldOutfit else menu.progress.wardrobe.outfit
                        creditsLine = s.credits!!.coinsLine(s.result.coins)
                    }
                    creditsShown = s
                    creditsThanksOwner = owner
                    creditsThanks = SupporterRules.credits(com.jaypetez.byrdman.ui.CreditsRoll.FINALE_LINE, owner)
                    creditsThanksBuilt++
                }
                drawBird(c, creditsOutfit, "jump", w / 2, 50 * u, 12 * u)
                columnText.clear()
                columnLine(creditsLine, com.jaypetez.byrdman.ui.EndingRules.COINS_Y * u, com.jaypetez.byrdman.ui.EndingRules.COINS_SIZE * u)
                // The credits stand where "+N more" would.
                drawRunGoals(c, menu.progress.goals, w, u, 50 * u, com.jaypetez.byrdman.ui.EndingRules.creditsButtonsBottom(u) - 14 * u, moreInHeader = true)
                drawCreditsThanks(c, w, u)
            } else if (s.practice != null) {
                // Practice: how it went, and nothing earned.
                overlay(c, w)
                text.textSize = 10 * u
                menuLine(c, Text.format(if (s.result.iron) "results_practice_iron" else "results_practice", s.result.stageId), w / 2, 26 * u, w)
                drawBird(c, menu.progress.wardrobe.outfit, "jump", w / 2, 50 * u, 10 * u)
                columnText.clear()
                columnLine(com.jaypetez.byrdman.ui.PracticeControl.resultsLine(s.result, s.practiceDeaths), 58 * u, 4 * u)
                columnLine(Text["results_practice_note"], 64 * u, 3.5f * u)
                drawColumn(c, w / 2, 50 * u, RESULTS_BUTTONS * u, w - 8 * u)
            } else {
                overlay(c, w)
                text.textSize = 10 * u
                // The last boss's first clear (batch 40): its own results; CONTINUE plays the ending, then
                // the credits flight, whose results are THE END.
                finaleDrawn = false
                val title = Text.format(if (s.result.iron) "results_iron_clear" else "results_stage_clear", s.result.stageId)
                menuLine(c, title, w / 2, 22 * u, w)
                // The three stars (#202), each lit for what earns it and captioned with it, so an
                // unlit one explains itself.
                val star = STAR_SIZE * u
                val pitch = starPitch(u)
                var foot = 44 * u // the bird's feet, or the captions' foot where that is lower
                for (i in 0 until 3) {
                    val cx = w / 2 + (i - 1) * pitch
                    val lit = StarArt.earned(i, s.result)
                    starIcon(c, cx - star / 2, STAR_TOP * u, star, lit)
                    text.color = if (lit) Color.WHITE else STAR_CAPTION_DIM
                    // Rimmed (#16): plain, a caption over the sky was 2.1 to 3.2:1.
                    val rows = fitText(c, Words.STAR_CAPTIONS[i], cx, STAR_CAPTION_BASELINE * u, pitch - 1f * u, STAR_CAPTION_SIZE * u, rimmed = true)
                    foot = maxOf(foot, STAR_CAPTION_BASELINE * u + (rows - 1) * fitSize * TextFit.LINE_GAP / 2 + below(Words.STAR_CAPTIONS[i], rows) * PixelFont.scaleOf(fitSize))
                }
                text.color = Color.WHITE
                text.textSize = 10 * u
                // Byrdman, in what he wears, jumping for joy beside the stars.
                drawBird(c, menu.progress.wardrobe.outfit, "jump", w / 2 - 1.5f * pitch - 9 * u, 44 * u, 10 * u)
                val r = s.result
                columnText.clear()
                columnLine(Words.stageStats(r.coins, r.bigCoins, r.totalBigCoins, r.heartsLost, r.deaths), 48 * u, 3.5f * u)
                val p = menu.progress
                val notes = listOfNotNull(
                    // The target time shows once it counts (the stage has 3 stars); a resumed run's
                    // clock was broken (#246), and it says so instead of a time.
                    com.jaypetez.byrdman.ui.ResumeRules.timeNote(r, p.ironUnlocked(r.stageId)),
                    if (s.improved) Text["results_new_best"] else null,
                    if (s.newFeather) Text["results_new_feather"] else null,
                    if (r.assisted) Words.ASSISTED_STAGE else null,
                    // Target times are the standard bird's (batch 32).
                    if (!r.resumed && r.bird != Bird.STANDARD && r.targetTicks > 0 && p.ironUnlocked(r.stageId)) Text["results_time_stars_standard"] else null,
                    // Only when earned by this run, not on every later qualifying clear.
                    if (s.newIron) Text["results_iron_badge"] else null,
                    if (s.newTimeStar) Text["results_time_star"] else null,
                    com.jaypetez.byrdman.ui.FeatherRecord.resultNote(r),
                )
                if (notes.isNotEmpty()) columnLine(notes.joinToString("  •  "), 54 * u, 3.5f * u)
                drawRunGoals(c, menu.progress.goals, w, u, foot)
            }
        }
        val shown = menu.layout(w, height)
        buttonsShown = shown
        val hideButtons = touchButtonsHidden && s is Screen.Playing && !s.paused
        buttonsDrawn = if (hideButtons) 0 else shown.size
        if (!hideButtons) for (i in shown.indices) drawButton(c, shown[i], menu, u)
        buttonsShown = emptyList()
        // Not over the Goals, Settings and Shop headers (those show the wallet anyway), nor over a
        // waiting tutorial prompt's panel and skip button.
        if (GoalsLayout.toastShown(s, menu.tutorialOn)) drawToast(c, menu, w, u, s is Screen.Playing && !s.paused)
    }

    /**
     * From one results star to the next, in pixels (#202): [STAR_PITCH] units, or wider when a caption
     * is wider than that at the text floor (#31: in the pixel font "No hits or falls" is about 31 units
     * there): each caption keeps to one line under its star, never wrapped up into the star or down
     * into the stats line.
     */
    private fun starPitch(u: Float): Float {
        val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        var widest = 0f
        for (caption in Words.STAR_CAPTIONS) widest = maxOf(widest, measureInked(caption, floor))
        return maxOf(STAR_PITCH * u, widest + 1f * u)
    }

    /**
     * A stage card's hint of its look: a thin strip of its sky along the card's foot with its sun
     * or moon on it, and a dot of its weather's colour.
     */
    private fun lookSwatch(c: Canvas, look: StageLook, card: RectF, u: Float) {
        val sky = StageLooks.sky(look.time)
        rimRect.set(card.left + 2.5f * u, card.bottom - 2.3f * u, card.right - 2.5f * u, card.bottom - 1f * u)
        fill.color = StageLooks.skyAt(look.time, 0.4f)
        c.drawRoundRect(rimRect, 0.6f * u, 0.6f * u, fill)
        fill.color = sky.body.color
        c.drawCircle(rimRect.right - 1.4f * u, rimRect.centerY(), 0.5f * u, fill)
        val spec = StageLooks.spec(look.weather)
        if (look.weather == Weather.FOG) fill.color = Color.rgb(220, 224, 230)
        else if (spec.count > 0) fill.color = spec.color
        if (look.weather != Weather.NONE) c.drawCircle(rimRect.left + 1.4f * u, rimRect.centerY(), 0.45f * u, fill)
    }

    private fun drawButton(c: Canvas, b: Button, menu: Menu, u: Float) {
        if (b.id.startsWith("item:") || b.id.startsWith("bird:")) return // shop and bird cards: drawn with their page
        if (b.id == "event") return // the title's event banner: drawn with the title
        if (b.id == Menu.ENDING_NEXT) return // the ending's whole screen: a tap goes on, nothing to draw
        if (b.id == Menu.GLIMPSE_NEXT || b.id == Menu.TRAILER) return // the glimpse's whole screen, the trailer's box (#277): drawn with their screens
        dst.set(b.left, b.top, b.right, b.bottom)
        if (b.id.startsWith("stage:") && b.fullFlight) {
            drawLockedCard(c, b, menu, u)
            return
        }
        if (b.id.startsWith("bonus:")) {
            drawBonusCard(c, b, menu, u)
            return
        }
        if (b.id == "remix" && b.fullFlight) {
            drawRemixDoor(c, b, u)
            return
        }
        if (b.id.startsWith("stage:")) {
            val id = b.id.removePrefix("stage:")
            fill.color = if (b.enabled) FeatherArt.CARD else Color.rgb(160, 150, 150)
            c.drawRoundRect(dst, 2 * u, 2 * u, fill)
            // A locked stage's edge is dashed (#145), besides its grey and its lock.
            edge(c, u, Cues.outline(b.enabled, selected = false))
            if (b.enabled) lookSwatch(c, Content.default.lookFor(id, 0L), dst, u)
            // A stage hiding feathers (batch 27) has its id a little higher and smaller, so the feather row fits above the stars on every card size.
            val featherRow = b.enabled && menu.progress.feathers.tierFor(id) > 0
            text.textSize = (if (featherRow) StageCard.FEATHER_NAME_SIZE else StageCard.NAME_SIZE) * u
            // Dark on the light card (and on a locked card's grey), like the PRACTICE and IRON labels.
            text.color = CARD_TEXT
            // #76: lower where the floor pushes the target time down; the feather row moves with it.
            val nameY = StageCard.nameBaseline(b, u, featherRow)
            val nameShift = nameY - (b.top + (if (featherRow) StageCard.FEATHER_NAME_BASELINE else StageCard.NAME_BASELINE) * u)
            c.drawText(id, dst.centerX(), nameY, text)
            text.color = Color.WHITE
            if (b.enabled) {
                // A count, not which stars: Progress keeps only the best star count, so the card lights
                // that many from the left (the results light each by its own rule, StarArt.earned).
                val stars = menu.progress.starsFor(id)
                val star = 4.5f * u
                // hudIcon reuses dst: read the card's place first.
                val cx = dst.centerX()
                val bottom = dst.bottom
                for (i in 0 until 3) {
                    starIcon(c, cx + (i - 1.5f) * (star + 0.5f * u), bottom - 7 * u, star, i < stars)
                }
                cardFeathersRow(c, id, menu, cx, b.top + nameShift, u)
                // 3 stars open Iron and the target time: their badges sit in the card's top corners,
                // faint until earned.
                if (menu.progress.ironUnlocked(id)) {
                    val inset = StageCard.BADGE_INSET * u
                    ironBadge(c, b.left + inset, b.top + inset, StageCard.BADGE_R * u, menu.progress.hasIron(id))
                    clockBadge(c, b.right - inset, b.top + inset, StageCard.BADGE_R * u, menu.progress.hasTimeStar(id))
                    // The target time beside the clock it earns (#153), dark on the card like its name.
                    val target = StageCard.targetTicks(id)
                    if (target > 0) {
                        val t = cardTarget
                        StageCard.target(b, u, t)
                        // Formatted once per stage, not per card per frame (#293).
                        val time = targetTimeText.get(target) ?: TargetTimes.format(target).also { targetTimeText.put(target, it) }
                        text.textAlign = Paint.Align.RIGHT
                        text.color = CARD_TEXT
                        fitText(c, time, t[StageCard.RIGHT], t[StageCard.BASELINE], t[StageCard.ROOM], t[StageCard.SIZE])
                        text.color = Color.WHITE
                        text.textAlign = Paint.Align.CENTER
                        cardTargets[id] = time
                    } else {
                        cardTargets.remove(id)
                    }
                } else {
                    cardTargets.remove(id)
                }
            } else {
                hudIcon(c, 28, dst.centerX() - 3 * u, dst.bottom - 8 * u, 6 * u) // lock
            }
            return
        }
        if (b.id == "badge") return // the PRACTICE label: drawn with the HUD
        if (b.info) {
            // A line of information (#200): plain text, no button shape, so it never looks tappable.
            val lines = if (b.id == "set:assistNote") Words.assistNote(menu.settings.assisted) else listOf(b.label ?: "")
            val size = 3.6f * u
            val top = dst.centerY() - (lines.size - 1) * 2.5f * u
            columnText.clear()
            for ((i, line) in lines.withIndex()) columnLine(line, top + i * 5f * u + size * 0.35f, size)
            // Rows stand 2 units apart: half of that each side is this one's. With no button shape to stay in, it may be
            // as wide as the screen's other text (rows are centred on it): at 854 x 480 the note wrapped in a row's width.
            drawColumn(c, dst.centerX(), dst.top - u, dst.bottom + u, 2 * dst.centerX() - 8 * u)
            infoRowsThisFrame++
            return
        }
        if (b.id.startsWith("practice:")) {
            // A small teal tab under a cleared card: practice it.
            fill.color = Color.rgb(104, 214, 200)
            c.drawRoundRect(dst, 2 * u, 2 * u, fill)
            stroke.color = Color.rgb(62, 39, 49)
            stroke.strokeWidth = 0.6f * u
            c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
            text.textSize = 3.4f * u
            val room = dst.width() - 1.5f * u
            val word = Text["button_practice"]
            val wide = text.measureText(word)
            text.textSize = PixelFont.fit(text.textSize, wide, room)
            text.color = Color.rgb(24, 20, 37)
            c.drawText(word, dst.centerX(), dst.centerY() + text.textSize * 0.35f, text)
            text.color = Color.WHITE
            return
        }
        if (b.id.startsWith("iron:")) {
            // A steel-grey button (the target time is on the card, beside its clock badge: #153).
            fill.color = Color.rgb(139, 155, 180)
            c.drawRoundRect(dst, 2 * u, 2 * u, fill)
            stroke.color = Color.rgb(62, 39, 49)
            stroke.strokeWidth = 0.6f * u
            c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
            text.textSize = 3.6f * u
            text.color = Color.rgb(24, 20, 37)
            c.drawText(Text["button_iron"], dst.centerX(), dst.centerY() + 1.3f * u, text)
            text.color = Color.WHITE
            return
        }
        val tabOn = (menu.screen as? Screen.Settings)?.let { b.id == "tab:${it.tab}" } == true ||
            (menu.screen as? Screen.Goals)?.let { b.id == "goals:${it.tab}" } == true ||
            (menu.screen as? Screen.Shop)?.let { b.id == "shop:${it.tab}" } == true ||
            (menu.screen as? Screen.RemixMenu)?.let { b.id == "pieces:${it.pieces}" } == true
        fill.color = when {
            // Opaque and dark (#147): white on it reads at 4.5:1 or better over any sky.
            !b.enabled -> Cues.DISABLED_FILL
            b.id.startsWith("tab:") || b.id.startsWith("goals:") || b.id.startsWith("shop:") || b.id.startsWith("pieces:") ->
                if (tabOn) Color.rgb(247, 118, 34) else Color.argb(170, 62, 39, 49)
            (b.id == "shopAction" || b.id == "birdAction") && menu.confirmingBuy -> Color.rgb(228, 59, 68)
            b.id == "shopAction" || b.id == "birdAction" -> Color.rgb(99, 199, 77)
            b.id in ButtonText.TOGGLES -> Color.argb(215, 62, 39, 49)
            b.id.startsWith("set:") -> Color.argb(215, 62, 39, 49)
            b.id == "pause" -> Color.argb(150, 62, 39, 49)
            else -> Color.rgb(247, 118, 34)
        }
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        // Not by colour alone (#145): a greyed button's edge is dashed, the open tab's thick and light.
        edge(c, u, Cues.outline(b.enabled, tabOn))
        val label = ButtonText.labelFor(b)
        // A greyed mode (issue #230): a lock before its name, not "(locked)"; a tap says how to open it.
        if (!b.enabled && b.id in ButtonText.LOCKABLE) {
            val l = ButtonText.locked(b, u, label, measureAt)
            val cy = dst.centerY()
            hudIcon(c, 28, l.lockLeft, cy - l.lock / 2, l.lock)
            text.textSize = l.size
            text.textAlign = Paint.Align.LEFT
            c.drawText(l.text, l.textLeft, cy + l.size * 0.35f, text)
            text.textAlign = Paint.Align.CENTER
            return
        }
        // Bigger with a bigger TEXT SIZE (#146).
        val size = ButtonText.labelSize(b, u, menuScale)
        // Narrow buttons (many settings tabs on a 4:3 screen) shrink their text to fit, keeping 3u
        // clear of each side, and a row of buttons shares the size its longest label needs (#162).
        // A value row (#225): < steps down on the left half, > up on the right; the label keeps clear of both.
        val fitted = ButtonText.rowSize(b, buttonsShown, u, labelOf, measureAt, menuScale)
        text.textSize = fitted
        // Rimmed (#147): white on the orange buttons was about 2.8:1 on its own.
        outlined(c, label, dst.centerX(), dst.centerY() + fitted * 0.35f)
        if (b.stepper) {
            text.textSize = size
            val y = dst.centerY() + size * 0.35f
            c.drawText("<", dst.left + STEPPER_INSET * u / 2 + u, y, text)
            c.drawText(">", dst.right - STEPPER_INSET * u / 2 - u, y, text)
        }
    }

    /** The buttons [drawMenuIn] is drawing this frame: [ButtonText.rowSize] sizes each row's labels as one. */
    private var buttonsShown: List<Button> = emptyList()

    /** The text a plain button shows. */
    private val labelOf: (Button) -> String = ButtonText::labelFor
    /**
     * Tests only (#152): while [recordShrunk] is on, every text [fitText] had to shrink to fit its
     * room is added to [shrunk] (up to 64; the list never grows past it, so no frame allocates).
     */
    @Volatile var recordShrunk = false
    val shrunk = ArrayList<String>(64)

    /** A mission card's line and its reward: their size (units of h/100), and the reward's room (units). */
    val MISSION_TEXT_SIZE = 4.2f
    private val MISSION_REWARD_ROOM = 16f // "+100" at the text floor on the smallest screen (#142)

    /** A mission card's coin: its size and its gap from the reward (units). */
    private val MISSION_COIN = 4.5f
    private val MISSION_COIN_GAP = 0.6f

    /** The reward [reward] ("+60") as drawn on a mission card on a screen whose unit is [u]: its width. */
    private fun missionRewardWidth(reward: String, u: Float): Float {
        val f = TextFit.fit(reward, TextFit.scaled(MISSION_TEXT_SIZE * u, menuScale, u), MISSION_REWARD_ROOM * u, PixelFont.atLeast(TextFit.MIN_UNITS * u), measureInked)
        return measureInked(f.first, f.size)
    }

    /** Where a mission card [card]'s coin starts (pixels): left of its reward [reward] (#31). */
    private fun missionCoinLeft(card: Button, reward: String, u: Float): Float =
        card.right - 3 * u - missionRewardWidth(reward, u) - MISSION_COIN_GAP * u - MISSION_COIN * u

    /**
     * The room for a mission card [card]'s line (pixels), with the reward [reward] at its right on a screen
     * whose unit is [u]: from the card's left pad to a unit short of the coin, which stands left of the
     * reward as drawn (#31: the old fixed spot let a whole-pixel "+100" run into it).
     */
    fun missionTextRoom(card: Button, reward: String, u: Float): Float = missionCoinLeft(card, reward, u) - 1f * u - (card.left + 3 * u)

    /**
     * A mission card [b]'s text: [label] in the room left of the coin ([missionTextRoom]), the [reward] at the card's
     * right with its coin, and over the bar the [count] at the right and the first of [notes] that fits on a row beside
     * it. A [label] too long for one row is drawn as [shortLabel], with [shortNotes]. The two rows never touch (#142):
     * the top one moves up as far as the lower one needs, and where the card has no room for that the lower one is drawn
     * smaller. Each row is as tall as its own ink: a capital and a descender in English, more where a translation's
     * accents reach higher (#169). Leaves the text aligned left.
     */
    private fun missionText(
        c: Canvas, b: Button, label: String, notes: List<String>, shortLabel: String, shortNotes: List<String>,
        reward: String, count: String, u: Float,
    ) {
        val left = b.left + 3 * u
        val right = b.right - 3 * u
        val room = missionTextRoom(b, reward, u)
        val countRoom = (right - left) / 2
        val low = floor(b.bottom - 7.2f * u + 0.5f)
        fitText(c, reward, 0f, 0f, MISSION_REWARD_ROOM * u, MISSION_TEXT_SIZE * u, draw = false)
        val rewardScale = PixelFont.scaleOf(fitSize)
        val short = fitText(c, label, 0f, 0f, room, MISSION_TEXT_SIZE * u, draw = false) > 1
        val head = if (short) shortLabel else label
        val said = if (short) shortNotes else notes
        val headRows = fitText(c, head, 0f, 0f, room, MISSION_TEXT_SIZE * u, draw = false)
        val headHalf = (headRows - 1) * fitSize * TextFit.LINE_GAP / 2
        val headScale = maxOf(rewardScale, PixelFont.scaleOf(fitSize))
        // How far the top row's ink reaches above and below its baseline, in font pixels: a capital and a descender for English.
        val face = PixelFont.faceOf(text)
        val headAbove = maxOf(PixelFont.lineAbove(face, head), PixelFont.lineAbove(face, reward))
        val headBelow = maxOf(PixelFont.lineBelow(face, head), PixelFont.lineBelow(face, reward))
        val countAbove = PixelFont.lineAbove(face, count)
        val least = PixelFont.scaleOf(PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f))
        var countSize = menuSize(3.2f * u)
        var noteSize = menuSize(3f * u)
        var y = 0f
        var note = said[0]
        var noteRoom = 0f
        while (true) {
            fitText(c, count, 0f, 0f, countRoom, countSize, scaled = false, draw = false)
            val countScale = PixelFont.scaleOf(fitSize)
            noteRoom = right - left - u - TextFit.inked(text.measureText(count), fitSize)
            var k = 0
            var rows = fitText(c, said[0], 0f, 0f, noteRoom, noteSize, scaled = false, draw = false)
            while (rows > 1 && k < said.lastIndex) rows = fitText(c, said[++k], 0f, 0f, noteRoom, noteSize, scaled = false, draw = false)
            note = said[k]
            val lowTop = low - (rows - 1) * fitSize * TextFit.LINE_GAP / 2 - maxOf(countAbove * countScale, PixelFont.lineAbove(face, note) * PixelFont.scaleOf(fitSize))
            y = minOf(b.top + 6.5f * u, floor(lowTop) - headBelow * headScale - headHalf)
            if (y - headHalf - headAbove * headScale >= b.top + 0.5f * u) break
            val lower = maxOf(PixelFont.scaleOf(countSize), PixelFont.scaleOf(noteSize)) - 1
            if (lower < least) break
            countSize = minOf(countSize, PixelFont.sizeOf(lower))
            noteSize = minOf(noteSize, PixelFont.sizeOf(lower))
        }
        hudIcon(c, TileArt.item(EntityKind.COIN), missionCoinLeft(b, reward, u), b.top + 2.5f * u, MISSION_COIN * u)
        text.textAlign = Paint.Align.RIGHT
        fitText(c, reward, right, y, MISSION_REWARD_ROOM * u, MISSION_TEXT_SIZE * u)
        fitText(c, count, right, low, countRoom, countSize, scaled = false)
        text.textAlign = Paint.Align.LEFT
        fitText(c, head, left, y, room, MISSION_TEXT_SIZE * u)
        fitText(c, note, left, low, noteRoom, noteSize, scaled = false)
    }

    /** The world map's title, as wide as it was last drawn in pixels (#152: the longest names fit). */
    @Volatile var worldTitleWidth = 0f

    /** The world map title's text size as last drawn, in units of height/100 (9 unless shrunk to fit). */
    @Volatile var worldTitleSize = 0f

    /** The world map title keeps this far (units of h/100) from each side: BACK's right edge plus one. */
    val WORLD_TITLE_CLEAR = 23f

    /**
     * The room for a title centred on a screen [w] wide that keeps clear of BACK's label (#169): the label's end as
     * BACK draws it on [menu]'s screen (its words in the language shown, at its own size), and a quarter unit more,
     * each side. Measured, not a flat margin (#171 review): an English title that cleared the label keeps its size.
     */
    private fun titleRoomClearOfBack(menu: Menu, w: Float, u: Float): Float {
        val shown = menu.layout(w, height)
        val back = shown.firstOrNull { it.id == "back" } ?: return w - 8 * u
        val size = ButtonText.rowSize(back, shown, u, labelOf, measureAt, menuScale)
        val end = (back.left + back.right) / 2 + measureAt(ButtonText.labelFor(back), size) / 2
        return w - 2 * (end + 0.25f * u)
    }

    /** [s]'s width in pixels at [size] pixels, in the menu text's paint (tests: does a line fit unshrunk, #152). */
    fun menuTextWidth(s: String, size: Float): Float = measureAt(s, size)

    /** [s]'s width in pixels at [size] pixels, in the menu text's Bold face or, [bold] false, the Regular (#31). */
    fun menuTextWidth(s: String, size: Float, bold: Boolean): Float = if (bold) measureAt(s, size) else measureLight(s, size)

    /** A string's width at a text size, in the menu text's paint (for the pure layouts' measure). */
    private val measureAt: TextMeasure = TextMeasure { s, size ->
        text.textSize = size
        text.measureText(s)
    }

    /** A string's width at a size in the Regular face (#31: a locked tag on a narrow card). */
    private val lightRuler = Paint()
    private val measureLight: TextMeasure = TextMeasure { s, size ->
        lightRuler.textSize = size
        lightRuler.measureText(s)
    }

    /** [measureAt] with fake bold's extra ink ([TextFit.inked], #289): what [fitText] fits to its room. */
    private val measureInked: TextMeasure = TextMeasure { s, size -> TextFit.inked(measureAt(s, size), size) }

    /**
     * The title's REMIX without Full Flight (issue #220): a purchase door, not a play button. A muted
     * card like a locked stage card, "REMIX" at full size, and the lock and gold FULL FLIGHT tag
     * along its foot ([RemixLayout.door]).
     */
    private fun drawRemixDoor(c: Canvas, b: Button, u: Float) {
        val door = RemixLayout.door(b, u)
        dst.set(b.left, b.top, b.right, b.bottom)
        fill.color = Color.rgb(196, 182, 160)
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = Color.rgb(62, 39, 49)
        stroke.strokeWidth = 0.6f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        val cx = dst.centerX()
        text.color = CARD_TEXT
        fitText(c, b.label ?: Text["remix_title"], cx, door.label.baseline, b.right - b.left - 2 * u, door.label.size)
        val t = door.tag
        dst.set(t.left, t.top, t.right, t.bottom)
        fill.color = Color.rgb(62, 39, 49)
        c.drawRoundRect(dst, 1.2f * u, 1.2f * u, fill)
        // Only the lock, centred (#32): no product name, and "ASK A GROWN-UP" doesn't fit; a tap asks a grown-up.
        val lock = (t.bottom - t.top) * 0.85f
        hudIcon(c, 28, (t.left + t.right) / 2 - lock / 2, (t.top + t.bottom) / 2 - lock / 2, lock)
    }

    /**
     * A stage card's feathers (batch 27), under its id: the tier being looked for (its feather)
     * and a pip per feather of it, lit when found; once every tier is complete, all three feathers.
     */
    private fun cardFeathersRow(c: Canvas, id: String, menu: Menu, cx: Float, cardTop: Float, u: Float) {
        val rec = menu.progress.feathers
        val tier = rec.tierFor(id)
        if (tier == 0) {
            cardFeathers.remove(id)
            return
        }
        val top = cardTop + 8.2f * u
        val h = 2.4f * u
        if (rec.tiersDone(id) == com.jaypetez.byrdman.core.Feathers.TIERS) {
            for (t in 1..3) featherIcon(c, t, cx + (t - 2) * 2.6f * u - 1f * u, top, h)
            cardFeathers[id] = 4 to rec.total(id, 3)
            return
        }
        val total = rec.total(id, tier)
        val mask = rec.mask(id, tier)
        val pip = 1.5f * u
        val step = 2f * u
        val wide = h * 0.75f + 0.8f * u + total * step
        val left = cx - wide / 2
        featherIcon(c, tier, left, top, h)
        val colors = FeatherArt.colors(tier)
        var lit = 0
        for (i in 0 until total) {
            val px = left + h * 0.75f + 0.8f * u + i * step + pip / 2
            val py = top + h / 2
            val on = mask and (1 shl i) != 0
            if (on) lit++
            // Found: filled with the tier's dark pip colour (3:1 or more on the card); not found: hollow.
            fill.color = if (on) colors.pip else FeatherArt.CARD
            c.drawCircle(px, py, pip / 2, fill)
            stroke.color = FeatherArt.OUTLINE
            stroke.strokeWidth = 0.35f * u
            c.drawCircle(px, py, pip / 2, stroke)
        }
        cardFeathers[id] = tier to lit
    }

    // ------------------------------------------------------------------ Bonus stages (batch 28)

    /**
     * A world's secret bonus card, under its stage cards. Locked: a dark panel with an orange
     * outline (the tutorial's look), a lock, "SECRET BONUS STAGE" in gold and the feather hint in
     * white. Open: warm gold with dark text, a coin, the stage's name and its coin best. Every text
     * colour reads 4.5:1 on its panel (`BonusRulesTest`).
     */
    private fun drawBonusCard(c: Canvas, b: Button, menu: Menu, u: Float) {
        val world = b.id.removePrefix("bonus:").toIntOrNull() ?: return
        val open = b.enabled
        val name = Content.default.bonusFor(world)?.let(Names::of) ?: Text["bonus_name_fallback"]
        val title = if (open) Text.format("bonus_card_open", name.uppercase()) else Text["bonus_card_secret"]
        var line = if (open) BonusRules.bestLine(world, menu.progress) else BonusRules.hint(world, menu.worldName(world), menu.progress)
        dst.set(b.left, b.top, b.right, b.bottom)
        fill.color = if (open) BonusRules.OPEN_FILL else BonusRules.LOCKED_FILL
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = if (open) Color.rgb(62, 39, 49) else Color.rgb(247, 118, 34)
        stroke.strokeWidth = 0.6f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        val icon = (b.bottom - b.top) * 0.62f
        val left = b.left + 1.6f * u
        val iconTop = (b.top + b.bottom) / 2 - icon / 2
        hudIcon(c, if (open) TileArt.item(EntityKind.COIN) else 28, left, iconTop, icon)
        val textLeft = left + icon + 1.4f * u
        val room = b.right - 1.6f * u - textLeft
        val cx = textLeft + room / 2
        // A hint that would wrap drops the world's name (the heading above says it), so it keeps to one row (#16).
        if (!open && fitText(c, line, cx, 0f, room, 3.2f * u, draw = false) > 1) line = BonusRules.shortHint(world, menu.progress)
        // The title over the hint, as one block in the card's middle: a hint that wraps pushes the
        // title up rather than running off the card (#16).
        fitBlock(
            c, cx, (b.top + b.bottom) / 2 + 0.3f * u, room, b.bottom - b.top - 1.2f * u, 4.34f * u,
            title, 3.6f * u, if (open) BonusRules.OPEN_TEXT else BonusRules.LOCKED_TITLE,
            line, 3.2f * u, if (open) BonusRules.OPEN_TEXT else BonusRules.LOCKED_HINT,
        )
        text.color = Color.WHITE
        bonusCards[world] = listOf(title, line)
    }

    /** A finished bonus stage: its coins of the stage's, and the best. No stars (it has none to earn). */
    private fun drawBonusResults(c: Canvas, menu: Menu, s: Screen.Results, o: BonusOutcome, w: Float, u: Float) {
        overlay(c, w)
        val r = s.result
        text.textSize = 10 * u
        menuLine(c, Text["bonus_clear"], w / 2, 22 * u, w)
        text.textSize = 4.5f * u
        menuLine(c, Content.default.bonusFor(o.world)?.let(Names::of) ?: Text["bonus_stage_fallback"], w / 2, 28.5f * u, w)
        // The icon and the count centred as one group: the count starts past the icon (BonusRules.coinLine).
        val label = "${o.coins} / ${o.total}"
        text.textSize = BonusRules.COIN_TEXT * u
        val line = BonusRules.coinLine(w, u, label) { text.measureText(it) / text.textSize }
        hudIcon(c, TileArt.item(EntityKind.COIN), line[0], 31 * u, BonusRules.COIN_ICON * u)
        c.drawText(label, line[1] + line[2] / 2, 38.5f * u, text)
        drawBird(c, menu.progress.wardrobe.outfit, "jump", w / 2 - 34 * u, 44 * u, 10 * u)
        columnText.clear()
        columnLine(Words.bonusStats(r.coins, r.heartsLost, r.deaths), 48 * u, 3.5f * u)
        val notes = listOfNotNull(
            if (o.allCoins) Text["results_every_coin"] else null,
            when {
                o.before == null -> Text["results_first_clear"]
                o.newBest -> Text["results_new_best"]
                else -> Text.format("results_bonus_best", o.best, o.total)
            },
            if (r.assisted) Text["results_assisted"] else null,
        )
        // Rimmed (#16) like the other results lines: plain over the sky it was 4.0:1.
        columnLine(notes.joinToString("  •  "), 54 * u, 3.5f * u)
        drawRunGoals(c, menu.progress.goals, w, u, 44 * u)
    }

    // ------------------------------------------------------------------ Full Flight

    /**
     * A stage card locked behind Full Flight: muted, with a lock and "FULL FLIGHT". Stars and badges
     * already earned on it still show (records are kept).
     */
    private fun drawLockedCard(c: Canvas, b: Button, menu: Menu, u: Float) {
        val id = b.id.removePrefix("stage:")
        dst.set(b.left, b.top, b.right, b.bottom)
        fill.color = Color.rgb(196, 182, 160)
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = Color.rgb(62, 39, 49)
        stroke.strokeWidth = 0.6f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        val cx = dst.centerX()
        // A count lit from the left, as on an open card (StarArt.earned: Progress keeps no per-star flags).
        val stars = menu.progress.starsFor(id)
        // The number, the big lock or stars, and the tag along the card's foot (#289: its words laid
        // out to fit inside it; with stars, the tag carries the lock).
        val tag = LockedTag.layout(b, u, menuScale, measureAt, stars = stars > 0, light = measureLight)
        text.textSize = 5 * u
        // Dark on the muted card, like the open cards' numbers (issue #97: white on tan was 2:1).
        text.color = CARD_TEXT
        c.drawText(id, cx, tag.numberBaseline, text)
        text.color = Color.WHITE
        if (stars > 0) {
            val star = minOf(LockedTag.STAR * u, tag.mark)
            val y = tag.markTop + (tag.mark - star) / 2
            if (star > 0f) for (i in 0 until 3) {
                starIcon(c, cx + (i - 1.5f) * (star + 0.4f * u), y, star, i < stars)
            }
        } else if (tag.bigLock && tag.mark > 0f) {
            // A big lock where the stars would be (none earned yet).
            hudIcon(c, 28, cx - tag.mark / 2, tag.markTop, tag.mark)
        }
        val t = tag.tag
        dst.set(t.left, t.top, t.right, t.bottom)
        fill.color = Color.rgb(62, 39, 49)
        c.drawRoundRect(dst, 1.2f * u, 1.2f * u, fill)
        // A two-line tag carries the lock itself.
        if (tag.lock > 0f) hudIcon(c, 28, tag.lockLeft, tag.lockTop, tag.lock)
        text.color = Color.rgb(255, 214, 92)
        // Drawn as laid out (not through fitText, whose floor-size wrap would spill out of the tag).
        text.textSize = tag.size
        text.isFakeBoldText = tag.bold
        for (i in tag.lines.indices) {
            val line = tag.lines[i]
            if (recordFits) recordFit(line, TextFit.inked(text.measureText(line), tag.size), tag.room, tag.size, tag.textX, tag.baselines[i], rimmed = false)
            c.drawText(line, tag.textX, tag.baselines[i], text)
        }
        text.isFakeBoldText = true
        text.color = Color.WHITE
    }

    /**
     * The Full Flight panel: what it opens, that it costs real money (said once, on the price line),
     * the local price (or a line saying Play will show it), two equal buttons, and RESTORE at the
     * top right. No timer, no countdown, no "limited" offer.
     */
    private fun drawPaywall(c: Canvas, menu: Menu, w: Float, u: Float) {
        overlay(c, w)
        overlay(c, w)
        text.textSize = 9 * u
        outlined(c, Text["paywall_title"], w / 2, 15 * u)
        val more = paywallWorlds(menu)
        val priceLine = FullFlightRules.priceLine(menu.price)
        val lay = paywallLayout(w, u, more.size, priceLine)
        // Under RESTORE (top right): what it is for. Room to the screen edge (but a unit): the pixel font's
        // floor size (#31) is wider than 30 units. Too wide even so: two lines downwards, clear of the button above.
        val caption = lay.caption
        // #76: on the smallest screens everything but the title and heading is in the narrower Regular face.
        text.isFakeBoldText = !lay.light
        text.textSize = caption.size
        outlined(c, caption.first, lay.captionX, lay.captionY)
        caption.second?.let { outlined(c, it, lay.captionX, lay.captionY + lay.captionPitch) }
        text.isFakeBoldText = true
        text.color = Color.rgb(255, 214, 92)
        if (lay.headed) fitText(c, lay.heading, w / 2, lay.headingY, w - 8 * u, lay.headingSize, rimmed = true, scaled = !lay.squeezed)
        text.color = Color.WHITE
        text.isFakeBoldText = !lay.light
        // The worlds by name (issue #209), as many lines as the names need at the floor, broken only between
        // two names, all at one size: the biggest every line fits at, never shrunk below the fine print.
        var y = lay.listFirst
        for (f in lay.list) {
            text.textSize = f.size
            outlined(c, f.first, w / 2, y)
            if (recordFits) recordFit(f.first, TextFit.inked(text.measureText(f.first), f.size), lay.room, f.size, w / 2, y)
            y += lay.listPitch
            val second = f.second ?: continue
            outlined(c, second, w / 2, y)
            if (recordFits) recordFit(second, TextFit.inked(text.measureText(second), f.size), lay.room, f.size, w / 2, y)
            y += lay.listPitch
        }
        // #31: the fine print, then the ASK line over the price line (each as many lines as it takes), above the buttons.
        val fineSize = lay.fineSize
        val finePitch = lay.finePitch
        y = lay.fineFirst
        for (line in lay.fine) {
            fitText(c, line, w / 2, y, lay.room, fineSize, rimmed = true, scaled = false)
            y += finePitch
        }
        // The trailer (#277) where the bird stood, under the fine print, when it leaves the room; else neither.
        trailerDrawn = -1
        val ask = lay.ask
        // #31: and only when it ends above the ASK line's capitals (a wrapped ASK line climbs into its room).
        val askTop = lay.askFirst - PixelFont.lineHeight(ask.size) * 10 / 14
        if (Upsell.trailerFits(y - finePitch, fineSize, u) && Upsell.TRAILER_BOTTOM * u <= askTop) drawTrailer(c, menu, w, u, Upsell.trailerTop(y - finePitch, fineSize, u))
        text.textSize = ask.size
        // Tinted apart from the white fine print (#31 review): the instruction a grown-up must not miss.
        text.color = ASK_TINT
        outlined(c, ask.first, w / 2, lay.askFirst)
        ask.second?.let { outlined(c, it, w / 2, lay.askLast) }
        if (recordFits) {
            recordFit(ask.first, TextFit.inked(text.measureText(ask.first), ask.size), lay.room, ask.size, w / 2, lay.askFirst)
            ask.second?.let { recordFit(it, TextFit.inked(text.measureText(it), ask.size), lay.room, ask.size, w / 2, lay.askLast) }
        }
        text.color = Color.rgb(255, 214, 92)
        // The price line at its own size (#31 review: never smaller than the fine print), on two lines when it must.
        text.textSize = lay.priceSize
        val pricePitch = TextFit.pitch(lay.priceSize)
        for ((i, line) in lay.price.withIndex()) {
            val py = lay.priceY - (lay.price.size - 1 - i) * pricePitch
            outlined(c, line, w / 2, py)
            if (recordFits) recordFit(line, TextFit.inked(text.measureText(line), lay.priceSize), lay.room, lay.priceSize, w / 2, py)
        }
        text.isFakeBoldText = true
        text.color = Color.WHITE
        val note = menu.paywallNote
        if (note != null) fitText(c, note, w / 2, Menu.PAYWALL_NOTE_Y * u, w - 8 * u, 3.2f * u, rimmed = true)
    }

    // ------------------------------------------------------------------ the upsell's pictures (#277)

    /** Tests: what the paywall's trailer drew last frame: -1 nothing, 0 the still strip, 1 moving. */
    @Volatile var trailerDrawn = -1
        private set

    /** Tests: the world the moving trailer showed last frame (0 when it didn't move). */
    @Volatile var trailerWorldDrawn = 0
        private set

    /** Tests: the glimpse's frames drawn so far. */
    @Volatile var glimpseFrames = 0
        private set

    /** The trailer's scenery: its own small sets (one per locked world, at the box's height), kept apart from the stage's. */
    private val trailerBackdrops = BackdropRenderer(capacity = 12)

    /** Each world's scenery: its first stage's backdrop set, from the game's content. */
    private val worldBackdrops = HashMap<Int, String>()

    private fun worldBackdrop(world: Int): String = worldBackdrops.getOrPut(world) {
        Content.default.stages.firstOrNull { com.jaypetez.byrdman.ui.Progress.worldOf(it.id) == world }?.backdrop
            ?: com.jaypetez.byrdman.core.StageBackdrop.DEFAULT
    }

    /** The bosses as silhouettes: drawn in one dark colour, so nothing about them is given away but their shape. */
    private val silhouette = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        colorFilter = com.jaypetez.byrdman.draw.PorterDuffColorFilter(Color.rgb(28, 22, 40), com.jaypetez.byrdman.draw.PorterDuff.Mode.SRC_IN)
    }
    /** On a night or space sky a dark shape would vanish: there the silhouette is pale. */
    private val paleSilhouette = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        colorFilter = com.jaypetez.byrdman.draw.PorterDuffColorFilter(Color.rgb(214, 218, 236), com.jaypetez.byrdman.draw.PorterDuff.Mode.SRC_IN)
    }
    private val trailerFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.rgb(61, 38, 51) }
    private val trailerDst = RectF()

    /**
     * The Full Flight screen's trailer (#277, [Upsell]): the locked worlds one after another, each
     * its scenery with its boss's silhouette crossing it, cross-fading on; or, once it is over,
     * skipped, or with reduced motion, the still strip of them all side by side. In its box only.
     */
    private fun drawTrailer(c: Canvas, menu: Menu, w: Float, u: Float, top: Float) {
        val worlds = menu.trailerWorlds
        if (worlds.isEmpty()) return
        val half = minOf(Upsell.TRAILER_HALF_W * u, w / 2 - 4 * u)
        val left = w / 2 - half
        val right = w / 2 + half
        val bottom = Upsell.TRAILER_BOTTOM * u
        val t = menu.trailerTicks
        if (Upsell.trailerPlaying(t, worlds.size, menu.trailerSkipped, reducedMotion)) {
            val slot = Upsell.trailerSlot(t, worlds.size)
            val pan = Upsell.trailerPan(t, worlds.size)
            drawWorldTile(c, worlds[slot], left, top, right, bottom, pan, 255)
            val fade = Upsell.trailerFade(t, worlds.size)
            if (fade > 0f) drawWorldTile(c, worlds[slot + 1], left, top, right, bottom, 0f, (255 * fade).toInt())
            trailerDrawn = 1
            trailerWorldDrawn = worlds[slot]
        } else {
            val gap = 0.8f * u
            val tileW = (right - left - (worlds.size - 1) * gap) / worlds.size
            for (i in worlds.indices) {
                val l = left + i * (tileW + gap)
                drawWorldTile(c, worlds[i], l, top, l + tileW, bottom, -1f, 255)
            }
            trailerDrawn = 0
            trailerWorldDrawn = 0
        }
    }

    /**
     * One world in a tile: its sky, its scenery and its boss's silhouette, clipped to the tile, at
     * [alpha]. [pan] 0..1 moves the scenery and sends the boss across; below 0 it is the still pose.
     */
    private fun drawWorldTile(c: Canvas, world: Int, left: Float, top: Float, right: Float, bottom: Float, pan: Float, alpha: Int) {
        val tileW = right - left
        val tileH = bottom - top
        val time = WorldMapLook.time(world)
        val set = worldBackdrop(world)
        val space = BackdropArt.SETS[set]?.space == true
        if (alpha < 255) c.saveLayerAlpha(left, top, right, bottom, alpha)
        c.save()
        c.clipRect(left, top, right, bottom)
        val sky = StageLooks.sky(time)
        fill.color = if (space) Color.BLACK else sky.top
        c.drawRect(left, top, right, top + tileH * 0.5f, fill)
        fill.color = if (space) Color.BLACK else sky.bottom
        c.drawRect(left, top + tileH * 0.5f, right, bottom, fill)
        c.translate(left, top)
        val still = pan < 0f
        trailerBackdrops.draw(c, set, time, tileW, tileH.toInt().coerceAtLeast(1), if (still) 0f else pan * tileH * 2f, still)
        // The boss: a dark shape over the scenery, flying in from the right as the world goes by.
        if (world - 1 in bossBitmaps.indices) {
            val bmp = bossBitmaps[world - 1][0]
            val tall = tileH * 0.5f
            val wide = tall * bmp.width / bmp.height
            val cx = if (still) tileW / 2 else tileW * (0.85f - 0.3f * pan)
            val cy = tileH * 0.42f
            trailerDst.set(cx - wide / 2, cy - tall / 2, cx + wide / 2, cy + tall / 2)
            c.drawBitmap(bmp, null, trailerDst, if (space || time == TimeOfDay.NIGHT) paleSilhouette else silhouette)
        }
        c.restore()
        trailerFrame.strokeWidth = maxOf(2f, tileH * 0.03f)
        c.drawRect(left, top, right, bottom, trailerFrame)
        if (alpha < 255) c.restore()
    }

    /**
     * The glimpse (#277): World 3's scenery fills the screen (drawn by the backdrop, drifting unless
     * motion is reduced), with its name and one plain line over it, and SKIP.
     */
    private fun drawGlimpse(c: Canvas, w: Float, u: Float) {
        glimpseFrames++
        fitText(c, Upsell.glimpseTitle(), w / 2, 30 * u, w - 2 * WORLD_TITLE_CLEAR * u, 11 * u, rimmed = true)
        fitText(c, Upsell.glimpseLine(), w / 2, 38 * u, w - 8 * u, 4.2f * u, rimmed = true)
    }

    // The paywall's world list and free line, made once (the content never changes under a menu).
    private var paywallFor: Menu? = null
    private var paywallWorldList: List<Int> = emptyList()
    private var paywallWorldNames: List<String> = emptyList()
    private var paywallWorldLinesFit: List<String> = emptyList()
    private var paywallWorldLinesSize = 0f
    private var paywallWorldLinesRoom = 0f

    /**
     * The world list's lines in [room] ([FullFlightRules.worldListLines]), as many as they take at [size]: the
     * list's NORMAL size (#209, #31 review: on 16:10 four names a line only fit a step under it, so there the
     * list takes three lines rather than shrink; a bigger TEXT SIZE's line wider than that steps down to fit,
     * [TextFit.fit]); made again only when either changes.
     */
    private fun paywallWorldLines(size: Float, room: Float, light: Boolean = false): List<String> {
        if (size != paywallWorldLinesSize || room != paywallWorldLinesRoom || light != paywallWorldLinesLight || paywallWorldLinesFit.isEmpty()) {
            val measure = if (light) measureLight else measureInked
            paywallWorldLinesFit = FullFlightRules.worldListLines(paywallWorldNames, room) { measure(it, size) }
            paywallWorldLinesSize = size
            paywallWorldLinesRoom = room
            paywallWorldLinesLight = light
        }
        return paywallWorldLinesFit
    }
    private var paywallWorldLinesLight = false
    private val paywallFreeLine = FullFlightRules.freeLine()

    /**
     * Where everything on the paywall goes (#31 review). An owner decision: a parent sees all three fine-print
     * lines (what Full Flight holds, what stays free, the order worlds open in) in full at every TEXT SIZE, so
     * none is ever dropped. The page as designed: the RESTORE caption, "N MORE WORLDS" at 24 units, the
     * world list from 29.5 units, the fine print each line wrapped to the room, then the ASK line over the
     * price line (75 units), above the buttons (their tops at 80 units). The price line keeps its own size,
     * wrapped onto two lines if it must, and the fine print is never bigger than it; the ASK line sits half a
     * line clear of the paragraph, no bigger than the fine print, broken only at a sentence's end (#31 legal
     * review). When that doesn't fit, room is made in this order: the trailer under the fine print goes (it is
     * only drawn when it fits), the ASK line steps down, then the fine print, which then runs on as one paragraph
     * (fewer half-empty lines), the price line comes down to just over the buttons, the lines close up to the
     * font's own line height, the top closes up (the caption at the floor, the heading right under the title,
     * the list right under them), the heading steps down to the floor, and last (a 540-pixel screen at a bigger
     * TEXT SIZE) the price line steps down. Where even that leaves no room (#161: an 854 x 480 phone whose status
     * bar takes some of its height), "N MORE WORLDS" goes, the RESTORE caption moves beside its button
     * ([captionBeside]) and the list, which still names every world, starts right under the title. Worked out
     * again only when the screen, the text size or the worlds change.
     */
    private fun paywallLayout(w: Float, u: Float, worlds: Int, priceLine: String): PaywallLayout {
        val l = paywallLaid
        if (l.w == w && l.u == u && l.scale == menuScale && l.height == height && l.worlds == worlds && l.priceLine == priceLine) return l
        l.priceLine = priceLine
        l.w = w
        l.u = u
        l.scale = menuScale
        l.height = height
        l.worlds = worlds
        l.heading = Text.format("paywall_more_worlds", worlds)
        // #76: when nothing fits in the Bold face, a second pass in the narrower Regular, a unit from each side.
        var light = false
        var room = w - 8 * u
        var m: TextMeasure = measureInked
        val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        val fineAsked = menuSize(FullFlightRules.FINE_PRINT_SIZE * u)
        // The price line (#31 review): at its own size, wrapped onto a second line rather than shrunk. Only when
        // the screen has no room for that does it step down, and never under the fine print (capped to it below).
        var priceSize = menuSize(4.2f * u)
        var price = listOf(priceLine)
        // From the price line's first baseline to its last.
        var priceUp = 0f
        fun priceAt(size: Float) {
            var at = size
            while (true) {
                price = TextFit.wrap(priceLine, at, room, 2, m) ?: listOf(priceLine)
                if (price.all { m(it, at) <= room } || at <= floor) break
                at = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(at) - 1)))
            }
            priceSize = at
            priceUp = (price.size - 1) * TextFit.pitch(at)
        }
        priceAt(priceSize)
        val worldSize = menuSize(FullFlightRules.WORLD_LIST_SIZE * u)
        var worldLines = emptyList<String>()
        var listTop = worldSize
        fun listAt() {
            worldLines = paywallWorldLines(maxOf(floor, TextFit.scaled(FullFlightRules.WORLD_LIST_SIZE * u, 1f, u)), room, light)
            listTop = worldSize
            for (line in worldLines) listTop = minOf(listTop, TextFit.fit(line, worldSize, room, floor, m).size)
        }
        listAt()
        val separate = listOf(FullFlightRules.WHAT_LINE, paywallFreeLine, FullFlightRules.ORDER_LINE)
        val paragraph = listOf(separate.joinToString(" "))
        val priceHigh = 75 * u
        fun priceLow() = maxOf(priceHigh, 80 * u - 0.6f * u - PixelFont.lineHeight(priceSize) * 4 / 14)
        fun lh(size: Float) = PixelFont.lineHeight(size)
        fun close(size: Float) = lh(size) + PixelFont.scaleOf(size)
        // One try with the world list at [listSize]: true when everything fits (and [l] holds it).
        // #161: the last pass leaves the heading out, its caption beside RESTORE; null in the others.
        var beside: TextFit.Fit? = null
        fun place(listSize: Float): Boolean {
        val list = worldLines.map { TextFit.fit(it, listSize, room, floor, m) }
        val listCount = list.sumOf { it.lines }
        val aside = beside
        for (level in if (aside == null) 0..2 else 2..2) {
            // 1: the top closed up; 2: and the heading at the floor too.
            val squeeze = level > 0
            // The top: the caption under RESTORE, the heading, the world list.
            val caption = if (aside != null) {
                aside
            } else if (squeeze) {
                TextFit.fit(FullFlightRules.RESTORE_CAPTION, floor, 44 * u, floor, m)
            } else {
                TextFit.fit(FullFlightRules.RESTORE_CAPTION, menuSize(2.8f * u), 36 * u, floor, m)
            }
            val captionBottom = 19.5f * u + (caption.lines - 1) * TextFit.pitch(caption.size) + lh(caption.size) * 4 / 14
            val headingSize = if (level == 2) floor else 6 * u
            val headingY = if (squeeze) closedHeadingY(u, headingSize) else 24 * u
            val listPitch = if (squeeze) close(listSize) else maxOf(FullFlightRules.WORLD_LIST_PITCH * u, TextFit.pitch(listSize))
            // Under the title's rim: where the list starts with no heading (#161).
            val titleFoot = 15 * u + PixelFont.scaleOf(9 * u)
            val listFirst = if (aside != null) {
                titleFoot + 0.5f * u + lh(listSize) * 10 / 14
            } else if (squeeze) {
                // The heading is capitals: nothing under its baseline but the rim.
                maxOf(headingY + PixelFont.scaleOf(headingSize), captionBottom) + 0.5f * u + lh(listSize) * 10 / 14
            } else {
                // A caption wrapped onto two lines (#31) may reach the list's first line: the list starts under it.
                maxOf(29.5f * u, (if (caption.second == null) 0f else captionBottom) + lh(worldSize) * 10 / 14 + 0.5f * u)
            }
            val listLast = listFirst + (listCount - 1) * listPitch
            for (tight in listOf(false, true)) {
                for (priceY in listOf(priceHigh, priceLow())) {
                    // The fine print as big as it fits (never over the price line), then the ASK line under it as
                    // big as it fits, up to the fine print's own size.
                    var s = minOf(fineAsked, priceSize)
                    while (true) {
                        val pitch = if (tight) close(s) else maxOf(4.5f * u, TextFit.pitch(s))
                        // As designed, the fine print starts a list's pitch under the list; closed up, a gap under it.
                        val start = if (!squeeze && !tight) {
                            maxOf(39.5f * u, listLast + maxOf(4.5f * u, TextFit.pitch(fineAsked)) + 1f * u)
                        } else {
                            listLast + lh(listSize) * 4 / 14 + 0.5f * u + lh(s) * 10 / 14
                        }
                        var askSize = s
                        while (true) {
                            val ask = askFit(askSize, room, floor, askSize <= floor, m)
                            if (ask != null) {
                                val askPitch = if (tight) close(ask.size) else TextFit.pitch(ask.size)
                                val askLast = minOf(priceY - priceUp - 6.5f * u, priceY - priceUp - lh(priceSize) * 10 / 14 - lh(ask.size) * 4 / 14 - 0.6f * u)
                                val askFirst = askLast - (ask.lines - 1) * askPitch
                                // The last fine line's descenders may come down to the ASK line's tops less a gap: half
                                // a fine line when there is room (closed up, half a unit); the ASK line is tinted apart
                                // too (#31 review).
                                val bottom = askFirst - lh(ask.size) * 10 / 14 - (if (tight) 0.5f * u else maxOf(1f * u, lh(s) / 2))
                                for (parts in listOf(separate, paragraph)) {
                                    val lines = ArrayList<String>()
                                    var whole = true
                                    for (part in parts) {
                                        val wrapped = TextFit.wrap(part, s, room, 8, m)
                                        if (wrapped == null) whole = false else lines += wrapped
                                    }
                                    if (!whole || start + (lines.size - 1) * pitch + lh(s) * 4 / 14 > bottom) continue
                                    l.squeezed = squeeze
                                    l.caption = caption
                                    l.headed = aside == null
                                    if (aside == null) {
                                        l.captionX = if (squeeze) w - 23 * u else w - 19 * u
                                        l.captionY = 19.5f * u
                                        l.captionPitch = TextFit.pitch(caption.size)
                                    } else {
                                        // Its last line's descenders end with the title's rim, above the list.
                                        l.captionPitch = close(caption.size)
                                        l.captionX = w - 35 * u - maxOf(m(caption.first, caption.size), caption.second?.let { m(it, caption.size) } ?: 0f) / 2
                                        l.captionY = titleFoot - lh(caption.size) * 4 / 14 - (caption.lines - 1) * l.captionPitch
                                    }
                                    l.headingSize = headingSize
                                    l.headingY = headingY
                                    l.list = list
                                    l.listFirst = listFirst
                                    l.listPitch = listPitch
                                    l.fine = lines
                                    l.fineFirst = start
                                    l.fineSize = s
                                    l.finePitch = pitch
                                    l.ask = ask
                                    l.askFirst = askFirst
                                    l.askLast = askLast
                                    l.priceY = priceY
                                    l.price = price
                                    l.priceSize = priceSize
                                    l.light = light
                                    l.room = room
                                    return true
                                }
                            }
                            if (askSize <= floor) break
                            askSize = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(askSize) - 1)))
                        }
                        if (s <= floor) break
                        s = maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(s) - 1)))
                    }
                }
            }
        }
        return false
        }
        // The list as big as it fits, but given back a step at a time when that lets the fine print be bigger
        // (at LARGEST on 20:9 a list a step bigger than at LARGE took the fine print a step under LARGE's), never
        // under the fine print's own step, nor under the list's NORMAL step (#209: the list is never shrunk; a
        // bigger TEXT SIZE may only give back what it added).
        // The price steps down (the fine print with it, never over it) only when nothing fits at its own size.
        // #76: at 854 x 480 nothing fits in Bold at the floor (the floor rounds up to 5.2 units): a second pass in
        // the narrower Regular face, a unit from each side, takes the caption to one line, the world list to two
        // and the ASK line to one, so all three fine-print lines fit above the buttons.
        // #161: a third, in the same face, with no heading.
        for (pass in 0..2) {
        if (pass == 2) beside = captionBeside(w, u, floor, m) ?: break
        if (pass >= 1) {
            light = true
            m = measureLight
            room = w - 2 * u
            priceAt(menuSize(4.2f * u))
            listAt()
        }
        val listLeast = minOf(PixelFont.scaleOf(listTop), maxOf(PixelFont.scaleOf(floor), PixelFont.scaleOf(TextFit.scaled(FullFlightRules.WORLD_LIST_SIZE * u, 1f, u))))
        while (true) {
            var best = -1
            var bestFine = -1
            var step = PixelFont.scaleOf(listTop)
            while (step >= listLeast) {
                val size = if (step == PixelFont.scaleOf(listTop)) listTop else PixelFont.sizeOf(step)
                if (place(size)) {
                    val fine = PixelFont.scaleOf(l.fineSize)
                    if (fine <= step && fine > bestFine) {
                        bestFine = fine
                        best = step
                    }
                    if (l.fineSize >= minOf(fineAsked, priceSize) || fine >= step) break
                }
                step--
            }
            if (best > 0 && place(if (best == PixelFont.scaleOf(listTop)) listTop else PixelFont.sizeOf(best))) return l
            if (priceSize <= floor) break
            priceAt(maxOf(floor, PixelFont.sizeOf(maxOf(1, PixelFont.scaleOf(priceSize) - 1))))
        }
        }
        val listSize = listTop
        val list = worldLines.map { TextFit.fit(it, listSize, room, floor, m) }
        val listCount = list.sumOf { it.lines }
        // Nothing fits (narrower still than the short screens, as 854 x 480 with a side navigation bar is: #177): the
        // last try, closed up all the way, overlapping if it must.
        l.squeezed = true
        l.caption = TextFit.fit(FullFlightRules.RESTORE_CAPTION, floor, 44 * u, floor, m)
        l.captionX = w - 23 * u
        l.captionY = 19.5f * u
        l.captionPitch = TextFit.pitch(floor)
        l.headed = true
        l.headingSize = floor
        l.headingY = closedHeadingY(u, floor)
        l.list = list
        l.listPitch = close(listSize)
        l.listFirst = maxOf(l.headingY + PixelFont.scaleOf(floor), 19.5f * u + (l.caption.lines - 1) * TextFit.pitch(floor) + lh(floor) * 4 / 14) + 0.5f * u + lh(listSize) * 10 / 14
        l.fineSize = floor
        l.finePitch = close(floor)
        l.fine = separate.flatMap { TextFit.wrap(it, floor, room, 8, m) ?: listOf(it) }
        l.fineFirst = l.listFirst + (listCount - 1) * l.listPitch + lh(listSize) * 4 / 14 + 0.5f * u + lh(floor) * 10 / 14
        l.ask = askFit(floor, room, floor, true, m)!!
        val priceLow = priceLow()
        l.priceY = priceLow
        l.price = price
        l.priceSize = priceSize
        l.askLast = priceLow - priceUp - lh(priceSize) * 10 / 14 - lh(floor) * 4 / 14 - 0.6f * u
        l.askFirst = l.askLast - (l.ask.lines - 1) * close(floor)
        l.light = light
        l.room = room
        return l
    }

    /**
     * The paywall's ASK line at [size] (#31 review): one line when it fits [room], else broken only at sentence
     * ends ("A one-time purchase. Ask a grown-up first." over "No ads, no subscription."); else null, so the
     * caller tries a step smaller, or, when [last], as [TextFit.fit].
     */
    private fun askFit(size: Float, room: Float, floor: Float, last: Boolean, measure: TextMeasure = measureInked): TextFit.Fit? {
        val ask = FullFlightRules.ASK_LINE
        if (measure(ask, size) <= room) return TextFit.Fit(ask, null, size, false, false)
        val lines = TextFit.sentences(ask, size, room, 2, measure)
        if (lines != null && lines.size == 2) return TextFit.Fit(lines[0], lines[1], size, false, false)
        return if (last) TextFit.fit(ask, size, room, floor, measure) else null
    }

    /**
     * RESTORE's caption beside its button (#161): at [size], on one line or two, in the room between the title
     * (centred) and the button's left edge (34 units from the right), a unit clear of each; null when it doesn't fit.
     */
    private fun captionBeside(w: Float, u: Float, size: Float, measure: TextMeasure): TextFit.Fit? {
        val room = w - 35 * u - (w / 2 + measureInked(Text["paywall_title"], 9 * u) / 2 + u)
        val lines = TextFit.wrap(FullFlightRules.RESTORE_CAPTION, size, room, 2, measure) ?: return null
        return TextFit.Fit(lines[0], lines.getOrNull(1), size, false, false)
    }

    /**
     * The paywall's heading closed up under the title (FULL FLIGHT, baseline 15 units), at [size]: both are
     * capitals, so nothing hangs under the title's baseline but its rim.
     */
    private fun closedHeadingY(u: Float, size: Float): Float =
        15 * u + PixelFont.scaleOf(9 * u) + 0.5f * u + PixelFont.lineHeight(size) * 10 / 14

    /** The paywall as [paywallLayout] last laid it out, and what for. */
    private class PaywallLayout {
        var w = -1f
        var u = -1f
        var scale = -1f
        var height = -1f
        var worlds = -1
        var priceLine = ""
        var squeezed = false
        var caption = TextFit.Fit("", null, 0f, false, false)
        var captionX = 0f
        var captionY = 0f
        var captionPitch = 0f
        var heading = ""
        /** False (#161): no room for the heading, so it isn't drawn. */
        var headed = true
        var headingSize = 0f
        var headingY = 0f
        var list: List<TextFit.Fit> = emptyList()
        var listFirst = 0f
        var listPitch = 0f
        var fine: List<String> = emptyList()
        var fineFirst = 0f
        var fineSize = 0f
        var finePitch = 0f
        var ask = TextFit.Fit("", null, 0f, false, false)
        var askFirst = 0f
        var askLast = 0f
        var priceY = 0f
        var price: List<String> = emptyList()
        var priceSize = 0f
        /** #76: the caption, list, fine print, ASK and price lines in the narrower Regular face, [room] wide. */
        var light = false
        var room = 0f
    }
    private val paywallLaid = PaywallLayout()

    private fun paywallWorlds(menu: Menu): List<Int> {
        if (menu !== paywallFor) {
            paywallFor = menu
            paywallWorldList = menu.worlds.filter(FullFlightRules::needsFullFlight)
            paywallWorldNames = paywallWorldList.map(menu::worldName)
            paywallWorldLinesFit = emptyList()
        }
        return paywallWorldList
    }

    /** The Supporter Pack's four looks, each on its own bird, with its name (built once). */
    private val supportLooks: List<Pair<Outfit, String>> by lazy {
        SupporterRules.SKINS.map { Outfit(it.id, Cosmetics.NO_HAT.id) to it.name } +
            SupporterRules.HATS.map { Outfit(Cosmetics.DEFAULT_SKIN.id, it.id) to it.name }
    }

    /**
     * Support Byrdman: the Supporter Pack, the only real-money thing sold here. What it holds (worn
     * by four small birds), that it is looks only, that it costs real money, the local price, and
     * two equal buttons. No coins anywhere on it, no timer, no "limited" offer.
     */
    /** The licences page's "page of pages" line, made once per page shown (not every frame). */
    private var licencePageLabel = ""
    private var licencePageFor = -1
    private var licencePagesFor: List<List<String>>? = null

    /** Tests: the licences page the last frame drew (-1: none), and how many of its lines. */
    @Volatile var licencePageDrawn = -1
    @Volatile var licenceLinesDrawn = 0

    /**
     * The open-source licences (#137): the page's lines, left-aligned on a dark panel, all at one
     * size (shrunk only when the page's widest line wouldn't fit), and the page number between the
     * page buttons. Plain text: nothing on it is a link.
     */
    private fun drawLicences(c: Canvas, menu: Menu, s: Screen.Licences, w: Float, u: Float) {
        overlay(c, w)
        overlay(c, w)
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        // Clear of BACK's label (#169: a longer language's title ran into it); shrunk only when it doesn't fit there.
        fitText(c, Text["licences_title"], w / 2, 13 * u, titleRoomClearOfBack(menu, w, u), 7 * u, rimmed = true, scaled = false)
        val pages = menu.licencePages
        val page = pages.getOrNull(s.page).orEmpty()
        fill.color = Color.argb(215, 24, 20, 37)
        c.drawRoundRect(4 * u, 17 * u, w - 4 * u, 86 * u, 2 * u, 2 * u, fill)
        val left = 7 * u
        val room = w - 14 * u
        text.textSize = Licences.SIZE * u
        var widest = 0f
        for (line in page) widest = maxOf(widest, text.measureText(line))
        text.textSize = PixelFont.fit(text.textSize, widest, room)
        text.textAlign = Paint.Align.LEFT
        for ((i, line) in page.withIndex()) {
            if (line.isNotEmpty()) c.drawText(line, left, (Licences.TOP + i * Licences.PITCH) * u, text)
        }
        text.textAlign = Paint.Align.CENTER
        if (s.page != licencePageFor || pages !== licencePagesFor) {
            licencePageFor = s.page
            licencePagesFor = pages
            licencePageLabel = if (pages.isEmpty()) "" else "${s.page + 1} / ${pages.size}"
        }
        text.textSize = 4 * u
        outlined(c, licencePageLabel, w / 2, (Menu.LICENCE_BUTTONS_TOP + 6.5f) * u)
        licencePageDrawn = s.page
        licenceLinesDrawn = page.size
    }

    private fun drawSupport(c: Canvas, menu: Menu, w: Float, u: Float) {
        overlay(c, w)
        overlay(c, w)
        text.textAlign = Paint.Align.CENTER
        // Room for three lines under it on the shortest screen (#147); clear of BACK's label (#169: a longer language's
        // title ran into it), shrunk only when it doesn't fit there.
        val title = Text["support_title"]
        val titleRows = fitText(c, title, w / 2, 13 * u, titleRoomClearOfBack(menu, w, u), 9 * u, rimmed = true)
        val titleFoot = floor(13 * u + (titleRows - 1) * fitSize * TextFit.LINE_GAP / 2 + 0.5f) + below(title, titleRows) * PixelFont.scaleOf(fitSize)
        val gold = Color.rgb(255, 214, 92)
        // Three parts, each clear of the next however its lines wrap or grow (#142): what it is, under the title; the
        // four looks; and what it costs, over the buttons.
        columnText.clear()
        columnLine(Text["support_pack"], 22.5f * u, 5.5f * u, gold)
        columnLine(Text["support_contents"], 28.5f * u, 3.4f * u)
        columnLine(Text["support_looks_only"], 33.5f * u, 3.4f * u)
        drawColumn(c, w / 2, titleFoot, 39 * u, w - 8 * u)
        // The four looks, each on its own bird: as far apart as the longest name needs on one row.
        val looks = supportLooks
        val pitch = minOf(42 * u, (w - 8 * u) / looks.size)
        var foot = 56 * u
        for ((i, look) in looks.withIndex()) {
            val cx = w / 2 + (i - 1.5f) * pitch
            drawBird(c, look.first, runFrame(), cx, 50.5f * u, 8 * u)
            val name = look.second.uppercase()
            val rows = fitText(c, name, cx, 56 * u, pitch, 3 * u, rimmed = true)
            foot = maxOf(foot, floor(56 * u + (rows - 1) * fitSize * TextFit.LINE_GAP / 2 + 0.5f) + below(name, rows) * PixelFont.scaleOf(fitSize))
        }
        if (menu.supporter) {
            columnLine(Text.format("support_thanks", SupporterRules.CREDITS_THANKS), 68 * u, 3.4f * u, Color.rgb(99, 199, 77))
        } else {
            columnLine(SupporterRules.COST_LINE, 66 * u, 3.4f * u)
            columnLine(SupporterRules.priceLine(menu.supporterPrice), 75 * u, 4.2f * u, gold)
        }
        drawColumn(c, w / 2, foot, 81.5f * u, w - 8 * u)
        val note = menu.supportNote
        if (note != null) fitText(c, note, w / 2, Menu.SUPPORT_NOTE_Y * u, w - 8 * u, 3 * u, rimmed = true)
    }

    // ------------------------------------------------------------------ the daily challenge

    /** Tests (#76 review): the daily card as last drawn, in screen pixels (its width grows when a line needs it). */
    val dailyCardDrawn = RectF()

    /** The title's daily card: today's date, today's best, the streak and whether today's reward is claimed. */
    private fun drawDailyCard(c: Canvas, menu: Menu, w: Float, u: Float) {
        var card = DailyLayout.card(height)
        val pad = 1.2f * u
        val date = menu.today()
        val day = date.epochDay
        val daily = menu.progress.daily
        text.textAlign = Paint.Align.CENTER
        // #31: a stack of single lines, each fitted (never wrapped into its neighbours), spaced by their
        // drawn sizes and spread over the card. A title too wide at the floor takes two rows when they fit, else "DAILY".
        dailyRows.clear()
        dailyRows.add(Text["daily_card_title"], orange, 3.4f * u)
        dailyRows.add(DailyRecord.label(date).substringBeforeLast(' '), Color.WHITE, 3.2f * u)
        if (!menu.dailyUnlocked) {
            dailyRows.add(Text["daily_card_locked_1"], Color.WHITE, 3f * u)
            dailyRows.add(Text["daily_card_locked_2"], Color.WHITE, 3f * u)
        } else {
            val best = daily.bestOn(day)
            dailyRows.add(if (best > 0) Text.format("daily_card_best", best) else Words.NO_BEST_YET, Color.WHITE, 3f * u)
            dailyRows.add(Text.format("daily_card_streak", Counts.days(daily.streakOn(day))), Color.WHITE, 3f * u)
            // Paid, or not; a day paid under a wrong clock still says the streak needs it played.
            if (daily.claimed(day)) dailyRows.add(daily.rewardLine(day), Color.rgb(180, 180, 190), 3f * u)
            else dailyRows.add(daily.rewardLine(day), Color.rgb(254, 231, 97), 3.2f * u)
        }
        // The card is its usual height ([DailyLayout.USUAL_TOP] down) and grows upwards, to at most the
        // space it holds, when its lines need more (#31): the safe area's units can be smaller than the floor's.
        var need = layoutStack(dailyRows, card.bottom - card.top - 2 * pad, card.right - card.left - 3 * u, split = 0, short = Text["daily_card_short"], gap = DailyLayout.LINE_GAP * u)
        // #76: a line still cut short (854 x 480, where the floor is over 5 units): the card widens to the right, as
        // far as its widest line needs, up to [DailyLayout.widest].
        if (stackLines.any { it.endsWith(TextFit.ELLIPSIS) }) {
            val widest = DailyLayout.widest(height, w)
            val floor = PixelFont.atLeast(TextFit.MIN_UNITS * u)
            var wide = 0f
            for (i in dailyRows.text.indices) wide = maxOf(wide, measureAt(dailyRows.text[i], maxOf(floor, menuSize(dailyRows.size[i]))))
            card = card.copy(right = (card.left + wide + 3 * u).coerceIn(card.right, widest.right))
            need = layoutStack(dailyRows, card.bottom - card.top - 2 * pad, card.right - card.left - 3 * u, split = 0, short = Text["daily_card_short"], gap = DailyLayout.LINE_GAP * u)
        }
        val x = (card.left + card.right) / 2
        val top = (card.bottom - need - 2 * pad).coerceIn(card.top, DailyLayout.USUAL_TOP * u)
        dst.set(card.left, top, card.right, card.bottom)
        dailyCardDrawn.set(dst.left + safe.left, dst.top + safe.top, dst.right + safe.left, dst.bottom + safe.top)
        fill.color = Color.argb(215, 38, 43, 68)
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = Color.rgb(62, 39, 49)
        stroke.strokeWidth = 0.6f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        drawStackLines(c, x, top + pad, card.bottom - pad)
        text.color = Color.WHITE
    }

    /**
     * The credits line under the credits flight's results: one line at the foot when it fits ([fitText]),
     * else filled word by word into at most [THANKS_LINES] lines (at its fitted size, else the floor),
     * the last one's foot at [THANKS_FOOT] units, all of them below the buttons. Too long for that in Bold at
     * the floor (#76: the Supporter Pack's thank-you at 854 x 480): the narrower Regular, a unit from each side.
     */
    private fun drawCreditsThanks(c: Canvas, w: Float, u: Float) {
        val room = w - 8 * u
        val asked = TextFit.scaled(2.8f * u, menuScale, height / 100f)
        if (thanksFor !== creditsThanks || thanksRoom != room || thanksAsked != asked) {
            thanksFor = creditsThanks
            thanksRoom = room
            thanksAsked = asked
            val min = PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f)
            val fit = TextFit.fit(creditsThanks, asked, room, min, measureInked)
            thanksLines = null
            thanksLight = false
            if (fit.second != null || fit.cut) {
                for (s in listOf(fit.size, min)) {
                    val lines = TextFit.wrap(creditsThanks, s, room, THANKS_LINES, measureInked) ?: continue
                    thanksLines = lines
                    thanksSize = s
                    break
                }
                if (thanksLines == null) {
                    // Even so too long (the Supporter Pack's thank-you, not on sale in 1.0): its last line cut short.
                    val wide = w - 2 * u
                    val all = TextFit.wrap(creditsThanks, min, wide, 8, measureLight)
                    if (all != null) {
                        thanksLines = all.take(THANKS_LINES - 1) + TextFit.cut(all.drop(THANKS_LINES - 1).joinToString(" "), min, wide, measureLight)
                        thanksSize = min
                        thanksLight = true
                    }
                }
            }
        }
        val lines = thanksLines
        if (lines == null) {
            fitText(c, creditsThanks, w / 2, 97 * u, room, 2.8f * u, rimmed = true)
            return
        }
        text.textSize = thanksSize
        val pitch = TextFit.pitch(thanksSize)
        val last = THANKS_FOOT * u - (PixelFont.DESCENT + 1) * PixelFont.scaleOf(thanksSize)
        text.isFakeBoldText = !thanksLight
        for (i in lines.indices) outlined(c, lines[i], w / 2, last - (lines.size - 1 - i) * pitch)
        text.isFakeBoldText = true
    }

    /** Lines for [drawStack]: text, colour and asked size (before the menu text size). */
    private class Rows {
        val text = ArrayList<String>()
        val color = ArrayList<Int>()
        val size = ArrayList<Float>()
        fun clear() {
            text.clear()
            color.clear()
            size.clear()
        }
        fun add(t: String, c: Int, s: Float) {
            text += t
            color += c
            size += s
        }
    }
    private val dailyRows = Rows()

    /**
     * Lays out [rows] for [drawStackLines], in at most [room] pixels across and [high] down (#31): each one line, at its size times
     * the menu text size, stepped down whole pixel-font scales to fit [room] but never under the
     * floor. A row too wide even at the floor takes two rows (split at the space nearest the middle)
     * while the stack still fits with a font pixel between its lines: row [split] is the first to give
     * way (it becomes [short]), then the others from the bottom up (cut short with an ellipsis). The
     * device check of #31 found "Streak 0 days" and "Reward claimed" cut to "Streak 0…" and "Reward cl…"
     * on the daily card when only [split] could take two rows. Rows are spaced by the height they draw
     * (capitals and rim above the baseline, descenders and rim below) and the room left over is shared
     * between them, so no row runs into the next. Returns the height the lines take with [gap] between
     * them and above and below.
     */
    private fun layoutStack(rows: Rows, high: Float, room: Float, split: Int, short: String, gap: Float): Float {
        val min = PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f)
        val lines = stackLines
        val sizes = stackSizes
        val colors = stackColors
        lines.clear()
        sizes.clear()
        colors.clear()
        fun sized(t: String, asked: Float): Float {
            text.textSize = asked
            val wide = text.measureText(t)
            return if (wide <= room) asked else maxOf(min, PixelFont.fit(asked, wide, room))
        }
        fun fits(t: String, s: Float): Boolean {
            text.textSize = s
            return text.measureText(t) <= room
        }
        fun tall(s: Float) = (PixelFont.CAP + 1 + PixelFont.DESCENT + 1) * PixelFont.scaleOf(s).toFloat()
        val n = rows.text.size
        // Each row's one-line size, its one-line form (itself, [short] for [split], or cut short), and its two halves when it may take two rows.
        val single = arrayOfNulls<String>(n)
        val singleSize = FloatArray(n)
        val halves = arrayOfNulls<String>(2 * n)
        val halfSize = FloatArray(2 * n)
        val two = BooleanArray(n)
        for (i in 0 until n) {
            val t = rows.text[i]
            val s = sized(t, menuSize(rows.size[i]))
            if (fits(t, s)) {
                single[i] = t
                singleSize[i] = s
                continue
            }
            if (i == split) {
                single[i] = short
                singleSize[i] = sized(short, s)
            } else {
                single[i] = TextFit.cut(t, s, room) { str, sz -> text.textSize = sz; text.measureText(str) }
                singleSize[i] = s
            }
            val at = TextFit.splitAt(t)
            if (at <= 0) continue
            val a = t.substring(0, at)
            val b = t.substring(at + 1)
            val sa = sized(a, s)
            val sb = sized(b, s)
            if (fits(a, sa) && fits(b, sb)) {
                halves[2 * i] = a
                halves[2 * i + 1] = b
                halfSize[2 * i] = sa
                halfSize[2 * i + 1] = sb
                two[i] = true
            }
        }
        val pixel = PixelFont.scaleOf(min).toFloat()
        fun stackHeight(): Float {
            var total = 0f
            var count = 0
            for (i in 0 until n) {
                if (two[i]) {
                    total += tall(halfSize[2 * i]) + tall(halfSize[2 * i + 1])
                    count += 2
                } else {
                    total += tall(singleSize[i])
                    count++
                }
            }
            return total + (count + 1) * pixel
        }
        // Too tall: [split] gives way first, then the others from the bottom up.
        if (split in 0 until n && stackHeight() > high) two[split] = false
        for (i in n - 1 downTo 0) if (stackHeight() > high) two[i] = false
        for (i in 0 until n) {
            if (two[i]) {
                lines += halves[2 * i]!!; sizes += halfSize[2 * i]; colors += rows.color[i]
                lines += halves[2 * i + 1]!!; sizes += halfSize[2 * i + 1]; colors += rows.color[i]
            } else {
                lines += single[i]!!; sizes += singleSize[i]; colors += rows.color[i]
            }
        }
        var total = 0f
        for (s in sizes) total += tall(s)
        return total + (lines.size + 1) * gap
    }

    /** The lines [layoutStack] laid out, their sizes and colours. */
    private val stackLines = ArrayList<String>()
    private val stackSizes = ArrayList<Float>()
    private val stackColors = ArrayList<Int>()

    /** [layoutStack]'s lines from [top] to [bottom], centred on [x], the room left over shared between them. */
    private fun drawStackLines(c: Canvas, x: Float, top: Float, bottom: Float) {
        val lines = stackLines
        val sizes = stackSizes
        val colors = stackColors
        fun tall(s: Float) = (PixelFont.CAP + 1 + PixelFont.DESCENT + 1) * PixelFont.scaleOf(s).toFloat()
        var total = 0f
        for (s in sizes) total += tall(s)
        val gap = maxOf(0f, (bottom - top - total) / (lines.size + 1))
        var y = top + gap
        for (i in lines.indices) {
            val s = sizes[i]
            val scale = PixelFont.scaleOf(s).toFloat()
            text.textSize = s
            text.color = colors[i]
            outlined(c, lines[i], x, y + (PixelFont.CAP + 1) * scale)
            y += tall(s) + gap
        }
    }

    /**
     * A screen's [title] on baseline [y] (units, as all here but [limit]), with the small line [under] below it on
     * [underY]. That line moves down only as far as the title needs, as a bigger TEXT SIZE or a second row grows it up
     * into the title (#140, #142), and is drawn smaller where it would pass [limit] (pixels). [short] is drawn instead
     * when [under] does not fit on one row. [titleRoom]: the title's room, in pixels.
     *
     * When the small line has no room at all under the title, even at the text floor (#169: a longer language takes
     * two rows on 854 x 480), the title moves up by what is missing, and no further.
     */
    private fun titleOver(
        c: Canvas, title: String, y: Float, size: Float, under: String, underY: Float, underSize: Float, limit: Float,
        w: Float, u: Float, titleRoom: Float = w - 8 * u, short: String = under,
    ) {
        val room = w - 8 * u
        val rows = fitText(c, title, w / 2, y * u, titleRoom, size * u, draw = false)
        val half = (rows - 1) * fitSize * TextFit.LINE_GAP / 2
        val foot = floor(y * u + half + 0.5f) + below(title, rows) * PixelFont.scaleOf(fitSize)
        val line = if (fitText(c, under, 0f, 0f, room, underSize * u, draw = false) > 1) short else under
        val lineRows = fitText(c, line, 0f, 0f, room, underSize * u, draw = false)
        val fit = if (lineRows > 1) wrapped[line]?.fit else null
        val second = fit?.second
        val s = PixelFont.scaleOf(fitSize)
        // From the first row's baseline to the second's: what their letters need, when that is more than [fitText] leaves.
        val pitch = if (second == null) 0f else ((below(fit.first, 1) + above(second, 1)) * s).toFloat()
        // #169: a cedilla or an accented capital, past what English letters reach, so English rows stay as they were.
        val tall = fit != null && second != null && (below(fit.first, 1) > PixelFont.DESCENT + 1 || above(second, 1) > PixelFont.CAP + 1)
        if (tall && fit != null && second != null && pitch > fit.size * TextFit.LINE_GAP) {
            val rise = above(fit.first, 1) * s
            val lowest = floor(limit) - below(second, 1) * s - pitch
            val first = minOf(maxOf(floor(underY * u - pitch / 2 + 0.5f), ceil(foot) + rise), lowest)
            fitText(c, title, w / 2, y * u - maxOf(0f, foot - (first - rise)), titleRoom, size * u, rimmed = true)
            text.textSize = fit.size
            outlined(c, fit.first, w / 2, first)
            outlined(c, second, w / 2, first + pitch)
            if (recordFits) {
                recordFit(fit.first, measureInked(fit.first, fit.size), room, fit.size, w / 2, first)
                recordFit(second, measureInked(second, fit.size), room, fit.size, w / 2, first + pitch)
            }
            return
        }
        columnText.clear()
        columnLine(line, underY * u, underSize * u)
        var lift = 0f
        if (!placeColumn(c, foot, limit, room)) {
            val placed = fitText(c, line, 0f, 0f, room, columnSizes[0], scaled = false, draw = false)
            val top = columnCentres[0] - (placed - 1) * fitSize * TextFit.LINE_GAP / 2 - above(line, placed) * PixelFont.scaleOf(fitSize)
            lift = maxOf(0f, foot - top)
        }
        fitText(c, title, w / 2, y * u - lift, titleRoom, size * u, rimmed = true)
        drawColumn(c, w / 2, foot, limit, room)
    }

    /** The top of the daily's and the remix's big line (its score or time, 8 units on baseline 37), in pixels. */
    private fun bigLineTop(u: Float): Float = floor(37 * u + 0.5f) - (PixelFont.CAP + 1) * PixelFont.scaleOf(8 * u)

    /** The results of a daily run: score, the day's best, the streak and the reward. */
    private fun drawDailyResults(c: Canvas, menu: Menu, s: Screen.Results, w: Float, u: Float) {
        val d = s.daily!!
        overlay(c, w)
        text.textAlign = Paint.Align.CENTER
        titleOver(c, Text["daily_title"], 21f, 9f, DailyRecord.label(d.date), 27f, 3.6f, bigLineTop(u), w, u)
        text.textSize = 8 * u
        text.color = Color.rgb(254, 231, 97)
        menuLine(c, Text.format("daily_score", d.score), w / 2, 37 * u, w)
        text.color = Color.WHITE
        // Byrdman, in what he wears, jumping for joy beside the score.
        drawBird(c, menu.progress.wardrobe.outfit, "jump", w / 2 - 40 * u, 40 * u, 10 * u)
        val bestLine = when {
            d.assisted -> Text.format("daily_assisted_best", Words.ASSISTED_NO_RECORD, d.best)
            d.newBest -> Text["daily_new_best"]
            else -> Text.format("daily_best", d.best)
        }
        columnText.clear()
        columnLine(bestLine, 43 * u, 3.5f * u)
        val r = s.result
        columnLine(Words.dailyStats(r.coins, r.bigCoins, r.deaths), 48 * u, 3.5f * u)
        val streak = Text.format("daily_streak", Counts.days(d.streak))
        columnLine(
            if (d.reward > 0) Text.format("daily_reward", Counts.plusCoins(d.reward), streak) else Text.format("daily_reward_claimed", streak),
            54 * u, 3.5f * u, if (d.reward > 0) Color.rgb(254, 231, 97) else Color.rgb(200, 200, 210),
        )
        drawRunGoals(c, menu.progress.goals, w, u, 40 * u)
    }

    // ------------------------------------------------------------------ remix

    /** "worlds 1-5" or "worlds 1, 3": the worlds a course drew from, short. */
    private fun worldsLabel(worlds: List<Int>): String = when {
        worlds.size == 1 -> Text.format("remix_world", worlds[0])
        worlds == (worlds.first()..worlds.last()).toList() -> Text.format("remix_worlds_range", worlds.first(), worlds.last())
        else -> Text.format("remix_worlds_list", worlds.joinToString(", "))
    }

    /** The remix screen: the length picker (buttons), that length's best and its course, and the worlds a new course uses. */
    private fun drawRemixMenu(c: Canvas, menu: Menu, s: Screen.RemixMenu, w: Float, u: Float) {
        text.textAlign = Paint.Align.CENTER
        text.textSize = 9 * u
        titleOver(c, Text["remix_title"], 18f, 9f, Words.REMIX_BLURB, 23.5f, 3.4f, 26 * u, w, u, titleRoom = titleRoomClearOfBack(menu, w, u), short = Words.REMIX_BLURB_SHORT)
        val best = menu.progress.remix.best(s.pieces)
        columnText.clear()
        columnLine(
            if (best == null) Text.format("remix_no_best", s.pieces) else Text.format("remix_best", RemixRecord.formatMargin(best.margin), RemixRecord.format(best.ticks)),
            RemixLayout.BEST_Y * u, 5 * u, Color.rgb(254, 231, 97),
        )
        val line = if (best == null) {
            Text.format("remix_new_courses", worldsLabel(menu.remixWorlds()))
        } else {
            Text.format("remix_seed_line", best.course.seed, worldsLabel(best.course.worlds), worldsLabel(menu.remixWorlds()))
        }
        columnLine(line, RemixLayout.WORLDS_Y * u, 3.4f * u)
        // Between the length picker and the play buttons, together: a long line wraps on the smallest screen (#142).
        drawColumn(c, w / 2, 36 * u, 60 * u, w - 8 * u)
    }

    /** A finished remix: its time, the best for its length, its seed and worlds. */
    private fun drawRemixResults(c: Canvas, menu: Menu, s: Screen.Results, w: Float, u: Float) {
        val o = s.remix!!
        overlay(c, w)
        text.textAlign = Paint.Align.CENTER
        titleOver(c, Text.format("remix_clear_title", o.course.pieces), 21f, 9f, Text.format("remix_clear_line", o.course.seed, worldsLabel(o.course.worlds), RemixRecord.format(o.par)), 27f, 3.6f, bigLineTop(u), w, u)
        text.textSize = 8 * u
        text.color = Color.rgb(254, 231, 97)
        menuLine(c, Text.format("remix_time", RemixRecord.format(o.ticks), RemixRecord.formatMargin(o.margin)), w / 2, 37 * u, w)
        text.color = Color.WHITE
        drawBird(c, menu.progress.wardrobe.outfit, "jump", w / 2 - 40 * u, 40 * u, 10 * u)
        val bestLine = when {
            o.assisted -> Words.ASSISTED_NO_RECORD + (o.best?.let { Text.format("remix_assisted_best", RemixRecord.formatMargin(it.margin)) } ?: "")
            o.newBest -> Text.format("remix_new_best", o.course.pieces)
            o.best != null -> Text.format("remix_best_line", RemixRecord.formatMargin(o.best!!.margin), RemixRecord.format(o.best!!.ticks))
            else -> Words.NO_BEST_YET
        }
        columnText.clear()
        columnLine(bestLine, 43 * u, 3.5f * u)
        val r = s.result
        columnLine(Words.remixStats(r.score, r.coins, r.heartsLost, r.deaths), 48 * u, 3.5f * u)
        drawRunGoals(c, menu.progress.goals, w, u, 40 * u)
    }

    // ------------------------------------------------------------------ goals (coins, missions, achievements, stats)

    /** A coin and the wallet's coins, from ([x], baseline [y]) to the right (LEFT) or ending there (RIGHT). */
    private fun drawWallet(c: Canvas, coins: Int, x: Float, y: Float, u: Float, align: Paint.Align) {
        val icon = 5 * u
        text.textSize = 4.5f * u
        text.textAlign = Paint.Align.LEFT
        val label = "$coins"
        val wide = icon + u + text.measureText(label)
        val left = if (align == Paint.Align.LEFT) x else x - wide
        hudIcon(c, TileArt.item(EntityKind.COIN), left, y - icon + 0.6f * u, icon)
        outlined(c, label, left + icon + u, y)
        text.textAlign = Paint.Align.CENTER
    }

    /** Tests: the last results screen drawn was the game's finale (THE END and the credits). */
    @Volatile var finaleDrawn = false
        private set

    /** How many of a run's [goalsOf] completed goals [drawRunGoals] last had room to show. */
    private var goalsShown = 0
    private var goalsOf = -1

    /**
     * The results screen's goal lines, coins banked and what was completed this run, under the lines already in the
     * column ([columnLine]): all of them are drawn together, between [first] and [last] (pixels), so none runs into
     * another or a button at any TEXT SIZE (#140). Goals with no room even at the text floor are counted in
     * "+N more", as those past the second are. [moreInHeader]: that count goes on the wallet line, not at the foot.
     */
    private fun drawRunGoals(c: Canvas, goals: Goals, w: Float, u: Float, first: Float, last: Float = RESULTS_BUTTONS * u, moreInHeader: Boolean = false) {
        val run = goals.lastRun
        val room = w - 8 * u
        val above = columnText.size
        val header = run.header(goals.wallet)
        val most = minOf(2, run.completed.size)
        // Last frame's answer first: when it is still the placed column, nothing is worked out again. (Under a daily's
        // or a remix's title, whose line is a column of its own, it is placed each frame: two columns, one kept.)
        var shown = if (run.completed.size == goalsOf) minOf(goalsShown, most) else most
        var sure = shown == most
        while (true) {
            while (columnText.size > above) columnText.removeAt(columnText.lastIndex)
            val more = run.completed.size - shown
            columnLine(if (moreInHeader && more > 0) Text.format("run_goals_more_header", header, more) else header, GoalsLayout.RUN_HEADER_Y * u, GoalsLayout.RUN_HEADER_SIZE * u)
            for (i in 0 until shown) columnLine(run.completed[i], (65.5f + i * 4.5f) * u, 3f * u)
            if (!sure) {
                sure = true
                if (columnPlaced(first, last, room)) break
                shown = most // something changed: from the top
                continue
            }
            if (placeColumn(c, first, last, room) || shown == 0) break
            shown--
        }
        goalsOf = run.completed.size
        goalsShown = shown
        drawColumn(c, w / 2, first, last, room)
        text.textSize = GoalsLayout.RESULTS_FOOTER_SIZE * u
        // Toasts keep clear of this line (GoalsLayout.resultsFooter, issue #94).
        if (!moreInHeader && run.completed.size > shown) menuLine(c, Text.format("run_goals_more", run.completed.size - shown), w / 2, GoalsLayout.RESULTS_FOOTER_Y * u, w)
    }

    /**
     * Where a toast [wide] pixels across goes now: clear of the menu's buttons and, while playing, of
     * the start card and a ride prompt the last game frame drew (tests check the wiring).
     */
    fun toastBox(menu: Menu, w: Float, wide: Float, playing: Boolean, minW: Float = 0f): Button {
        val ready = readyOnScreen?.takeIf { playing }
        return GoalsLayout.toastBox(GoalsLayout.toastAvoids(menu, w, height, ready, ridePromptOnScreen?.takeIf { playing }), w, height, wide, playing, minW)
    }

    /** A banner near the top for a moment: mission done, achievement, coins banked. */
    private fun drawToast(c: Canvas, menu: Menu, w: Float, u: Float, playing: Boolean) {
        val message = menu.progress.goals.toast ?: return
        text.textSize = menuSize(3.6f * u)
        text.textAlign = Paint.Align.CENTER
        val asked = text.textSize
        val measured = text.measureText(message)
        val toastW = minOf(measured + 6 * u, w - 8 * u)
        val box = toastBox(menu, w, toastW, playing, GoalsLayout.toastMinWidth(asked, measured, u))
        // The box can come back narrower than asked (#106): the text is fitted to the box it got.
        text.textSize = GoalsLayout.toastTextSize(asked, measured, toastW, box, u)
        dst.set(box.left, box.top, box.right, box.bottom)
        fill.color = Color.argb(225, 38, 43, 68)
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = Color.rgb(254, 174, 52)
        stroke.strokeWidth = 0.5f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        c.drawText(message, dst.centerX(), dst.centerY() + text.textSize * 0.35f, text)
    }

    /**
     * A shop card's price, centred on [cx] with its baseline at [baseline]: a coin and the number when
     * the wallet can pay it, a lock and the number when it can't (#145: a shape, not a dimmer number,
     * which also kept it under 4.5:1, #147).
     */
    private fun drawPrice(c: Canvas, price: Int, affordable: Boolean, cx: Float, baseline: Float, u: Float) =
        drawPrice(c, "$price", affordable, cx, baseline, u)

    /** [drawPrice] for a price already written out as [label]. */
    private fun drawPrice(c: Canvas, label: String, affordable: Boolean, cx: Float, baseline: Float, u: Float) {
        text.textSize = menuSize(3f * u)
        val icon = 3.2f * u
        val wide = icon + 0.6f * u + text.measureText(label)
        val left = cx - wide / 2
        val sprite = if (Cues.priceIcon(affordable) == Cues.PRICE_COIN) TileArt.item(EntityKind.COIN) else 28
        hudIcon(c, sprite, left, baseline - icon + 0.4f * u, icon)
        text.textAlign = Paint.Align.LEFT
        c.drawText(label, left + icon + 0.6f * u, baseline, text)
        text.textAlign = Paint.Align.CENTER
    }

    /** [Bobbing.CRACKS] over the tile whose top-left is world ([x], [top]): a crumbling tile's still cue (#208). */
    private fun crumbleCracks(c: Canvas, x: Float, top: Float) {
        val t = Config.TILE
        val k = com.jaypetez.byrdman.art.Bobbing.CRACKS
        stroke.color = Color.rgb(40, 24, 20)
        stroke.strokeWidth = 1.2f * scale
        var i = 0
        while (i < k.size) {
            c.drawLine(sx(x + k[i] * t), sy(top - k[i + 1] * t), sx(x + k[i + 2] * t), sy(top - k[i + 3] * t), stroke)
            i += 4
        }
    }

    /**
     * Draws [label] centred (or as [text]'s alignment says) on baseline [y], asked at [size] pixels:
     * made bigger by the player's text size in the menus ([menuScale], #146), shrunk to fit [room]
     * pixels across but never below [TextFit.MIN_UNITS], and wrapped onto two lines about [y] (or
     * cut short) when even that won't fit ([TextFit.fit]). [rimmed]: with the dark rim. Widths are
     * measured with fake bold's extra ink ([TextFit.inked], #289). A wrapped line takes about
     * [size] more height than one line: a caller with a short box (a tag) lays its words out
     * itself ([com.jaypetez.byrdman.ui.LockedTag]), or stacks lines with [fitBlock].
     *
     * Returns how many rows it took (1 or 2), and leaves the size it drew at in [fitSize]. With [draw]
     * false it only works that out ([fitBlock] places lines by it, #16).
     */
    private fun fitText(
        c: Canvas, label: String, x: Float, y: Float, room: Float, size: Float,
        rimmed: Boolean = false, scaled: Boolean = true, draw: Boolean = true,
    ): Int {
        val min = PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f)
        // [scaled] false: the caller already sized it for the menu text size (it is still kept over the floor).
        val asked = if (scaled) TextFit.scaled(size, menuScale, height / 100f) else maxOf(size, min)
        text.textSize = asked
        val wide = TextFit.inked(text.measureText(label), asked)
        if (wide <= room || room <= 0f) {
            fitSize = asked
            if (!draw) return 1
            if (recordFits) recordFit(label, wide, room, asked, x, y, rimmed)
            if (rimmed) outlined(c, label, x, y) else c.drawText(label, x, y, text)
            return 1
        }
        if (draw && recordShrunk && shrunk.size < 64) shrunk += label
        var one = TextFit.size(asked, wide, room, min)
        text.textSize = one
        var oneWide = TextFit.inked(text.measureText(label), one)
        // Text width isn't quite in proportion to its size (hinting): one more step closes the gap.
        if (oneWide > room && one > min) {
            one = TextFit.size(one, oneWide, room, min)
            text.textSize = one
            oneWide = TextFit.inked(text.measureText(label), one)
        }
        // Above the floor a shrunk line always stays one line; only at the floor does it wrap.
        if (one > min || oneWide <= room * 1.001f) {
            fitSize = one
            if (!draw) return 1
            if (recordFits) recordFit(label, oneWide, room, one, x, y, rimmed)
            if (rimmed) outlined(c, label, x, y) else c.drawText(label, x, y, text)
            return 1
        }
        // Too long at the floor: two lines (worked out once per text, size and room; no frame allocates).
        val known = wrapped[label]
        val fit = if (known != null && known.size == asked && known.room == room) known.fit else {
            val f = TextFit.fit(label, asked, room, min, measureInked)
            if (wrapped.size > 64) wrapped.clear()
            wrapped[label] = Wrapped(asked, room, f)
            f
        }
        text.textSize = fit.size
        fitSize = fit.size
        if (!draw) return fit.lines
        val gap = if (fit.second == null) 0f else fit.size * TextFit.LINE_GAP / 2
        for (i in 0 until fit.lines) {
            val line = if (i == 0) fit.first else fit.second!!
            val ly = y - gap + i * 2 * gap
            if (recordFits) recordFit(line, TextFit.inked(text.measureText(line), fit.size), room, fit.size, x, ly, rimmed)
            if (rimmed) outlined(c, line, x, ly) else c.drawText(line, x, ly, text)
        }
        return fit.lines
    }

    /**
     * The smallest ring (radius, units) the power-up preview draws (#16 review). Below it the preview has no
     * ring: the selected card under it still shows one. Only the magnet at 854 x 480 is below it (its four
     * rows of details leave a 2.3 px ring at most), and the rocket too at 854 x 456 and shorter (#189); every other preview keeps a ring.
     */
    private val PREVIEW_RING_MIN = 1.5f

    /** The height (units) under a power-up's pips for its details, down to a unit above the card's bottom. */
    private val UPGRADE_DETAILS = 11f

    /** The power-up preview's blurb cut short to one row (#169), and the text, size and room it was cut for. */
    private var cutBlurb = ""
    private var cutBlurbFrom: String? = null
    private var cutBlurbSize = -1f
    private var cutBlurbRoom = -1f

    /** Tests: the power-up preview's ring radius the last frame drew, in pixels (0: none, under [PREVIEW_RING_MIN]). */
    @Volatile var previewRing = 0f
        private set

    /** The size [fitText] last drew (or would draw) at, in pixels. */
    private var fitSize = 0f

    /**
     * Where to centre a line that [fitText] wraps to [rows] rows at [size] so its last row's baseline is
     * [last] (#16): a wrapped line's rows sit half a row either side of the y it is given.
     */
    private fun wrapCentre(last: Float, rows: Int, size: Float) = last - (rows - 1) * size * TextFit.LINE_GAP / 2

    /** That line's first row's baseline: what is above it moves up by the rows under it. */
    private fun wrapFirst(last: Float, rows: Int, size: Float) = last - (rows - 1) * size * TextFit.LINE_GAP

    /**
     * The baseline for a line at [size] that sits over a line at [belowSize] whose first row's baseline is
     * [below]: [want], or higher when only that keeps the upper line's descenders and rim clear of the lower
     * line's capitals and rim (#16: at 854 x 480 the pixel font's 25 px floor is taller than a 4 unit pitch).
     * Given the upper line [upper] (drawn in [upperRows] rows) and the lower line [lower] ([lowerRows] rows), the
     * upper's last row's letters and the lower's first row's are measured too (#169: an accented capital stands over
     * a capital's height, a cedilla under the baseline); in English no letter passes a capital or a descender, so the
     * gap is as it was.
     */
    private fun clearAbove(
        want: Float, size: Float, below: Float, belowSize: Float,
        upper: String = "", upperRows: Int = 1, lower: String = "", lowerRows: Int = 1,
    ): Float {
        val face = PixelFont.faceOf(text)
        val rise = maxOf(PixelFont.CAP, PixelFont.above(face, lower, 0, firstRowEnd(lower, lowerRows))) + 1
        val drop = maxOf(PixelFont.DESCENT, PixelFont.below(face, upper, lastRowStart(upper, upperRows), upper.length)) + 1
        return minOf(want, below - rise * PixelFont.scaleOf(belowSize) - drop * PixelFont.scaleOf(size))
    }

    /** Where the first row of [label] drawn in [rows] rows by [fitText] ends (split at [TextFit.splitAt]; uncut). */
    private fun firstRowEnd(label: String, rows: Int): Int {
        val at = TextFit.splitAt(label)
        return if (rows == 1 || at < 0) label.length else at
    }

    /** Where the last row of [label] drawn in [rows] rows by [fitText] starts (uncut). */
    private fun lastRowStart(label: String, rows: Int): Int {
        val at = TextFit.splitAt(label)
        return if (rows == 1 || at < 0) 0 else at + 1
    }

    /**
     * The baseline for line [upper] (at [size]) over line [lower] (at [lowerSize], its baseline at [below]): [want], or
     * higher when only that keeps [upper]'s ink clear of [lower]'s, measured from the letters drawn (#169). The fixed
     * pitches above assume capitals end at [PixelFont.CAP] and names have no descenders: in a longer language an accent
     * over a capital and a cedilla under one reach past them. English, which fits them, never moves.
     */
    private fun inkClear(want: Float, upper: String, size: Float, lower: String, lowerSize: Float, below: Float, lowerRimmed: Boolean = false): Float =
        minOf(want, floor(below + 0.5f) - inkAbove(lower, lowerSize, lowerRimmed) - inkBelow(upper, size) - 1f)

    /** How far [s]'s ink reaches above its baseline at [size], in pixels, with the rim when [rimmed] (#169). */
    private fun inkAbove(s: String, size: Float, rimmed: Boolean = false): Float =
        ((PixelFont.above(PixelFont.faceOf(text), s) + if (rimmed) 1 else 0) * PixelFont.scaleOf(size)).toFloat()

    /** How far [s]'s ink reaches below its baseline at [size], in pixels, as [inkAbove]. */
    private fun inkBelow(s: String, size: Float, rimmed: Boolean = false): Float =
        ((PixelFont.below(PixelFont.faceOf(text), s) + if (rimmed) 1 else 0) * PixelFont.scaleOf(size)).toFloat()

    /**
     * Row [row] (0: the first) of [label] as the [fitText] just before laid it out in [rows] rows: call it before
     * another [fitText], which may clear what it keeps.
     */
    private fun fitRow(label: String, rows: Int, row: Int): String {
        if (rows < 2) return label
        val f = wrapped[label]?.fit ?: return label
        return if (row == 0) f.first else f.second ?: f.first
    }

    /**
     * Two lines of text, [first] (asked at [firstSize] in [firstColor]) over [second] ([secondSize],
     * [secondColor]), centred as one block on [cy] and kept within [room] high: each takes as many
     * rows as it wraps to, a row [TextFit.LINE_GAP] of its size, and two single lines are spread to
     * [pitch] apart when that fits. Laid out at fixed baselines, two lines that both wrapped drew
     * over each other, and a wrapped hint ran off its card (#16, the contrast audit at 854 x 480).
     * A block taller than [room] (a big TEXT SIZE over a wrapped line) shrinks what is above the
     * [TextFit.MIN_UNITS] floor just enough to fit; at the floor it can shrink no further.
     */
    private fun fitBlock(
        c: Canvas, x: Float, cy: Float, width: Float, room: Float, pitch: Float,
        first: String, firstSize: Float, firstColor: Int, second: String, secondSize: Float, secondColor: Int,
        rimmed: Boolean = false,
    ) {
        var rowsA = fitText(c, first, x, 0f, width, firstSize, draw = false)
        var sizeA = fitSize
        var rowsB = fitText(c, second, x, 0f, width, secondSize, draw = false)
        var sizeB = fitSize
        var tight = (rowsA * sizeA + rowsB * sizeB) * TextFit.LINE_GAP
        var scaled = true
        if (tight > room) {
            // Height is linear in each size: the floor's share is fixed, the rest shrinks by k.
            val min = PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f)
            val fixed = (rowsA + rowsB) * min * TextFit.LINE_GAP
            val give = (rowsA * (sizeA - min) + rowsB * (sizeB - min)) * TextFit.LINE_GAP
            val k = if (give > 0f) ((room - fixed) / give).coerceIn(0f, 1f) else 1f
            val askA = min + (sizeA - min) * k
            val askB = min + (sizeB - min) * k
            scaled = false
            rowsA = fitText(c, first, x, 0f, width, askA, scaled = false, draw = false)
            sizeA = fitSize
            rowsB = fitText(c, second, x, 0f, width, askB, scaled = false, draw = false)
            sizeB = fitSize
            tight = (rowsA * sizeA + rowsB * sizeB) * TextFit.LINE_GAP
        }
        val rowA = sizeA * TextFit.LINE_GAP
        val rowB = sizeB * TextFit.LINE_GAP
        // Single lines keep the spacing they always had (never closer than their rows); wrapped ones close up to rows.
        val spread = if (rowsA == 1 && rowsB == 1 && pitch * 2 <= room) maxOf(pitch * 2, tight) else tight
        val stretch = spread / tight
        val top = cy - spread / 2
        // A line's baseline sits about 0.35 of its size below its middle.
        val midA = top + rowsA * rowA * stretch / 2
        val midB = top + rowsA * rowA * stretch + rowsB * rowB * stretch / 2
        text.color = firstColor
        fitText(c, first, x, midA + sizeA * 0.35f, width, if (scaled) firstSize else sizeA, rimmed, scaled)
        text.color = secondColor
        fitText(c, second, x, midB + sizeB * 0.35f, width, if (scaled) secondSize else sizeB, rimmed, scaled)
    }

    /**
     * The grown-up check's explanation (#31 review): at the menu text size on baseline 24 units, and on two
     * lines rather than one shrunk back a step ([TextFit.fitTwo]), so a bigger TEXT SIZE really is bigger.
     * The two lines sit between the title (baseline 14 units) and the question's capitals (36 units); when
     * they can't, it is one line as [fitText] draws it. Worked out once per text, size and room.
     */
    private fun drawGateWhy(c: Canvas, why: String, question: String, w: Float, u: Float) {
        val asked = menuSize(3.6f * u)
        val room = w - 8 * u
        if (why != gateWhyText || asked != gateWhyAsked || room != gateWhyRoom || question != gateWhyQuestion) {
            gateWhyText = why
            gateWhyAsked = asked
            gateWhyRoom = room
            gateWhyQuestion = question
            val min = PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f)
            val face = PixelFont.faceOf(text)
            // The title is capitals: nothing under its baseline but the rim.
            val titleFoot = 14 * u + PixelFont.scaleOf(9 * u)
            val questionTop = 36 * u - (maxOf(PixelFont.CAP, PixelFont.above(face, question)) + 1) * PixelFont.scaleOf(7 * u)
            // Two rows [f] between the title and the question: true (and [gateWhyY] set) when they fit there.
            // #169: the letters measured, so an accented capital (over a capital's height) or a cedilla (under the
            // baseline) keeps clear too; in English no letter passes a capital or a descender, so all is as it was.
            fun place(f: TextFit.Fit): Boolean {
                val second = f.second ?: return false
                val s = PixelFont.scaleOf(f.size)
                val rise = (maxOf(PixelFont.CAP, PixelFont.above(face, f.first)) + 1) * s
                val drop = (maxOf(PixelFont.DESCENT, PixelFont.below(face, second)) + 1) * s
                val pitch = gateWhyPitch(f)
                val top = titleFoot + 0.5f * u + rise
                val bottom = questionTop - 0.5f * u - drop - pitch
                gateWhyY = maxOf(24 * u - pitch / 2, top)
                return gateWhyY <= bottom
            }
            val asTwo = TextFit.fitTwo(why, asked, room, min, measureInked)
            var f: TextFit.Fit? = if (asTwo.second != null && !place(asTwo)) null else asTwo
            if (f == null) {
                // What [fitText] would draw instead (one line, or two about 24 units). #171 review: where those two rows
                // would run into the title or the question (a longer language), they go between them, a step smaller
                // at a time while they don't fit, down to the floor. Never cut: that is [fitText]'s last resort.
                val fb = TextFit.fit(why, asked, room, min, measureInked)
                val second = fb.second
                if (second != null && !fb.cut) {
                    val s0 = PixelFont.scaleOf(fb.size)
                    val gap = fb.size * TextFit.LINE_GAP / 2
                    val clashes = 24 * u - gap - (maxOf(PixelFont.CAP, PixelFont.above(face, fb.first)) + 1) * s0 < titleFoot ||
                        24 * u + gap + (maxOf(PixelFont.DESCENT, PixelFont.below(face, second)) + 1) * s0 > questionTop
                    var size = fb.size
                    while (clashes) {
                        val two = TextFit.Fit(fb.first, second, size, true, false)
                        if (measureInked(fb.first, size) <= room && measureInked(second, size) <= room && place(two)) {
                            f = two
                            break
                        }
                        if (PixelFont.scaleOf(size) <= PixelFont.scaleOf(min)) break
                        size = PixelFont.sizeOf(PixelFont.scaleOf(size) - 1)
                    }
                }
            }
            gateWhyFit = f
        }
        val f = gateWhyFit
        if (f == null || f.second == null) {
            fitText(c, why, w / 2, 24 * u, room, 3.6f * u, rimmed = true)
            return
        }
        text.textSize = f.size
        val pitch = gateWhyPitch(f)
        outlined(c, f.first, w / 2, gateWhyY)
        outlined(c, f.second, w / 2, gateWhyY + pitch)
        if (recordFits) {
            recordFit(f.first, TextFit.inked(text.measureText(f.first), f.size), room, f.size, w / 2, gateWhyY)
            recordFit(f.second, TextFit.inked(text.measureText(f.second), f.size), room, f.size, w / 2, gateWhyY + pitch)
        }
    }
    private var gateWhyText: String? = null
    private var gateWhyQuestion: String? = null

    /**
     * From the grown-up check's explanation's first baseline to its second: [TextFit.pitch], or more when the first
     * row's descenders and the second's accents need it (#169); in English never more.
     */
    private fun gateWhyPitch(f: TextFit.Fit): Float {
        val face = PixelFont.faceOf(text)
        val s = PixelFont.scaleOf(f.size)
        val inked = (maxOf(PixelFont.DESCENT, PixelFont.below(face, f.first)) + 1 + maxOf(PixelFont.CAP, PixelFont.above(face, f.second ?: "")) + 1) * s
        return maxOf(TextFit.pitch(f.size), inked.toFloat())
    }
    private var gateWhyAsked = -1f
    private var gateWhyRoom = -1f
    private var gateWhyFit: TextFit.Fit? = null
    private var gateWhyY = 0f

    /** A wrapped line's fit, kept while its size and room stay the same. */
    private class Wrapped(val size: Float, val room: Float, val fit: TextFit.Fit)
    private val wrapped = HashMap<String, Wrapped>()

    /**
     * The menus' text size (#146): [textScale] while a menu screen is drawn, 1 in play. Set by
     * [drawMenu]; [fitText] and [menuSize] read it.
     */
    private var menuScale = 1f

    /** The player's TEXT SIZE ([com.jaypetez.byrdman.ui.TextSize.scale]); set from the settings. */
    @Volatile var textScale = 1f

    /** A menu line's size [size] pixels made bigger by the player's text size, never under [TextFit.MIN_UNITS] (#146). */
    private fun menuSize(size: Float): Float = TextFit.scaled(size, menuScale, height / 100f)

    /**
     * A plain line on the menus' backdrop at [text]'s size (#146, #147): rimmed dark so it reads at
     * 4.5:1 over any sky, made bigger by the player's text size, and fitted to the screen ([w]
     * wide, centred on [x]) less 4 units each side. [text]'s size is put back afterwards: [fitText]
     * leaves it at the size it drew (scaled or shrunk), and the next line must not grow from that.
     */
    private fun menuLine(c: Canvas, s: String, x: Float, y: Float, w: Float) {
        val asked = text.textSize
        fitText(c, s, x, y, w - 8 * height / 100f, asked, rimmed = true)
        text.textSize = asked
    }

    /** Tests only (#146): while on, every line [fitText] draws is recorded in [fits] (up to 400). */
    @Volatile var recordFits = false

    /**
     * A drawn line: its text, width and room in pixels, its size in units of the height, and its
     * box on the canvas (left, top, right, bottom in pixels: its ink's top and bottom in the pixel font, with the rim).
     */
    data class DrawnLine(
        val text: String, val width: Float, val room: Float, val units: Float,
        val left: Float, val top: Float, val right: Float, val bottom: Float,
        /** Drawn in the Bold face (the menus'); false: the narrower Regular (#31). */
        val bold: Boolean = true,
    )
    val fits = ArrayList<DrawnLine>()

    private fun recordFit(label: String, wide: Float, room: Float, size: Float, x: Float, y: Float, rimmed: Boolean = true) {
        if (fits.size >= 400) return
        val left = when (text.textAlign) {
            Paint.Align.LEFT -> x
            Paint.Align.RIGHT -> x - wide
            else -> x - wide / 2
        }
        // Top and bottom from the pixel font's ink box (#31), as the JVM's text log has them: capitals with no
        // descenders end at their rim, not a fifth of the size below the baseline. A [rimmed] line ([outlined])
        // is measured with the rim's paint, so its box takes in the dark rim's font pixel all round.
        var top = y - size * 0.72f
        var bottom = y + size * 0.2f
        val paint = if (rimmed) rim else text
        val was = paint.textSize
        paint.textSize = size
        if (rimmed) {
            rim.textAlign = text.textAlign
            rim.isFakeBoldText = text.isFakeBoldText
        }
        if (fitChars.size < label.length) fitChars = CharArray(label.length * 2)
        label.toCharArray(fitChars, 0, 0, label.length)
        if (PixelFont.box(fitChars, 0, label.length, x, y, paint, fitBox)) {
            top = fitBox[1]
            bottom = fitBox[3]
        }
        paint.textSize = was
        fits += DrawnLine(label, wide, room, size / (height / 100f), left, top, left + wide, bottom, text.isFakeBoldText)
    }

    private val fitBox = FloatArray(4)
    private var fitChars = CharArray(128)

    private fun card(c: Canvas, b: Button, u: Float, color: Int) {
        dst.set(b.left, b.top, b.right, b.bottom)
        fill.color = color
        c.drawRoundRect(dst, 2 * u, 2 * u, fill)
        stroke.color = Color.rgb(62, 39, 49)
        stroke.strokeWidth = 0.6f * u
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
    }

    /** The dashes of a greyed button's edge (#145), made once per unit size. */
    private var dashes: com.jaypetez.byrdman.draw.DashPathEffect? = null
    private var dashesFor = 0f

    /** The edge [o] round [dst] (a button or card), [u] pixels a unit: dashed, thick and light, or the usual (#145). */
    private fun edge(c: Canvas, u: Float, o: Cues.Outline) {
        stroke.color = if (o.light) SELECTED_EDGE_COLOR else Color.rgb(62, 39, 49)
        stroke.strokeWidth = o.width * u
        if (o.dashed) {
            if (dashes == null || dashesFor != u) {
                dashes = com.jaypetez.byrdman.draw.DashPathEffect(floatArrayOf(1.6f * u, 1.1f * u), 0f)
                dashesFor = u
            }
            stroke.pathEffect = dashes
        }
        c.drawRoundRect(dst, 2 * u, 2 * u, stroke)
        stroke.pathEffect = null
    }

    /**
     * A selected card (#145): a thick light edge and a tick in its top right corner, so the choice
     * shows by shape, not only by the card's warmer brown. [selectedCardsDrawn] counts them (tests).
     */
    private fun selectedCard(c: Canvas, b: Button, u: Float) {
        dst.set(b.left, b.top, b.right, b.bottom)
        edge(c, u, Cues.outline(enabled = true, selected = true))
        tick(c, b.right - 1.2f * u, b.top + 1.2f * u, minOf((b.bottom - b.top) * Cues.TICK_SHARE, Cues.TICK_MAX * u))
        selectedThisFrame++
    }

    /** A tick in a light disc, its top-right corner at ([right], [top]), [size] across. */
    private fun tick(c: Canvas, right: Float, top: Float, size: Float) {
        val r = size / 2
        val cx = right - r
        val cy = top + r
        fill.color = SELECTED_EDGE_COLOR
        c.drawCircle(cx, cy, r, fill)
        stroke.color = Color.rgb(38, 43, 68)
        stroke.strokeWidth = size * 0.16f
        stroke.strokeCap = Paint.Cap.ROUND
        c.drawLine(cx - r * 0.5f, cy, cx - r * 0.1f, cy + r * 0.4f, stroke)
        c.drawLine(cx - r * 0.1f, cy + r * 0.4f, cx + r * 0.55f, cy - r * 0.45f, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
    }

    private var selectedThisFrame = 0

    /** Tests (#145): how many cards the last menu frame drew as selected (edge and tick). */
    @Volatile var selectedCardsDrawn = 0
        private set

    private fun drawGoals(c: Canvas, menu: Menu, s: Screen.Goals, w: Float, u: Float) {
        overlay(c, w)
        val goals = menu.progress.goals
        text.textSize = 9 * u
        menuLine(c, Text["goals_title"], w / 2, 14 * u, w)
        drawWallet(c, goals.wallet, w - 4 * u, 13 * u, u, Paint.Align.RIGHT)
        val cells = GoalsLayout.cells(s.tab, w, height, s.page)
        when (s.tab) {
            "missions" -> for ((i, b) in cells.withIndex()) {
                val m = goals.missions[i]
                card(c, b, u, Color.argb(215, 62, 39, 49))
                val pad = 3 * u
                // The progress bar, with the count above its right end.
                val barTop = b.bottom - 6 * u
                dst.set(b.left + pad, barTop, b.right - pad, barTop + 3 * u)
                fill.color = Color.argb(200, 24, 20, 37)
                c.drawRoundRect(dst, 1.5f * u, 1.5f * u, fill)
                val f = m.progress.toFloat() / m.goal
                if (f > 0f) {
                    dst.right = dst.left + (dst.right - dst.left) * f.coerceIn(0f, 1f)
                    fill.color = Color.rgb(99, 199, 77)
                    c.drawRoundRect(dst, 1.5f * u, 1.5f * u, fill)
                }
                val once = m.def.kind.singleRun
                val (short, rest) = GoalsLayout.missionParts(m.text, once)
                missionText(c, b, m.text, if (once) ONE_RUN else MANY_RUNS, short, listOf(rest), "+${m.reward}", "${m.progress} / ${m.goal}", u)
                text.textAlign = Paint.Align.CENTER
            }
            "event" -> drawEventMissions(c, menu, cells, u)
            "achievements" -> {
                // A page of 8 badges, grouped by world (issue #133), and the pager under them.
                for (b in cells) drawBadge(c, menu, b, u)
                text.color = Color.WHITE
                fitText(c, GoalsLayout.pagerLabel(s.page), w / 2, GoalsLayout.PAGER_LABEL_Y * u, 30 * u, GoalsLayout.PAGER_LABEL_SIZE * u, rimmed = true)
            }
            "stats" -> for ((i, b) in cells.withIndex()) {
                val st = Stat.entries[i]
                card(c, b, u, if (i % 2 == 0) Color.argb(200, 62, 39, 49) else Color.argb(160, 62, 39, 49))
                val y = b.bottom - (b.bottom - b.top) * 0.28f
                val v = goals[st]
                val value = if (st == Stat.TICKS) playTime(v) else "$v"
                // The label takes the row up to the value, not a fixed 60% (#16: "Coins collected" wrapped at the
                // 25 px floor over the next row, beside a one-digit value).
                val valueRoom = (b.right - b.left) * 0.35f
                fitText(c, value, b.right - 2 * u, y, valueRoom, 3.4f * u, draw = false)
                text.textSize = fitSize
                val valueWide = minOf(valueRoom, TextFit.inked(text.measureText(value), fitSize))
                val labelRoom = maxOf((b.right - b.left) * 0.6f, b.right - b.left - 6 * u - valueWide)
                text.textAlign = Paint.Align.LEFT
                statLabel(c, st.label, b, y, labelRoom, u)
                text.textAlign = Paint.Align.RIGHT
                fitText(c, value, b.right - 2 * u, y, valueRoom, 3.4f * u)
                text.textAlign = Paint.Align.CENTER
            }
        }
        text.textAlign = Paint.Align.CENTER
    }

    /** How a stats label is drawn ([statLabel]): its text (cut short or not), size and whether it is scaled; and what for. */
    private class StatFit(
        val room: Float, val top: Float, val bottom: Float, val y: Float, val scale: Float, val tall: Float,
        val text: String, val size: Float, val scaled: Boolean,
    )
    private val statFits = HashMap<String, StatFit>()

    /**
     * A stats row's [label], left on row [b] at baseline [y] in [room] pixels (#169): as [fitText] draws it while it
     * is one row of plain ink (a capital and a descender: every English label) or its ink stays in its row (the row
     * and half the gap to each neighbour); else a step smaller; and at the floor, where even two rows would run into
     * the next row (854 x 480's rows are a line tall), one row cut short. Worked out once per label, room and size.
     */
    private fun statLabel(c: Canvas, label: String, b: Button, y: Float, room: Float, u: Float) {
        val top = b.top - GoalsLayout.STAT_GAP * u / 2
        val bottom = b.bottom + GoalsLayout.STAT_GAP * u / 2
        val known = statFits[label]
        val f = if (known != null && known.room == room && known.top == top && known.bottom == bottom && known.y == y &&
            known.scale == menuScale && known.tall == height) known else fitStatLabel(c, label, y, room, top, bottom, u).also { statFits[label] = it }
        fitText(c, f.text, b.left + 2 * u, y, room, f.size, scaled = f.scaled)
    }

    private fun fitStatLabel(c: Canvas, label: String, y: Float, room: Float, top: Float, bottom: Float, u: Float): StatFit {
        val min = PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f)
        val face = PixelFont.faceOf(text)
        // English letters reach no further than a capital and a descender: such a line, on one row, draws as it always did.
        val plain = PixelFont.lineAbove(face, label) == PixelFont.CAP && PixelFont.lineBelow(face, label) == PixelFont.DESCENT
        var size = 3.4f * u
        var scaled = true
        while (true) {
            val rows = fitText(c, label, 0f, y, room, size, scaled = scaled, draw = false)
            val drawn = fitSize
            val fits = if (rows == 1) {
                plain || inkWithin(label, y, drawn, top, bottom)
            } else {
                // Two rows half a row either side of [y], as [fitText] wraps them.
                val f = TextFit.fit(label, if (scaled) TextFit.scaled(size, menuScale, height / 100f) else maxOf(size, min), room, min, measureInked)
                val half = f.size * TextFit.LINE_GAP / 2
                inkWithin(f.first, y - half, f.size, top, bottom) && inkWithin(f.second ?: "", y + half, f.size, top, bottom)
            }
            if (fits) return StatFit(room, top, bottom, y, menuScale, height, label, size, scaled)
            if (PixelFont.scaleOf(drawn) <= PixelFont.scaleOf(min)) break
            size = PixelFont.sizeOf(PixelFont.scaleOf(drawn) - 1)
            scaled = false
        }
        return StatFit(room, top, bottom, y, menuScale, height, TextFit.cut(label, min, room, measureInked), min, false)
    }

    /** Whether [s] at [size] on baseline [y], in [text]'s face and with no rim, keeps its ink between [top] and [bottom]. */
    private fun inkWithin(s: String, y: Float, size: Float, top: Float, bottom: Float): Boolean {
        val face = PixelFont.faceOf(text)
        val base = floor(y + 0.5f)
        val k = PixelFont.scaleOf(size)
        return base - PixelFont.lineAbove(face, s) * k >= top && base + PixelFont.lineBelow(face, s) * k <= bottom
    }

    /** Each badge card laid out ([GoalsLayout.badgeCard]), and the card size, text scale and tag it was laid out for. */
    private val badgeCards = arrayOfNulls<GoalsLayout.BadgeCard>(Goals.ACHIEVEMENTS.size)
    private val badgeCardsKey = FloatArray(Goals.ACHIEVEMENTS.size * 5)

    /** Tests (#76): by each badge's index in [Goals.ACHIEVEMENTS], the description lines it drew last (-1: never drawn). */
    val badgeLinesDrawn = IntArray(Goals.ACHIEVEMENTS.size) { -1 }

    /**
     * One badge card [b] ("achievement:<index>"), its lines stacked by [GoalsLayout.badgeCard] (issue #133, #31):
     * the name, the description over as many lines as it takes, the LOCKED tag in its own strip (a
     * badge of a world that needs Full Flight, without it: listed, never hidden, issue #167), and
     * the reward.
     */
    private fun drawBadge(c: Canvas, menu: Menu, b: Button, u: Float) {
        val i = b.id.substringAfter(':').toIntOrNull() ?: return
        val a = Goals.ACHIEVEMENTS.getOrNull(i) ?: return
        val got = menu.progress.goals.unlocked(i)
        card(c, b, u, if (got) Color.rgb(247, 118, 34) else Color.argb(170, 90, 84, 96))
        val cx = (b.left + b.right) / 2
        val room = b.right - b.left - 2 * u
        val tagged = GoalsLayout.badgeTag(a.id, menu.fullFlight) != null
        text.color = Color.WHITE
        // Full white and rimmed (#147): the text reads on the orange of an earned badge and on the grey
        // of one still to earn; which is which shows by shape (#145): a tick, or a lock.
        if (got) {
            dst.set(b.left, b.top, b.right, b.bottom)
            tick(c, b.right - 1.2f * u, b.top + 1.2f * u, minOf((b.bottom - b.top) * Cues.TICK_SHARE, Cues.TICK_MAX * u))
        }
        if (!got && !tagged) { // a tagged badge has its lock on the LOCKED strip
            pixel.alpha = 150
            // Not earned yet: a small lock in the bottom-left corner, beside the short reward line,
            // so the name has the card's whole width.
            hudIcon(c, 28, b.left + u, b.bottom - 5 * u, 4 * u)
            pixel.alpha = 255
        }
        // #31: the name, the description, the tag and the reward stacked down the card, every line whole
        // and clear of the next (worked out once per badge, card size, text size, tag and earned: the
        // reward line, DONE or not, is formatted here once, not every frame).
        val k = 5 * i
        var card = badgeCards[i]
        val tagKey = if (tagged) 1f else 0f
        val gotKey = if (got) 1f else 0f
        if (card == null || badgeCardsKey[k] != b.right - b.left || badgeCardsKey[k + 1] != b.bottom - b.top || badgeCardsKey[k + 2] != menuScale || badgeCardsKey[k + 3] != tagKey || badgeCardsKey[k + 4] != gotKey) {
            card = GoalsLayout.badgeCard(
                Button("badge", 0f, 0f, b.right - b.left, b.bottom - b.top, enabled = false), u, menuScale,
                a.name.uppercase(), a.text, if (tagged) FullFlightRules.BADGE_TAG else null, FullFlightRules.achievementReward(a.reward, got), measureInked, measureLight,
            )
            badgeCards[i] = card
            badgeCardsKey[k] = b.right - b.left
            badgeCardsKey[k + 1] = b.bottom - b.top
            badgeCardsKey[k + 2] = menuScale
            badgeCardsKey[k + 3] = tagKey
            badgeCardsKey[k + 4] = gotKey
        }
        badgeLinesDrawn[i] = card.lines.size
        // Laid out on a card at (0, 0): moved to this one.
        val dy = b.top
        text.isFakeBoldText = card.nameBold
        for (n in card.nameLines.indices) fitText(c, card.nameLines[n], cx, dy + card.nameBaseline + card.nameDrops[n], room, card.nameSize, rimmed = true, scaled = false)
        text.isFakeBoldText = card.bold
        for (n in card.lines.indices) fitText(c, card.lines[n], cx, dy + card.baseline + card.drops[n], room, card.size, rimmed = true, scaled = false)
        text.isFakeBoldText = true
        val t = card.tag
        if (t != null) {
            dst.set(b.left + t.left, dy + t.top, b.left + t.right, dy + t.bottom)
            fill.color = Color.rgb(62, 39, 49)
            c.drawRoundRect(dst, 1.2f * u, 1.2f * u, fill)
            val lock = (t.bottom - t.top) * GoalsLayout.TAG_LOCK
            if (!card.tagWords) {
                // #76: no room for the word beside the reward (854 x 480): the strip holds its lock alone.
                hudIcon(c, 28, b.left + (t.left + t.right) / 2 - lock / 2, dy + (t.top + t.bottom) / 2 - lock / 2, lock)
            } else {
            text.color = Color.rgb(255, 214, 92)
            text.textSize = card.tagSize
            val words = text.measureText(FullFlightRules.BADGE_TAG)
            val tagRoom = t.right - t.left - lock - GoalsLayout.TAG_LOCK_GAP * u - 2 * GoalsLayout.TAG_SIDE * u
            val wide = minOf(words, tagRoom)
            // The lock and the words centred in the strip.
            val left = b.left + (t.left + t.right) / 2 - (lock + GoalsLayout.TAG_LOCK_GAP * u + wide) / 2
            hudIcon(c, 28, left, dy + (t.top + t.bottom) / 2 - lock / 2, lock)
            text.textAlign = Paint.Align.LEFT
            fitText(c, FullFlightRules.BADGE_TAG, left + lock + GoalsLayout.TAG_LOCK_GAP * u, dy + card.tagBaseline, tagRoom, card.tagSize, scaled = false)
            text.textAlign = Paint.Align.CENTER
            text.color = Color.WHITE
            }
        }
        fitText(c, card.reward, b.left + card.rewardX, dy + card.rewardBaseline, room, card.rewardSize, rimmed = true, scaled = false)
    }

    /** The event calendar's rows as [layoutCalendar] set them, the heading's one or two first, and the size all are drawn at. */
    private var calendarRows: List<String> = emptyList()
    private var calendarSize = 0f

    /** How much taller [calendarRows] are, all told, than a [PixelFont.lineHeight] each (#169: accents; 0 for English). */
    private var calendarExtra = 0f

    // What they were worked out for: kept until one of these changes, so a frame allocates nothing.
    private var calendarFor: SeasonEvent? = null
    private var calendarRoom = 0f
    private var calendarWidest = 0f
    private var calendarTall = 0f

    /** The room across that [calendarRows] were set in: the panel's usual, or more ([layoutCalendar]). */
    private var calendarAcross = 0f
    private var calendarScale = 0f
    private var calendarDay = Long.MIN_VALUE

    /** [rows] stacked at [size] in [text]'s face, each as tall as its ink with the rim (#169). */
    private fun rowsTall(rows: List<String>, size: Float): Float {
        val face = PixelFont.faceOf(text)
        var sum = 0f
        for (r in rows) sum += PixelFont.lineHeight(face, r, size)
        return sum
    }

    /**
     * Sets the event calendar (#117) in a panel [room] across and [tall] high: an event a row, the heading on one
     * row or two, all at the biggest size where every row fits across and the rows fit under each other, from 4
     * units (made bigger by the player's text size) down to the text floor. Each row is as tall as its own ink.
     *
     * Where the floor can't hold them so, but could with the heading on one row, the panel is up to [widest] across
     * (#189: 854 x 480 less its status bar left the last event out).
     *
     * When even that can't hold them (#169: a longer language on 854 x 480), an event too wide for a row takes
     * two, its name over its dates; and when the panel can't hold every event so, it lists the ones to come from
     * [day] (an epoch day: the one on, else the next), as many as it holds. The first always fits: at the floor the
     * heading and an event take two rows each at most, under half the panel at any height.
     */
    private fun layoutCalendar(on: SeasonEvent?, room: Float, widest: Float, tall: Float, u: Float, day: Long) {
        if (calendarRows.isNotEmpty() && on == calendarFor && room == calendarRoom && widest == calendarWidest && tall == calendarTall && menuScale == calendarScale && day == calendarDay) return
        calendarFor = on
        calendarRoom = room
        calendarWidest = widest
        calendarAcross = room
        calendarTall = tall
        calendarScale = menuScale
        calendarDay = day
        val lines = Words.eventCalendar(on)
        val events = lines.drop(1)
        val floor = PixelFont.scaleOf(PixelFont.atLeast(TextFit.MIN_UNITS * height / 100f))
        var scale = maxOf(floor, PixelFont.scaleOf(menuSize(4f * u)))
        while (true) {
            val size = PixelFont.sizeOf(scale)
            // Never smaller than [size]: it wraps instead.
            val heading = TextFit.fit(lines[0], size, room, size, measureInked)
            calendarRows = listOfNotNull(heading.first, heading.second) + events
            calendarSize = size
            val fits = !heading.cut && events.all { measureInked(it, size) <= room } && rowsTall(calendarRows, size) <= tall
            if (fits) {
                calendarExtra = rowsTall(calendarRows, size) - calendarRows.size * PixelFont.lineHeight(size)
                return
            }
            if (scale <= floor) break
            scale--
        }
        val size = PixelFont.sizeOf(floor)
        if (lines.all { measureInked(it, size) <= widest } && rowsTall(lines, size) <= tall) {
            calendarRows = lines
            calendarSize = size
            calendarAcross = widest
            calendarExtra = rowsTall(lines, size) - lines.size * PixelFont.lineHeight(size)
            return
        }
        val heading = TextFit.fit(lines[0], size, room, size, measureInked)
        val head = listOfNotNull(heading.first, heading.second)
        val order = SeasonEvent.CALENDAR
        // An event's row, or its two: the name over the dates, each cut short if even that is too wide.
        fun entry(i: Int): List<String> =
            if (measureInked(events[i], size) <= room) listOf(events[i])
            else listOf(TextFit.cut(order[i].title, size, room, measureInked), TextFit.cut(order[i].dates, size, room, measureInked))
        var rows = head + order.indices.flatMap(::entry)
        if (rowsTall(rows, size) > tall) {
            val today = MonthDay.from(Dates.ofEpochDay(day))
            // The one on, else the next to start: after the year's last start, January's first.
            val from = if (on != null) order.indexOf(on) else order.indexOfFirst { it.start > today }.coerceAtLeast(0)
            rows = head
            for (k in order.indices) {
                val more = rows + entry((from + k) % order.size)
                if (rowsTall(more, size) > tall) break
                rows = more
            }
        }
        calendarRows = rows
        calendarSize = size
        calendarExtra = rowsTall(rows, size) - rows.size * PixelFont.lineHeight(size)
    }

    /** The Goals screen's event tab: the event's three missions, or, between events, when they come. */
    private fun drawEventMissions(c: Canvas, menu: Menu, cells: List<Button>, u: Float) {
        val key = menu.eventNow()
        val events = menu.progress.events
        val pad = 3 * u
        // Between events, or for a free player (no missions or rewards shown): the event and the
        // calendar, as one plain text panel, not three cards that look like missions (#200).
        if (key == null || !menu.eventMissionsShown) {
            if (cells.isEmpty()) return
            val first = cells.first()
            val last = cells.last()
            val tall = last.bottom - first.top
            // As wide as the mission cards, or the screen less its margins where the rows need it (#189).
            val across = first.right - first.left
            val widest = across + 2 * maxOf(0f, first.left - 4 * u)
            layoutCalendar(key?.event, across - 2 * pad, widest - 2 * pad, tall, u, menu.eventDay)
            val room = calendarAcross
            val mid = (first.left + first.right) / 2
            dst.set(mid - room / 2 - pad, first.top, mid + room / 2 + pad, last.bottom)
            if (room == across - 2 * pad) dst.set(first.left, first.top, first.right, last.bottom)
            eventCalendarPanel.set(dst.left, dst.top, dst.right, dst.bottom)
            fill.color = Color.argb(150, 24, 20, 37)
            c.drawRoundRect(dst, 2 * u, 2 * u, fill)
            // The room the rows leave, shared out evenly: a [step] a row, and each row as much taller as its ink is (#169).
            val step = (tall - calendarExtra) / calendarRows.size
            val face = PixelFont.faceOf(text)
            val lineTall = PixelFont.lineHeight(calendarSize)
            var below = 0f
            for ((i, row) in calendarRows.withIndex()) {
                // Each row's ink (capitals, descenders and the rim) in the middle of its share of the panel.
                val rise = (step - lineTall) / 2 + (PixelFont.lineAbove(face, row) + 1) * PixelFont.scaleOf(calendarSize)
                fitText(c, row, (first.left + first.right) / 2, first.top + step * i + (below + rise), room, calendarSize, rimmed = true, scaled = false)
                below += PixelFont.lineHeight(face, row, calendarSize) - lineTall
            }
            eventCalendarDrawn = true
            return
        }
        eventCalendarDrawn = false
        for ((i, b) in cells.withIndex()) {
            card(c, b, u, Color.argb(215, 58, 42, 85))
            val m = key.event.missions[i]
            val progress = events.progress(key, i)
            val barTop = b.bottom - 6 * u
            dst.set(b.left + pad, barTop, b.right - pad, barTop + 3 * u)
            fill.color = Color.argb(200, 24, 20, 37)
            c.drawRoundRect(dst, 1.5f * u, 1.5f * u, fill)
            val f = progress.toFloat() / m.goal
            if (f > 0f) {
                dst.right = dst.left + (dst.right - dst.left) * f.coerceIn(0f, 1f)
                fill.color = Color.rgb(99, 199, 77)
                c.drawRoundRect(dst, 1.5f * u, 1.5f * u, fill)
            }
            val hat = Cosmetics.hat(key.event.hat)?.name ?: key.event.hat
            // The third card's note also says what all three earn; on a narrow card, only that.
            val notes = when {
                i < 2 -> MANY_RUNS
                events.hasHat(key.event.hat) -> listOf(Text.format("event_hat_yours_long", MANY_RUNS[0], hat), Text.format("event_hat_yours", hat))
                else -> listOf(Text.format("event_hat_earn_long", MANY_RUNS[0], hat), Text.format("event_hat_earn", hat), Text.format("event_hat_earn_short", hat))
            }
            val goal = m.text(m.goal)
            missionText(c, b, Text.format("event_mission", key.event.title, goal), notes, goal, notes, "+${m.reward}", "$progress / ${m.goal}", u)
        }
        text.textAlign = Paint.Align.CENTER
    }

    // ------------------------------------------------------------------ shop (skins and hats)

    /** The menu's running bird: two frames, still with reduced motion (the menu clock stops). */
    private fun runFrame() = if ((menuScroll / 8).toInt() % 2 == 0) "run1" else "run2"

    /**
     * Byrdman in [outfit], [frame], [wide] pixels across (16 art pixels), centred on [cx] with his
     * feet on [bottom]. A hat makes him taller upwards, never moves his feet.
     */
    private fun drawBird(c: Canvas, outfit: Outfit, frame: String, cx: Float, bottom: Float, wide: Float, bird: Bird = Bird.STANDARD) {
        val bmp = byrdman(outfit, bird).getValue(frame)
        // [wide] is the bird (16 art pixels); a hat that sticks out at the sides widens the frame evenly.
        val px = wide / 16f
        dst.set(cx - bmp.width * px / 2, bottom - bmp.height * px, cx + bmp.width * px / 2, bottom)
        c.drawBitmap(bmp, null, dst, pixel)
    }

    /** What Byrdman would wear with [item]: it, plus what is on from the other shelf. */
    private fun tryOn(menu: Menu, item: ShopItem): Outfit {
        val worn = menu.progress.wardrobe.outfit
        return if (item.kind == ShopKind.SKIN) worn.copy(skin = item.id) else worn.copy(hat = item.id)
    }

    private fun ringOf(u: Upgrade) = when (u) {
        Upgrade.MAGNET -> PowerRings.Ring.MAGNET
        Upgrade.MEGA -> PowerRings.Ring.MEGA
        Upgrade.ROCKET -> PowerRings.Ring.ROCKET
    }

    /** "5.0 s" for [ticks]. */
    private fun seconds(ticks: Int) = Text.format("upgrade_seconds", Formats.oneDecimal(ticks / Config.TICKS_PER_SECOND.toFloat()))

    /** A row of [PowerUps.MAX_LEVEL] level pips centred on [cx], [level] of them lit. */
    private fun levelPips(c: Canvas, level: Int, cx: Float, cy: Float, size: Float) {
        val gap = size * 0.5f
        val total = PowerUps.MAX_LEVEL * size + (PowerUps.MAX_LEVEL - 1) * gap
        for (i in 0 until PowerUps.MAX_LEVEL) {
            val x = cx - total / 2 + i * (size + gap)
            dst.set(x, cy - size / 2, x + size, cy + size / 2)
            fill.color = if (i < level) PowerRings.Ring.MEGA.color else Color.argb(90, 255, 255, 255)
            c.drawRoundRect(dst, size * 0.25f, size * 0.25f, fill)
        }
    }

    /**
     * The shop's power-up shelf: each power-up's ring, its level pips and what the next level
     * costs, in coins (earned in play only: nothing here is for sale for money). The preview says
     * how long it lasts now and after the next level.
     */
    private fun drawUpgrades(c: Canvas, menu: Menu, s: Screen.Shop, w: Float, u: Float) {
        val upgrades = menu.progress.upgrades
        val p = ShopLayout.preview(w, height)
        val chosen = Upgrade.of(s.item.id) ?: Upgrade.MAGNET
        card(c, p, u, Color.argb(215, 62, 39, 49))
        val cx = (p.left + p.right) / 2
        val room = p.right - p.left - 4 * u
        val level = upgrades.level(chosen)
        val now = seconds(chosen.ticksAt(level))
        val line = if (upgrades.maxed(chosen)) Text.format("upgrade_lasts_max", now) else Text.format("upgrade_lasts", now, seconds(chosen.ticksAt(level + 1)))
        // The magnet's two lines go as one block under the pips, a unit from each side so they wrap
        // less (#16). At the smallest size both wrap: four rows, taller than the 11 units under the
        // pips, so the ring, name, blurb and pips move up by what is over (the ring shrinks by half
        // of it). At fixed baselines the two lines drew over each other.
        val reach = if (chosen == Upgrade.MAGNET) {
            Words.magnetReach(chosen.reachAt(level), if (upgrades.maxed(chosen)) null else chosen.reachAt(level + 1))
        } else {
            null
        }
        val wide = p.right - p.left - 2 * u
        var lift = 0f
        var single = true
        if (reach != null) {
            val rowsA = fitText(c, line, cx, 0f, wide, 3.2f * u, draw = false)
            val sizeA = fitSize
            val rowsB = fitText(c, reach, cx, 0f, wide, 3.2f * u, draw = false)
            val sizeB = fitSize
            val tight = (rowsA * sizeA + rowsB * sizeB) * TextFit.LINE_GAP
            // Two single lines no taller than their old 4 unit pitch keep their old baselines.
            single = rowsA == 1 && rowsB == 1 && tight <= 8 * u
            lift = maxOf(0f, tight - UPGRADE_DETAILS * u)
        }
        text.textAlign = Paint.Align.CENTER
        // Every power-up's lines from the details up (#16: at 854 x 480 the floor wrapped MEGA's and the
        // rocket's blurb and "Lasts ..." line, and at fixed baselines they drew over the name and the pips).
        // The details' line wraps downward to the card's foot; the pips, blurb and name sit at their old
        // places or higher, just clear of what is under them, and the ring's foot moves up with the name
        // (it shrinks, its top staying put). Only single lines whose old pitch clears stay put: a blurb or
        // "Lasts ..." line that wraps moves what is above it on any screen (MEGA's blurb wraps even at 1080
        // pixels), and the floor's rows push the magnet's name up at a big TEXT SIZE.
        var pipsY = p.top + 32.5f * u - lift
        var lineRows = 1
        var lineSize = 0f
        var lineFirst = p.top + 37.5f * u
        if (reach == null) {
            lineRows = fitText(c, line, cx, 0f, room, 3.2f * u, draw = false)
            lineSize = fitSize
            val maxLast = p.bottom - 1 * u - (PixelFont.DESCENT + 1) * PixelFont.scaleOf(lineSize)
            val last = lineFirst + (lineRows - 1) * lineSize * TextFit.LINE_GAP
            if (last > maxLast) lineFirst -= last - maxLast
            pipsY = minOf(pipsY, lineFirst - (PixelFont.CAP + 1 + 1) * PixelFont.scaleOf(lineSize) - 1.3f * u)
        }
        var blurb = chosen.blurb
        var blurbRows = fitText(c, blurb, cx, 0f, room, 3.2f * u, draw = false)
        val blurbSize = fitSize
        val blurbLast = minOf(p.top + 28.5f * u - lift, pipsY - 1.3f * u - (PixelFont.DESCENT + 1 + 1) * PixelFont.scaleOf(blurbSize))
        val label = chosen.label.uppercase()
        val nameRows = fitText(c, label, cx, 0f, room, 4.6f * u, draw = false)
        val nameSize = fitSize
        var nameLast = clearAbove(p.top + 24 * u - lift, nameSize, wrapFirst(blurbLast, blurbRows, blurbSize), blurbSize)
        var blurbCut = false
        // #169: a name pushed up into the tabs has the blurb cut short to one row instead: in a longer language the
        // magnet's at 854 x 480 (its details take four rows, its name and blurb two each), and in English the magnet's on
        // screens 417 to 464 px tall, where its blurb wraps at the text floor and the name would reach the tabs.
        val nameTop = wrapFirst(nameLast, nameRows, nameSize)
        if (blurbRows > 1 && floor(nameTop + 0.5f) - inkAbove(fitRow(label, nameRows, 0), nameSize) < ShopLayout.TABS_BOTTOM * u) {
            // Worked out once per text, size and room (no frame allocates).
            if (blurb != cutBlurbFrom || blurbSize != cutBlurbSize || room != cutBlurbRoom) {
                cutBlurbFrom = blurb
                cutBlurbSize = blurbSize
                cutBlurbRoom = room
                cutBlurb = TextFit.cut(blurb, blurbSize, room, measureInked)
            }
            blurb = cutBlurb
            blurbRows = 1
            blurbCut = true
            nameLast = clearAbove(p.top + 24 * u - lift, nameSize, blurbLast, blurbSize)
        }
        val shift = (p.top + 24 * u - lift) - wrapFirst(nameLast, nameRows, nameSize)
        val ringR = 8 * u - lift / 2 - shift / 2
        previewRing = if (ringR >= PREVIEW_RING_MIN * u) ringR else 0f
        if (previewRing > 0f) drawRing(c, ringOf(chosen), cx, p.top + 11 * u - lift / 2 - shift / 2, ringR, 1f)
        fitText(c, label, cx, wrapCentre(nameLast, nameRows, nameSize), room, 4.6f * u)
        // A cut blurb is drawn at the size it was cut for.
        fitText(c, blurb, cx, wrapCentre(blurbLast, blurbRows, blurbSize), room, if (blurbCut) blurbSize else 3.2f * u, scaled = !blurbCut)
        levelPips(c, level, cx, pipsY, 2.6f * u)
        if (reach != null) {
            // Single lines keep their old baselines (37.5 and 41.5); wrapped ones fill the room under the pips.
            val cy = if (single) p.top + 38.4f * u else p.top + (34.5f + UPGRADE_DETAILS / 2) * u - lift / 2
            fitBlock(c, cx, cy, wide, UPGRADE_DETAILS * u + lift, 4f * u, line, 3.2f * u, Color.WHITE, reach, 3.2f * u, Color.WHITE)
        } else {
            fitText(c, line, cx, lineFirst + (lineRows - 1) * lineSize * TextFit.LINE_GAP / 2, room, 3.2f * u)
        }
        for (b in ShopLayout.items(s.tab, w, height)) {
            val up = Upgrade.of(b.id.removePrefix("item:")) ?: continue
            val selected = up == chosen
            card(c, b, u, if (selected) Color.argb(235, 120, 72, 60) else Color.argb(190, 62, 39, 49))
            if (selected) selectedCard(c, b, u)
            val bw = b.right - b.left
            val bcx = (b.left + b.right) / 2
            // The ring sits on its label (issue #101), not at the card's top. A label that wraps takes its rows
            // upward, and the ring moves up (and shrinks to stay on the card) with it (#16: at 854 x 480
            // "ROCKET BURST" wrapped over its ring and its pips).
            val label = up.label.uppercase()
            val labelY = ShopLayout.labelBaseline(b, height, power = true)
            val rows = fitText(c, label, bcx, 0f, bw - 2 * u, ShopLayout.LABEL_SIZE * u, draw = false)
            val labelSize = fitSize
            val ringFoot = ShopLayout.artBottom(b, height, power = true) - (labelY - wrapFirst(labelY, rows, labelSize))
            var r = minOf(bw * 0.22f, 7f * u, (b.bottom - b.top) * 0.22f)
            if (rows > 1) r = maxOf(0f, minOf(r, (ringFoot - b.top - 1 * u) / 2))
            drawRing(c, ringOf(up), bcx, ringFoot - r, r, 1f)
            fitText(c, label, bcx, wrapCentre(labelY, rows, labelSize), bw - 2 * u, ShopLayout.LABEL_SIZE * u)
            levelPips(c, upgrades.level(up), bcx, b.bottom - 6 * u, 2f * u)
            val price = upgrades.nextPrice(up)
            if (price == null) {
                text.color = Color.rgb(99, 199, 77)
                fitText(c, Text["upgrade_max"], bcx, b.bottom - 1.6f * u, bw - 2 * u, 3f * u)
                text.color = Color.WHITE
            } else {
                // A coin and the next level's price, dimmed when the wallet can't pay it.
                drawPrice(c, price, upgrades.canBuy(up, menu.progress.goals), bcx, b.bottom - 1.6f * u, u)
            }
        }
    }

    private fun drawShop(c: Canvas, menu: Menu, s: Screen.Shop, w: Float, u: Float) {
        overlay(c, w)
        val wardrobe = menu.progress.wardrobe
        text.textSize = 9 * u
        menuLine(c, Text["shop_title"], w / 2, 14 * u, w)
        drawWallet(c, menu.progress.goals.wallet, w - 4 * u, 13 * u, u, Paint.Align.RIGHT)
        if (s.kind == ShopKind.POWER) {
            drawUpgrades(c, menu, s, w, u)
            return
        }

        // The preview: the bird wearing the item looked at, big, with its name and state.
        val p = ShopLayout.preview(w, height)
        val item = s.item
        card(c, p, u, Color.argb(215, 62, 39, 49))
        val cx = (p.left + p.right) / 2
        val room = p.right - p.left - 4 * u
        val state = when {
            wardrobe.isEquipped(item) -> Words.WEARING_LINE
            wardrobe.owns(item) -> Text["owned_line"]
            item.supporter -> Text["shop_supporter_line"]
            item.event != null -> Text.format("shop_event_line", item.event!!.title)
            item.featherTier > 0 -> Words.featherPreview(item.featherTier)
            else -> Counts.coins(item.price)
        }
        // The name over the state, each on its baseline; one that wraps moves what is above it up by its
        // rows (#16: at 854 x 480 both wrap at the 25 px floor and drew over each other), the bird too.
        val itemName = item.name.uppercase()
        val stateRows = fitText(c, state, cx, 0f, room, 3.6f * u, draw = false)
        val stateSize = fitSize
        val stateTop = fitRow(state, stateRows, 0)
        val nameRows = fitText(c, itemName, cx, 0f, room, 5 * u, draw = false)
        val nameSize = fitSize
        val stateFirst = wrapFirst(p.top + 43 * u, stateRows, stateSize)
        val nameLast = inkClear(
            clearAbove(p.top + 37 * u, nameSize, stateFirst, stateSize),
            fitRow(itemName, nameRows, nameRows - 1), nameSize, stateTop, stateSize, stateFirst,
        )
        val nameFirst = wrapFirst(nameLast, nameRows, nameSize)
        drawBird(c, tryOn(menu, item), runFrame(), cx, nameFirst - 7 * u, 16 * u)
        fitText(c, itemName, cx, wrapCentre(nameLast, nameRows, nameSize), room, 5 * u)
        fitText(c, state, cx, wrapCentre(p.top + 43 * u, stateRows, stateSize), room, 3.6f * u)

        // The grid: every item, worn by a small bird, with its price or whether it is owned or on.
        for (b in ShopLayout.items(s.tab, w, height, menu.shelf(s.kind), s.page)) {
            val it = s.kind.item(b.id.removePrefix("item:")) ?: continue
            val selected = it.id == item.id
            card(c, b, u, if (selected) Color.argb(235, 120, 72, 60) else Color.argb(190, 62, 39, 49))
            if (selected) selectedCard(c, b, u)
            val bw = b.right - b.left
            val bcx = (b.left + b.right) / 2
            // The name sits clear of the tag under it, and the bird clear of the name (#31 review: at a bigger
            // TEXT SIZE the whole-step text is taller than the card's fixed gaps): capitals, so the name ends at its
            // rim. Both move up only when they must.
            val labelSize = menuSize(ShopLayout.LABEL_SIZE * u)
            val tag = when {
                wardrobe.isEquipped(it) -> Words.WEARING
                // A Supporter Pack item (shown only once owned): a thank-you tag, never a price.
                it.supporter -> Text["shop_tag_supporter"]
                wardrobe.owns(it) -> Text["owned_tag"]
                // An event hat: earned by its event's missions, never for coins.
                it.event != null -> it.event!!.title.uppercase()
                // A feather hat: earned by its colour's feathers, never for coins (#168: named by colour).
                it.featherTier > 0 -> Words.featherTag(it.featherTier)
                // A coin and the price.
                else -> null
            }
            val name = it.name.uppercase()
            // A tag or name that wraps takes its rows upward, moving what is above it up (#16: at 854 x 480 the 25 px
            // floor wraps "WINTER HOLIDAYS" and "SKY QUILL CAP", and fixed baselines drew them over each other).
            val tagFoot = b.bottom - 1.6f * u
            val tagRows = if (tag != null) fitText(c, tag, bcx, 0f, bw - 2 * u, 3f * u, draw = false) else 1
            val tagSize = fitSize
            // What the name sits over (#169): the tag's first row, or the price's number (the coin beside it is lower).
            val priceLabel = if (tag == null) "${it.price}" else ""
            val under = if (tag != null) fitRow(tag, tagRows, 0) else priceLabel
            val underSize = if (tag != null) tagSize else menuSize(3f * u)
            val tagTop = wrapFirst(tagFoot, tagRows, tagSize) - PixelFont.lineHeight(menuSize(3f * u)) * 10 / 14
            val nameRows = fitText(c, name, bcx, 0f, bw - 2 * u, ShopLayout.LABEL_SIZE * u, draw = false)
            val nameSize = fitSize
            val labelY = inkClear(
                minOf(ShopLayout.labelBaseline(b, height, power = false), tagTop - PixelFont.scaleOf(labelSize)),
                fitRow(name, nameRows, nameRows - 1), nameSize, under, underSize, wrapFirst(tagFoot, tagRows, tagSize),
                lowerRimmed = tag != null && wardrobe.isEquipped(it),
            )
            val nameTop = wrapFirst(labelY, nameRows, nameSize)
            val artBottom = minOf(
                ShopLayout.artBottom(b, height, power = false),
                nameTop - PixelFont.lineHeight(labelSize) * 10 / 14,
                floor(nameTop + 0.5f) - inkAbove(fitRow(name, nameRows, 0), nameSize),
            )
            // Shorter cards (a third row, when the Supporter Pack adds its items) get a smaller bird.
            val birdW = maxOf(0f, minOf(bw * 0.42f, 9.5f * u, artBottom - b.top - 1 * u))
            drawBird(c, tryOn(menu, it), "run1", bcx, artBottom, birdW)
            fitText(c, name, bcx, wrapCentre(labelY, nameRows, nameSize), bw - 2 * u, ShopLayout.LABEL_SIZE * u)
            val tagY = wrapCentre(tagFoot, tagRows, tagSize)
            when {
                tag == null -> {
                    // A coin and the price, centred; dimmed when the wallet can't pay it.
                    drawPrice(c, priceLabel, wardrobe.canBuy(it, menu.progress.goals), bcx, tagFoot, u)
                }
                wardrobe.isEquipped(it) -> {
                    text.color = Color.rgb(99, 199, 77)
                    // Rimmed (#16): green on the selected card was 3.4:1.
                    fitText(c, tag, bcx, tagY, bw - 2 * u, 3f * u, rimmed = true)
                    text.color = Color.WHITE
                }
                else -> fitText(c, tag, bcx, tagY, bw - 2 * u, 3f * u)
            }
        }
    }

    /**
     * The shop's birds page (batch 32): the bird looked at, big, in what he wears, with its name,
     * what it does and its state; a card per bird with its price (earned coins only) or whether it
     * is owned or chosen; and a line that ranked runs use the standard bird.
     */
    private fun drawBirds(c: Canvas, menu: Menu, s: Screen.Birds, w: Float, u: Float) {
        overlay(c, w)
        val birds = menu.progress.birds
        val outfit = menu.progress.wardrobe.outfit
        text.textSize = 9 * u
        menuLine(c, Text["birds_title"], w / 2, 14 * u, w)
        drawWallet(c, menu.progress.goals.wallet, w - 4 * u, 13 * u, u, Paint.Align.RIGHT)
        fitText(c, Text["birds_blurb"], w / 2, 27 * u, w - 8 * u, 3.4f * u, rimmed = true)

        val p = ShopLayout.preview(w, height)
        val shown = Birds.card(s.selected)
        card(c, p, u, Color.argb(215, 62, 39, 49))
        val cx = (p.left + p.right) / 2
        val room = p.right - p.left - 4 * u
        val state = when {
            birds.chosen == s.selected -> Words.PLAYING_LINE
            birds.owns(s.selected) -> Text["owned_line"]
            else -> Counts.coins(shown.price)
        }
        // Its three lines inside the card, clear of its bottom edge (#175), from the state up: each on its
        // baseline, or higher when the line under it wraps or the floor's rows are taller than the pitch
        // (#16: at 854 x 480 "The standard bird" wrapped over the name and the state). The bird moves up with them.
        val birdName = shown.name.uppercase()
        val stateY = p.top + ShopLayout.BIRD_STATE_Y * u
        val stateRows = fitText(c, state, cx, 0f, room, ShopLayout.BIRD_STATE_SIZE * u, draw = false)
        val stateSize = fitSize
        val blurbRows = fitText(c, shown.blurb, cx, 0f, room, ShopLayout.BIRD_BLURB_SIZE * u, draw = false)
        val blurbSize = fitSize
        val blurbLast = clearAbove(
            p.top + ShopLayout.BIRD_BLURB_Y * u, blurbSize, wrapFirst(stateY, stateRows, stateSize), stateSize,
            shown.blurb, blurbRows, state, stateRows,
        )
        val nameRows = fitText(c, birdName, cx, 0f, room, 5 * u, draw = false)
        val nameSize = fitSize
        val nameLast = clearAbove(
            p.top + ShopLayout.BIRD_NAME_Y * u, nameSize, wrapFirst(blurbLast, blurbRows, blurbSize), blurbSize,
            birdName, nameRows, shown.blurb, blurbRows,
        )
        val nameFirst = wrapFirst(nameLast, nameRows, nameSize)
        drawBird(c, outfit, runFrame(), cx, nameFirst - (ShopLayout.BIRD_NAME_Y - 30) * u, 16 * u, s.selected)
        fitText(c, birdName, cx, wrapCentre(nameLast, nameRows, nameSize), room, 5 * u)
        fitText(c, shown.blurb, cx, wrapCentre(blurbLast, blurbRows, blurbSize), room, ShopLayout.BIRD_BLURB_SIZE * u)
        fitText(c, state, cx, wrapCentre(stateY, stateRows, stateSize), room, ShopLayout.BIRD_STATE_SIZE * u)

        for (b in menu.layout(w, height).filter { it.id.startsWith("bird:") }) {
            val bird = Bird.of(b.id.removePrefix("bird:")) ?: continue
            val info = Birds.card(bird)
            val selected = bird == s.selected
            card(c, b, u, if (selected) Color.argb(235, 120, 72, 60) else Color.argb(190, 62, 39, 49))
            if (selected) selectedCard(c, b, u)
            val bw = b.right - b.left
            val bcx = (b.left + b.right) / 2
            // The name clear of the tag under it; a name that wraps takes its rows upward and the bird moves up
            // with it (#16: at 854 x 480 "QUICK DASHER" wrapped over its price, and "BYRDMAN"'s rim touched PLAYING's).
            // Where the old pitch clears the tag (a 1080-pixel screen), lines keep their baselines.
            val name = info.name.uppercase()
            // The tag's words (none for a price: digits and a coin), its last row on the tag's baseline; a tag that wraps
            // (#169: a longer language's PLAYING) takes its rows upward, and its accents are measured, as the name's cedillas.
            val tag = when {
                birds.chosen == bird -> Words.PLAYING
                birds.owns(bird) -> Text["owned_tag"]
                else -> null
            }
            val tagY = b.bottom - 1.6f * u
            var tagRows = 1
            var tagSize = 0f
            var tagTop = tagY - PixelFont.lineHeight(menuSize(3f * u)) * 10 / 14
            if (tag != null) {
                tagRows = fitText(c, tag, bcx, 0f, bw - 2 * u, 3f * u, draw = false)
                tagSize = fitSize
                tagTop = minOf(tagTop, wrapFirst(tagY, tagRows, tagSize) - (maxOf(PixelFont.CAP, PixelFont.above(PixelFont.faceOf(text), tag, 0, firstRowEnd(tag, tagRows))) + 1) * PixelFont.scaleOf(tagSize))
            }
            val nameRows = fitText(c, name, bcx, 0f, bw - 2 * u, 3.2f * u, draw = false)
            val nameSize = fitSize
            val nameDrop = maxOf(0, PixelFont.below(PixelFont.faceOf(text), name, lastRowStart(name, nameRows), name.length)) + 1
            val nameLast = minOf(b.bottom - 5.5f * u, tagTop - nameDrop * PixelFont.scaleOf(nameSize))
            val nameFirst = wrapFirst(nameLast, nameRows, nameSize)
            val artBottom = nameFirst - 4.5f * u
            drawBird(c, outfit, "run1", bcx, artBottom, maxOf(0f, minOf(bw * 0.42f, 9.5f * u, artBottom - b.top - 1 * u)), bird)
            fitText(c, name, bcx, wrapCentre(nameLast, nameRows, nameSize), bw - 2 * u, 3.2f * u)
            when {
                birds.chosen == bird -> {
                    text.color = Color.rgb(99, 199, 77)
                    // Rimmed (#16), as WEARING.
                    fitText(c, Words.PLAYING, bcx, wrapCentre(tagY, tagRows, tagSize), bw - 2 * u, 3f * u, rimmed = true)
                    text.color = Color.WHITE
                }
                birds.owns(bird) -> fitText(c, Text["owned_tag"], bcx, wrapCentre(tagY, tagRows, tagSize), bw - 2 * u, 3f * u)
                else -> {
                    drawPrice(c, info.price, birds.canBuy(bird, menu.progress.goals), bcx, b.bottom - 1.6f * u, u)
                }
            }
        }
    }

    private fun playTime(ticks: Long): String {
        val secs = ticks / Config.TICKS_PER_SECOND
        return "${secs / 3600}:${Formats.twoDigits(secs / 60 % 60)}:${Formats.twoDigits(secs % 60)}"
    }

    // ------------------------------------------------------------------ ride prompts (#204)

    /** The ride prompt up now, if any (fed each game tick in [onTick]). */
    private val ridePrompt = RidePrompt.Timer()

    /** Tests: the ride prompt's title the last frame drew (null: none). */
    @Volatile var ridePromptDrawn: String? = null
        private set

    /** The prompt's panel the last game frame drew (null: none): toasts keep clear of it. */
    private var ridePromptOnScreen: Button? = null

    /** The panel's rect, remade only when the screen or the prompt's width changes. */
    private var ridePromptPanel: Button? = null
    private var ridePromptKeyW = 0f
    private var ridePromptKeyH = 0f
    private var ridePromptKeyHalf = 0f

    /** The HUD's stage label, made once per stage (not per frame). */
    private var labelFor = ""
    private var labelIron = false
    private var label = ""

    private fun stageLabel(g: Game): String {
        if (g.stageId != labelFor || g.iron != labelIron || label.isEmpty()) {
            labelFor = g.stageId
            labelIron = g.iron
            label = HudLayout.stageLabel(g.stageId, g.iron)
        }
        return label
    }

    /**
     * A ride's prompt over the running game (#204), the tutorial's look made small: a dark panel
     * under the HUD with the gesture's icon, what to do, and a line under it. The game keeps going.
     */
    private fun drawRidePrompt(c: Canvas, prompt: RidePrompt.Prompt, w: Float) {
        val u = height / 100f
        text.textAlign = Paint.Align.CENTER
        text.textSize = 6f * u
        val titleW = text.measureText(prompt.title)
        text.textSize = 3.4f * u
        val hintW = text.measureText(prompt.hint)
        val iconS = 7f * u
        val half = maxOf(titleW + iconS + 2 * u, hintW) / 2 + 3 * u
        // Made only when the size changes, not per frame; toasts keep clear of it.
        if (ridePromptPanel == null || ridePromptKeyW != w || ridePromptKeyH != height || ridePromptKeyHalf != half) {
            ridePromptPanel = RidePrompt.panel(w, height, half)
            ridePromptKeyW = w
            ridePromptKeyH = height
            ridePromptKeyHalf = half
        }
        val panel = ridePromptPanel!!
        ridePromptOnScreen = panel
        val top = panel.top
        dst.set(panel.left, top, panel.right, panel.bottom)
        fill.color = readyPanelFill
        c.drawRoundRect(dst, 2.5f * u, 2.5f * u, fill)
        stroke.color = orange
        stroke.strokeWidth = 0.7f * u
        c.drawRoundRect(dst, 2.5f * u, 2.5f * u, stroke)
        val rowLeft = w / 2 - (titleW + iconS + 2 * u) / 2
        // (No Button made here: this is drawn every frame.)
        controlIcon(c, ControlIcons.of(prompt.gesture, leftHanded), rowLeft, top + 1.5f * u, rowLeft + iconS, top + 1.5f * u + iconS)
        text.textAlign = Paint.Align.LEFT
        text.textSize = 6f * u
        c.drawText(prompt.title, rowLeft + iconS + 2 * u, top + 7.5f * u, text)
        text.textAlign = Paint.Align.CENTER
        text.textSize = 3.4f * u
        text.color = readyFooterColor
        c.drawText(prompt.hint, w / 2, top + 12.5f * u, text)
        text.color = Color.WHITE
        ridePromptDrawn = prompt.title
    }

    // ------------------------------------------------------------------ tutorial

    /** Drives the looping hand (counts every tick, paused game or not). */
    private var promptTicks = 0

    /** Tests: draw the hand at this point of its loop instead of the live one. */
    var promptFrame: Int? = null

    private val skin = Color.rgb(255, 214, 170)
    private val ink = Color.rgb(62, 39, 49)
    private val orange = Color.rgb(247, 118, 34)

    /**
     * A tutorial prompt over the (held) game: a panel with what to do, and a hand showing it,
     * looping. With reduced motion the hand stands still and an arrow or ring shows the gesture.
     */
    fun drawTutorial(c: Canvas, step: TutorialStep, leftHanded: Boolean) {
        fill.color = Color.argb(70, 24, 20, 37)
        c.drawPaint(fill)
        // The prompt and its hand sit in the safe area (#135), like the buttons.
        val s = safe
        c.save()
        c.translate(s.left, s.top)
        try {
            drawTutorialInSafe(c, step, leftHanded, s.width(c.width.toFloat()), s.height(c.height.toFloat()))
        } finally {
            c.restore()
        }
    }

    private fun drawTutorialInSafe(c: Canvas, step: TutorialStep, leftHanded: Boolean, w: Float, h: Float) {
        val u = h / 100f

        // The panel: the prompt, and a hint under it.
        val title = Tutorial.text(step, leftHanded)
        text.textAlign = Paint.Align.CENTER
        text.textSize = 7.5f * u
        val titleW = text.measureText(title)
        text.textSize = 3.8f * u
        val hintW = text.measureText(step.hint)
        val half = maxOf(titleW, hintW) / 2 + 5 * u
        dst.set(w / 2 - half, 15 * u, w / 2 + half, 40 * u)
        fill.color = Color.argb(215, 40, 28, 44)
        c.drawRoundRect(dst, 3 * u, 3 * u, fill)
        stroke.color = orange
        stroke.strokeWidth = 0.8f * u
        c.drawRoundRect(dst, 3 * u, 3 * u, stroke)
        text.textSize = 7.5f * u
        c.drawText(title, w / 2, 28 * u, text)
        text.textSize = 3.8f * u
        text.color = Color.rgb(255, 230, 190)
        c.drawText(step.hint, w / 2, 36 * u, text)
        text.color = Color.WHITE

        val cx = w / 2
        val cy = 64 * u
        val t = promptFrame ?: (promptTicks % LOOP)
        val still = reducedMotion
        val dir = if (leftHanded) -1f else 1f
        when (step.move) {
            Move.TAP, Move.DOUBLE_JUMP -> {
                // The loop's frames the finger touches down on (fixed arrays, not a new list a frame, #293).
                val taps = if (step.move == Move.TAP) TAP_FRAMES else DOUBLE_TAP_FRAMES
                if (still) {
                    ring(c, cx, cy, 5 * u, 255, u)
                    if (step.move == Move.DOUBLE_JUMP) ring(c, cx, cy, 8 * u, 160, u)
                    hand(c, cx, cy, u, pressed = true)
                } else {
                    // Down to the tap, a ripple, back up.
                    var near = taps[0]
                    for (at in taps) if (kotlin.math.abs(t - at) < kotlin.math.abs(t - near)) near = at
                    val d = t - near
                    val lift = if (d in 0..5) 0f else minOf(1f, kotlin.math.abs(d) / 8f) * 6 * u
                    for (at in taps) if (t >= at && t < at + 22) {
                        val k = (t - at) / 22f
                        ring(c, cx, cy, (2 + 9 * k) * u, (255 * (1 - k)).toInt(), u)
                    }
                    hand(c, cx, cy - lift, u, pressed = lift == 0f)
                }
                if (step.move == Move.DOUBLE_JUMP) {
                    text.textSize = 6 * u
                    c.drawText("×2", cx + 16 * u, cy - 4 * u, text)
                }
            }
            Move.HOLD -> {
                // Pressed, and a ring filling up the longer it is held.
                val held = if (still) 1f else ((t - 8).coerceIn(0, 40) / 40f)
                val down = still || t in 8 until 52
                ring(c, cx, cy, 6 * u, 90, u)
                if (down && held > 0f) {
                    stroke.color = orange
                    stroke.strokeWidth = 1.4f * u
                    dst.set(cx - 6 * u, cy - 6 * u, cx + 6 * u, cy + 6 * u)
                    c.drawArc(dst, -90f, 360f * held, false, stroke)
                }
                hand(c, cx, if (down) cy else cy - 6 * u, u, pressed = down)
            }
            Move.SLIDE, Move.THROW -> {
                val down = step.move == Move.SLIDE
                val len = 22 * u
                val fx = if (down) cx else cx - dir * len / 2
                val fy = if (down) cy - len / 2 else cy
                val tx = if (down) cx else cx + dir * len / 2
                val ty = if (down) cy + len / 2 else cy
                arrow(c, fx, fy, tx, ty, u, if (still) 255 else 110)
                if (still) {
                    hand(c, fx, fy, u, pressed = true)
                } else {
                    // Touch down at the start, swipe along, lift and come back round.
                    val k = ((t - 10).coerceIn(0, 24)) / 24f
                    val e = k * k * (3 - 2 * k)
                    val on = t in 10..40
                    hand(c, fx + (tx - fx) * e, fy + (ty - fy) * e - (if (on) 0f else 5 * u), u, pressed = on)
                }
            }
        }
    }

    /** A ripple ring around a touch. */
    private fun ring(c: Canvas, x: Float, y: Float, r: Float, alpha: Int, u: Float) {
        stroke.color = Color.argb(alpha.coerceIn(0, 255), 255, 255, 255)
        stroke.strokeWidth = 0.8f * u
        c.drawCircle(x, y, r, stroke)
    }

    /** A thick arrow from ([fx], [fy]) to ([tx], [ty]). */
    private fun arrow(c: Canvas, fx: Float, fy: Float, tx: Float, ty: Float, u: Float, alpha: Int) {
        stroke.color = Color.argb(alpha, 247, 118, 34)
        stroke.strokeWidth = 2.2f * u
        stroke.strokeCap = Paint.Cap.ROUND
        c.drawLine(fx, fy, tx, ty, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
        val len = kotlin.math.hypot(tx - fx, ty - fy)
        val ux = (tx - fx) / len
        val uy = (ty - fy) / len
        val head = 5 * u
        val path = shapePath
        path.rewind()
        path.moveTo(tx + ux * head * 0.6f, ty + uy * head * 0.6f)
        path.lineTo(tx - ux * head - uy * head * 0.8f, ty - uy * head + ux * head * 0.8f)
        path.lineTo(tx - ux * head + uy * head * 0.8f, ty - uy * head - ux * head * 0.8f)
        path.close()
        fill.color = Color.argb(alpha, 247, 118, 34)
        c.drawPath(path, fill)
    }

    /** A pointing hand whose fingertip is at ([x], [y]); a pressed one is drawn a little smaller. */
    private fun hand(c: Canvas, x: Float, y: Float, u: Float, pressed: Boolean) {
        val k = if (pressed) 0.92f else 1f
        val s = 1.25f * u * k
        // Reused rects, set afresh, not new ones each frame (#293).
        val parts = handParts
        parts[0].set(x - 1.6f * s, y - 0.4f * s, x + 1.6f * s, y + 6.5f * s) // pointing finger
        parts[1].set(x + 1.2f * s, y + 4.2f * s, x + 4.2f * s, y + 8.5f * s) // folded fingers
        parts[2].set(x + 3.6f * s, y + 5.2f * s, x + 6.4f * s, y + 9.2f * s)
        parts[3].set(x - 3.6f * s, y + 6.6f * s, x - 0.8f * s, y + 9.8f * s) // thumb
        parts[4].set(x - 2.6f * s, y + 6.4f * s, x + 6.0f * s, y + 13.5f * s) // palm
        parts[5].set(x - 1.6f * s, y + 13f * s, x + 5.0f * s, y + 16.5f * s) // wrist
        stroke.color = ink
        stroke.strokeWidth = 1.6f * s
        for (i in 0 until HAND_PARTS) c.drawRoundRect(parts[i], 1.5f * s, 1.5f * s, stroke)
        fill.color = skin
        for (i in 0 until HAND_PARTS) c.drawRoundRect(parts[i], 1.5f * s, 1.5f * s, fill)
        // The nail, so it reads as a fingertip.
        fill.color = Color.rgb(255, 236, 214)
        val nail = parts[HAND_PARTS]
        nail.set(x - 0.9f * s, y + 0.3f * s, x + 0.9f * s, y + 2.2f * s)
        c.drawRoundRect(nail, 0.8f * s, 0.8f * s, fill)
    }

    /** The tutorial hand's parts ([HAND_PARTS] of them) and then its nail, set afresh each frame by [hand]. */
    private val handParts = Array(HAND_PARTS + 1) { RectF() }

    private companion object {
        /** The paywall's ASK line (#31 review): pale blue, set apart from the white fine print and the gold price. */
        val ASK_TINT = Color.rgb(160, 216, 255)

        /** The credits line's most lines under the credits flight's results, and the last one's foot (units). */
        const val THANKS_LINES = com.jaypetez.byrdman.ui.EndingRules.THANKS_LINES
        const val THANKS_FOOT = com.jaypetez.byrdman.ui.EndingRules.THANKS_FOOT

        /** The tutorial hand's rounded parts: finger, two folded fingers, thumb, palm, wrist. */
        const val HAND_PARTS = 6

        /** The tutorial loop's frames where the finger touches down: one tap, and a double jump's two. */
        val TAP_FRAMES = intArrayOf(20)
        val DOUBLE_TAP_FRAMES = intArrayOf(14, 32)

        /** A selected tab's or card's thick edge and its tick's disc (#145): a pale gold, light on every card. */
        val SELECTED_EDGE_COLOR = Color.rgb(255, 236, 170)

        /** The text paint's drop shadow: its blur radius, its drop and its darkness (the boss banner fades it). */
        const val TEXT_SHADOW_R = 3f
        const val TEXT_SHADOW_DY = 2f
        const val TEXT_SHADOW_A = 200

        /** A settings value row's < and > each take this much of its width (units), kept clear of the label. */
        const val STEPPER_INSET = ButtonText.STEPPER_INSET

        /** The results' buttons' top (units): their lines end over it ([Menu.buttons]). */
        const val RESULTS_BUTTONS = 72f

        /** The most lines in a column ([columnLine]): the daily's results, three and the wallet and two goals, and to spare. */
        const val COLUMN_LINES = 8

        /** A mission card's note: its count starts again each run, or goes on from run to run. */
        val ONE_RUN get() = listOf(Text["goal_one_run"])
        val MANY_RUNS get() = listOf(Text["goal_many_runs"])

        /** The results' stars (#202): their size, pitch and top, and their captions' size and baseline (units). */
        const val STAR_SIZE = 10.5f
        const val STAR_PITCH = 19f
        const val STAR_TOP = 28f
        const val STAR_CAPTION_SIZE = 2.8f
        const val STAR_CAPTION_BASELINE = 42f

        /** An unearned star's caption: dimmer, still readable on the results' veil. */
        val STAR_CAPTION_DIM = Color.rgb(214, 206, 224)


        /** Stars in the Moon's sky (batch 38): more than any night's. */
        const val SPACE_STARS = 90


        /** The credits flight's (batch 40) old sky fades off a new section over this many ticks. */
        const val SECTION_FADE = 60

        /** A stage card's number: near-black ink (24, 20, 37), readable on the cream card and the locked grey one. */
        const val CARD_TEXT = 0xFF181425.toInt()

        /** One loop of the tutorial hand, in ticks. */
        const val LOOP = 60

        /** How long a trick's "+N" shows (ticks). */
        const val POP_TICKS = 50

        /** How solid the ghost is, out of 255. */
        const val GHOST_ALPHA = 170

    
        /** The ghost always wears the classic look (its colour comes from [ghostPaint]). */
        val GHOST_LOOK = com.jaypetez.byrdman.ui.Outfit()

        /** A world map's look for each time of day, made once (no allocation while a map is drawn). */
        val MAP_LOOKS = TimeOfDay.entries.map { StageLook(it, Weather.NONE) }.toTypedArray()

        /** The light coat (on a dark band): each channel times this / 255, plus [CRITTER_LIGHT_ADD]. */
        const val CRITTER_LIGHT_MUL = 90
        const val CRITTER_LIGHT_ADD = 165
        val RIM_DX = floatArrayOf(-1f, 1f, 0f)
        val RIM_DY = floatArrayOf(0f, 0f, -1f)

    }
}
