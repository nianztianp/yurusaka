package io.github.nianztianp.yurusaka.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import io.github.nianztianp.yurusaka.data.netlog.RequestLogDao
import io.github.nianztianp.yurusaka.data.netlog.RequestLogEntity

/**
 * The app's Room database (design §6 `data/local`). Schemas are exported to `app/schemas`.
 *
 * Google places are stored as their place id only (see `PlaceStorage`). No `fallbackToDestructiveMigration` is used, so
 * every future schema change must come with its own migration.
 */
@Database(
    entities = [
        RequestLogEntity::class,
        TabEntity::class,
        LabeledPlaceEntity::class,
        FavoriteEntity::class,
        PlaceListEntity::class,
        SearchHistoryEntity::class,
        RouteHistoryEntity::class,
        BriskRecordEntity::class,
    ],
    version = YurusakaDatabase.VERSION,
    exportSchema = true,
)
abstract class YurusakaDatabase : RoomDatabase() {
    abstract fun requestLogDao(): RequestLogDao
    abstract fun tabDao(): TabDao
    abstract fun labeledPlaceDao(): LabeledPlaceDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun placeListDao(): PlaceListDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun routeHistoryDao(): RouteHistoryDao
    abstract fun briskRecordDao(): BriskRecordDao

    companion object {
        const val NAME = "yurusaka.db"

        /**
         * Current schema version; `app/schemas/.../<VERSION>.json` must exist. Every future change needs a real
         * [Migration] in [MIGRATIONS] (no destructive fallback: it would wipe the user's places).
         */
        const val VERSION = 1

        val MIGRATIONS: Array<Migration> = emptyArray()
    }
}
