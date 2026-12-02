package io.github.nianztianp.yurusaka.data.local

import io.github.nianztianp.yurusaka.core.places.PlaceStorage

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Room rows for the user-data tables. Every synced table carries `updatedAt` + `deleted` (soft delete) for
 * last-write-wins sync (design §7.8). Column types here must match [YurusakaDatabase.MIGRATION_1_2].
 */
@Entity(tableName = "labeled_places")
data class LabeledPlaceEntity(
    @PrimaryKey val id: String,
    val label: String,
    val icon: String,
    val placeId: String?,
    val name: String,
    val lat: Double,
    val lng: Double,
    val address: String?,
    val sortOrder: Int,
    val pinned: Boolean,
    val updatedAt: Long,
    val deleted: Boolean,
    val lastUsedAt: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val id: String,
    val placeId: String?,
    val name: String,
    val lat: Double,
    val lng: Double,
    val address: String?,
    val updatedAt: Long,
    val deleted: Boolean,
)

@Entity(tableName = "place_lists")
data class PlaceListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    /** JSON array of [PlaceRef]. */
    val itemsJson: String,
    val updatedAt: Long,
    val deleted: Boolean,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val id: String,
    val queryText: String,
    val placeId: String?,
    val updatedAt: Long,
    val deleted: Boolean,
)

/** One open tab: [json] is a `TabState` (see `core/tabs/TabJson`). */
@Entity(tableName = "tabs")
data class TabEntity(
    @PrimaryKey val id: String,
    val orderIndex: Int,
    val active: Boolean,
    val json: String,
)

/**
 * One route search or bookmark (design §7.5 / §7.10). [requestJson] is the [RouteRequest] only. Route results
 * must never be written here (Google Maps Platform terms forbid caching); see [RouteHistoryEntry]. It stays on this device.
 */
@Entity(tableName = "route_history")
data class RouteHistoryEntity(
    @PrimaryKey val id: String,
    val requestJson: String,
    val bookmarked: Boolean,
    val updatedAt: Long,
    val deleted: Boolean,
)

// ---- mapping -----------------------------------------------------------------------------------------

private val refListSerializer = ListSerializer(PlaceRef.serializer())
private val entityJson = Json { ignoreUnknownKeys = true }

fun LabeledPlaceEntity.toDomain() = LabeledPlace(
    id, label, icon, placeId, name, LatLng(lat, lng), address, sortOrder, pinned, updatedAt, deleted, lastUsedAt,
)

fun LabeledPlace.toEntity() = PlaceStorage.strip(this).toEntityRaw()

private fun LabeledPlace.toEntityRaw() = LabeledPlaceEntity(
    id, label, icon, placeId, name, coord.lat, coord.lng, address, order, pinned, updatedAt, deleted, lastUsedAt,
)

fun FavoriteEntity.toDomain() = FavoritePlace(id, placeId, name, LatLng(lat, lng), address, updatedAt, deleted)

fun FavoritePlace.toEntity() = PlaceStorage.strip(this).let { FavoriteEntity(it.id, it.placeId, it.name, it.coord.lat, it.coord.lng, it.address, it.updatedAt, it.deleted) }

fun PlaceListEntity.toDomain() = PlaceList(
    id = id,
    name = name,
    order = sortOrder,
    items = runCatching { entityJson.decodeFromString(refListSerializer, itemsJson) }.getOrDefault(emptyList()),
    updatedAt = updatedAt,
    deleted = deleted,
)

fun PlaceList.toEntity() = PlaceStorage.strip(this).toEntityRaw()

private fun PlaceList.toEntityRaw() = PlaceListEntity(
    id, name, order, entityJson.encodeToString(refListSerializer, items), updatedAt, deleted,
)

/** The JSON of a request as stored; only the user's own request, never a response (see [RouteHistoryEntry]). */
fun encodeRouteRequest(request: RouteRequest): String = entityJson.encodeToString(RouteRequest.serializer(), PlaceStorage.strip(request))

/** Null when the stored JSON can't be read (the row is then skipped, not shown broken). */
fun RouteHistoryEntity.toDomainOrNull(): RouteHistoryEntry? = runCatching {
    RouteHistoryEntry(id, entityJson.decodeFromString(RouteRequest.serializer(), requestJson), bookmarked, updatedAt, deleted)
}.getOrNull()

fun SearchHistoryEntity.toDomain() = SearchHistoryEntry(id, queryText, placeId, updatedAt, deleted)

/** A place opened from search is stored as its place id only (the name came from Google, see [PlaceStorage]). */
fun SearchHistoryEntry.toEntity() = SearchHistoryEntity(id, if (placeId != null) "" else text, placeId, updatedAt, deleted)
