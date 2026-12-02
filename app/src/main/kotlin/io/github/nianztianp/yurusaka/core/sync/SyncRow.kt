package io.github.nianztianp.yurusaka.core.sync

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Names of the tables in the backup file. */
object SyncTables {
    const val LABELED_PLACES = "labeled_places"
    const val FAVORITES = "favorites"
    const val LISTS = "lists"
    const val SEARCH_HISTORY = "search_history"

    val ALL = listOf(LABELED_PLACES, FAVORITES, LISTS, SEARCH_HISTORY)

    /** History is sensitive, so it syncs only when the user opted in. */
    fun enabled(historySync: Boolean): Set<String> =
        if (historySync) ALL.toSet() else ALL.filter { it != SEARCH_HISTORY }.toSet()
}

/**
 * One row of a synced table in its remote (snake_case) JSON shape. [id], [updatedAt] and [deleted] are
 * lifted out for merging; [data] is the complete row including those columns.
 */
data class SyncRow(val id: String, val updatedAt: Long, val deleted: Boolean, val data: JsonObject) {
    companion object {
        /** Reads a row from JSON; null when it lacks an id or an `updated_at`. */
        fun fromJson(obj: JsonObject): SyncRow? {
            val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            val updatedAt = obj["updated_at"]?.jsonPrimitive?.longOrNull ?: return null
            val deleted = obj["deleted"]?.jsonPrimitive?.booleanOrNull ?: false
            return SyncRow(id, updatedAt, deleted, obj)
        }
    }
}
