package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The stamps a ghost and a remix best are saved with, as the Android build before :core went
 * multiplatform (#28) made them, still come out the same: on the JVM (so saved ghosts and remix
 * bests still load on Android) and on the iOS simulator (so they would load there too).
 *
 * The values were taken from that build (the base of #28's PR): the autopilot's run of every world
 * and bonus stage and of ten remix courses, its end state hashed as `ui/Ghosts.stampOf` hashes it
 * (64-bit FNV-1a of [Game.fingerprint]), its score and time, and each remix's content stamp
 * ([Remix.stamp]) and par. androidApp's SavedGhostsTest loads saved ghost and remix-best text itself.
 */
class SavedStampsTest {
    data class Saved(val stamp: ULong, val score: Int, val ticks: Int)
    data class Remixed(val course: String, val stamp: String, val par: Int, val end: ULong, val score: Int, val ticks: Int)

    /** As `ui/Ghosts.stampOf`. */
    private fun stampOf(g: Game): ULong {
        var h = -0x340d631b7bdddcdbL
        for (ch in g.fingerprint()) {
            h = h xor ch.code.toLong()
            h *= 0x100000001b3L
        }
        return h.toULong()
    }

    @Test
    fun `every stage's autopilot run ends with the stamp the Android build saved`() {
        val content = Content.default
        assertEquals(STAGES.keys, (content.stages + content.bonus).map { it.id }.toSet())
        val got = STAGES.keys.toList().parMap { id ->
            val g = Game.stage(id)
            playOut(g)
            id to Saved(stampOf(g), g.result?.score ?: -1, g.result?.ticks ?: -1)
        }.toMap()
        val bad = STAGES.filter { (id, want) -> got[id] != want }.map { (id, want) -> "$id: saved $want, now ${got[id]}" }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun `remix courses build with the content stamp and par the Android build saved, and their runs end the same`() {
        val content = Content.default
        val bad = REMIXES.parMap { want ->
            val course = Remix.Course.decode(want.course)
            val g = Game.remix(course)
            playOut(g)
            val now = Remixed(want.course, content.remixStamp(course), content.remixPar(course), stampOf(g), g.result?.score ?: -1, g.result?.ticks ?: -1)
            if (now == want) null else "saved $want, now $now"
        }.filterNotNull()
        assertEquals(emptyList(), bad)
    }

    companion object {
        val STAGES: Map<String, Saved> = mapOf(
            "0-1" to Saved(0x5844f7e8a7e19468UL, 250, 2201),
            "0-2" to Saved(0x2bd01d3280a99d3eUL, 170, 2293),
            "0-3" to Saved(0x3ab20ee651713cfeUL, 160, 2032),
            "1-1" to Saved(0xa23b7566dd389b2aUL, 440, 4139),
            "1-2" to Saved(0x6194667947e6b546UL, 560, 4661),
            "1-3" to Saved(0xea9f7f060bd186b8UL, 440, 5186),
            "1-4" to Saved(0x2bc4c41655f551b6UL, 390, 5257),
            "1-5" to Saved(0xda5181f6ee539312UL, 840, 4022),
            "2-1" to Saved(0xe6ee4c5f2ea2925UL, 280, 4956),
            "2-2" to Saved(0x6c91f2b1294b4187UL, 400, 4707),
            "2-3" to Saved(0xa4a15708c3552c90UL, 170, 5239),
            "2-4" to Saved(0x6be4a76ad75c3e9bUL, 100, 5271),
            "2-5" to Saved(0x1c72f6602fd6d94dUL, 560, 4081),
            "3-1" to Saved(0x1a8028fd5b52f137UL, 160, 4790),
            "3-2" to Saved(0x8214915469638964UL, 100, 5082),
            "3-3" to Saved(0xbe01a673564b499eUL, 170, 5143),
            "3-4" to Saved(0xec60ff9f594e56c7UL, 40, 5060),
            "3-5" to Saved(0xaaa4d481239f8dfbUL, 530, 4572),
            "4-1" to Saved(0xb95f3d93506b516dUL, 210, 5216),
            "4-2" to Saved(0xa8ec7d0df1df64cbUL, 160, 5078),
            "4-3" to Saved(0x689d90b8d0953c36UL, 240, 5298),
            "4-4" to Saved(0x931a6112d3db13caUL, 150, 5244),
            "4-5" to Saved(0xdfe2094520e01febUL, 720, 5189),
            "5-1" to Saved(0x1067aa089aba666UL, 200, 5200),
            "5-2" to Saved(0x963c3759be43a14cUL, 110, 4863),
            "5-3" to Saved(0xf6f9b3008c4b4a20UL, 100, 4567),
            "5-4" to Saved(0xcf7dc1043a17412fUL, 150, 4991),
            "5-5" to Saved(0x20a4f74bb3eeaf1cUL, 710, 5285),
            "6-1" to Saved(0x7b8a8de8466af7a2UL, 100, 5250),
            "6-2" to Saved(0xbf01c5a255ae479UL, 160, 5165),
            "6-3" to Saved(0xd885f10711531406UL, 90, 4870),
            "6-4" to Saved(0x2612e9574eb05e89UL, 160, 5019),
            "6-5" to Saved(0xcbad18f25b29ed94UL, 580, 5251),
            "7-1" to Saved(0x4aea38cb19590f89UL, 60, 5182),
            "7-2" to Saved(0xb7e22d519307b66eUL, 190, 5321),
            "7-3" to Saved(0xcd752ce5124ba549UL, 100, 5270),
            "7-4" to Saved(0x9a8b212b17eb5c94UL, 110, 5269),
            "7-5" to Saved(0xb04cff1dd2c83c5UL, 550, 5326),
            "8-1" to Saved(0x1670203ce18b9bf8UL, 160, 4975),
            "8-2" to Saved(0x89563476808f2fcUL, 220, 5173),
            "8-3" to Saved(0x672a901d08c4088cUL, 260, 5238),
            "8-4" to Saved(0x72bb87df7d4eac25UL, 220, 4993),
            "8-5" to Saved(0x94d4d60dc9e6cc7bUL, 750, 4915),
            "9-1" to Saved(0xbdaaa4a47fd2ceaaUL, 360, 4399),
            "9-2" to Saved(0x70d286da79c394e9UL, 340, 4446),
            "9-3" to Saved(0x5f61720c9694db6aUL, 400, 4907),
            "9-4" to Saved(0x9d0f1c8e16ff5f92UL, 480, 4814),
            "9-5" to Saved(0x21d47a603a02afddUL, 620, 4970),
            "10-1" to Saved(0x6e63cdd1fdf8fb0dUL, 40, 4057),
            "10-2" to Saved(0x109a0e53827c9956UL, 80, 4445),
            "10-3" to Saved(0x22d5c7d70dad4be1UL, 310, 4179),
            "10-4" to Saved(0x1929f86fb0dad307UL, 520, 4086),
            "10-5" to Saved(0x3097dc60d6123d93UL, 550, 5174),
            "1-B" to Saved(0x353cb3ba33a43582UL, 1210, 1583),
            "2-B" to Saved(0xd59d9450013746acUL, 1030, 1590),
            "3-B" to Saved(0x52f8515c3bd9f742UL, 1140, 1277),
            "4-B" to Saved(0x1a2a716caa154b40UL, 1020, 1390),
            "5-B" to Saved(0x63bacc875b0d8190UL, 940, 1298),
            "6-B" to Saved(0x4fb44ff02158caaUL, 1000, 1295),
            "7-B" to Saved(0xc61c46ccf4eb8f0fUL, 1000, 1374),
            "8-B" to Saved(0x43801e97faeb240eUL, 1440, 1853),
            "9-B" to Saved(0x6415726028162a80UL, 1180, 1825),
            "10-B" to Saved(0x2f70a1468eefc0ddUL, 1110, 1386),
        )

        val REMIXES = listOf(
            Remixed("5_1234567890_797467", "af33a8f2", 1305, 0x34e2d6d1c006d40UL, 100, 1326),
            Remixed("5_1234567890_673279", "ed35122d", 1328, 0xe1a7f87b443c086dUL, 140, 1356),
            Remixed("5_1234567890_263752", "19d5f34d", 1223, 0xf7eb053b76dd36c2UL, 100, 1276),
            Remixed("5_1234567890_73327", "dfe1657f", 1500, 0xf059d0c9f00d8ad1UL, 100, 1549),
            Remixed("5_1234567890_401880", "289d2a51", 1560, 0x569099f74deb6e40UL, 80, 1564),
            Remixed("10_1234567890_797467", "78112761", 2693, 0x4dcc072c4c11ad30UL, 70, 2681),
            Remixed("10_1234567890_673279", "6908c895", 2543, 0x39511332657077efUL, 60, 2496),
            Remixed("10_1234567890_263752", "f785dc69", 2040, 0x828c602ebef788efUL, 0, 1957),
            Remixed("10_1234567890_73327", "40cc7cc0", 2693, 0x61a2c2cf9564da7aUL, 110, 2678),
            Remixed("10_1234567890_401880", "c56ea897", 2445, 0x59cbe127201e0181UL, 80, 2606),
        )
    }
}
