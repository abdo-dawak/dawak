package com.abdo.dawak.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abdo.dawak.data.DawakRepository
import com.abdo.dawak.data.Drug
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val query: String = "",
    val favoritesOnly: Boolean = false,
    val loading: Boolean = false,
    val drugs: List<Drug> = emptyList(),
    val error: Boolean = false,
    /** Nothing typed and the favourites filter is off: the screen shows the search history. */
    val idle: Boolean = true,
    /** The last few searches, newest first: what the screen shows while nothing is typed. */
    val history: List<String> = emptyList(),
)

/** The search screen's state: what was typed, the favourites filter, the history, the rows. */
class HomeViewModel(
    private val repo: DawakRepository,
    initialQuery: String = "",
) : ViewModel() {

    private val query = MutableStateFlow(initialQuery)
    private val favOnly = MutableStateFlow(false)
    private val tick = MutableStateFlow(0)

    private val _state = MutableStateFlow(HomeUiState(query = initialQuery, idle = initialQuery.isBlank()))
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    @OptIn(FlowPreview::class)
    private val search = combine(query.debounce(150), favOnly, tick) { q, f, _ -> q to f }

    init {
        viewModelScope.launch { _state.update { it.copy(history = repo.recentSearches()) } }
        viewModelScope.launch {
            search.collectLatest { (q, f) ->
                if (q.isBlank() && !f) {
                    _state.update { it.copy(favoritesOnly = f, loading = false, drugs = emptyList(), error = false, idle = true) }
                    // back to the opening screen: the history may have gained or lost rows
                    _state.update { it.copy(history = repo.recentSearches()) }
                    return@collectLatest
                }
                _state.update { it.copy(favoritesOnly = f, loading = true, error = false, idle = false) }
                try {
                    val rows = repo.search(q, f)
                    _state.update { it.copy(loading = false, drugs = rows, error = false, idle = false) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e   // a newer query replaced this one: not an error
                } catch (e: Exception) {
                    // an unreadable index is an error to report, not an empty result
                    _state.update { it.copy(loading = false, drugs = emptyList(), error = true) }
                }
            }
        }
    }

    /** The field shows this immediately; only the search itself waits for the debounce. */
    fun setQuery(q: String) {
        // with the favourites filter on, an empty box still has something to show: the list must
        // not fall back to the history screen for the length of the debounce
        _state.update { it.copy(query = q, idle = q.isBlank() && !it.favoritesOnly) }
        query.value = q
    }

    /** A tapped history row: run that search again and move it to the top of the list. */
    fun openHistory(q: String) {
        setQuery(q)
        viewModelScope.launch {
            repo.logSearch(q)
            _state.update { it.copy(history = repo.recentSearches()) }
        }
    }

    /**
     * A search is worth remembering when he acted on it, not while he is still typing: the row he
     * opened carries the query into the history, so the list holds real searches and no prefixes.
     */
    fun logCurrentQuery() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            repo.logSearch(q)
            _state.update { it.copy(history = repo.recentSearches()) }
        }
    }

    fun toggleFavoritesFilter() { favOnly.value = !favOnly.value }

    /** Back on this screen: results and the history may both have changed elsewhere. */
    fun refresh() {
        tick.value++
        viewModelScope.launch { _state.update { it.copy(history = repo.recentSearches()) } }
    }
}
