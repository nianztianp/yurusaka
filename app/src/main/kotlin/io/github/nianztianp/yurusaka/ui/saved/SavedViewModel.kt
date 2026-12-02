package io.github.nianztianp.yurusaka.ui.saved

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.core.export.ListsCsv
import io.github.nianztianp.yurusaka.core.model.FavoritePlace
import io.github.nianztianp.yurusaka.core.model.PlaceList
import io.github.nianztianp.yurusaka.core.model.PlaceRef
import io.github.nianztianp.yurusaka.core.model.SearchHistoryEntry
import io.github.nianztianp.yurusaka.data.local.UserDataRepository
import io.github.nianztianp.yurusaka.ui.map.MapRequest
import io.github.nianztianp.yurusaka.ui.map.MapRequests
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** Callbacks of the favorites / history / lists screen. */
class SavedActions(
    val openFavorite: (FavoritePlace) -> Unit,
    val deleteFavorite: (FavoritePlace) -> Unit,
    val openHistory: (SearchHistoryEntry) -> Unit,
    val deleteHistory: (SearchHistoryEntry) -> Unit,
    val clearHistory: () -> Unit,
    val createList: (String) -> Unit,
    val renameList: (PlaceList, String) -> Unit,
    val deleteList: (PlaceList) -> Unit,
    val openListItem: (PlaceRef) -> Unit,
    val removeFromList: (PlaceList, PlaceRef) -> Unit,
)

/** Outcome of a CSV export, shown once. */
enum class CsvResult { DONE, FAILED }

/** Favorites, search history and lists (design §5 R1, §7.8). Opening an item asks the map screen to show it. */
@HiltViewModel
class SavedViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userData: UserDataRepository,
    private val mapRequests: MapRequests,
) : ViewModel() {

    val favorites: StateFlow<List<FavoritePlace>> = userData.favoriteList
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<SearchHistoryEntry>> = userData.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lists: StateFlow<List<PlaceList>> = userData.placeLists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _csv = MutableStateFlow<CsvResult?>(null)
    val csvResult: StateFlow<CsvResult?> = _csv.asStateFlow()

    val actions = SavedActions(
        openFavorite = { mapRequests.post(MapRequest.ShowPlace(it.toRef())) },
        deleteFavorite = { viewModelScope.launch { userData.removeFavorite(it.id) } },
        openHistory = { mapRequests.post(MapRequest.RunHistory(it)) },
        deleteHistory = { viewModelScope.launch { userData.deleteHistoryEntry(it.id) } },
        clearHistory = { viewModelScope.launch { userData.clearHistory() } },
        createList = { name -> if (name.isNotBlank()) viewModelScope.launch { userData.createList(name) } },
        renameList = { list, name -> if (name.isNotBlank()) viewModelScope.launch { userData.renameList(list.id, name) } },
        deleteList = { viewModelScope.launch { userData.deleteList(it.id) } },
        openListItem = { mapRequests.post(MapRequest.ShowPlace(it)) },
        removeFromList = { list, ref -> viewModelScope.launch { userData.removeFromList(list.id, ref) } },
    )

    /** Writes [list] (or every list when null) as CSV to [target]. */
    fun exportCsv(target: Uri, list: PlaceList?) {
        val selection = if (list != null) lists.value.filter { it.id == list.id } else lists.value
        viewModelScope.launch {
            _csv.value = try {
                val text = ListsCsv.BOM + ListsCsv.encode(selection)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: throw IOException("cannot open $target")
                }
                CsvResult.DONE
            } catch (_: IOException) {
                CsvResult.FAILED
            } catch (_: SecurityException) {
                CsvResult.FAILED
            }
        }
    }

    fun onCsvResultShown() {
        _csv.value = null
    }
}
