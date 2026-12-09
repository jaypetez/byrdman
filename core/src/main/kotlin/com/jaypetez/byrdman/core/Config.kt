package com.jaypetez.byrdman.core

/**
 * Every tuning number in one place.
 *
 * Units: one world unit is one pixel of the 18 px tile art, so a tile is [TILE] units. The view
 * shows [VIEW_ROWS] tiles from the bottom of the level up. Time is in ticks, 60 per second.
 * Y points up; row 0 is the bottom row of the level.
 */
object Config {
    const val TICKS_PER_SECOND = 60

    const val TILE = 18f
    /** Every level is this many tiles tall, which is also the height of the view. */
    const val VIEW_ROWS = 15

    // Player body.
    const val PLAYER_W = 12f
    const val PLAYER_H = 20f
    const val SLIDE_H = 10f
    /** The player stands this far from the left edge of the view. */
    const val PLAYER_SCREEN_X = 90f

    // Jump physics (per tick). A full held jump rises ~4.5 tiles and lasts ~44 ticks.
    const val GRAVITY = 0.34f
    const val JUMP_VELOCITY = 7.4f
    const val DOUBLE_JUMP_VELOCITY = 6.2f
    /** Letting go while rising multiplies upward speed by this: tap = hop, hold = full jump. */
    const val JUMP_CUT = 0.45f
    const val MAX_FALL_SPEED = 7.5f

    /** Ticks after running off a ledge in which a jump still counts as a ground jump. */
    const val COYOTE_TICKS = 6
    /** Ticks a jump press is remembered for, so pressing just before landing still jumps. */
    const val BUFFER_TICKS = 6

    /** A slide lasts this long, and longer while there's no headroom to stand up. */
    const val SLIDE_TICKS = 28

    // Run speed. Stages run at a steady pace; Endless speeds up.
    const val RUN_SPEED = 2.4f
    const val ENDLESS_MAX_SPEED = 4.2f
    const val ENDLESS_SPEED_GAIN_PER_TICK = 0.0003f

    // Health.
    const val MAX_HEARTS = 3
    /** Ticks of invincibility (blinking) after a hit or a respawn. */
    const val INVINCIBLE_TICKS = 90
    /** A hit bounces the player up at this speed. */
    const val HURT_BOUNCE = 4.5f
    /** Below this the player has fallen out of the level. */
    const val FALL_DEATH_Y = -2 * TILE
    /** Ticks between dying and respawning at the checkpoint. */
    const val RESPAWN_DELAY_TICKS = 45

    // Seeds (the throw).
    const val START_SEEDS = 5
    const val MAX_SEEDS = 9
    const val SEED_PICKUP = 3
    const val SEED_COOLDOWN_TICKS = 18
    /** Seed speed on top of the run speed. */
    const val SEED_SPEED = 6f
    const val SEED_RANGE = 220f
    const val SEED_SIZE = 6f

    // Pickups and score.
    const val PICKUP_SIZE = 12f
    const val COIN_VALUE = 10
    const val BIG_COIN_VALUE = 100
    /** Endless: distance units per point of score. */
    const val UNITS_PER_POINT = 10f

    // Obstacles.
    /** Moving platforms swing this far either side of where they are written. */
    const val MOVER_RANGE = 2 * TILE
    const val MOVER_PERIOD = 180
    const val PLATFORM_THICKNESS = 6f
    /** Crumbling platforms fall this long after you first stand on them... */
    const val CRUMBLE_TICKS = 24
    /** ...and grow back this long after that. */
    const val CRUMBLE_REGROW_TICKS = 240
    /** A spring launches you up at this speed (about 7 tiles high). */
    const val SPRING_VELOCITY = 9.5f
    /** A speed strip multiplies run speed by this for [BOOST_TICKS]. */
    const val BOOST_FACTOR = 1.6f
    const val BOOST_TICKS = 90
    /** Updrafts push up this much per tick, up to [UPDRAFT_MAX_RISE]. */
    const val UPDRAFT_ACCEL = 0.9f
    const val UPDRAFT_MAX_RISE = 4.5f
    const val SAW_RADIUS = 8f
    const val SAW_RANGE = 2 * TILE
    const val SAW_PERIOD = 120
    /** Crushers wait up, fall fast, wait down, then rise slowly. */
    const val CRUSHER_RISE = 4 * TILE
    const val CRUSHER_PERIOD = 150
    const val CRUSHER_UP_TICKS = 60
    const val CRUSHER_FALL_TICKS = 8
    const val CRUSHER_DOWN_TICKS = 30
    /**
     * Written one row above head height (row 6 on standard ground), the ball's lowest point
     * clips a standing player's head but clears a slide: the answer to a mace is to slide.
     */
    const val MACE_CHAIN = 3 * TILE + 7f
    /** Radians either side of straight down. */
    const val MACE_SWING = 1.2f
    const val MACE_PERIOD = 170
    const val MACE_RADIUS = 7f
    /**
     * A rock starts falling when the player is this many ticks away at their current speed
     * (boost included). Even after a boost starts mid-fall that leaves time to land (a fall from
     * the top row takes about 30 ticks), so the rock is on the ground, to be jumped, when you arrive.
     */
    const val ROCK_LEAD_TICKS = 50
    const val ROCK_GRAVITY = 0.5f
    const val ROCK_MAX_FALL = 9f
    const val ROCK_SIZE = 14f
    /** Hazard boxes are shrunk by this much so near misses feel fair. */
    const val HAZARD_INSET = 2f

    // Enemies.
    const val ENEMY_VALUE = 50
    const val FLYER_W = 14f
    const val FLYER_H = 10f
    const val FLYER_AMP_Y = 1.5f * TILE
    const val FLYER_AMP_X = 1f * TILE
    const val FLYER_PERIOD = 110
    const val HOVER_RANGE = 2f * TILE
    const val HOVER_PERIOD = 160
    /** A diver swoops when the player is this many ticks away at their current speed. */
    const val DIVER_LEAD_TICKS = 55
    /** How far a diver drops (to the ground when written 4 rows above it). */
    const val DIVE_DEPTH = 4 * TILE
    const val DIVE_DOWN_TICKS = 18
    const val DIVE_HOLD_TICKS = 40
    const val DIVE_UP_TICKS = 50
    /** Shooters fire only while the player is ahead of them and within this range. */
    const val SHOT_RANGE = 14 * TILE
    const val SQUIRREL_PERIOD = 100
    const val ACORN_SPEED = 1.6f
    const val ACORN_SIZE = 8f
    const val CANNON_PERIOD = 130
    const val CANNONBALL_SPEED = 2.6f
    const val CANNONBALL_SIZE = 10f
    /** A cannonball flies this high above the cannon's row: through a standing head, over a slide. */
    const val CANNONBALL_HEIGHT = 10f
    /** Shots this far behind the player are dropped. */
    const val CULL_SHOTS = 6 * TILE

    // Bosses (see [Motion.bossBox]). A boss wakes when you come near, then keeps
    // [BOSS_LEAD] ahead of you, bobbing, shooting and swooping on a fixed beat.
    const val BOSS_W = 30f
    const val BOSS_H = 24f
    /** How far ahead of the player's centre a boss hovers. */
    const val BOSS_LEAD = 8 * TILE
    /** Hover height (centre) and how far it bobs either side: low enough, often, for a seed. */
    const val BOSS_HOVER_Y = 74f
    const val BOSS_BOB = 26f
    /** A swoop passes this high (centre): over a slide (top 46), through a standing head (56). */
    const val BOSS_SWOOP_Y = 60f
    /** ...ends this far behind the player's centre, climbs to [BOSS_HIGH_Y] and flies back ahead. */
    const val BOSS_BEHIND = -5 * TILE
    const val BOSS_HIGH_Y = 220f
    const val BOSS_SWOOP_TICKS = 70
    const val BOSS_RETURN_TICKS = 50

    /**
     * Issue #215: the HUD's top-left counters (the seeds and coins rows, and the first power-up
     * ring under them), in world units from the view's left edge and top. A boss's box and its
     * heart dots never fly into this corner: behind the runner it climbs only to
     * [BOSS_UNDER_HUD_Y], and rises to [BOSS_HIGH_Y] only once clear of the corner, before it
     * passes over him.
     */
    const val HUD_CORNER_W = 38f
    const val HUD_CORNER_H = 70f

    /**
     * How far a boss's heart dots reach past its box at full hearts: to the left of it (the UFO's
     * row of 18, 13.7), and above its top (the Crow King's three rows, 16.3). `BossFairnessTest`
     * checks the renderer's rows against these.
     */
    const val BOSS_HEARTS_LEFT = 14f
    const val BOSS_HEARTS_UP = 17f

    /** Behind the runner a boss climbs this high (its centre) and no higher: its dots stay under the HUD corner. */
    const val BOSS_UNDER_HUD_Y = 170f
    /** After a hit a boss flashes this long; seeds that hit it then just bounce off. */
    const val BOSS_HURT_TICKS = 30
    const val BOSS_SHOT_SPEED = 2.4f
    const val BOSS_VALUE = 500
    /** Polish P3 (#86): 7 hits, so the first boss fight lasts about 10 s, not over in a few. */
    const val CROW_HP = 7
    const val OWL_HP = 8
    const val HAWK_HP = 10

    // Power-ups.
    const val MAGNET_TICKS = 600
    const val MAGNET_RADIUS = 4 * TILE
    /** Each shop upgrade level (see [PowerUps]) adds this much to a magnet's time and reach. */
    const val MAGNET_TICKS_PER_LEVEL = 120
    const val MAGNET_RADIUS_PER_LEVEL = TILE
    /** Mega (`g`): big, unhurtable, and smashes breakable walls and enemies, for this long (+ per level). */
    const val MEGA_TICKS = 300
    const val MEGA_TICKS_PER_LEVEL = 60
    /** How tall mega smashes (and is drawn): this many times the bird's height. Its body for walls and floors stays the usual size. */
    const val MEGA_SCALE = 1.5f
    /** How far ahead of the bird mega smashes, on top of this tick's run. */
    const val MEGA_REACH = 4f
    /** Rocket burst (`y`): flies on ahead, faster and unhurtable, for this long (+ per level). */
    const val ROCKET_TICKS = 120
    const val ROCKET_TICKS_PER_LEVEL = 30
    /** A rocket multiplies the run speed by this (instead of a speed strip's [BOOST_FACTOR]). */
    const val ROCKET_FACTOR = 1.5f
    /** It holds the bird this high over the highest ground beneath and just ahead of him... */
    const val ROCKET_ALTITUDE = 3 * TILE
    /** ...looking this many columns ahead of his front, so it climbs before a wall rather than into it... */
    const val ROCKET_LOOK_AHEAD = 3
    /** ...closing this share of the gap each tick, at most this fast up and this fast down. */
    const val ROCKET_EASE = 0.15f
    const val ROCKET_RISE = 3f
    const val ROCKET_SINK = 1.5f
    /** In its last this-many ticks a rocket sets the bird down on the ground below, at least this fast a tick; it ends only once he stands. */
    const val ROCKET_LAND_TICKS = 40
    const val ROCKET_LAND_MIN = 1f
    /** After mega or a rocket runs out, the bird blinks unhurtable this long (never dropped onto a hazard). */
    const val POWER_GRACE_TICKS = 60
    const val RAPID_TICKS = 300
    const val RAPID_COOLDOWN_TICKS = 5

    // Stage gimmicks (see [Player.drift] and [Game.floodTop], [Game.chaseX]).
    /** Wind (`{` against you, `}` behind you) pushes your speed this far off the run speed... */
    const val WIND_SPEED = 0.8f
    /** ...changing it by this much per tick while you're in it. */
    const val WIND_ACCEL = 0.05f
    /** Running on ice (`I`) builds this much extra speed... */
    const val ICE_SPEED = 1.0f
    /** ...by this much per tick. A slide's timer pauses on ice, so it lasts the ice plus what was left of [SLIDE_TICKS]. */
    const val ICE_ACCEL = 0.02f
    /** Off ice and out of wind the extra speed fades this much per tick on the ground... */
    const val GROUND_GRIP = 0.08f
    /** ...and only this much per tick in the air, so a jump off ice or out of wind carries it. */
    const val AIR_DRAG = 0.005f
    /** A rising flood (`%`) starts at the bottom of the level and rises this much per tick. */
    const val FLOOD_RISE = 0.3f
    /** The water hurts once it is this far above your feet. */
    const val FLOOD_GRACE = 3f
    /** A chasing wall (`&`) starts this far behind you... */
    const val CHASE_START_GAP = 7 * TILE
    /** ...and moves this much faster than the run speed: only so long a chase can last. */
    const val CHASE_GAIN = 0.15f

    // Desert (world 4): quicksand, cacti, scorpions, tumbleweeds and the vulture.
    /** Quicksand (`s`) drags your speed this far under the run speed... */
    const val QUICKSAND_SLOW = 0.9f
    /** ...changing it by this much per tick while you stand on it (it fades like any drift once you're off). */
    const val QUICKSAND_ACCEL = 0.1f
    /** A jump from quicksand starts at this fraction of the usual speed (about 60% of the height). */
    const val QUICKSAND_JUMP = 0.78f
    /** Standing on quicksand this many ticks in all swallows you ([DeathCause.SUNK])... */
    const val QUICKSAND_SINK_TICKS = 90
    /** ...and every tick off it you climb this much back out (a hop or two clears it all). */
    const val QUICKSAND_RECOVER = 3
    /** How far the bird is drawn sunk in when fully swallowed (looks only). */
    const val QUICKSAND_DEPTH = 14f
    /** A cactus (`|`) hurts in a box this much narrower than its tile on each side, and this tall. */
    const val CACTUS_INSET_X = 4f
    const val CACTUS_HEIGHT = 16f
    /** A scorpion paces this far either side of where it is written... */
    const val SCORPION_RANGE = 1.5f * TILE
    /** ...once every this many ticks. */
    const val SCORPION_PERIOD = 150
    const val SCORPION_W = 14f
    /** Low, but tall enough that a seed thrown standing up hits it. */
    const val SCORPION_H = 12f
    /** A tumbleweed starts rolling when you are this many ticks away at your current speed... */
    const val TUMBLE_LEAD_TICKS = 60
    /** ...rolls towards you this fast, bouncing up to [TUMBLE_HOP] every [TUMBLE_BOUNCE] ticks... */
    const val TUMBLE_SPEED = 1.3f
    const val TUMBLE_HOP = 9f
    const val TUMBLE_BOUNCE = 32
    const val TUMBLE_SIZE = 14f
    /** ...and blows away after rolling this far. */
    const val TUMBLE_RANGE = 24 * TILE
    const val VULTURE_HP = 12
    /** The vulture's bones fall like rocks, then lie on the ground (hop them). */
    const val BONE_SIZE = 10f

    // Volcano (world 5): lava, fire spouts, fire bats and the phoenix.
    /**
     * Lava (`l`) burns you once your feet are this far under its top: running past its edge is safe,
     * and every coyote tick after running off its edge still jumps you clear (as off a pit).
     */
    const val LAVA_SURFACE = 6f
    /** A fire spout (`f`) keeps this beat: quiet, then [SPOUT_WARN_TICKS] sputtering (harmless), then [SPOUT_FLAME_TICKS] of flame. */
    const val SPOUT_PERIOD = 160
    const val SPOUT_WARN_TICKS = 40
    const val SPOUT_FLAME_TICKS = 50
    /** The flame is this tall from the ground (a held jump clears it) and this wide, centred in its cell. */
    const val SPOUT_HEIGHT = 2.5f * TILE
    const val SPOUT_W = 10f
    /** A fire bat (`e`) swoops back and forth this far either side of its spot... */
    const val FIRE_BAT_AMP_X = 2.5f * TILE
    /** ...dipping this far below it at the bottom of each swoop (written 5 rows up: down to just over a slide)... */
    const val FIRE_BAT_DEPTH = 48f
    /** ...one swoop each way every this many ticks. */
    const val FIRE_BAT_PERIOD = 150
    const val PHOENIX_HP = 14
    /** The phoenix's fireballs: their size, the pull on them, how fast they are thrown up... */
    const val FIRE_SIZE = 10f
    const val FIRE_GRAVITY = 0.18f
    const val FIRE_VY = 3f
    /** ...and forward: the near one lands about 5 tiles ahead of you, the far one 8 (under where the phoenix was). */
    const val FIRE_VX_NEAR = 1.2f
    const val FIRE_VX_FAR = RUN_SPEED
    /** A fireball burns this long where it lands, then goes out. */
    const val FIRE_BURN_TICKS = 90

    // Sky castle (world 6): bouncy clouds, lightning and the storm eagle.
    /** A bouncy cloud (`j`) throws you up at this speed (about 5.5 tiles high: under a spring's 7). */
    const val CLOUD_BOUNCE_VELOCITY = 8.2f
    /**
     * Lightning (`z`) keeps this beat: quiet, then [LIGHTNING_WARN_TICKS] of warning glow
     * (harmless), then [LIGHTNING_STRIKE_TICKS] of the bolt.
     */
    const val LIGHTNING_PERIOD = 180
    const val LIGHTNING_WARN_TICKS = 60
    const val LIGHTNING_STRIKE_TICKS = 30
    /** The storm cloud's underside is this high over the ground: the bolt below it hurts, a held jump clears it. */
    const val LIGHTNING_HEIGHT = 2.5f * TILE
    /** The bolt's width, centred in its cell. */
    const val LIGHTNING_W = 8f
    const val EAGLE_HP = 16
    /** A storm eagle's strike: a spot this wide, struck after its warning, the bolt lasting [STRIKE_BOLT_TICKS]... */
    const val STRIKE_W = 12f
    const val STRIKE_BOLT_TICKS = 18
    /** ...then crackling on the ground this long and this high (hop it); a strike over a pit is lost. */
    const val STRIKE_CHARGE_TICKS = 90
    const val STRIKE_CHARGE_H = 9f
    // Night city (world 7): neon signs, pigeons, chimney smoke and the giant bat.
    /** A neon sign (`t`) drifts in a slow loop: this far either side along the run... */
    const val NEON_RANGE_X = 2f * TILE
    /** ...and this far up and down, a quarter beat behind, so it goes round an oval... */
    const val NEON_RANGE_Y = 0.75f * TILE
    /** ...once every this many ticks. */
    const val NEON_PERIOD = 240
    /** A pigeon (`p`): its box, small and low, but tall enough that a seed thrown standing hits it. */
    const val PIGEON_W = 12f
    const val PIGEON_H = 12f
    /** It struts this far either side of its cell, once every [PIGEON_STRUT_PERIOD] ticks. */
    const val PIGEON_STRUT = 0.4f * TILE
    const val PIGEON_STRUT_PERIOD = 130
    /**
     * Its beat: on the roof, flapping [PIGEON_TELL_TICKS] before it takes off (the tell), up over
     * [PIGEON_UP_TICKS] to [PIGEON_RISE] (well over a standing head), [PIGEON_AIR_TICKS] there, then
     * a glide down over [PIGEON_DOWN_TICKS].
     */
    const val PIGEON_PERIOD = 160
    const val PIGEON_TELL_TICKS = 30
    const val PIGEON_UP_TICKS = 8
    const val PIGEON_AIR_TICKS = 56
    const val PIGEON_DOWN_TICKS = 14
    const val PIGEON_RISE = 3.5f * TILE
    /** Chimney smoke (`u`) keeps this beat: quiet, then [SMOKE_WARN_TICKS] of wisps (harmless), then [SMOKE_PUFF_TICKS] of soot. */
    const val SMOKE_PERIOD = 180
    const val SMOKE_WARN_TICKS = 45
    const val SMOKE_PUFF_TICKS = 45
    /** The soot cloud is this tall over the chimney's top (a held jump over the chimney clears it) and this wide. */
    const val SMOKE_HEIGHT = 2f * TILE
    const val SMOKE_W = 12f
    const val BAT_HP = 16
    /**
     * The bat's sonic rings fly at you slower than other shots, a ring's width: a high one at head
     * height (slide under it, or jump), a low one along the roof (hop it).
     */
    const val RING_SIZE = 14f
    const val RING_SPEED = 1.6f
    const val RING_HEIGHT = 10f
    /**
     * How far round its head a street lamp (`i`) lights the dark. Looks only (the app draws the pool
     * this size, fading out at its edge); the level checks keep every dark stretch, gap edge and
     * neon sign within it.
     */
    const val LAMP_LIGHT = 4.5f * TILE

    // Coral reef (world 8): swim sections, currents, air bubbles, jellyfish, pufferfish and the giant crab.
    /**
     * A water section (`$` to `!`) is water from the bottom of the level up to here: 12 rows, so
     * about 10 tiles of it over the usual sea floor. The bird swims while his middle is under it
     * ([Game.swimming]); above it he is in the air as usual and falls back in.
     */
    const val WATER_SURFACE = 12 * TILE
    /** A press under water is a stroke: it sets his climb to this (about 1.7 tiles a stroke)... */
    const val SWIM_STROKE = 4f
    /** ...and swiping down dives at least this fast (about 1.4 tiles a swipe, a stroke turned over). */
    const val SWIM_DIVE = 4.5f
    /** Under water the pull down is this much a tick... */
    const val SWIM_GRAVITY = 0.08f
    /** ...and the water slows him: climbing speed keeps this share a tick, sinking speed this share, so he sinks slowly (about 0.45 a tick at most). */
    const val SWIM_DRAG_UP = 0.93f
    const val SWIM_DRAG_DOWN = 0.85f
    /** Out of a current, its push fades this much a tick in the water (quicker than in air, slower than on the ground). */
    const val WATER_GRIP = 0.04f
    /** A current (`(` back, `)` forward) pushes your speed this far off the run speed... */
    const val CURRENT_SPEED = 1.0f
    /** ...changing it by this much per tick while you're in it (no faster than the wind: the look-ahead allows for it). */
    const val CURRENT_ACCEL = 0.05f
    /** Swimming through an air bubble (`@`) pops it and lifts you at least this fast. */
    const val AIR_BUBBLE_LIFT = 5f
    /** A jellyfish (`x`): its box... */
    const val JELLY_W = 14f
    const val JELLY_H = 14f
    /** ...and its beat: a pulse up [JELLY_RISE] over [JELLY_PULSE_TICKS], then a slow drift back down for the rest of [JELLY_PERIOD]. */
    const val JELLY_PERIOD = 180
    const val JELLY_PULSE_TICKS = 40
    const val JELLY_RISE = 2.5f * TILE
    /** A pufferfish (`*`): small and calm, then a wobble (the tell), then puffed up big for a while... */
    const val PUFFER_PERIOD = 200
    const val PUFFER_SWELL_TICKS = 40
    const val PUFFER_PUFF_TICKS = 60
    /** ...its box small (calm and wobbling) and puffed, centred on its cell, bobbing [PUFFER_BOB] up and down. */
    const val PUFFER_SMALL_W = 14f
    const val PUFFER_SMALL_H = 10f
    const val PUFFER_BIG = 30f
    const val PUFFER_BOB = 4f
    const val CRAB_HP = 17
    /** The crab's claw snaps: a shot this size, fired after its claw is raised [CLAW_TELL_TICKS]. */
    const val CLAW_SIZE = 10f
    const val CLAW_TELL_TICKS = 40
    /** Its bubbles: slow, a bubble's width, at head height (slide under or jump over). */
    const val CRAB_BUBBLE_SIZE = 14f
    const val CRAB_BUBBLE_SPEED = 1.2f
    /** Its coral chunks: tossed up over its shell, they arc down ahead of you and lie on the ground (hop them). */
    const val CORAL_SIZE = 12f
    const val CORAL_GRAVITY = 0.18f
    const val CORAL_VY = 3f
    const val CORAL_VX = 1.2f

    // Moon (world 9): low gravity, fuel, meteor showers, rovers and the giant UFO.
    /**
     * Under low gravity (a stage's `gravity: low` line, see [Level.lowGravityAt]) the pull is this
     * much a tick instead of [GRAVITY], and a jump starts at [MOON_JUMP_VELOCITY]: a held jump rises
     * about 5.3 tiles (4.5 on Earth) but hangs about 62 ticks (44) and carries about 8 tiles (6).
     */
    const val MOON_GRAVITY = 0.2f
    const val MOON_JUMP_VELOCITY = 6.2f
    /** The double jump adds about 3.5 tiles more. */
    const val MOON_DOUBLE_JUMP_VELOCITY = 5.0f
    /** The fall, and a fast-fall (a swipe down in the air), is no faster than this. */
    const val MOON_MAX_FALL = 4.5f
    /** A fuel can (`+`) fires a jet burst: for this long he climbs at least [FUEL_JET_VY] a tick (about 6 tiles in all), and the double jump is his again. */
    const val FUEL_JET_TICKS = 28
    const val FUEL_JET_VY = 3.0f
    /**
     * A meteor (`?`) keeps this beat: quiet, then [METEOR_WARN_TICKS] of warning (its shadow
     * grows on the ground under it while it falls from the sky: harmless), then [METEOR_IMPACT_TICKS]
     * of impact, [METEOR_W] wide and [METEOR_HEIGHT] high from the ground (a hop clears it).
     */
    const val METEOR_PERIOD = 200
    const val METEOR_WARN_TICKS = 70
    const val METEOR_IMPACT_TICKS = 24
    const val METEOR_W = 14f
    const val METEOR_HEIGHT = 1.5f * TILE
    /** A rover (`-`) drives this far either side of its cell, pausing at each end, once every [ROVER_PERIOD] ticks. */
    const val ROVER_RANGE = 2f * TILE
    const val ROVER_PERIOD = 240
    const val ROVER_W = 16f
    /** Low, but tall enough that a seed thrown standing hits it. */
    const val ROVER_H = 12f
    const val UFO_HP = 18
    /**
     * The UFO's tractor beam: it marks a spot [BEAM_LEAD] ahead (a ring of light on the ground for
     * [BEAM_TELL_TICKS], harmless: the tell), then beams down on it [BEAM_ON_TICKS], [BEAM_W] wide.
     * In it your speed is dragged [BEAM_PULL] under the run speed (by [BEAM_ACCEL] a tick, like a
     * headwind): keep running out of it. It never hurts.
     */
    const val BEAM_LEAD = 10 * TILE
    const val BEAM_TELL_TICKS = 50
    const val BEAM_ON_TICKS = 80
    const val BEAM_W = 2.5f * TILE
    const val BEAM_PULL = 1.2f
    const val BEAM_ACCEL = 0.08f
    /** Its probes: dropped from under it after its hatch glows [UFO_TELL_TICKS], they sink slowly and lie on the ground (hop them). */
    const val PROBE_SIZE = 10f
    const val PROBE_GRAVITY = 0.12f
    /** Its ray: after its eye glows [UFO_TELL_TICKS], a slow shot at head height (slide under it, or jump). */
    const val RAY_SIZE = 12f
    const val RAY_SPEED = 1.3f
    const val UFO_TELL_TICKS = 30

    // Clockwork Tower (world 10): conveyors, gears, pendulums, bells, cuckoos, beetles, pistons, drummers and the Mecha Crow King.
    /** A conveyor belt (`[` back, `]` forward) drives your speed this far off the run speed while you stand on it (about 30% of it)... */
    const val CONVEYOR_SPEED = 0.72f
    /** ...changing it by this much a tick (no faster than the wind: the look-ahead allows for it). */
    const val CONVEYOR_ACCEL = 0.05f
    /** A gear (`:` its hub): its teeth go round the hub this far out, once every [GEAR_PERIOD] ticks... */
    const val GEAR_RADIUS = 2.5f * TILE
    const val GEAR_PERIOD = 360
    /** ...this many of them, evenly spaced, each a one-way platform this wide. */
    const val GEAR_TEETH = 6
    const val GEAR_TOOTH_W = 1.5f * TILE
    /** A pendulum (`'` its pivot) hangs its bob this far below the pivot... */
    const val PENDULUM_LENGTH = 5f * TILE
    /** ...and swings it this many radians either side of straight down, once every [PENDULUM_PERIOD] ticks... */
    const val PENDULUM_SWING = 0.7f
    const val PENDULUM_PERIOD = 240
    /** ...the bob a one-way platform this wide. */
    const val PENDULUM_BOB_W = 2f * TILE
    /** A rung bell (`"`) slows every hazard, platform and enemy to half speed for this long... */
    const val BELL_SLOW_TICKS = 180
    /** ...and rings again this long after it was rung. */
    const val BELL_REARM_TICKS = 300
    /** A bell's pull rope hangs this far under it (a seed meeting it rings the bell too). */
    const val BELL_ROPE = 10f
    /** A cuckoo (`<`) keeps this beat: in, then [CUCKOO_TELL_TICKS] of its door cracking open (the tell), then [CUCKOO_OUT_TICKS] out. */
    const val CUCKOO_PERIOD = 200
    const val CUCKOO_TELL_TICKS = 40
    const val CUCKOO_OUT_TICKS = 60
    /** Out, it pokes this far out of its door (back towards you, its door at the front of its cell)... */
    const val CUCKOO_W = 1.5f * TILE
    /** ...this tall, its bottom this far over the ground: over a slide, into a standing head. */
    const val CUCKOO_H = 10f
    const val CUCKOO_Y = 12f
    /** A wind-up beetle (`,`) paces this far either side of its cell, once every [BEETLE_PERIOD] ticks. */
    const val BEETLE_RANGE = 1.5f * TILE
    const val BEETLE_PERIOD = 180
    const val BEETLE_W = 14f
    /** Low, but tall enough that a seed thrown standing hits it. */
    const val BEETLE_H = 12f
    /** A steam piston (`\`) keeps this beat: quiet, then [PISTON_STEAM_TICKS] of steam (harmless: the warning), then [PISTON_OUT_TICKS] shot out. */
    const val PISTON_PERIOD = 180
    const val PISTON_STEAM_TICKS = 40
    const val PISTON_OUT_TICKS = 40
    /** Out, it reaches this far from its floor or ceiling (a held jump clears a floor's; a slide passes under a ceiling's written one row over head height)... */
    const val PISTON_REACH = 2.5f * TILE
    /** ...and is this wide, centred in its cell. */
    const val PISTON_W = 12f
    /** A drummer (`` ` ``) fires a cork once every [DRUM_PERIOD] ticks, its drum arm lifting [DRUM_TELL_TICKS] before. */
    const val DRUM_PERIOD = 90
    const val DRUM_TELL_TICKS = 30
    /** Its box on its ledge: a toy soldier, tall enough that a seed thrown standing hits it. */
    const val DRUMMER_W = 12f
    const val DRUMMER_H = 18f
    /** Its corks fly slowly at head height (slide under them, or jump). */
    const val CORK_SIZE = 10f
    const val CORK_SPEED = 1.5f
    /** The Mecha Crow King's hearts in each of his three phases (26 in all, more than any other boss). */
    const val KING_HP_1 = 8
    const val KING_HP_2 = 8
    const val KING_HP_3 = 10
    /**
     * Between phases his suit sparks and staggers at least this long (about 2 s): no attacks, and
     * seeds bounce off. It lasts on to where his next phase is out of a swoop, so he never jumps.
     */
    const val KING_STAGGER_TICKS = 120
    /** Over the stagger's first this many ticks he eases from where his last phase left him to his hover. */
    const val KING_STAGGER_EASE = 40
    /** Phase 3's gear-saws roll at you along the ground, bouncing up to [GEAR_SAW_HOP] once every [GEAR_SAW_BOUNCE] units (hop them). */
    const val GEAR_SAW_SIZE = 12f
    const val GEAR_SAW_SPEED = 2.0f
    const val GEAR_SAW_HOP = 0.6f * TILE
    const val GEAR_SAW_BOUNCE = 40f
    /** Phase 3's spinning gear flies at you at head height (slide under it, or jump). */
    const val GEAR_SPIN_SIZE = 14f
    const val GEAR_SPIN_SPEED = 1.8f
    /**
     * In phase 3 a bell hangs over his arena, this far ahead of you and this high (a double jump
     * and a throw at its top reach it): seed it and his beat runs at half speed ([BELL_SLOW_TICKS]).
     */
    const val KING_BELL_LEAD = 5f * TILE
    const val KING_BELL_Y = 9f * TILE
    const val KING_BELL_SIZE = 16f
    // Rides (batch 31; see [RideKind] and [Game.ride]). Speeds multiply the run speed.
    const val GLIDER_SPEED = 1.0f
    /** Holding lifts the glider this much per tick, up to [GLIDER_MAX_RISE]... */
    const val GLIDER_LIFT = 0.22f
    const val GLIDER_MAX_RISE = 2.2f
    /** ...and letting go it sinks, gaining this much per tick, up to [GLIDER_MAX_SINK]. */
    const val GLIDER_SINK_ACCEL = 0.12f
    const val GLIDER_MAX_SINK = 1.8f
    /** Past its end marker a glider or bubble comes down this fast to land, whatever you press. */
    const val GLIDER_LAND_SINK = 3f
    const val BUBBLE_LAND_SINK = 2.5f
    /** A mine cart rolls faster than a run, and its jump is always this one (no hold, no double). */
    const val CART_SPEED = 1.25f
    const val CART_JUMP = 6.6f
    /** A snowboard is fast downhill. */
    const val BOARD_SPEED = 1.5f
    /** A flip takes this many ticks; landed (not mid-flip), each pays [FLIP_COINS] coins. */
    const val FLIP_TICKS = 24
    const val FLIP_COINS = 2
    /** At most this many flips of one jump are paid (and counted), however long the fall. */
    const val FLIP_MAX_PAID = 1
    /** A bubble drifts along slower than a run and floats up this much per tick... */
    const val BUBBLE_SPEED = 0.75f
    const val BUBBLE_RISE = 0.6f
    /** ...and a press dodges: this much extra speed for [BUBBLE_DASH_TICKS], then a [BUBBLE_DASH_COOLDOWN] wait. */
    const val BUBBLE_DASH_SPEED = 2.4f
    const val BUBBLE_DASH_TICKS = 14
    const val BUBBLE_DASH_COOLDOWN = 30

    // Birds (batch 32; see [Bird]). Abilities act on foot only: a ride keeps its own physics.
    /** The high jumper rises against this share of gravity while jump is held: a held jump goes about a quarter higher, a tap hops as usual. */
    const val HOPPER_RISE = 0.8f
    /** The quick dasher's slide is a dash: this many times the run speed while it lasts. */
    const val DASH_FACTOR = 1.5f
    /** A dash lasts at most this long (a slide's length), only on the ground... */
    const val DASH_TICKS = SLIDE_TICKS
    /** ...and the next waits this long after it ends, however long slide is held. */
    const val DASH_COOLDOWN = 60
    /** The glider, holding jump while falling, falls no faster than this a tick. */
    const val GLIDE_FALL = 1.2f
    /** The tough bird's extra hearts... */
    const val TOUGH_HEARTS = 1
    /** ...and its pace: this share of the run speed, on foot. */
    const val TOUGH_PACE = 0.9f

    /** Spike hitboxes are smaller than their tile so near misses feel fair. */
    const val SPIKE_INSET_X = 3f
    const val SPIKE_HEIGHT = 10f

    /**
     * Pinned against a wall this long counts as a death (a runner can't stand still): Endless
     * ends, a stage respawns at the checkpoint with seeds topped up, so nothing can softlock.
     * Never at a boss's closed gate while its fight is on (issue #214): the fight goes on there,
     * with no clock, until the boss is beaten ([Game.heldAtGate]).
     */
    const val STUCK_TICKS = 180

    /** Endless: ticks after dying before a press starts a new run. */
    const val RESTART_DELAY_TICKS = 30
    /** The level is built at least this far ahead of the player. */
    const val BUILD_AHEAD = 1200f
}
