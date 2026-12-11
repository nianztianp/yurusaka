package io.github.nianztianp.yurusaka.core.route.walk

import io.github.nianztianp.yurusaka.TestFixtures
import io.github.nianztianp.yurusaka.core.model.SlopeProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden routes (`app/src/test/resources/golden/walk_routes.json`, made-up profiles): the route [WalkChoice] shows first and the
 * order of the offered routes, under the Tobler model and under the old `minutes + climb / 4 m` rule, so every ranking change
 * between the two is pinned and explained in the fixture (and `docs/HILLS.md`).
 */
class GoldenWalkRoutesTest {

    private class Golden(val name: String, val candidates: List<WalkCandidate>, val obj: JsonObject) {
        fun int(key: String) = obj.getValue(key).jsonPrimitive.int
        fun ints(key: String) = obj.getValue(key).jsonArray.map { it.jsonPrimitive.int }
    }

    private val routes: List<Golden> by lazy {
        val root = Json.parseToJsonElement(TestFixtures.resource("golden/walk_routes.json")).jsonObject
        root.getValue("routes").jsonArray.map { r ->
            val o = r.jsonObject
            val candidates = o.getValue("candidates").jsonArray.map { c ->
                val co = c.jsonObject
                val segments = co.getValue("segments").jsonArray.map { s ->
                    val pair = s.jsonArray
                    pair[0].jsonPrimitive.double to pair[1].jsonPrimitive.double
                }
                WalkCandidate.of(co.getValue("min").jsonPrimitive.int, profile(segments))
            }
            Golden(o.getValue("name").jsonPrimitive.content, candidates, o)
        }
    }

    private fun legacy(c: List<WalkCandidate>) = c.map { it.copy(effortFactor = null) }

    private fun describe(g: Golden): String = g.name + ": " + g.candidates.mapIndexed { i, c ->
        "#$i ${c.durationMin} min, up ${c.ascentM} m, red ${c.steepM} m, effort %.2f (legacy %.2f)".format(WalkChoice.effort(c), WalkChoice.legacyEffort(c))
    }.joinToString("; ")

    @Test fun fixturesLoadAndEveryCandidateHasAnEffortFactor() {
        assertTrue(routes.size >= 6)
        routes.forEach { g -> g.candidates.forEach { assertNotNull(g.name, it.effortFactor) } }
    }

    @Test fun toblerPicksMatchTheGoldenFixtures() {
        routes.forEach { g ->
            assertEquals(describe(g), g.int("best"), WalkChoice.best(g.candidates))
            assertEquals(describe(g), g.ints("order"), WalkChoice.order(g.candidates))
        }
    }

    @Test fun legacyPicksMatchTheGoldenFixtures() {
        routes.forEach { g ->
            val old = legacy(g.candidates)
            assertEquals(describe(g), g.int("legacyBest"), WalkChoice.best(old))
            assertEquals(describe(g), g.ints("legacyOrder"), WalkChoice.order(old))
        }
    }

    @Test fun onlyTheDocumentedRoutesChangeTheirPick() {
        // docs/HILLS.md lists these two as the intended changes (a wall vs a ramp, a steep descent); everything else keeps its pick.
        val changed = routes.filter { it.int("best") != it.int("legacyBest") }.map { it.name }.toSet()
        assertEquals(setOf("wall_vs_ramp_same_climb", "steep_descent"), changed)
    }

    @Test fun avoidSettingsAreNotAffectedByTheEffortModel() {
        // 急坂なし / 坂なし picks go by minutes and spans only.
        routes.forEach { g ->
            val old = legacy(g.candidates)
            for (label in listOf(WalkLabel.NO_STEEP, WalkLabel.NO_SLOPE)) {
                assertEquals(g.name, WalkChoice.bestAvoiding(old, label), WalkChoice.bestAvoiding(g.candidates, label))
            }
            assertEquals(g.name, WalkChoice.leastSteep(old), WalkChoice.leastSteep(g.candidates))
        }
    }

    companion object {
        /** The profile of a walk made of straight [segments] (length m, grade), sampled every 10 m from a start height of 20 m. */
        fun profile(segments: List<Pair<Double, Double>>, startM: Double = 20.0): SlopeProfile {
            val total = segments.sumOf { it.first }
            val along = ArrayList<Double>()
            var d = 0.0
            while (d < total) {
                along += d
                d += Slope.SAMPLE_M
            }
            along += total
            val heights = along.map { x ->
                var h = startM
                var at = 0.0
                for ((len, grade) in segments) {
                    val part = (x - at).coerceIn(0.0, len)
                    h += part * grade
                    at += len
                }
                h
            }
            return checkNotNull(Slope.profile(along, heights))
        }
    }
}
