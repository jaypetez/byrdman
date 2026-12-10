package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Ghosts and remix bests saved by the Android build from before :core went multiplatform (#28)
 * still load, replay and match. The texts are what that build's [Ghost.encode] and
 * [RemixRecord.encode] wrote for the autopilot's runs: a mace stage, a desert stage with maces and
 * tumbleweeds, a Clockwork stage with gears and a pendulum, and two boss fights (the sin and cos
 * the sim now takes from core's DetMath, and the Float text the stamps hash). core's SavedStampsTest
 * checks the same stamps for every stage, on the JVM and on iOS.
 */
class SavedGhostsTest {
    @Test
    fun `ghosts saved by the earlier build still play to the same end`() {
        for (text in GHOSTS) {
            val ghost = Ghost.decode(text)
            assertNotNull(text.lineSequence().first(), ghost)
            ghost!!
            assertTrue("no longer valid: ${text.lineSequence().first()}", ghost.stillValid())
            assertEquals("written back the same", text, ghost.encode())
        }
    }

    @Test
    fun `remix bests saved by the earlier build are kept when read`() {
        for ((pieces, raw) in REMIX_BESTS) {
            val r = RemixRecord()
            assertTrue(r.decodeKey("r.$pieces", raw))
            val best = r.best(pieces)
            assertNotNull("dropped: r.$pieces=$raw", best)
            best!!
            assertEquals("written back the same", listOf("r.$pieces=$raw"), r.encode())
            assertEquals(raw.substringAfterLast('/'), best.stamp)
        }
    }

    companion object {
        val GHOSTS = listOf(
            "ghost2;score=170;ticks=2293;end=2bd01d3280a99d3e\nbyrdman2:stage:0-2:b1a403b28a12b24a426b9a38b2a103b2a68b2a709b2a73b2a265b9a116\n",
            "ghost2;score=150;ticks=5244;end=931a6112d3db13ca\nbyrdman2:stage:4-4:b1a240b5a46b5a67b5a142b2a103b2a114b5a16b9a106b2a33b5a32b5a9b28a12b24a82b20a127b9a102b9a218b9a13b2a169b5a6b28a4b24a74b5a48b2a237b10a4b12a197b2a70b2a70b2a154b9a96b9a178b2a100b2a31b2a122c1a23b2a221b5a152b5a90b20a231b2a70b2a152b5a45b5a67b5a186b9a84b2a131b2a93b2a7b28a12b24a62b9a35b9a162\n",
            "ghost2;score=310;ticks=4179;end=22d5c7d70dad4be1\nbyrdman2:stage:10-3:b1a288b9a23b10a4b12a769b2a35b5a40b9a38b9a223c1a322b20a6b16a43b14a156b9a38b9a38b9a38b9a308b14a42b14a316b20a6b16a29b10a4b12a213c1a39b2a58c1a58b20a63b9a38b9a181c1a96b9a38b9a38b9a38b9a245\n",
            "ghost2;score=550;ticks=5174;end=3097dc60d6123d93\nbyrdman2:stage:10-5:b1a289b14a604b2a71b2a3b28a12b24a20b2a3b28a12b24a215b2a114c1a38e1a252e1a53b14a8e1a10b28a12b24a28c1a57e1a112b9a17e1a44b2a4e1a51c1a70e1a34e1a65b9a61b2a2e1a177e1a29e1a83b2a21b14a31c1a63c1a57e1a56b5a1e1a48c1a75e1a34e1a66b2a21b14a31c1a63c1a65e1a48b5a1e1a153e1a74c1a116b9a1e1a74b9a1e1a64b9a1e1a37e1a94c1a64e1a51b9a1e1a29e1a44b9a1e1a64b9a1e1a726\n",
            "ghost2;score=840;ticks=4022;end=da5181f6ee539312\nbyrdman2:stage:1-5:b1a217b2a68b2a53b2a182b2a77c1a61c1a70b9a58b2a3b28a12b24a28b2a196b9a81b2a1b28a12b24a53b9a38b9a147b5a19b2a16b5a133b2a38b9a20b2a185b2a53b2a270b9a58b2a3b28a12b24a28b2a300c1a5e1a34e1a59b2a1e1a29e1a69c1a115c1e1a99b2a11e1a89c1a115c1a100b2a1e1a535\n",
        )

        /** `r.<pieces>=<ticks>/<score>/<course>/<par>/<stamp>`: one stamp with its top bit set, one without. */
        val REMIX_BESTS = listOf(
            5 to "1326/100/5_1234567890_797467/1305/af33a8f2",
            5 to "1276/100/5_1234567890_263752/1223/19d5f34d",
            10 to "1957/0/10_1234567890_263752/2040/f785dc69",
        )
    }
}
