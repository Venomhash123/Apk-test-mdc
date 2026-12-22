package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.DefaultConfig
import com.example.core.engine.summarizeValidation
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.ToolkitConfig
import com.example.core.model.ValidatedEvent
import com.example.data.PersistedToolkitState
import com.example.data.ToolkitStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MainTab {
    EVENTS,
    REPORTS,
    FEEDERS
}

data class ToolkitUiState(
    val isLoaded: Boolean = false,
    val activeTab: MainTab = MainTab.EVENTS,
    val date: String = getTodayMmDdYyyy(),
    val mode: String = "E",
    val isDarkTheme: Boolean = true,
    val zoomScale: Float = 1.0f,
    val events: List<EventRow> = DefaultConfig.createEmptyEvents(12),
    val feeders: List<FeederRow> = DefaultConfig.defaultFeeders(),
    val config: ToolkitConfig = DefaultConfig.create(),
    val validationById: Map<String, ValidatedEvent> = emptyMap(),
    val validCount: Int = 0,
    val errorCount: Int = 0
)

fun getTodayMmDdYyyy(): String {
    val formatter = SimpleDateFormat("MM/dd/yyyy", Locale.US)
    return formatter.format(Date())
}

@OptIn(FlowPreview::class)
class ToolkitViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = ToolkitStorage(application)

    private val _uiState = MutableStateFlow(ToolkitUiState())
    val uiState: StateFlow<ToolkitUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = storage.load()
            val summary = withContext(Dispatchers.Default) {
                summarizeValidation(saved.events, saved.feeders, saved.config)
            }
            _uiState.value = ToolkitUiState(
                isLoaded = true,
                activeTab = MainTab.EVENTS,
                // Always reset date to today on every app start (per B1)
                date = getTodayMmDdYyyy(),
                mode = saved.mode,
                isDarkTheme = saved.isDarkTheme,
                zoomScale = saved.zoomScale,
                events = saved.events,
                feeders = saved.feeders,
                config = saved.config,
                validationById = summary.results.associateBy { it.id },
                validCount = summary.validCount,
                errorCount = summary.errorCount
            )
            observeForValidation()
            observeForPersistence()
        }
    }

    private fun observeForValidation() {
        viewModelScope.launch {
            _uiState
                .map { Triple(it.events, it.feeders, it.config) }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest { (events, feeders, config) ->
                    val summary = withContext(Dispatchers.Default) {
                        summarizeValidation(events, feeders, config)
                    }
                    _uiState.update { state ->
                        if (state.events === events && state.feeders === feeders) {
                            state.copy(
                                validationById = summary.results.associateBy { it.id },
                                validCount = summary.validCount,
                                errorCount = summary.errorCount
                            )
                        } else {
                            // Re-apply cleanly if still same content
                            state.copy(
                                validationById = summary.results.associateBy { it.id },
                                validCount = summary.validCount,
                                errorCount = summary.errorCount
                            )
                        }
                    }
                }
        }
    }

    private fun observeForPersistence() {
        viewModelScope.launch {
            _uiState
                .map { state ->
                    PersistedToolkitState(
                        mode = state.mode,
                        isDarkTheme = state.isDarkTheme,
                        zoomScale = state.zoomScale,
                        events = state.events,
                        feeders = state.feeders,
                        config = state.config
                    )
                }
                .distinctUntilChanged()
                .drop(1)
                .debounce(250L)
                .collectLatest { persisted ->
                    storage.save(persisted)
                }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun zoomIn() {
        _uiState.update {
            val next = ((it.zoomScale + 0.1f) * 10f).toInt() / 10f
            it.copy(zoomScale = next.coerceIn(0.8f, 1.4f))
        }
    }

    fun zoomOut() {
        _uiState.update {
            val next = ((it.zoomScale - 0.1f) * 10f).toInt() / 10f
            it.copy(zoomScale = next.coerceIn(0.8f, 1.4f))
        }
    }

    fun updateDate(newDate: String) {
        _uiState.update { it.copy(date = newDate) }
    }

    fun resetDateToToday() {
        _uiState.update { it.copy(date = getTodayMmDdYyyy()) }
    }

    fun setMode(mode: String) {
        val normalized = if (mode.uppercase() == "R") "R" else "E"
        _uiState.update { it.copy(mode = normalized) }
    }

    fun updateEventCell(rowId: String, column: EventColumnKey, value: String) {
        _uiState.update { state ->
            val updated = state.events.map { row ->
                if (row.id != rowId) return@map row
                when (column) {
                    EventColumnKey.CB_NO -> row.copy(cbNo = value)
                    EventColumnKey.SE -> row.copy(se = value)
                    EventColumnKey.FLAG -> row.copy(flag = value)
                    EventColumnKey.TAK -> row.copy(tak = value)
                    EventColumnKey.TYPE -> row.copy(type = value)
                    EventColumnKey.SIDE -> row.copy(side = value)
                    EventColumnKey.JACK_BUS_CB -> row.copy(jackBusCb = value)
                }
            }
            state.copy(events = updated)
        }
    }

    fun addEventRow() {
        _uiState.update { state ->
            if (state.events.size >= state.config.eventsMaxRows) return@update state
            val newRow = DefaultConfig.createEmptyEventRow(state.events.size)
            state.copy(events = state.events + newRow)
        }
    }

    fun clearEvents() {
        _uiState.update { state ->
            val count = state.config.eventsDefaultRows
            state.copy(events = DefaultConfig.createEmptyEvents(count))
        }
    }

    fun moveEventUp(rowId: String) {
        _uiState.update { state ->
            val idx = state.events.indexOfFirst { it.id == rowId }
            if (idx <= 0) return@update state
            val mutable = state.events.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx - 1, item)
            state.copy(events = mutable)
        }
    }

    fun moveEventDown(rowId: String) {
        _uiState.update { state ->
            val idx = state.events.indexOfFirst { it.id == rowId }
            if (idx < 0 || idx >= state.events.lastIndex) return@update state
            val mutable = state.events.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx + 1, item)
            state.copy(events = mutable)
        }
    }

    fun deleteEventRow(rowId: String) {
        _uiState.update { state ->
            val remaining = state.events.filterNot { it.id == rowId }
            val next = if (remaining.isEmpty()) {
                listOf(DefaultConfig.createEmptyEventRow(0))
            } else {
                remaining
            }
            state.copy(events = next)
        }
    }

    fun addFeederRow() {
        _uiState.update { state ->
            if (state.feeders.size >= state.config.feedersMaxRows) return@update state
            val newFeeder = DefaultConfig.createEmptyFeederRow(state.feeders.size)
            state.copy(feeders = state.feeders + newFeeder)
        }
    }

    fun updateFeederField(feederId: String, updater: (FeederRow) -> FeederRow) {
        _uiState.update { state ->
            val updated = state.feeders.map { fd ->
                if (fd.id == feederId) updater(fd) else fd
            }
            state.copy(feeders = updated)
        }
    }

    fun deleteFeederRow(feederId: String) {
        _uiState.update { state ->
            state.copy(feeders = state.feeders.filterNot { it.id == feederId })
        }
    }

    fun resetFeedersToDefaults() {
        _uiState.update { state ->
            state.copy(feeders = DefaultConfig.defaultFeeders())
        }
    }

    fun countEventsUsingCb(cbNo: String): Int {
        val trimmed = cbNo.trim()
        if (trimmed.isEmpty()) return 0
        return _uiState.value.events.count {
            it.cbNo.trim() == trimmed || it.jackBusCb.trim() == trimmed
        }
    }
}
