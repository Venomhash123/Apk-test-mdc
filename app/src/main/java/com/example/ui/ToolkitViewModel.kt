package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.HistoryEngine
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReport
import com.example.core.model.BackupPayload
import com.example.core.model.BackupPreview
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.HistoryEntry
import com.example.core.model.RegisterBlock
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.Report33Row
import com.example.core.model.TextTemplateConfig
import com.example.core.model.ToolkitConfig
import com.example.core.model.ValidatedEvent
import com.example.data.PersistedToolkitState
import com.example.data.ToolkitStorage
import com.example.data.currentIsoTimestamp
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

enum class ReportSubTab {
    REGISTER,
    REPORT_33KV
}

private data class CalcInputs(
    val mode: String,
    val events: List<EventRow>,
    val feeders: List<FeederRow>,
    val config: ToolkitConfig
)

data class ToolkitUiState(
    val isLoaded: Boolean = false,
    val activeTab: MainTab = MainTab.EVENTS,
    val activeReportTab: ReportSubTab = ReportSubTab.REGISTER,
    val date: String = getTodayMmDdYyyy(),
    val mode: String = "E",
    val isDarkTheme: Boolean = true,
    val zoomScale: Float = 1.0f,
    val events: List<EventRow> = DefaultConfig.createEmptyEvents(12),
    val feeders: List<FeederRow> = DefaultConfig.defaultFeeders(),
    val config: ToolkitConfig = DefaultConfig.create(),
    val validationById: Map<String, ValidatedEvent> = emptyMap(),
    val registerBlocks: List<RegisterBlock> = emptyList(),
    val report33Rows: List<Report33Row> = emptyList(),
    val validCount: Int = 0,
    val errorCount: Int = 0,
    val history: List<HistoryEntry> = emptyList(),
    val askSaveHistory: Boolean = true,
    val preservedBackupRawJson: String = "{}"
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
            val output = withContext(Dispatchers.Default) {
                evaluateWorkbook(saved.mode, saved.events, saved.feeders, saved.config)
            }
            _uiState.value = ToolkitUiState(
                isLoaded = true,
                activeTab = MainTab.EVENTS,
                activeReportTab = ReportSubTab.REGISTER,
                // Always reset date to today on every app start (per B1)
                date = getTodayMmDdYyyy(),
                mode = saved.mode,
                isDarkTheme = saved.isDarkTheme,
                zoomScale = saved.zoomScale,
                events = saved.events,
                feeders = saved.feeders,
                config = saved.config,
                validationById = output.validatedEvents.associateBy { it.id },
                registerBlocks = output.registerBlocks,
                report33Rows = output.report33Rows,
                validCount = output.validCount,
                errorCount = output.errorCount,
                history = saved.history,
                askSaveHistory = saved.askSaveHistory,
                preservedBackupRawJson = saved.preservedBackupRawJson
            )
            observeForEvaluation()
            observeForPersistence()
        }
    }

    private fun observeForEvaluation() {
        viewModelScope.launch {
            _uiState
                .map { CalcInputs(it.mode, it.events, it.feeders, it.config) }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest { inputs ->
                    val output = withContext(Dispatchers.Default) {
                        evaluateWorkbook(inputs.mode, inputs.events, inputs.feeders, inputs.config)
                    }
                    _uiState.update { state ->
                        state.copy(
                            validationById = output.validatedEvents.associateBy { it.id },
                            registerBlocks = output.registerBlocks,
                            report33Rows = output.report33Rows,
                            validCount = output.validCount,
                            errorCount = output.errorCount
                        )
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
                        config = state.config,
                        history = state.history,
                        askSaveHistory = state.askSaveHistory,
                        preservedBackupRawJson = state.preservedBackupRawJson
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

    fun selectReportTab(tab: ReportSubTab) {
        _uiState.update { it.copy(activeReportTab = tab) }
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

    fun buildTextReport(): String {
        val state = _uiState.value
        return generateTextReport(
            template = state.config.textTemplate,
            date = state.date,
            report33Rows = state.report33Rows
        )
    }

    // ---- Events CRUD ----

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

    // ---- Feeders CRUD ----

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

    // ---- History (B10) ----

    fun setAskSaveHistory(enabled: Boolean) {
        _uiState.update { it.copy(askSaveHistory = enabled) }
    }

    fun saveCurrentDateToHistory() {
        val savedAt = currentIsoTimestamp()
        _uiState.update { state ->
            val nextHistory = HistoryEngine.saveForDate(
                existing = state.history,
                date = state.date,
                mode = state.mode,
                events = state.events,
                feeders = state.feeders,
                config = state.config,
                savedAtIso = savedAt
            )
            state.copy(history = nextHistory)
        }
    }

    fun loadHistoryEntry(entry: HistoryEntry) {
        _uiState.update { state ->
            val padded = HistoryEngine.padEventsForLoad(entry.events, minRows = 12)
            state.copy(
                date = entry.date.ifBlank { state.date },
                mode = if (entry.mode == "R") "R" else "E",
                events = padded,
                feeders = entry.feeders.ifEmpty { state.feeders },
                activeTab = MainTab.EVENTS
            )
        }
    }

    fun deleteHistoryEntry(id: String) {
        _uiState.update { state ->
            state.copy(history = HistoryEngine.deleteById(state.history, id))
        }
    }

    fun clearAllHistory() {
        _uiState.update { it.copy(history = emptyList()) }
    }

    // ---- Backup Import/Export (B11) ----

    fun buildBackupExportJson(): String {
        val state = _uiState.value
        val now = currentIsoTimestamp()
        val payload = BackupPayload(
            exportedAt = now,
            date = state.date,
            mode = state.mode,
            isDarkTheme = state.isDarkTheme,
            events = state.events,
            feeders = state.feeders,
            config = state.config,
            history = state.history,
            askSaveHistory = state.askSaveHistory,
            preservedRawJson = state.preservedBackupRawJson
        )
        return BackupCodec.exportBackup(payload, now)
    }

    fun getBackupFileName(): String = BackupCodec.exportFileName(_uiState.value.date)

    suspend fun parseBackupJson(rawJson: String): Result<BackupPreview> =
        withContext(Dispatchers.Default) {
            BackupCodec.importBackup(rawJson)
        }

    fun applyImportedBackup(preview: BackupPreview) {
        val p = preview.payload
        _uiState.update { state ->
            state.copy(
                date = p.date.ifBlank { state.date },
                mode = p.mode,
                isDarkTheme = p.isDarkTheme,
                events = p.events,
                feeders = p.feeders,
                config = p.config,
                history = p.history,
                askSaveHistory = p.askSaveHistory,
                preservedBackupRawJson = p.preservedRawJson
            )
        }
    }

    // ---- Customization Editors (Phase 4) ----

    fun updateDropdowns(dropdowns: DropdownConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(dropdowns = dropdowns))
        }
    }

    fun updateColumnRules(rules: ColumnRulesConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(columnRules = rules))
        }
    }

    fun updateRemarksTemplates(templates: RemarksTemplateConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(remarksTemplates = templates))
        }
    }

    fun updateTextTemplate(template: TextTemplateConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(textTemplate = template))
        }
    }

    fun updateReport33Headers(headers: List<Report33HeaderConfig>) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(report33Headers = headers))
        }
    }

    fun resetCustomizationToDefaults() {
        val defaults = DefaultConfig.create()
        _uiState.update { state ->
            state.copy(
                config = state.config.copy(
                    dropdowns = defaults.dropdowns,
                    columnRules = defaults.columnRules,
                    remarksTemplates = defaults.remarksTemplates,
                    textTemplate = defaults.textTemplate,
                    report33Headers = defaults.report33Headers
                )
            )
        }
    }
}
