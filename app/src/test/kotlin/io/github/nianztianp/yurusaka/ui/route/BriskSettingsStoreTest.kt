package io.github.nianztianp.yurusaka.ui.route

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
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

/** The 快走 settings in DataStore: defaults, round trip and clamping. */
class BriskSettingsStoreTest {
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

    @Test fun defaults() = withRepo { repo ->
        assertEquals(BriskSettings(), repo.brisk.first())
        assertEquals(BriskMode.INTERVAL, repo.brisk.first().mode)
        assertEquals(false, repo.brisk.first().voice) // voice cues are off until the user turns them on
    }

    @Test fun valuesRoundTrip() = withRepo { repo ->
        repo.setBriskMode(BriskMode.TIME_ATTACK)
        repo.setBriskFastMin(4)
        repo.setBriskSlowMin(2)
        repo.setBriskGoalPercent(25)
        repo.setBriskVibrate(false)
        assertEquals(BriskSettings(BriskMode.TIME_ATTACK, 4, 2, 25, false), repo.brisk.first())
        repo.setBriskVoice(true)
        assertEquals(BriskSettings(BriskMode.TIME_ATTACK, 4, 2, 25, vibrate = false, voice = true), repo.brisk.first())
    }

    @Test fun valuesAreClamped() = withRepo { repo ->
        repo.setBriskFastMin(0)
        repo.setBriskSlowMin(99)
        repo.setBriskGoalPercent(5)
        assertEquals(BriskSettings.MIN_PHASE_MIN, repo.brisk.first().fastMin)
        assertEquals(BriskSettings.MAX_PHASE_MIN, repo.brisk.first().slowMin)
        assertEquals(BriskSettings.MIN_GOAL_PERCENT, repo.brisk.first().goalPercent)
        repo.setBriskGoalPercent(95)
        assertEquals(BriskSettings.MAX_GOAL_PERCENT, repo.brisk.first().goalPercent)
    }

    @Test fun noProfileLeavesTheGoalAtThirty() = withRepo { repo ->
        assertEquals(io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile(), repo.walkingProfile.first())
        assertEquals(30, repo.brisk.first().goalPercent)
        repo.setProfileSex(io.github.nianztianp.yurusaka.core.route.walk.ProfileSex.FEMALE) // no age: still nothing to seed
        assertEquals(30, repo.brisk.first().goalPercent)
    }

    @Test fun profileRoundTripSeedsTheGoalAndDeleteRestoresIt() = withRepo { repo ->
        val sex = io.github.nianztianp.yurusaka.core.route.walk.ProfileSex.MALE
        repo.setProfileAge(45)
        repo.setProfileSex(sex)
        repo.setProfileHeight(172)
        assertEquals(io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile(45, sex, 172), repo.walkingProfile.first())
        assertEquals(20, repo.brisk.first().goalPercent) // seeded from the age
        repo.setProfileAge(80)
        assertEquals(10, repo.brisk.first().goalPercent)
        repo.setProfileAge(null)
        assertEquals(30, repo.brisk.first().goalPercent)
        repo.setProfileAge(45)
        repo.clearWalkingProfile()
        assertEquals(io.github.nianztianp.yurusaka.core.route.walk.WalkingProfile(), repo.walkingProfile.first())
        assertEquals(BriskSettings(), repo.brisk.first()) // exactly the defaults again
    }

    @Test fun aGoalTheUserSetBeatsTheSeededOne() = withRepo { repo ->
        repo.setProfileAge(25)
        assertEquals(25, repo.brisk.first().goalPercent)
        repo.setBriskGoalPercent(40)
        assertEquals(40, repo.brisk.first().goalPercent)
        repo.clearWalkingProfile()
        assertEquals(40, repo.brisk.first().goalPercent) // an explicit choice stays
    }

    @Test fun profileValuesAreClamped() = withRepo { repo ->
        repo.setProfileAge(3)
        repo.setProfileHeight(999)
        assertEquals(10, repo.walkingProfile.first().age)
        assertEquals(220, repo.walkingProfile.first().heightCm)
    }
}
