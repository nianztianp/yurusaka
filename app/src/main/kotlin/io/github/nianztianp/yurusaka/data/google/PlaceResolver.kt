package io.github.nianztianp.yurusaka.data.google

import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.toRef
import io.github.nianztianp.yurusaka.core.places.PlaceHydrator
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches saved Google places by place id (Place Details, [PlacesFieldMasks.SUMMARY]) and keeps them **in memory only**
 * for this app run: the database holds the place id alone (Google Maps Platform terms, see `PlaceStorage`). A failed id
 * is not asked again for [RETRY_AFTER_MS], so an offline start does not repeat requests.
 */
@Singleton
class PlaceResolver @Inject constructor(
    private val api: PlacesApi,
    private val keys: ApiKeyProvider,
) : PlaceHydrator {
    private val cache = ConcurrentHashMap<String, PlaceRef>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val limit = Semaphore(MAX_PARALLEL)

    override fun cached(placeIds: Set<String>): Map<String, PlaceRef> =
        placeIds.mapNotNull { id -> cache[id]?.let { id to it } }.toMap()

    override suspend fun fetch(placeIds: Set<String>): Map<String, PlaceRef> {
        if (!keys.current.hasGoogle) return cached(placeIds)
        val now = System.currentTimeMillis()
        val missing = placeIds.filter { id -> !cache.containsKey(id) && (failedAt[id]?.let { now - it > RETRY_AFTER_MS } ?: true) }
        if (missing.isNotEmpty()) {
            coroutineScope {
                missing.map { id ->
                    async {
                        limit.withPermit {
                            try {
                                cache[id] = api.summary(id).toRef()
                                failedAt.remove(id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                failedAt[id] = System.currentTimeMillis()
                            }
                        }
                    }
                }.awaitAll()
            }
        }
        return cached(placeIds)
    }

    private companion object {
        const val MAX_PARALLEL = 4
        const val RETRY_AFTER_MS = 5 * 60_000L
    }
}
