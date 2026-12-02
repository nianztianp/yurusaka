package io.github.nianztianp.yurusaka.core.sync

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Converts a domain object to and from its [SyncRow] (stable column names, used by the backup file). */
interface RowCodec<T> {
    fun toRow(item: T): SyncRow

    /** Null when the row is malformed (it is then skipped instead of crashing the sync). */
    fun fromRow(row: SyncRow): T?
}

object SyncCodecs {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val labeledPlaces: RowCodec<LabeledPlace> = object : RowCodec<LabeledPlace> {
        override fun toRow(item: LabeledPlace): SyncRow = row(item.id, item.updatedAt, item.deleted) {
            put("label", item.label)
            put("icon", item.icon)
            put("place_id", item.placeId)
            put("name", item.name)
            put("lat", item.coord.lat)
            put("lng", item.coord.lng)
            put("address", item.address)
            put("sort_order", item.order)
            put("pinned", item.pinned)
        }

        override fun fromRow(row: SyncRow): LabeledPlace? = runCatching {
            val d = row.data
            LabeledPlace(
                id = row.id,
                label = d.str("label") ?: return null,
                icon = d.str("icon") ?: "star",
                placeId = d.str("place_id"),
                name = d.str("name") ?: return null,
                coord = LatLng(d.dbl("lat") ?: return null, d.dbl("lng") ?: return null),
                address = d.str("address"),
                order = d.int("sort_order") ?: 0,
                pinned = d.bool("pinned") ?: false,
                updatedAt = row.updatedAt,
                deleted = row.deleted,
            )
        }.getOrNull()
    }

    val favorites: RowCodec<FavoritePlace> = object : RowCodec<FavoritePlace> {
        override fun toRow(item: FavoritePlace): SyncRow = row(item.id, item.updatedAt, item.deleted) {
            put("place_id", item.placeId)
            put("name", item.name)
            put("lat", item.coord.lat)
            put("lng", item.coord.lng)
            put("address", item.address)
        }

        override fun fromRow(row: SyncRow): FavoritePlace? = runCatching {
            val d = row.data
            FavoritePlace(
                id = row.id,
                placeId = d.str("place_id"),
                name = d.str("name") ?: return null,
                coord = LatLng(d.dbl("lat") ?: return null, d.dbl("lng") ?: return null),
                address = d.str("address"),
                updatedAt = row.updatedAt,
                deleted = row.deleted,
            )
        }.getOrNull()
    }

    private val refList = ListSerializer(PlaceRef.serializer())

    val lists: RowCodec<PlaceList> = object : RowCodec<PlaceList> {
        override fun toRow(item: PlaceList): SyncRow = row(item.id, item.updatedAt, item.deleted) {
            put("name", item.name)
            put("sort_order", item.order)
            put("items", json.encodeToJsonElement(refList, item.items))
        }

        override fun fromRow(row: SyncRow): PlaceList? = runCatching {
            val d = row.data
            PlaceList(
                id = row.id,
                name = d.str("name") ?: return null,
                order = d.int("sort_order") ?: 0,
                items = d["items"]?.takeIf { it !is JsonNull }?.let { json.decodeFromJsonElement(refList, it) } ?: emptyList(),
                updatedAt = row.updatedAt,
                deleted = row.deleted,
            )
        }.getOrNull()
    }

    val searchHistory: RowCodec<SearchHistoryEntry> = object : RowCodec<SearchHistoryEntry> {
        override fun toRow(item: SearchHistoryEntry): SyncRow = row(item.id, item.updatedAt, item.deleted) {
            put("text", item.text)
            put("place_id", item.placeId)
        }

        override fun fromRow(row: SyncRow): SearchHistoryEntry? = runCatching {
            SearchHistoryEntry(
                id = row.id,
                text = row.data.str("text") ?: return null,
                placeId = row.data.str("place_id"),
                updatedAt = row.updatedAt,
                deleted = row.deleted,
            )
        }.getOrNull()
    }

    private fun row(id: String, updatedAt: Long, deleted: Boolean, fill: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): SyncRow {
        val obj = buildJsonObject {
            put("id", id)
            fill()
            put("updated_at", updatedAt)
            put("deleted", deleted)
        }
        return SyncRow(id, updatedAt, deleted, obj)
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.dbl(key: String): Double? = this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? = this[key]?.jsonPrimitive?.booleanOrNull
}
