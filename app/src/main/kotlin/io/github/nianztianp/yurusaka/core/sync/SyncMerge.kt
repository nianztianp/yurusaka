package io.github.nianztianp.yurusaka.core.sync

/** What to do after comparing a local and a remote copy of one table. */
data class MergeResult(
    /** Rows to write to the remote. */
    val toPush: List<SyncRow>,
    /** Rows to write locally. */
    val toPull: List<SyncRow>,
)

/**
 * Last-write-wins per row by `updated_at` (design §7.8), with soft deletes.
 *
 *  - only on one side → copied to the other, except tombstones, which carry no information there;
 *  - on both sides → the newer `updated_at` wins; on a tie a tombstone beats a live row, otherwise they
 *    are taken as equal.
 */
object SyncMerge {

    fun merge(local: List<SyncRow>, remote: List<SyncRow>): MergeResult {
        val l = newestById(local)
        val r = newestById(remote)
        val push = mutableListOf<SyncRow>()
        val pull = mutableListOf<SyncRow>()

        for ((id, lr) in l) {
            val rr = r[id]
            when {
                rr == null -> if (!lr.deleted) push += lr
                lr.updatedAt > rr.updatedAt -> push += lr
                lr.updatedAt < rr.updatedAt -> pull += rr
                lr.deleted != rr.deleted -> if (lr.deleted) push += lr else pull += rr
            }
        }
        for ((id, rr) in r) {
            if (id !in l && !rr.deleted) pull += rr
        }
        return MergeResult(push, pull)
    }

    /** Duplicate ids inside one list collapse to the newest row (a tombstone wins a tie). */
    private fun newestById(rows: List<SyncRow>): Map<String, SyncRow> {
        val out = LinkedHashMap<String, SyncRow>()
        for (row in rows) {
            val cur = out[row.id]
            if (cur == null || row.updatedAt > cur.updatedAt || (row.updatedAt == cur.updatedAt && row.deleted && !cur.deleted)) {
                out[row.id] = row
            }
        }
        return out
    }
}
