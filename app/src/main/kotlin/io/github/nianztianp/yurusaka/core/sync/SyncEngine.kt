package io.github.nianztianp.yurusaka.core.sync

/** The local side of one synced table (Room in the app). */
interface SyncCollection {
    val table: String

    /** Every local row including tombstones. */
    suspend fun localRows(): List<SyncRow>

    /**
     * Writes [rows] locally. Implementations must re-check last-write-wins per row (skip a row when the local
     * copy is newer by now), because the user may have edited while the sync was running.
     */
    suspend fun applyPulled(rows: List<SyncRow>)
}

/** The other side of a merge (the backup file being imported). */
interface RemoteSyncStore {
    suspend fun fetch(table: String): List<SyncRow>
    suspend fun upsert(table: String, rows: List<SyncRow>)
}

data class SyncReport(val pushed: Map<String, Int>, val pulled: Map<String, Int>) {
    val totalPushed: Int get() = pushed.values.sum()
    val totalPulled: Int get() = pulled.values.sum()
}

/** Orchestrates a two-way sync and the local-only import of an export file. */
class SyncEngine(private val collections: List<SyncCollection>, private val batchSize: Int = 200) {

    /** Syncs the [tables] that are enabled, in collection order. Errors propagate to the caller. */
    suspend fun sync(remote: RemoteSyncStore, tables: Set<String> = SyncTables.ALL.toSet()): SyncReport {
        val pushed = linkedMapOf<String, Int>()
        val pulled = linkedMapOf<String, Int>()
        for (c in collections) {
            if (c.table !in tables) continue
            val merge = SyncMerge.merge(c.localRows(), remote.fetch(c.table))
            if (merge.toPull.isNotEmpty()) c.applyPulled(merge.toPull)
            merge.toPush.chunked(batchSize).forEach { remote.upsert(c.table, it) }
            pushed[c.table] = merge.toPush.size
            pulled[c.table] = merge.toPull.size
        }
        return SyncReport(pushed, pulled)
    }

    /** Merges rows from an export file into the local data with the same last-write-wins rule. */
    suspend fun importRows(rows: Map<String, List<SyncRow>>): Map<String, Int> {
        val applied = linkedMapOf<String, Int>()
        for (c in collections) {
            val incoming = rows[c.table] ?: continue
            val toPull = SyncMerge.merge(c.localRows(), incoming).toPull
            if (toPull.isNotEmpty()) c.applyPulled(toPull)
            applied[c.table] = toPull.size
        }
        return applied
    }
}
