package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Feathers
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * Issue #267 (BH-1203-2): a restored or reinstalled Full Flight owner's stored unlock reads "not
 * owned" (`full_flight.xml` isn't backed up) until the store answers. A World 3+ mission, and a
 * feather mission counting World 3+ feathers, must survive that lock, and also a verified "not
 * owned" on such a phone (kid-safe: dormant, not lost). Only a lapse the store confirms (owned,
 * then checked not owned) retires them (MissionDealTest, FeathersTest).
 */
class RestoredOwnerMissionTest {
    private val seq = 28
    private fun day() = LocalDate(2026, 12, 3)

    /** The backed-up save (byrdman.xml): slot 0 holds World 5's mission, one stage done. */
    private fun restored(): Progress {
        assertEquals("index 28 is World 5's mission", 5, Goals.POOL[seq].world)
        val p = Progress.decode("v=14;pool=${Goals.POOL.size};m0=$seq;mp0=1;m1=0;m2=1;mseq=3")
        assertEquals(seq, p.goals.missions[0].seq)
        assertEquals(1, p.goals.missions[0].progress)
        return p
    }

    private fun assertKept(p: Progress) {
        assertEquals("slot 0 still holds the World 5 mission", seq, p.goals.missions[0].seq)
        assertEquals("with its progress", 1, p.goals.missions[0].progress)
    }

    @Test
    fun `a restored owner's World 5 mission survives launch before the store answers OWNED`() {
        val p = restored()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        // MainActivity: full_flight.xml isn't restored, so the stored unlock is false at launch.
        m.setFullFlight(false, Entitlement.NONE)
        // Then the store answers: the player owns Full Flight.
        m.setFullFlight(true, Entitlement.OWNED)
        assertKept(p)
    }

    @Test
    fun `an unchecked change - the price arriving or offline - and a finished run before the answer retire nothing`() {
        val p = restored()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        m.setFullFlight(false, Entitlement.NONE, checked = false)
        // The price answers before the purchases do: still not the store's word on the purchase.
        m.setFullFlight(false, Entitlement.NONE, price = "$4.99", checked = false)
        // Offline, a World 1 run finishes: the after-run check runs with the lock still unconfirmed.
        assertFalse(p.goals.retireStuck())
        assertKept(p)
        // Nothing new is dealt from a closed world meanwhile.
        assertFalse(p.goals.worldOpen(5))
    }

    @Test
    fun `a verified empty answer on a restored phone keeps the paid world's mission dormant`() {
        val p = restored()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        m.setFullFlight(false, Entitlement.NONE, checked = false)
        assertKept(p)
        // The store's check comes back empty, verified: but the phone never saw it owned, so this
        // is no lapse (a store that hasn't caught up looks the same). Dormant, not lost.
        m.setFullFlight(false, Entitlement.NONE, checked = true)
        assertKept(p)
        assertFalse(p.goals.retireStuck())
        assertKept(p)
        // Nothing new is dealt from the closed world meanwhile.
        assertFalse(p.goals.worldOpen(5))
        // And when the store later says it is owned, the mission is still there to finish.
        m.setFullFlight(true, Entitlement.OWNED, checked = true)
        assertKept(p)
    }

    @Test
    fun `a lapse the store confirms - owned then checked not owned - retires the paid world's mission`() {
        val p = restored()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        // The stored unlock at launch says owned (this phone bought it).
        m.setFullFlight(true, Entitlement.OWNED, checked = false)
        assertKept(p)
        // An unchecked "not owned" (offline) is no lapse yet.
        m.setFullFlight(false, Entitlement.NONE, checked = false)
        assertKept(p)
        m.setFullFlight(true, Entitlement.OWNED, checked = false)
        // The store checks and says it is no longer owned: a confirmed lapse.
        m.setFullFlight(false, Entitlement.NONE, checked = true)
        assertTrue(p.goals.missions.none { it.def.needsFullFlight })
    }

    @Test
    fun `a restored owner's feather mission survives the unconfirmed lock too`() {
        // Slot 0: "find feathers" (pool 20) part done; slot 1: "a full tier" (pool 21).
        val p = Progress.decode("v=9;pool=22;m0=20;mp0=1;m1=21;m2=0;mseq=20")
        assertEquals(listOf(MissionKind.FEATHERS, MissionKind.FEATHER_SET), p.goals.missions.take(2).map { it.def.kind })
        // Every feather of Worlds 1 and 2 found: only World 3+ feathers are left to find.
        for (s in Content.default.stages) {
            val w = Progress.worldOf(s.id)
            if ((w == 1 || w == 2) && Feathers.hasFeathers(s.id)) p.feathers.grantForTests(s.id, Feathers.TIERS)
        }
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        m.setFullFlight(false, Entitlement.NONE)
        m.setFullFlight(true, Entitlement.OWNED)
        assertEquals(
            "both feather missions kept",
            listOf(MissionKind.FEATHERS, MissionKind.FEATHER_SET),
            p.goals.missions.take(2).map { it.def.kind },
        )
        assertEquals(1, p.goals.missions[0].progress)
        // A confirmed lapse (owned, then checked not owned) retires them (FeathersTest pins the rule itself).
        m.setFullFlight(false, Entitlement.NONE, checked = true)
        assertTrue(p.goals.missions.none { it.def.kind == MissionKind.FEATHERS || it.def.kind == MissionKind.FEATHER_SET })
    }

    @Test
    fun `a restored owner's feather missions stay dormant through a verified empty answer`() {
        val p = Progress.decode("v=9;pool=22;m0=20;mp0=1;m1=21;m2=0;mseq=20")
        for (s in Content.default.stages) {
            val w = Progress.worldOf(s.id)
            if ((w == 1 || w == 2) && Feathers.hasFeathers(s.id)) p.feathers.grantForTests(s.id, Feathers.TIERS)
        }
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        m.setFullFlight(false, Entitlement.NONE)
        m.setFullFlight(false, Entitlement.NONE, checked = true)
        assertEquals(listOf(MissionKind.FEATHERS, MissionKind.FEATHER_SET), p.goals.missions.take(2).map { it.def.kind })
        assertEquals(1, p.goals.missions[0].progress)
    }

    @Test
    fun `a lapse stored in an earlier session plus a verified not owned retires the paid world's mission - issue 19`() {
        // The store confirmed the lapse last session, after the progress save: full_flight.xml says
        // not owned and lapsed, while the save still holds World 5's mission.
        val p = restored()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        m.setFullFlight(false, Entitlement.NONE, checked = false, lapsed = true)
        assertKept(p)
        // The store checks and says not owned: no owned-to-not-owned change is seen this session, but
        // the stored lapse makes it a confirmed one.
        m.setFullFlight(false, Entitlement.NONE, checked = true, lapsed = true)
        assertTrue(p.goals.missions.none { it.def.needsFullFlight })
    }

    @Test
    fun `a stored lapse alone - offline or the price arriving - retires nothing until the store answers - issue 19`() {
        val p = restored()
        val m = Menu(Content.default, p, Settings(tutorialDone = true)) { day() }
        m.setFullFlight(false, Entitlement.NONE, checked = false, lapsed = true)
        m.setFullFlight(false, Entitlement.NONE, price = "$4.99", checked = false, lapsed = true)
        assertFalse(p.goals.retireStuck())
        assertKept(p)
        // Bought again on another phone: the store says owned, and the mission is still there.
        m.setFullFlight(true, Entitlement.OWNED, checked = true, lapsed = false)
        assertKept(p)
    }
}
