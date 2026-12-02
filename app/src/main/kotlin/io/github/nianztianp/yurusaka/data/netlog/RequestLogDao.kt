package io.github.nianztianp.yurusaka.data.netlog

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RequestLogDao {
    @Insert
    suspend fun insert(entity: RequestLogEntity)

    /** Newest first. */
    @Query("SELECT * FROM request_log ORDER BY id DESC LIMIT :limit")
    fun observeLatest(limit: Int): Flow<List<RequestLogEntity>>

    @Query("SELECT COUNT(*) FROM request_log")
    suspend fun count(): Int

    /** Keeps only the newest [keep] rows. */
    @Query("DELETE FROM request_log WHERE id NOT IN (SELECT id FROM request_log ORDER BY id DESC LIMIT :keep)")
    suspend fun trimTo(keep: Int)

    @Query("DELETE FROM request_log")
    suspend fun clear()

    @Transaction
    suspend fun insertAndTrim(entity: RequestLogEntity) {
        insert(entity)
        trimTo(REQUEST_LOG_MAX_ENTRIES)
    }
}
