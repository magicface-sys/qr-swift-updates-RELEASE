package com.example.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.HistoryEntity
import com.example.data.local.HistoryRepository
import com.example.data.local.HistorySource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String) {
    ALL("All"),
    SCANNED("Scanned"),
    GENERATED("Generated")
}

data class HistoryUiState(
    val items: List<HistoryEntity> = emptyList(),
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val activeFilter: HistoryFilter = HistoryFilter.ALL,
    val selectedEntry: HistoryEntity? = null
)

class HistoryViewModel(
    private val historyRepository: HistoryRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow(HistoryFilter.ALL)
    private val selectedEntry = MutableStateFlow<HistoryEntity?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        historyRepository.observeHistory(),
        searchQuery,
        activeFilter,
        selectedEntry
    ) { allItems, query, filter, selected ->
        val trimmedQuery = query.trim()
        val filtered = allItems.filter { item ->
            val matchesFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SCANNED -> item.source == HistorySource.SCANNED_CAMERA.name ||
                    item.source == HistorySource.SCANNED_GALLERY.name
                HistoryFilter.GENERATED -> item.source == HistorySource.GENERATED.name
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                item.content.contains(trimmedQuery, ignoreCase = true) ||
                item.contentType.contains(trimmedQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }

        HistoryUiState(
            items = filtered,
            totalCount = allItems.size,
            searchQuery = query,
            activeFilter = filter,
            selectedEntry = selected
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState()
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterSelected(filter: HistoryFilter) {
        activeFilter.value = filter
    }

    fun openEntry(entry: HistoryEntity) {
        selectedEntry.value = entry
    }

    fun dismissEntry() {
        selectedEntry.value = null
    }

    fun deleteEntry(id: Long) {
        if (selectedEntry.value?.id == id) {
            selectedEntry.value = null
        }
        viewModelScope.launch {
            historyRepository.deleteById(id)
        }
    }

    fun clearAllHistory() {
        selectedEntry.value = null
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    class Factory(
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(historyRepository) as T
        }
    }
}
