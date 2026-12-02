package io.github.nianztianp.yurusaka.data.local

import io.github.nianztianp.yurusaka.core.places.PlaceHydrator
import io.github.nianztianp.yurusaka.core.places.PlaceStorage
import io.github.nianztianp.yurusaka.core.model.RouteEndpoint
import kotlinx.coroutines.flow.transformLatest

import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.LabeledPlace
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.RouteHistoryEntry
import io.github.nianztianp.yurusaka.core.model.RouteRequest
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.core.places.MyPlacesOrdering
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The user's own data: my places, favorites, lists and search history. Room is the source of truth; every mutation
 * stamps `updatedAt` and never hard-deletes.
 *
 * Google places are stored as their place id only ([PlaceStorage], Google Maps Platform terms). Every flow here hands out
 * the rows at once (stubs with empty names) and again once [hydrator] fetched the missing places (memory only).
 */
@Singleton
class UserDataRepository @Inject constructor(
    private val labeled: LabeledPlaceDao,
    private val favorites: FavoriteDao,
    private val lists: PlaceListDao,
    private val history: SearchHistoryDao,
    private val routes: RouteHistoryDao,
    private val hydrator: PlaceHydrator,
) {
    private val _mutations = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    /** Emits after every local change made through this class (not for rows applied by sync / import). */
    val mutations: SharedFlow<Unit> = _mutations.asSharedFlow()

    private fun now() = System.currentTimeMillis()

    /** [this] rows as they are, then (when some are stubs) again with the fetched Google places filled in. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun <T> Flow<List<T>>.hydrated(refs: (T) -> List<PlaceRef?>, fill: (T, Map<String, PlaceRef>) -> T): Flow<List<T>> =
        transformLatest { rows ->
            val ids = PlaceStorage.stubIds(rows.flatMap(refs))
            if (ids.isEmpty()) {
                emit(rows)
                return@transformLatest
            }
            val cached = hydrator.cached(ids)
            emit(rows.map { fill(it, cached) })
            if (cached.size < ids.size) {
                val known = try {
                    hydrator.fetch(ids)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    cached
                }
                if (known.size > cached.size) emit(rows.map { fill(it, known) })
            }
        }

    private fun changed() {
        _mutations.tryEmit(Unit)
    }

    // ---- my places -----------------------------------------------------------------------------------

    val myPlaces: Flow<List<LabeledPlace>> = labeled.observeActive().map { rows -> rows.map { it.toDomain() } }
        .hydrated({ listOf(it.toRef()) }, PlaceStorage::hydrate)

    suspend fun addMyPlace(label: String, icon: String, ref: PlaceRef, pinned: Boolean = true): LabeledPlace {
        val place = LabeledPlace(
            id = UUID.randomUUID().toString(),
            label = label.trim(),
            icon = icon,
            placeId = ref.placeId,
            name = ref.name,
            coord = ref.coord,
            address = ref.address,
            order = labeled.maxOrder() + 1,
            pinned = pinned,
            updatedAt = now(),
        )
        labeled.upsert(place.toEntity())
        changed()
        return place
    }

    /** Applies [transform] to the live row [id] and stamps it. */
    suspend fun updateMyPlace(id: String, transform: (LabeledPlace) -> LabeledPlace) {
        val current = labeled.getById(id)?.toDomain()?.takeIf { !it.deleted } ?: return
        labeled.upsert(transform(current).copy(id = id, updatedAt = now()).toEntity())
        changed()
    }

    suspend fun renameMyPlace(id: String, label: String, name: String) = updateMyPlace(id) {
        it.copy(label = label.trim(), icon = io.github.nianztianp.yurusaka.core.model.MyPlaceLabels.iconFor(label), name = name.trim())
    }

    suspend fun setMyPlacePinned(id: String, pinned: Boolean) = updateMyPlace(id) { it.copy(pinned = pinned) }

    suspend fun deleteMyPlace(id: String) = updateMyPlace(id) { it.copy(deleted = true, pinned = false) }

    suspend fun moveMyPlace(id: String, delta: Int) {
        val all = labeled.getAll().map { it.toDomain() }
        val changedRows = MyPlacesOrdering.move(all, id, delta, now())
        if (changedRows.isEmpty()) return
        changedRows.forEach { labeled.upsert(it.toEntity()) }
        changed()
    }

    /** Remembers that this place was just used as a route end (for 「自宅へ」 picking). Not synced. */
    suspend fun markMyPlaceUsed(id: String) = labeled.markUsed(id, now())

    // ---- favorites -----------------------------------------------------------------------------------

    val favoriteList: Flow<List<FavoritePlace>> = favorites.observeActive().map { rows -> rows.map { it.toDomain() } }
        .hydrated({ listOf(it.toRef()) }, PlaceStorage::hydrate)

    /** Ids (see [FavoritePlace.idFor]) of the starred places. */
    val favoriteIds: Flow<Set<String>> = favoriteList.map { list -> list.map { it.id }.toSet() }

    suspend fun toggleFavorite(ref: PlaceRef) {
        val id = FavoritePlace.idFor(ref)
        val current = favorites.getById(id)?.toDomain()
        val next = if (current != null && !current.deleted) {
            current.copy(deleted = true, updatedAt = now())
        } else {
            FavoritePlace(id, ref.placeId, ref.name, ref.coord, ref.address, now())
        }
        favorites.upsert(next.toEntity())
        changed()
    }

    // ---- lists ---------------------------------------------------------------------------------------

    val placeLists: Flow<List<PlaceList>> = lists.observeActive().map { rows -> rows.map { it.toDomain() } }
        .hydrated({ it.items }, PlaceStorage::hydrate)

    suspend fun createList(name: String): PlaceList {
        val list = PlaceList(UUID.randomUUID().toString(), name.trim(), lists.maxOrder() + 1, emptyList(), now())
        lists.upsert(list.toEntity())
        changed()
        return list
    }

    private suspend fun updateList(id: String, transform: (PlaceList) -> PlaceList) {
        val current = lists.getById(id)?.toDomain()?.takeIf { !it.deleted } ?: return
        lists.upsert(transform(current).copy(id = id, updatedAt = now()).toEntity())
        changed()
    }

    suspend fun renameList(id: String, name: String) = updateList(id) { it.copy(name = name.trim()) }

    suspend fun deleteList(id: String) = updateList(id) { it.copy(deleted = true) }

    suspend fun addToList(id: String, ref: PlaceRef) = updateList(id) { list ->
        if (list.items.any { sameListItem(it, ref) }) list else list.copy(items = list.items + ref)
    }

    /** Removes [ref] from the list: by Google place id when it has one, otherwise the item with the same name and position. */
    suspend fun removeFromList(id: String, ref: PlaceRef) = updateList(id) { list ->
        list.copy(items = list.items.filterNot { sameListItem(it, ref) })
    }

    // ---- search history ------------------------------------------------------------------------------

    fun recentHistory(limit: Int = 20): Flow<List<SearchHistoryEntry>> =
        history.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }
            .hydrated(
                { e -> listOf(e.placeId?.takeIf { e.text.isEmpty() }?.let { PlaceRef(it, "", PlaceStorage.UNKNOWN) }) },
                { e, known -> if (e.text.isEmpty() && e.placeId != null) e.copy(text = known[e.placeId]?.name.orEmpty()) else e },
            )

    /** Records a search or an opened place; repeats of the same query / place just move to the top. */
    suspend fun recordSearch(text: String, placeId: String? = null) {
        val clean = text.trim()
        if (clean.isEmpty() && placeId == null) return
        history.upsert(SearchHistoryEntry(SearchHistoryEntry.idFor(clean, placeId), clean, placeId, now()).toEntity())
        history.liveBeyond(HISTORY_KEEP).forEach { history.upsert(it.copy(deleted = true, updatedAt = now())) }
        changed()
    }

    suspend fun clearHistory() {
        val t = now()
        history.getLive().forEach { history.upsert(it.copy(deleted = true, updatedAt = t)) }
        changed()
    }

    /** Deletes one search-history entry (the other entries stay). */
    suspend fun deleteHistoryEntry(id: String) {
        val current = history.getById(id) ?: return
        history.upsert(current.copy(deleted = true, updatedAt = now()))
        changed()
    }

    /** Removes the favorite [id] (see [FavoritePlace.idFor]). */
    suspend fun removeFavorite(id: String) {
        val current = favorites.getById(id)?.takeIf { !it.deleted } ?: return
        favorites.upsert(current.copy(deleted = true, updatedAt = now()))
        changed()
    }

    /** History with no limit on how much is shown beyond what is kept (200). */
    val allHistory: Flow<List<SearchHistoryEntry>> get() = recentHistory(HISTORY_KEEP)

    private fun sameListItem(a: PlaceRef, b: PlaceRef): Boolean =
        if (a.placeId != null || b.placeId != null) a.placeId == b.placeId
        else a.name == b.name && a.coord == b.coord

    // ---- route history (requests and bookmarks only; never route results) ------------------------
    // Local only: not synced and no `changed()`, so it never schedules an upload. See RouteHistoryEntry.

    /** Newest first, bookmarked or not: the list behind the 履歴 button and the route panel. */
    val routeHistory: Flow<List<RouteHistoryEntry>> =
        routes.observeRecent(ROUTE_SHOWN).map { rows -> rows.mapNotNull { it.toDomainOrNull() } }.hydratedRoutes()

    /** Bookmarked routes only, newest first: the list behind the ブックマーク button. */
    val bookmarkedRoutes: Flow<List<RouteHistoryEntry>> =
        routes.observeBookmarked().map { rows -> rows.mapNotNull { it.toDomainOrNull() } }.hydratedRoutes()

    private fun Flow<List<RouteHistoryEntry>>.hydratedRoutes() = hydrated(
        { e -> listOfNotNull(e.request.from, e.request.to).map { (it as? RouteEndpoint.AtPlace)?.ref } },
        { e, known -> e.copy(request = PlaceStorage.hydrate(e.request, known)) },
    )

    /** Records a complete request as searched (moves it to the top). Keeps its bookmark. */
    suspend fun recordRoute(request: RouteRequest) {
        if (!request.isComplete) return
        val id = RouteHistoryEntry.idFor(request)
        val current = routes.getById(id)
        routes.upsert(
            RouteHistoryEntity(
                id = id,
                requestJson = encodeRouteRequest(request),
                bookmarked = current?.takeIf { !it.deleted }?.bookmarked ?: false,
                updatedAt = now(),
                deleted = false,
            ),
        )
        routes.unbookmarkedBeyond(RouteHistoryEntry.KEEP_UNBOOKMARKED).forEach {
            routes.upsert(it.copy(deleted = true))
        }
    }

    /** Bookmarks (or un-bookmarks) a request; adds it to the history first when it is new. */
    suspend fun setRouteBookmarked(request: RouteRequest, bookmarked: Boolean) {
        if (!request.isComplete) return
        val id = RouteHistoryEntry.idFor(request)
        val current = routes.getById(id)?.takeIf { !it.deleted }
        routes.upsert(
            RouteHistoryEntity(
                id = id,
                requestJson = current?.requestJson ?: encodeRouteRequest(request),
                bookmarked = bookmarked,
                updatedAt = current?.updatedAt ?: now(),
                deleted = false,
            ),
        )
    }

    /** Removes one route from the history and the bookmarks. */
    suspend fun deleteRoute(id: String) {
        val current = routes.getById(id)?.takeIf { !it.deleted } ?: return
        routes.upsert(current.copy(bookmarked = false, deleted = true, updatedAt = now()))
    }

    private companion object {
        const val HISTORY_KEEP = 200
        const val ROUTE_SHOWN = 200
    }
}
