package io.github.nianztianp.yurusaka.data.local

import io.github.nianztianp.yurusaka.core.places.PlaceHydrator
import io.github.nianztianp.yurusaka.core.places.PlaceStorage
import io.github.nianztianp.yurusaka.core.tabs.TabJson
import io.github.nianztianp.yurusaka.core.tabs.TabsModel
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the open tabs in Room so they survive process death. Google places are stored as their place id only and
 * fetched again on load ([PlaceStorage]); a place that cannot be fetched in time stays a stub (the route search fetches
 * it again before it is used).
 */
@Singleton
class TabRepository @Inject constructor(private val dao: TabDao, private val hydrator: PlaceHydrator) {

    /** The stored tabs, or null when there are none (first start) or none could be read. */
    suspend fun load(): TabsModel? {
        val rows = dao.getAll()
        val stored = rows.mapNotNull { TabJson.decode(it.json) }
        val ids = PlaceStorage.stubIds(stored.flatMap { t ->
            listOf(t.selectedPlace) + listOfNotNull(t.route?.from, t.route?.to).map { (it as? io.github.nianztianp.yurusaka.core.model.RouteEndpoint.AtPlace)?.ref }
        })
        val known = if (ids.isEmpty()) emptyMap() else withTimeoutOrNull(LOAD_TIMEOUT_MS) { hydrator.fetch(ids) }.orEmpty()
        val tabs = stored.map { PlaceStorage.hydrate(it, known) }
        return TabsModel.restore(tabs, rows.firstOrNull { it.active }?.id)
    }

    suspend fun save(model: TabsModel) {
        dao.replaceAll(
            model.tabs.mapIndexed { index, tab ->
                TabEntity(tab.id, index, tab.id == model.activeId, TabJson.encode(PlaceStorage.strip(tab)))
            },
        )
    }

    private companion object {
        const val LOAD_TIMEOUT_MS = 3_000L
    }
}
