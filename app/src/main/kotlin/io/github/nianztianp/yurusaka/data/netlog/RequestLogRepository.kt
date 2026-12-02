package io.github.nianztianp.yurusaka.data.netlog

import io.github.nianztianp.yurusaka.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists request-log records in Room (keeping the newest [REQUEST_LOG_MAX_ENTRIES]) and exposes them
 * to the (later) request-log screen. Implements [RequestLogSink] so it can be handed to the interceptor;
 * writes happen on [scope] so the network thread is never blocked on the database.
 */
@Singleton
class RequestLogRepository @Inject constructor(
    private val dao: RequestLogDao,
    @ApplicationScope private val scope: CoroutineScope,
) : RequestLogSink {

    override fun record(record: RequestLogRecord) {
        scope.launch { dao.insertAndTrim(RequestLogEntity.from(record)) }
    }

    /** Newest first. */
    fun observe(): Flow<List<RequestLogRecord>> = dao.observeLatest(REQUEST_LOG_MAX_ENTRIES).map { rows -> rows.map { it.toRecord() } }

    suspend fun clear() = dao.clear()
}
