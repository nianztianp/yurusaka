package io.github.nianztianp.yurusaka.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.nianztianp.yurusaka.core.route.along.KeywordSet
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskSettings
import io.github.nianztianp.yurusaka.core.route.walk.HillDetour
import io.github.nianztianp.yurusaka.core.route.walk.TransitSuggest
import io.github.nianztianp.yurusaka.core.route.walk.WalkAvoid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Route settings kept in DataStore: 坂の避け方, 「この坂を迂回」 numbers, 快走, the train / bus suggestion threshold and the
 * keywords of the last 「ルート沿いで探す」. Settings only: no route results are stored.
 */
@Singleton
class RouteSettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    /** 坂の避け方: which walking route is shown first (`docs/HILLS.md`). */
    val walkAvoid: Flow<WalkAvoid> = safeData(store).map { WalkAvoid.parse(it[WALK_AVOID]) }

    /** 階段を避ける (OpenStreetMap route only, `ValhallaCosting`); default off. */
    val avoidStairs: Flow<Boolean> = safeData(store).map { it[AVOID_STAIRS] ?: false }

    /** 迂回してよい時間 (分): the card recommends a detour of at most this many extra minutes (`HillDetour`). */
    val detourLimitMin: Flow<Int> = safeData(store).map { HillDetour.clampDetourLimit(it[DETOUR_LIMIT]) }

    /** 長い坂とみなす時間 (分): a climb longer than this may be detoured up to twice its climb time. */
    val longClimbMin: Flow<Int> = safeData(store).map { HillDetour.clampLongClimb(it[LONG_CLIMB]) }

    /** 快走 settings (`docs/BRISK_WALK.md`): mode (also the last one used), interval minutes, goal percent, vibration, voice (default off). */
    val brisk: Flow<BriskSettings> = safeData(store).map {
        BriskSettings(
            mode = BriskMode.parse(it[BRISK_MODE]),
            fastMin = BriskSettings.clampPhaseMin(it[BRISK_FAST_MIN]),
            slowMin = BriskSettings.clampPhaseMin(it[BRISK_SLOW_MIN]),
            goalPercent = BriskSettings.clampGoal(it[BRISK_GOAL]),
            vibrate = it[BRISK_VIBRATE] ?: true,
            voice = it[BRISK_VOICE] ?: false,
        )
    }



    /** The keywords of the last 「ルート沿いで探す」, preselected the next time (コンビニ, まいばすけっと …). */
    val alongLastKeywords: Flow<List<String>> = safeData(store).map { KeywordSet.decode(it[ALONG_LAST_KEYWORDS]) }

    suspend fun setWalkAvoid(a: WalkAvoid) {
        store.edit { it[WALK_AVOID] = a.name }
    }

    suspend fun setAvoidStairs(on: Boolean) {
        store.edit { it[AVOID_STAIRS] = on }
    }

    suspend fun setDetourLimitMin(minutes: Int) {
        store.edit { it[DETOUR_LIMIT] = HillDetour.clampDetourLimit(minutes) }
    }

    suspend fun setLongClimbMin(minutes: Int) {
        store.edit { it[LONG_CLIMB] = HillDetour.clampLongClimb(minutes) }
    }

    suspend fun setBriskMode(mode: BriskMode) {
        store.edit { it[BRISK_MODE] = mode.name }
    }

    suspend fun setBriskFastMin(minutes: Int) {
        store.edit { it[BRISK_FAST_MIN] = BriskSettings.clampPhaseMin(minutes) }
    }

    suspend fun setBriskSlowMin(minutes: Int) {
        store.edit { it[BRISK_SLOW_MIN] = BriskSettings.clampPhaseMin(minutes) }
    }

    suspend fun setBriskGoalPercent(percent: Int) {
        store.edit { it[BRISK_GOAL] = BriskSettings.clampGoal(percent) }
    }

    suspend fun setBriskVibrate(on: Boolean) {
        store.edit { it[BRISK_VIBRATE] = on }
    }

    suspend fun setBriskVoice(on: Boolean) {
        store.edit { it[BRISK_VOICE] = on }
    }

    suspend fun setAlongLastKeywords(keywords: List<String>) {
        store.edit { it[ALONG_LAST_KEYWORDS] = KeywordSet.encode(KeywordSet.normalize(keywords)) }
    }

    /** Walks longer than this get the 「電車・バスで行く」 card (設定 → 電車・バスの提案). */
    val transitSuggestMin: Flow<Int> = safeData(store).map { TransitSuggest.clamp(it[TRANSIT_SUGGEST]) }

    suspend fun setTransitSuggestMin(minutes: Int) {
        store.edit { it[TRANSIT_SUGGEST] = TransitSuggest.clamp(minutes) }
    }

    private companion object {
        val WALK_AVOID = stringPreferencesKey("walk_avoid")
        val AVOID_STAIRS = booleanPreferencesKey("valhalla_avoid_stairs")
        val DETOUR_LIMIT = intPreferencesKey("hill_detour_limit_min")
        val LONG_CLIMB = intPreferencesKey("hill_long_climb_min")
        val BRISK_MODE = stringPreferencesKey("brisk_mode")
        val BRISK_FAST_MIN = intPreferencesKey("brisk_fast_min")
        val BRISK_SLOW_MIN = intPreferencesKey("brisk_slow_min")
        val BRISK_GOAL = intPreferencesKey("brisk_goal_percent")
        val BRISK_VIBRATE = booleanPreferencesKey("brisk_vibrate")
        val BRISK_VOICE = booleanPreferencesKey("brisk_voice")
        val TRANSIT_SUGGEST = intPreferencesKey("transit_suggest_min")
        val ALONG_LAST_KEYWORDS = stringPreferencesKey("along_last_keywords")
    }
}
