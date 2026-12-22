package io.github.nianztianp.yurusaka.data.local

import io.github.nianztianp.yurusaka.core.places.PlaceStorage
import kotlinx.coroutines.flow.transformLatest

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import io.github.nianztianp.yurusaka.core.route.walk.BriskMode
import io.github.nianztianp.yurusaka.core.route.walk.BriskRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One finished 快走 (database version 4). Numbers and the display names of the route ends only: no route line. Local only (`docs/BRISK_WALK.md` "History").
 */
@Entity(tableName = "brisk_records")
data class BriskRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    /** [BriskMode.name]. */
    val mode: String,
    val durationSec: Int,
    val distanceM: Int,
    val avgMPerMin: Int,
    val targetSec: Int,
    val achieved: Boolean,
    val endedEarly: Boolean,
    val fastSets: Int,
    val fastSec: Int,
    val fromName: String?,
    val toName: String?,
)

fun BriskRecordEntity.toDomain() = BriskRecord(
    id, startedAt, BriskMode.parse(mode), durationSec, distanceM, avgMPerMin, targetSec, achieved, endedEarly,
    fastSets, fastSec, fromName, toName,
)

fun BriskRecord.toEntity() = BriskRecordEntity(
    id, startedAt, mode.name, durationSec, distanceM, avgMPerMin, targetSec, achieved, endedEarly,
    fastSets, fastSec, fromName, toName,
)

@Dao
interface BriskRecordDao {
    @Query("SELECT * FROM brisk_records ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<BriskRecordEntity>>

    @Query("SELECT * FROM brisk_records")
    suspend fun getAll(): List<BriskRecordEntity>

    @Insert
    suspend fun insert(entity: BriskRecordEntity): Long

    @Query("DELETE FROM brisk_records WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM brisk_records")
    suspend fun deleteAll()
}

/**
 * The 快走 history (local only). A route end that is a Google place is stored as `gp:<place id>` (Google's name is not
 * stored, see `PlaceStorage`); [records] shows its name once fetched (memory only).
 */
@Singleton
class BriskRecordRepository @Inject constructor(
    private val dao: BriskRecordDao,
    private val hydrator: io.github.nianztianp.yurusaka.core.places.PlaceHydrator,
) {
    /** Every record, newest first, with `gp:` route ends shown by name (or 「保存した場所」 until fetched). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val records: Flow<List<BriskRecord>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }
        .transformLatest { rows ->
            val ids = rows.flatMap { listOfNotNull(PlaceStorage.placeIdOfKey(it.fromName), PlaceStorage.placeIdOfKey(it.toName)) }.toSet()
            fun named(known: Map<String, io.github.nianztianp.yurusaka.core.model.PlaceRef>) = rows.map { r ->
                fun show(key: String?) = PlaceStorage.placeIdOfKey(key)?.let { known[it]?.name ?: SAVED_PLACE } ?: key
                r.copy(fromName = show(r.fromName), toName = show(r.toName))
            }
            if (ids.isEmpty()) return@transformLatest emit(rows)
            val cached = hydrator.cached(ids)
            emit(named(cached))
            if (cached.size < ids.size) {
                val known = runCatching { hydrator.fetch(ids) }.getOrDefault(cached)
                if (known.size > cached.size) emit(named(known))
            }
        }

    /** The numbers only, with route ends as stored and no place lookups (for statistics such as the profile's history rule). */
    val rawRecords: Flow<List<BriskRecord>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun all(): List<BriskRecord> = dao.getAll().map { it.toDomain() }

    suspend fun add(record: BriskRecord): Long = dao.insert(record.copy(id = 0).toEntity())

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()

    private companion object {
        /** Shown for a Google place whose name could not be fetched (offline). */
        const val SAVED_PLACE = "保存した場所"
    }
}
