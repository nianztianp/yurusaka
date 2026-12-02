package io.github.nianztianp.yurusaka.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TabDao {
    @Query("SELECT * FROM tabs ORDER BY orderIndex ASC")
    suspend fun getAll(): List<TabEntity>

    @Query("DELETE FROM tabs")
    suspend fun clear()

    @Upsert
    suspend fun upsertAll(tabs: List<TabEntity>)

    /** Replaces the stored tabs with [tabs] atomically. */
    @Transaction
    suspend fun replaceAll(tabs: List<TabEntity>) {
        clear()
        upsertAll(tabs)
    }
}

@Dao
interface LabeledPlaceDao {
    @Query("SELECT * FROM labeled_places WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeActive(): Flow<List<LabeledPlaceEntity>>

    @Query("SELECT * FROM labeled_places")
    suspend fun getAll(): List<LabeledPlaceEntity>

    @Query("SELECT * FROM labeled_places WHERE id = :id")
    suspend fun getById(id: String): LabeledPlaceEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM labeled_places WHERE deleted = 0")
    suspend fun maxOrder(): Int

    @Upsert
    suspend fun upsert(entity: LabeledPlaceEntity)

    @Upsert
    suspend fun upsertAll(entities: List<LabeledPlaceEntity>)

    /** Device-local usage stamp; deliberately leaves `updatedAt` alone so it does not sync. */
    @Query("UPDATE labeled_places SET lastUsedAt = :usedAt WHERE id = :id")
    suspend fun markUsed(id: String, usedAt: Long)

    /** Applies rows from the remote / an import with last-write-wins, keeping the local-only `lastUsedAt`. */
    @Transaction
    suspend fun applyPulled(rows: List<LabeledPlaceEntity>) {
        for (row in rows) {
            val current = getById(row.id)
            if (current != null && current.updatedAt > row.updatedAt) continue
            upsert(row.copy(lastUsedAt = current?.lastUsedAt ?: 0))
        }
    }
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites")
    suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT * FROM favorites WHERE id = :id")
    suspend fun getById(id: String): FavoriteEntity?

    @Upsert
    suspend fun upsert(entity: FavoriteEntity)

    @Transaction
    suspend fun applyPulled(rows: List<FavoriteEntity>) {
        for (row in rows) {
            val current = getById(row.id)
            if (current != null && current.updatedAt > row.updatedAt) continue
            upsert(row)
        }
    }
}

@Dao
interface PlaceListDao {
    @Query("SELECT * FROM place_lists WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeActive(): Flow<List<PlaceListEntity>>

    @Query("SELECT * FROM place_lists")
    suspend fun getAll(): List<PlaceListEntity>

    @Query("SELECT * FROM place_lists WHERE id = :id")
    suspend fun getById(id: String): PlaceListEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM place_lists WHERE deleted = 0")
    suspend fun maxOrder(): Int

    @Upsert
    suspend fun upsert(entity: PlaceListEntity)

    @Transaction
    suspend fun applyPulled(rows: List<PlaceListEntity>) {
        for (row in rows) {
            val current = getById(row.id)
            if (current != null && current.updatedAt > row.updatedAt) continue
            upsert(row)
        }
    }
}

@Dao
interface RouteHistoryDao {
    @Query("SELECT * FROM route_history WHERE deleted = 0 ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<RouteHistoryEntity>>

    @Query("SELECT * FROM route_history WHERE deleted = 0 AND bookmarked = 1 ORDER BY updatedAt DESC")
    fun observeBookmarked(): Flow<List<RouteHistoryEntity>>

    @Query("SELECT * FROM route_history WHERE id = :id")
    suspend fun getById(id: String): RouteHistoryEntity?

    /** Live, unbookmarked, newest first, skipping the newest [keep]: the ones the cap retires. Bookmarks are never capped. */
    @Query("SELECT * FROM route_history WHERE deleted = 0 AND bookmarked = 0 ORDER BY updatedAt DESC LIMIT -1 OFFSET :keep")
    suspend fun unbookmarkedBeyond(keep: Int): List<RouteHistoryEntity>

    @Upsert
    suspend fun upsert(entity: RouteHistoryEntity)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history WHERE deleted = 0 ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history")
    suspend fun getAll(): List<SearchHistoryEntity>

    @Query("SELECT * FROM search_history WHERE id = :id")
    suspend fun getById(id: String): SearchHistoryEntity?

    /** Live rows, newest first, skipping the newest [keep]: the ones to retire. */
    @Query("SELECT * FROM search_history WHERE deleted = 0 ORDER BY updatedAt DESC LIMIT -1 OFFSET :keep")
    suspend fun liveBeyond(keep: Int): List<SearchHistoryEntity>

    @Query("SELECT * FROM search_history WHERE deleted = 0")
    suspend fun getLive(): List<SearchHistoryEntity>

    @Upsert
    suspend fun upsert(entity: SearchHistoryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SearchHistoryEntity>)

    @Transaction
    suspend fun applyPulled(rows: List<SearchHistoryEntity>) {
        for (row in rows) {
            val current = getById(row.id)
            if (current != null && current.updatedAt > row.updatedAt) continue
            upsert(row)
        }
    }
}
