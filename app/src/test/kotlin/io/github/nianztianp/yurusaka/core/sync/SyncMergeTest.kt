package io.github.nianztianp.yurusaka.core.sync

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {
    private fun row(id: String, at: Long, deleted: Boolean = false, tag: String = "") =
        SyncRow(id, at, deleted, buildJsonObject { put("id", id); put("updated_at", at); put("deleted", deleted); put("tag", tag) })

    private fun ids(rows: List<SyncRow>) = rows.map { it.id to it.updatedAt }.sortedBy { it.first }

    @Test fun rowsOnOneSideAreCopiedToTheOther() {
        val r = SyncMerge.merge(listOf(row("l", 1)), listOf(row("r", 1)))
        assertEquals(listOf("l" to 1L), ids(r.toPush))
        assertEquals(listOf("r" to 1L), ids(r.toPull))
    }

    @Test fun newerSideWins() {
        val r = SyncMerge.merge(listOf(row("a", 5), row("b", 1)), listOf(row("a", 3), row("b", 4)))
        assertEquals(listOf("a" to 5L), ids(r.toPush))
        assertEquals(listOf("b" to 4L), ids(r.toPull))
    }

    @Test fun identicalRowsAreLeftAlone() {
        val r = SyncMerge.merge(listOf(row("a", 5)), listOf(row("a", 5)))
        assertTrue(r.toPush.isEmpty() && r.toPull.isEmpty())
    }

    @Test fun localDeleteNewerThanRemoteIsPushed() {
        val r = SyncMerge.merge(listOf(row("a", 9, deleted = true)), listOf(row("a", 5)))
        assertEquals(listOf("a" to 9L), ids(r.toPush))
        assertTrue(r.toPull.isEmpty())
    }

    @Test fun remoteDeleteNewerThanLocalIsPulled() {
        val r = SyncMerge.merge(listOf(row("a", 5)), listOf(row("a", 9, deleted = true)))
        assertEquals(listOf("a" to 9L), ids(r.toPull))
        assertTrue(r.toPush.isEmpty())
    }

    @Test fun editAfterRemoteDeleteResurrectsTheRow() {
        val r = SyncMerge.merge(listOf(row("a", 10)), listOf(row("a", 9, deleted = true)))
        assertEquals(listOf("a" to 10L), ids(r.toPush))
    }

    @Test fun tombstoneWinsATie() {
        val a = SyncMerge.merge(listOf(row("a", 5, deleted = true)), listOf(row("a", 5)))
        assertEquals(1, a.toPush.size)
        val b = SyncMerge.merge(listOf(row("a", 5)), listOf(row("a", 5, deleted = true)))
        assertEquals(1, b.toPull.size)
    }

    @Test fun tombstonesNobodyKnowsAboutAreNotCopied() {
        val r = SyncMerge.merge(listOf(row("l", 1, deleted = true)), listOf(row("r", 1, deleted = true)))
        assertTrue(r.toPush.isEmpty() && r.toPull.isEmpty())
    }

    @Test fun duplicateIdsCollapseToTheNewest() {
        val r = SyncMerge.merge(listOf(row("a", 1, tag = "old"), row("a", 8, tag = "new")), emptyList())
        assertEquals("new", r.toPush.single().data["tag"].toString().trim('"'))
    }

    @Test fun mergeIsConvergent() {
        // After applying the result to both sides a second merge has nothing to do.
        val local = mutableMapOf("a" to row("a", 5), "b" to row("b", 1), "c" to row("c", 3, deleted = true))
        val remote = mutableMapOf("a" to row("a", 2), "b" to row("b", 7), "d" to row("d", 4))
        val r = SyncMerge.merge(local.values.toList(), remote.values.toList())
        r.toPush.forEach { remote[it.id] = it }
        r.toPull.forEach { local[it.id] = it }
        val again = SyncMerge.merge(local.values.toList(), remote.values.toList())
        assertTrue(again.toPush.isEmpty() && again.toPull.isEmpty())
    }
}
