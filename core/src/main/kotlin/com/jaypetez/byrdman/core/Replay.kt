package com.jaypetez.byrdman.core

/**
 * A recorded run: how it started (Endless and its seed, or a stage) plus every tick's input.
 * [Game] is deterministic, so that is enough to play the run back exactly.
 *
 * Encoded as text, run-length: `byrdman2:endless:42:a120b14a30`, `byrdman2:stage:1-1:...` or
 * `byrdman2:daily:<seed>:...`, and for the variants `byrdman2:iron:1-1:...` and `byrdman2:zen:42:...`.
 * A remix is `byrdman2:remix:<pieces>_<worlds>_<seed>:...` (`remix:5_123_482913`, see [Remix.Course]).
 * An assisted run adds `:h<extra hearts>[s]`, and a run with power-ups `:p<magnet><mega><rocket>` (their
 * upgrade levels, see [PowerUps]) after it, and a run with a bird other than the standard one `:b<id>`
 * (`:bhopper`, see [Bird]) last.
 * Each letter is one tick's [Input.code] (a = nothing, b = jump held, c = slide, e = throw,
 * and so on), followed by how many ticks in a row it repeats. Small enough to paste into a
 * bug report.
 */
data class Replay(
    val mode: Mode,
    val seed: Long,
    val stageId: String,
    val inputs: List<Int>,
    val assist: Assist = Assist.NONE,
    /** An Iron stage run ([Game.iron]). */
    val iron: Boolean = false,
    /** A Zen run ([Game.zen]). */
    val zen: Boolean = false,
    /** A remix's course ([Game.course]); null for every other mode. */
    val course: Remix.Course? = null,
    /** The run's power-ups and their upgrade levels ([Game.powerUps]). */
    val powerUps: PowerUps = PowerUps.NONE,
    /** The bird that played ([Game.bird]). */
    val bird: Bird = Bird.STANDARD,
) {
    init {
        require(!iron || mode == Mode.STAGE) { "Iron is for stages only" }
        require(!zen || mode == Mode.ENDLESS) { "Zen is Endless only" }
        require((course != null) == (mode == Mode.REMIX)) { "A remix, and only a remix, has a course" }
        // The daily, Iron and remixes never have power-ups (Game.powerUpsAllowed): a replay saying they did is damaged.
        require(!powerUps.on || (mode == Mode.STAGE && !iron) || mode == Mode.ENDLESS) { "no power-ups in the daily, Iron or a remix" }
        // Ranked runs use the standard bird (Game.birdAllowed): only stages and Zen record another.
        require(bird == Bird.STANDARD || (mode == Mode.STAGE && !iron) || (mode == Mode.ENDLESS && zen)) { "only stages and Zen play another bird" }
    }


    fun play(content: Content = Content.default): Game = playOn(start(content))

    /** Plays the inputs onto [game], a fresh game built the same way the recorded one was. */
    fun playOn(game: Game): Game {
        for (code in inputs) game.step(Input.fromCode(code))
        return game
    }

    fun start(content: Content = Content.default): Game {
        require(stageId != Game.CUSTOM) { "A custom-level replay has no level in it: build the level and use playOn()" }
        return when (mode) {
            Mode.ENDLESS -> if (zen) Game.zen(seed, content, assist, powerUps, bird) else Game.endless(seed, content, assist, powerUps)
            Mode.DAILY -> Game.daily(seed, content, assist)
            Mode.STAGE -> Game.stage(stageId, content, assist, iron, powerUps, bird = bird)
            Mode.REMIX -> Game.remix(course!!, content, assist)
        }
    }

    fun encode(): String = buildString {
        append(PREFIX).append(':')
        append(
            when (mode) {
                Mode.ENDLESS -> if (zen) "zen:${if (stageId == Game.CUSTOM) Game.CUSTOM else seed.toString()}" else "endless:$seed"
                Mode.DAILY -> "daily:$seed"
                Mode.STAGE -> if (iron) "iron:$stageId" else "stage:$stageId"
                Mode.REMIX -> "remix:${course!!.encode()}"
            },
        ).append(':')
        var i = 0
        while (i < inputs.size) {
            val v = inputs[i]
            var n = 0
            while (i < inputs.size && inputs[i] == v) { n++; i++ }
            append('a' + v).append(n)
        }
        // Only an assisted run adds the assist part, and only a run with power-ups the power-up
        // part (`:p` and the three levels), so older replays read the same.
        if (assist.any) append(":h${assist.extraHearts}").append(if (assist.slowed) "s" else "")
        if (powerUps.on) append(':').append(powerUps.code)
        if (bird != Bird.STANDARD) append(':').append(bird.code)
    }

    companion object {
        private const val PREFIX = "byrdman2"
        private val ASSIST = Regex("h(\\d)(s?)")

        /**
         * Reads [encode]'s text. [maxInputs] bounds how many ticks it may expand to: the counts
         * are summed before anything is expanded, so a damaged or hostile count can't run the
         * memory out.
         */
        fun decode(text: String, maxInputs: Int = Int.MAX_VALUE): Replay {
            val parts = text.trim().split(':')
            require(parts.size in 4..7 && parts[0] == PREFIX) { "Not a byrdman2 replay: ${text.take(80)}" }
            // Then an assist part, a power-up part and a bird part, each optional, in that order.
            var assist = Assist.NONE
            var powerUps = PowerUps.NONE
            var bird = Bird.STANDARD
            var k = 4
            ASSIST.matchEntire(parts.getOrElse(k) { "" })?.let { m ->
                assist = Assist(m.groupValues[1].toInt(), m.groupValues[2] == "s")
                k++
            }
            PowerUps.decode(parts.getOrElse(k) { "" })?.let { powerUps = it; k++ }
            Bird.decode(parts.getOrElse(k) { "" })?.let { bird = it; k++ }
            require(k == parts.size) { "Damaged replay options: ${parts.drop(4)}" }
            // Read by hand, not with a regex: a long body must not recurse the stack away.
            val body = parts[3]
            val codes = ArrayList<Int>()
            val counts = ArrayList<Int>()
            var i = 0
            var total = 0L
            while (i < body.length) {
                val c = body[i]
                require(c in 'a'..'h') { "Damaged replay inputs at $i: ${body.take(80)}" }
                var j = i + 1
                while (j < body.length && body[j] in '0'..'9') j++
                require(j - i - 1 in 1..7) { "Damaged replay inputs at $i: ${body.take(80)}" }
                val n = body.substring(i + 1, j).toInt()
                total += n
                require(total <= maxInputs) { "Replay too long: more than $maxInputs ticks" }
                codes += c - 'a'
                counts += n
                i = j
            }
            val inputs = ArrayList<Int>(total.toInt())
            for (k in codes.indices) repeat(counts[k]) { inputs += codes[k] }
            return when (parts[1]) {
                "endless" -> Replay(Mode.ENDLESS, parts[2].toLong(), "endless", inputs, assist, powerUps = powerUps, bird = bird)
                "stage" -> Replay(Mode.STAGE, 0, parts[2], inputs, assist, powerUps = powerUps, bird = bird)
                "iron" -> Replay(Mode.STAGE, 0, parts[2], inputs, assist, iron = true, powerUps = powerUps, bird = bird)
                // "zen:custom" is a Zen run on a hand-made level: it keeps that id, so start() refuses it.
                "zen" -> if (parts[2] == Game.CUSTOM) Replay(Mode.ENDLESS, 0, Game.CUSTOM, inputs, assist, zen = true, powerUps = powerUps, bird = bird)
                else Replay(Mode.ENDLESS, parts[2].toLong(), "endless", inputs, assist, zen = true, powerUps = powerUps, bird = bird)
                "daily" -> Replay(Mode.DAILY, parts[2].toLong(), Daily.STAGE_ID, inputs, assist, powerUps = powerUps, bird = bird)
                "remix" -> Remix.Course.decode(parts[2]).let { Replay(Mode.REMIX, it.seed, Remix.STAGE_ID, inputs, assist, course = it, powerUps = powerUps, bird = bird) }
                else -> throw IllegalArgumentException("Unknown replay mode '${parts[1]}'")
            }
        }
    }
}

/** Wraps a [Game] and records every input given to it. */
class Recorder(val game: Game) {
    private val inputs = ArrayList<Int>()

    fun step(input: Input) {
        inputs += input.code
        game.step(input)
    }

    fun replay() = Replay(game.mode, game.seed, game.stageId, inputs.toList(), game.assist, game.iron, game.zen, game.course, game.powerUps, game.bird)
}
