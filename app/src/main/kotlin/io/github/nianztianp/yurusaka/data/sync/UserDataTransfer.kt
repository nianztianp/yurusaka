package io.github.nianztianp.yurusaka.data.sync

import io.github.nianztianp.yurusaka.core.export.UserDataExport
import io.github.nianztianp.yurusaka.core.sync.SyncEngine
import javax.inject.Inject
import javax.inject.Singleton

/** Export / import of all user data as one JSON file (design §7.8). */
@Singleton
class UserDataTransfer @Inject constructor(collections: LocalSyncCollections) {
    private val engine = SyncEngine(collections.all)
    private val sources = collections.all

    suspend fun export(): String =
        UserDataExport.encode(sources.associate { it.table to it.localRows() }, System.currentTimeMillis())

    /** Merges the file into local data with last-write-wins; returns the number of rows applied. Throws `ImportException`. */
    suspend fun import(text: String): Int = engine.importRows(UserDataExport.decode(text)).values.sum()
}
