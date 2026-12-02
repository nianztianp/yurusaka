package io.github.nianztianp.yurusaka.ui.map

import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Something another screen (favorites, history, lists) or another app (a shared place name) asks the map screen to do. */
sealed interface MapRequest {
    /** Show this place in the active tab (as a Google place when it has an id, otherwise as a pin). */
    data class ShowPlace(val ref: PlaceRef) : MapRequest

    /** Run this history entry again: its place if it was a place, otherwise its text as a search. */
    data class RunHistory(val entry: SearchHistoryEntry) : MapRequest

    /** Search this text (a place name shared from another app): in the active tab if it is empty, else in a new tab. */
    data class SearchText(val text: String) : MapRequest
}

/**
 * One-way hand-over from the secondary screens to the map screen's `TabsViewModel`. The map screen stays on the
 * back stack under them, so its ViewModel is alive and collects [requests]; requests posted while nothing collects
 * wait in the buffer.
 */
@Singleton
class MapRequests @Inject constructor() {
    private val channel = Channel<MapRequest>(Channel.BUFFERED)

    val requests: Flow<MapRequest> = channel.receiveAsFlow()

    fun post(request: MapRequest) {
        channel.trySend(request)
    }
}
