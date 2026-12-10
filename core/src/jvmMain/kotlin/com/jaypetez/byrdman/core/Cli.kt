package com.jaypetez.byrdman.core

/**
 * Plays the game in a terminal, no phone needed. The autopilot plays.
 *
 *   ./gradlew :core:run --args="--stage 0-1 --watch"           a stage, animated as text
 *   ./gradlew :core:run --args="--endless --seed 7 --ticks 3600"
 *   ./gradlew :core:run --args="--daily 20261126"              that date's daily challenge
 *   ./gradlew :core:run --args="--replay byrdman2:stage:0-1:b1a200"
 */
fun main(args: Array<String>) {
    var stage: String? = null
    var daily: Int? = null
    var seed = 1L
    var ticks = 3600 * 5
    var watch = false
    var replayText: String? = null
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--stage" -> stage = args[++i]
            "--endless" -> stage = null
            "--daily" -> daily = args[++i].toInt()
            "--seed" -> seed = args[++i].toLong()
            "--ticks" -> ticks = args[++i].toInt()
            "--watch" -> watch = true
            "--replay" -> replayText = args[++i]
            else -> {
                System.err.println("usage: [--stage ID | --endless | --daily YYYYMMDD] [--seed N] [--ticks N] [--watch] [--replay TEXT]")
                return
            }
        }
        i++
    }

    if (replayText != null) {
        println(AsciiRenderer.render(Replay.decode(replayText).play()))
        return
    }

    val rec = Recorder(
        when {
            daily != null -> Game.daily(Daily.seed(daily))
            stage != null -> Game.stage(stage)
            else -> Game.endless(seed)
        },
    )
    val bot = Autopilot()
    for (t in 0 until ticks) {
        rec.step(bot.decide(rec.game))
        if (watch && t % 2 == 0) {
            print("\u001b[H\u001b[2J")
            println(AsciiRenderer.render(rec.game))
            Thread.sleep(33)
        }
        if (rec.game.phase == Phase.GAME_OVER || rec.game.phase == Phase.FINISHED) break
    }
    val g = rec.game
    println(AsciiRenderer.render(g))
    println()
    g.result?.let { println("finished: $it  stars=${it.stars}") }
    val replay = rec.replay().encode()
    println("replay (${replay.length} chars): ${if (replay.length <= 300) replay else replay.take(300) + "..."}")
}
