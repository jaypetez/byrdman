package com.jaypetez.byrdman

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.DetMath
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI

/**
 * Ghosts saved on Android before #28 were stamped with the sim's sin and cos from ART's `Math`
 * (bionic's libm). The sim now uses DetMath (fdlibm). This plays every argument the sim can pass
 * to them (Motion.kt: every wave period, the pendulum and mace angles, every gear angle and tooth,
 * the tumbleweed hop, the gear-saw bounce, every boss bob) through both, the old way and the new,
 * and checks the Float the sim keeps is the same. If it is, no saved ghost's replay can change.
 */
@RunWith(AndroidJUnit4::class)
class SimTrigDeviceTest {
    private var compared = 0
    private val diffs = ArrayList<String>()

    private fun same(site: String, arg: Any, old: Float, new: Float) {
        compared++
        if (old.toRawBits() != new.toRawBits() && diffs.size < 50) diffs += "$site($arg): Math $old vs DetMath $new"
    }

    /** Every remainder `wave` can see for [period], negative ones too (a lagged clock). */
    private fun remainders(period: Int) = -(period - 1) until period

    private fun waveArg(m: Int, period: Int) = 2.0 * PI * m / period

    @Test
    fun everySinAndCosTheSimTakesGivesTheSameFloatAsArtMath() {
        val periods = mapOf(
            "mover" to Config.MOVER_PERIOD, "neon" to Config.NEON_PERIOD, "pendulum" to Config.PENDULUM_PERIOD,
            "beetle" to Config.BEETLE_PERIOD, "saw" to Config.SAW_PERIOD, "flyerX" to Config.FLYER_PERIOD * 2,
            "flyerY" to Config.FLYER_PERIOD, "fireBat" to Config.FIRE_BAT_PERIOD, "pigeon" to Config.PIGEON_STRUT_PERIOD,
            "puffer" to 120, "scorpion" to Config.SCORPION_PERIOD, "hover" to Config.HOVER_PERIOD, "mace" to Config.MACE_PERIOD,
        )
        // Motion.wave (Motion.kt:18), and what the pendulum (:53, :55) and the mace (:1165, :1167) do with it.
        for ((name, period) in periods) for (m in remainders(period)) {
            val x = waveArg(m, period)
            val oldWave = Math.sin(x).toFloat()
            val newWave = DetMath.sin(x).toFloat()
            same("wave/$name", "$m/$period", oldWave, newWave)
            if (name == "pendulum") {
                val oldA = Config.PENDULUM_SWING * oldWave
                val newA = Config.PENDULUM_SWING * newWave
                same("pendulum.sin", "$m/$period", Math.sin(oldA.toDouble()).toFloat(), DetMath.sin(newA))
                same("pendulum.cos", "$m/$period", Math.cos(oldA.toDouble()).toFloat(), DetMath.cos(newA))
            }
            if (name == "mace") {
                val oldA = Config.MACE_SWING * oldWave
                val newA = Config.MACE_SWING * newWave
                same("mace.sin", "$m/$period", Math.sin(oldA.toDouble()).toFloat(), DetMath.sin(newA))
                same("mace.cos", "$m/$period", Math.cos(oldA.toDouble()).toFloat(), DetMath.cos(newA))
            }
            if (name == "beetle") same("beetlePace.cos", "$m/$period", Math.cos(x).toFloat(), DetMath.cos(x).toFloat()) // :107, drawing only
        }
        // Gears (:69, :72): every beat of GEAR_PERIOD and every tooth.
        for (t in 0 until Config.GEAR_PERIOD) for (k in 0 until Config.GEAR_TEETH) {
            val a = PI / 2 - 2.0 * PI * t / Config.GEAR_PERIOD + 2.0 * PI * k / Config.GEAR_TEETH
            same("gear.cos", "$t,$k", Math.cos(a).toFloat(), DetMath.cos(a).toFloat())
            same("gear.sin", "$t,$k", Math.sin(a).toFloat(), DetMath.sin(a).toFloat())
        }
        // The tumbleweed's hop (:423).
        val b = Config.TUMBLE_BOUNCE
        for (m in remainders(b)) { val x = PI * m / b; same("tumble.sin", m, Math.sin(x).toFloat(), DetMath.sin(x).toFloat()) }
        // The gear-saw's bounce (:852): it travels GEAR_SAW_SPEED a tick, up to 1.5 shot ranges.
        var travelled = 0f
        while (travelled <= Config.SHOT_RANGE * 1.5f + Config.GEAR_SAW_SPEED) {
            val x = PI * travelled / Config.GEAR_SAW_BOUNCE
            same("gearSaw.sin", travelled, Math.sin(x).toFloat(), DetMath.sin(x).toFloat())
            travelled += Config.GEAR_SAW_SPEED
        }
        // Every boss's bob (:1020), its phases' too.
        val bobs = EntityKind.values().filter { it.boss }.flatMap { k -> Motion.pattern(k).let { p -> listOf(p.bob) + p.phases.map { it.bob } } }.toSet()
        assertTrue("bosses found", bobs.isNotEmpty())
        for (bob in bobs) for (m in remainders(bob)) {
            val x = 2.0 * PI * m / bob
            same("bossHover.sin", "$m/$bob", Math.sin(x).toFloat(), DetMath.sin(x).toFloat())
        }
        android.util.Log.i("SimTrigDeviceTest", "compared $compared, differ ${diffs.size}: $diffs")
        assertEquals("compared $compared", emptyList<String>(), diffs)
    }
}
