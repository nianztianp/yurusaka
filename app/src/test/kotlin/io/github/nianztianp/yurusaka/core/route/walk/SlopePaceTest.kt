package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import io.github.nianztianp.yurusaka.core.route.walk.GoldenWalkRoutesTest.Companion.profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.tan

/** The Tobler time model (`SlopePace.kt`, `docs/HILLS.md` "Tobler time model"): table values, scaling and the integration. */
class SlopePaceTest {

    // ---- Tobler's function ----------------------------------------------------------------------------------------

    @Test fun toblerTable() {
        // grade (rise / run) -> km/h, from 6 e^(-3.5 |s + 0.05|)
        val table = listOf(
            -0.05 to 6.0,
            0.0 to 5.0367,
            0.05 to 4.2281,
            0.10 to 3.5493,
            0.20 to 2.5012,
            -0.10 to 5.0367, // symmetric around −5 %
            -0.30 to 2.5012,
        )
        for ((grade, kmh) in table) assertEquals("grade $grade", kmh, Tobler.kmh(grade), 1e-3)
        assertEquals(5.0367, Tobler.FLAT_KMH, 1e-3)
    }

    @Test fun sixKmhAtMinusFivePercentIsTheDegreeFormOfMinus286() {
        // "6 km/h at −2.86°": tan 2.86° is a grade of 5 %.
        assertEquals(6.0, Tobler.kmh(tan(Math.toRadians(-2.86))), 1e-3)
        // 5 km/h is reached at +0.21 % and −10.21 %, not at −2.86 % (which gives about 5.57 km/h).
        assertEquals(5.0, Tobler.kmh(0.0021), 1e-3)
        assertEquals(5.0, Tobler.kmh(-0.1021), 1e-3)
        assertEquals(5.567, Tobler.kmh(-0.0286), 1e-3)
    }

    @Test fun speedFallsAwayFromMinusFivePercentAndIsClamped() {
        var last = Tobler.kmh(-0.05)
        for (i in 1..40) {
            val v = Tobler.kmh(-0.05 + i * 0.01)
            assertTrue("up ${i}", v < last)
            last = v
        }
        last = Tobler.kmh(-0.05)
        for (i in 1..40) {
            val v = Tobler.kmh(-0.05 - i * 0.01)
            assertTrue("down ${i}", v < last)
            last = v
        }
        assertEquals(Tobler.kmh(Tobler.MAX_GRADE), Tobler.kmh(3.0), 1e-12)
        assertEquals(Tobler.kmh(-Tobler.MAX_GRADE), Tobler.kmh(-3.0), 1e-12)
    }

    @Test fun scaledByTheUsersFlatPace() {
        assertEquals(4.8, Tobler.kmh(0.0, 4.8), 1e-9)
        assertEquals(4.8 * 6.0 / 5.0367, Tobler.kmh(-0.05, 4.8), 1e-3)
        assertEquals(4.8 * 3.5493 / 5.0367, Tobler.kmh(0.10, 4.8), 1e-3)
    }

    @Test fun timeFactorIsRelativeToTheFlat() {
        assertEquals(1.0, Tobler.timeFactor(0.0), 1e-12)
        assertEquals(5.0367 / 6.0, Tobler.timeFactor(-0.05), 1e-3) // 0.839: 16 % quicker
        assertEquals(5.0367 / 3.5493, Tobler.timeFactor(0.10), 1e-3) // 1.419
        assertEquals(1.0, Tobler.timeFactor(-0.10), 1e-9)
    }

    // ---- effort weight ----------------------------------------------------------------------------------------------

    @Test fun effortWeightCreditsNoSpeedUpAndWeighsTheSlowDown() {
        assertEquals(1.0, SlopeTime.effort(0.84), 1e-12)
        assertEquals(1.0, SlopeTime.effort(1.0), 1e-12)
        assertEquals(1.0 + SlopeTime.HILL_WEIGHT * 0.2, SlopeTime.effort(1.2), 1e-12)
    }

    @Test fun metresOfClimbPerEffortMinuteAt80mPerMinute() {
        // Calibration against the old rule (4 m of climb = 1 minute): the cost of one metre of height at grade g on a walk of
        // 80 m/min is HILL_WEIGHT × (f(g) − 1) / (80 g) minutes.
        fun metresPerMinute(g: Double) = 80.0 * g / (SlopeTime.HILL_WEIGHT * (Tobler.timeFactor(g) - 1.0))
        assertEquals(4.41, metresPerMinute(0.02), 0.01)
        assertEquals(4.18, metresPerMinute(0.05), 0.01)
        assertEquals(3.96, metresPerMinute(0.08), 0.01)
        assertEquals(3.48, metresPerMinute(0.15), 0.01)
    }

    // ---- integration over a profile ---------------------------------------------------------------------------------

    @Test fun flatRouteHasFactorOne() {
        val flat = profile(listOf(1000.0 to 0.0))
        assertEquals(1.0, SlopeTime.timeFactor(flat)!!, 1e-9)
        assertEquals(1.0, SlopeTime.effortFactor(flat)!!, 1e-9)
        assertEquals(1000.0, SlopeTime.weightedM(flat, 0.0, 1000.0)!!, 1e-6)
        assertEquals(250.0, SlopeTime.weightedM(flat, 100.0, 350.0)!!, 1e-6)
    }

    @Test fun aSteadyClimbIntegratesItsTimeFactor() {
        // 1000 m at 6 %: away from the ends (smoothing) every metre is Tobler's 6 % metre.
        val p = profile(listOf(1000.0 to 0.06))
        assertEquals(0.06, SlopeTime.gradeAt(p, 500.0)!!, 1e-9)
        assertEquals(200.0 * Tobler.timeFactor(0.06), SlopeTime.weightedM(p, 400.0, 600.0)!!, 1e-6)
        assertTrue(SlopeTime.timeFactor(p)!! > 1.2)
    }

    @Test fun effortGrowsWithTheClimb() {
        val efforts = listOf(0.0, 5.0, 10.0, 20.0, 30.0).map { climb ->
            SlopeTime.effortFactor(profile(listOf(300.0 to 0.0, climb / 0.05 to 0.05, (700.0 - climb / 0.05) to 0.0)))!!
        }
        assertEquals(1.0, efforts.first(), 1e-9)
        efforts.zipWithNext().forEach { (a, b) -> assertTrue("$a < $b", a < b) }
    }

    @Test fun theSameClimbCostsMoreWhenSteep() {
        val wall = profile(listOf(300.0 to 0.0, 100.0 to 0.20, 400.0 to 0.0))
        val ramp = profile(listOf(150.0 to 0.0, 500.0 to 0.04, 150.0 to 0.0))
        assertEquals(wall.ascentM, ramp.ascentM)
        assertTrue(SlopeTime.effortFactor(wall)!! > SlopeTime.effortFactor(ramp)!!)
    }

    @Test fun gentleDescentIsQuickerButNoEffortBonusAndSteepDescentCosts() {
        val gentle = profile(listOf(1000.0 to -0.05))
        assertTrue(SlopeTime.timeFactor(gentle)!! < 0.9)
        assertEquals(1.0, SlopeTime.effortFactor(gentle)!!, 1e-9)
        val steep = profile(listOf(300.0 to 0.0, 200.0 to -0.18, 300.0 to 0.0))
        assertTrue(SlopeTime.effortFactor(steep)!! > 1.1)
    }

    @Test fun noSamplesMeansNoFactor() {
        val old = SlopeProfile(ascentM = 10, descentM = 0, spans = emptyList(), steepestPercent = 0)
        assertNull(SlopeTime.timeFactor(old))
        assertNull(SlopeTime.effortFactor(old))
        assertNull(SlopeTime.weightedM(old, 0.0, 100.0))
        assertNull(SlopeTime.gradeAt(old, 10.0))
        assertNull(WalkCandidate.of(10, old).effortFactor)
        assertNull(WalkCandidate.of(10, null).effortFactor)
    }

    @Test fun candidateEffortUsesTheFactorAndFallsBackToTheOldRule() {
        val c = WalkCandidate.of(10, profile(listOf(300.0 to 0.0, 200.0 to 0.05, 300.0 to 0.0)))
        assertEquals(10 * c.effortFactor!!, WalkChoice.effort(c), 1e-9)
        val legacy = c.copy(effortFactor = null)
        assertEquals(10 + c.ascentM!! / WalkChoice.CLIMB_M_PER_MIN, WalkChoice.effort(legacy), 1e-9)
        assertEquals(WalkChoice.legacyEffort(c), WalkChoice.effort(legacy), 1e-9)
    }
}
