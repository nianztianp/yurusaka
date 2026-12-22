package io.github.nianztianp.yurusaka.ui.route

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.data.local.RouteSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The two 「この坂を迂回」 settings in DataStore: defaults, round trip and clamping. */
class HillDetourSettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun withRepo(block: suspend (RouteSettingsRepository) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "s.preferences_pb") })
            runBlocking { block(RouteSettingsRepository(store)) }
        } finally {
            scope.cancel()
        }
    }

    @Test fun defaultsAre10And5() = withRepo { repo ->
        assertEquals(10, repo.detourLimitMin.first())
        assertEquals(5, repo.longClimbMin.first())
    }

    @Test fun valuesAreStoredAndClamped() = withRepo { repo ->
        repo.setDetourLimitMin(17)
        repo.setLongClimbMin(9)
        assertEquals(17, repo.detourLimitMin.first())
        assertEquals(9, repo.longClimbMin.first())
        repo.setDetourLimitMin(1)
        repo.setLongClimbMin(99)
        assertEquals(HillDetour.MIN_DETOUR_LIMIT_MIN, repo.detourLimitMin.first())
        assertEquals(HillDetour.MAX_LONG_CLIMB_MIN, repo.longClimbMin.first())
        repo.setDetourLimitMin(500)
        repo.setLongClimbMin(0)
        assertEquals(HillDetour.MAX_DETOUR_LIMIT_MIN, repo.detourLimitMin.first())
        assertEquals(HillDetour.MIN_LONG_CLIMB_MIN, repo.longClimbMin.first())
    }
}

/** The 坂の避け方 / 歩き方 setting: default, presets round trip, unknown value. */
class WalkAvoidSettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun defaultIsDefaultAndPresetsRoundTrip() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "w.preferences_pb") })
            val repo = RouteSettingsRepository(store)
            runBlocking {
                assertEquals(io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.DEFAULT, repo.walkAvoid.first())
                io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid.entries.forEach {
                    repo.setWalkAvoid(it)
                    assertEquals(it, repo.walkAvoid.first())
                }
            }
        } finally {
            scope.cancel()
        }
    }
}
