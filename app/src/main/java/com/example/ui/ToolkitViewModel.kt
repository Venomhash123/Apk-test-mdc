package com.example.ui

import android.app.Application
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.CustomTabEngine
import com.example.core.engine.HealthInspector
import com.example.core.engine.HistoryEngine
import com.example.core.engine.JsonVal
import com.example.core.engine.PureJson
import com.example.core.engine.ReferenceSyncEngine
import com.example.core.engine.TEXT_BUILT_IN_KEYS
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReportForSource
import com.example.core.model.BackupPayload
import com.example.core.model.BackupPreview
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.EventColumnKey
import com.example.core.model.EventRow
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.ExtraTarget
import com.example.core.model.FeederRow
import com.example.core.model.HighlightResult
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.HistoryEntry
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.Report33Row
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenIssue
import com.example.core.model.ToolkitConfig
import com.example.core.model.ValidatedEvent
import com.example.data.ExcelTemplateStore
import com.example.data.PersistedToolkitState
import com.example.data.ToolkitStorage
import com.example.data.currentIsoTimestamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class MainTab {
    EVENTS,
    REPORTS,
    FEEDERS,
    INPUTS,
    GUIDE
}

enum class ReportSubTab {
    REGISTER,
    REPORT_33KV
}

enum class ZoomTarget {
    APP,
    SHEET
}

private data class CalcInputs(
    val mode: String,
    val events: List<EventRow>,
    val feeders: List<FeederRow>,
    val config: ToolkitConfig,
    val report33CustomCells: Map<String, Map<String, String>>
)

data class ToolkitUiState(
    val isLoaded: Boolean = false,
    val activeTab: MainTab = MainTab.EVENTS,
    val activeReportTab: ReportSubTab = ReportSubTab.REGISTER,
    val date: String = getTodayMmDdYyyy(),
    val mode: String = "E",
    val isDarkTheme: Boolean = true,
    val zoomScale: Float = 1.0f,
    val appZoomScale: Float = 1.0f,
    val sheetZoomScale: Float = 1.0f,
    val tabZoomScales: Map<String, Float> = emptyMap(),
    val zoomTarget: ZoomTarget = ZoomTarget.APP,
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
    val preservedBackupRawJson: String = "{}",
    val report33CustomCells: Map<String, Map<String, String>> = emptyMap(),
    val eventHighlights: Map<String, HighlightResult> = emptyMap(),
    val feederHighlights: Map<String, HighlightResult> = emptyMap(),
    val registerHighlights: Map<String, HighlightResult> = emptyMap(),
    val report33Highlights: Map<String, HighlightResult> = emptyMap(),
    val eventExtraValues: Map<String, Map<String, String>> = emptyMap(),
    val feederExtraValues: Map<String, Map<String, String>> = emptyMap(),
    val activeCustomTabId: String? = null,
    val customTabData: Map<String, List<CustomTabRow>> = emptyMap()
) {
    fun activeSheetZoomKey(): String {
        val cId = activeCustomTabId
        if (!cId.isNullOrBlank() && config.customTabs.any { it.id == cId }) {
            return "custom:$cId"
        }
        return when (activeTab) {
            MainTab.EVENTS -> "events"
            MainTab.FEEDERS -> "feeders"
            MainTab.INPUTS -> "inputs"
            MainTab.GUIDE -> "guide"
            MainTab.REPORTS -> when (activeReportTab) {
                ReportSubTab.REGISTER -> "register"
                ReportSubTab.REPORT_33KV -> "report33"
            }
        }
    }

    fun activeSheetZoomLabel(): String {
        val cId = activeCustomTabId
        if (!cId.isNullOrBlank()) {
            config.customTabs.firstOrNull { it.id == cId }?.let { return it.name.ifBlank { "Tab" } }
        }
        return when (activeTab) {
            MainTab.EVENTS -> "Events"
            MainTab.FEEDERS -> "Feeders"
            MainTab.INPUTS -> "Inputs"
            MainTab.GUIDE -> "Guide"
            MainTab.REPORTS -> when (activeReportTab) {
                ReportSubTab.REGISTER -> "Register"
                ReportSubTab.REPORT_33KV -> "33 kV"
            }
        }
    }

    fun zoomForKey(key: String): Float =
        (tabZoomScales[key] ?: sheetZoomScale).coerceIn(0.7f, 1.6f)

    val currentSheetZoom: Float
        get() = zoomForKey(activeSheetZoomKey())
}

fun getTodayMmDdYyyy(): String {
    val formatter = SimpleDateFormat("MM/dd/yyyy", Locale.US)
    return formatter.format(Date())
}

class ToolkitViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = ToolkitStorage(application)
    private val templateStore = ExcelTemplateStore(application)
    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(ToolkitUiState())
    val uiState: StateFlow<ToolkitUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = storage.load()
            val output = withContext(Dispatchers.Default) {
                evaluateWorkbook(saved.mode, saved.events, saved.feeders, saved.config, saved.report33CustomCells)
            }
            _uiState.value = ToolkitUiState(
                isLoaded = true,
                activeTab = MainTab.EVENTS,
                activeReportTab = ReportSubTab.REGISTER,
                // Always reset date to today on every app start (per B1)
                date = getTodayMmDdYyyy(),
                mode = saved.mode,
                isDarkTheme = saved.isDarkTheme,
                zoomScale = saved.sheetZoomScale,
                appZoomScale = saved.appZoomScale,
                sheetZoomScale = saved.sheetZoomScale,
                tabZoomScales = saved.tabZoomScales,
                zoomTarget = if (saved.zoomTarget == "SHEET") ZoomTarget.SHEET else ZoomTarget.APP,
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
                preservedBackupRawJson = saved.preservedBackupRawJson,
                report33CustomCells = saved.report33CustomCells,
                eventHighlights = output.eventHighlights,
                feederHighlights = output.feederHighlights,
                registerHighlights = output.registerHighlights,
                report33Highlights = output.report33Highlights,
                eventExtraValues = output.eventExtraValues,
                feederExtraValues = output.feederExtraValues,
                activeCustomTabId = null,
                customTabData = saved.customTabData
            )
            observeForEvaluation()
            observeForPersistence()
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeForEvaluation() {
        viewModelScope.launch {
            _uiState
                .map { CalcInputs(it.mode, it.events, it.feeders, it.config, it.report33CustomCells) }
                .distinctUntilChanged()
                .drop(1)
                .debounce(90L)
                .collectLatest { inputs ->
                    val output = withContext(Dispatchers.Default) {
                        evaluateWorkbook(
                            inputs.mode,
                            inputs.events,
                            inputs.feeders,
                            inputs.config,
                            inputs.report33CustomCells
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            validationById = output.validatedEvents.associateBy { it.id },
                            registerBlocks = output.registerBlocks,
                            report33Rows = output.report33Rows,
                            validCount = output.validCount,
                            errorCount = output.errorCount,
                            eventHighlights = output.eventHighlights,
                            feederHighlights = output.feederHighlights,
                            registerHighlights = output.registerHighlights,
                            report33Highlights = output.report33Highlights,
                            eventExtraValues = output.eventExtraValues,
                            feederExtraValues = output.feederExtraValues
                        )
                    }
                }
        }
    }

    private fun ToolkitUiState.toPersisted(): PersistedToolkitState = PersistedToolkitState(
        mode = mode,
        isDarkTheme = isDarkTheme,
        zoomScale = sheetZoomScale,
        appZoomScale = appZoomScale,
        sheetZoomScale = sheetZoomScale,
        tabZoomScales = tabZoomScales,
        zoomTarget = zoomTarget.name,
        events = events,
        feeders = feeders,
        config = config,
        history = history,
        askSaveHistory = askSaveHistory,
        preservedBackupRawJson = preservedBackupRawJson,
        report33CustomCells = report33CustomCells,
        customTabData = customTabData
    )

    @OptIn(FlowPreview::class)
    private fun observeForPersistence() {
        viewModelScope.launch {
            _uiState
                .filter { it.isLoaded }
                .map { it.toPersisted() }
                .distinctUntilChanged()
                .drop(1)
                .debounce(300L)
                .conflate()
                .collect { persisted ->
                    withContext(NonCancellable + Dispatchers.IO) {
                        storage.save(persisted)
                    }
                }
        }
    }

    fun flushSaveNow() {
        val snapshot = _uiState.value
        if (!snapshot.isLoaded) return
        val persisted = snapshot.toPersisted()
        flushScope.launch {
            withContext(NonCancellable) {
                storage.save(persisted)
            }
        }
    }

    override fun onCleared() {
        flushSaveNow()
        super.onCleared()
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab, activeCustomTabId = null) }
    }

    fun selectCustomTab(tabId: String) {
        _uiState.update { state ->
            if (state.config.customTabs.any { it.id == tabId }) {
                state.copy(activeCustomTabId = tabId)
            } else {
                state.copy(activeCustomTabId = null, activeTab = MainTab.EVENTS)
            }
        }
    }

    fun selectReportTab(tab: ReportSubTab) {
        _uiState.update { it.copy(activeReportTab = tab) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun setZoomTarget(target: ZoomTarget) {
        _uiState.update { it.copy(zoomTarget = target) }
    }

    fun zoomIn() {
        _uiState.update { state ->
            when (state.zoomTarget) {
                ZoomTarget.APP -> {
                    val next = (((state.appZoomScale + 0.1f) * 10f).roundToInt() / 10f).coerceIn(0.7f, 1.6f)
                    state.copy(appZoomScale = next)
                }
                ZoomTarget.SHEET -> {
                    val key = state.activeSheetZoomKey()
                    val cur = state.zoomForKey(key)
                    val next = (((cur + 0.1f) * 10f).roundToInt() / 10f).coerceIn(0.7f, 1.6f)
                    state.copy(tabZoomScales = state.tabZoomScales + (key to next))
                }
            }
        }
    }

    fun zoomOut() {
        _uiState.update { state ->
            when (state.zoomTarget) {
                ZoomTarget.APP -> {
                    val next = (((state.appZoomScale - 0.1f) * 10f).roundToInt() / 10f).coerceIn(0.7f, 1.6f)
                    state.copy(appZoomScale = next)
                }
                ZoomTarget.SHEET -> {
                    val key = state.activeSheetZoomKey()
                    val cur = state.zoomForKey(key)
                    val next = (((cur - 0.1f) * 10f).roundToInt() / 10f).coerceIn(0.7f, 1.6f)
                    state.copy(tabZoomScales = state.tabZoomScales + (key to next))
                }
            }
        }
    }

    fun setZoomScale(scale: Float, tabKey: String? = null) {
        val clamped = ((scale * 100f).roundToInt() / 100f).coerceIn(0.7f, 1.6f)
        _uiState.update { state ->
            val key = tabKey?.takeIf { it.isNotBlank() } ?: state.activeSheetZoomKey()
            if (state.tabZoomScales[key] == clamped) state
            else state.copy(tabZoomScales = state.tabZoomScales + (key to clamped))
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

    fun buildTokenContext(state: ToolkitUiState = _uiState.value): TokenEvalContext = TokenEvalContext(
        date = state.date,
        mode = state.mode,
        feeders = state.feeders,
        validatedEvents = state.events.mapNotNull { state.validationById[it.id] },
        registerBlocks = state.registerBlocks,
        report33Rows = state.report33Rows,
        historyCount = state.history.size,
        errorCount = state.errorCount,
        customTabs = state.config.customTabs,
        customTabData = state.customTabData,
        remarksTemplates = state.config.remarksTemplates,
        dropdowns = state.config.dropdowns
    )

    fun buildTextReport(templateId: String? = null): String {
        val state = _uiState.value
        val tpl = if (templateId.isNullOrBlank()) {
            state.config.activeTextTemplate()
        } else {
            state.config.effectiveTextTemplates().firstOrNull { it.id == templateId }
                ?: state.config.activeTextTemplate()
        }
        return generateTextReportForSource(
            template = tpl,
            date = state.date,
            context = buildTokenContext(state),
            customTokens = state.config.customTokens
        )
    }

    fun checkTextExportIssues(templateId: String? = null): List<TokenIssue> {
        val state = _uiState.value
        val tpl = if (templateId.isNullOrBlank()) {
            state.config.activeTextTemplate()
        } else {
            state.config.effectiveTextTemplates().firstOrNull { it.id == templateId }
                ?: state.config.activeTextTemplate()
        }
        if (tpl.isSimpleMode()) {
            val ctx = buildTokenContext(state)
            val detailed = HealthInspector.validateTextTemplateDetailed(
                template = tpl,
                customTokens = state.config.customTokens,
                tokenContext = ctx,
                customTabs = state.config.customTabs,
                eventsExtraColumns = state.config.eventsExtraColumns,
                feedersExtraColumns = state.config.feedersExtraColumns,
                report33ExtraColumns = state.config.report33ExtraColumns
            )
            return detailed.map { iss ->
                TokenIssue(
                    key = tpl.id,
                    message = iss.message,
                    isBlocking = false
                )
            }
        }
        val builtIns = HealthInspector.validPlaceholdersForSources(
            sources = tpl.effectiveSources(),
            customTabs = state.config.customTabs,
            eventsExtraColumns = state.config.eventsExtraColumns,
            feedersExtraColumns = state.config.feedersExtraColumns,
            report33ExtraColumns = state.config.report33ExtraColumns
        )
        val secTexts = tpl.extraSections.flatMap { listOf(it.title, it.itemTemplate) }
        val allBuiltIns = tpl.extraSections.fold(builtIns) { acc, sec ->
            acc + HealthInspector.validPlaceholdersForSources(
                sources = listOf(sec.source),
                customTabs = state.config.customTabs,
                eventsExtraColumns = state.config.eventsExtraColumns,
                feedersExtraColumns = state.config.feedersExtraColumns,
                report33ExtraColumns = state.config.report33ExtraColumns
            )
        }
        return TokenEngine.validateBeforeExport(
            textsToScan = listOf(tpl.headerTemplate, tpl.itemTemplate, tpl.footerTemplate) + secTexts,
            tokens = state.config.customTokens,
            context = buildTokenContext(state),
            builtInKeysLower = allBuiltIns
        )
    }

    fun checkExportIssues(extraTexts: List<String> = emptyList()): List<TokenIssue> {
        val state = _uiState.value
        val rt = state.config.remarksTemplates
        val ruleTpls = rt.customRules.filter { it.enabled }.map { it.template }
        val customColTexts = state.config.customRegisterColumns.filter { it.visible }.map { it.staticText }
        return TokenEngine.validateBeforeExport(
            textsToScan = listOf(
                rt.tr, rt.bd, rt.trbd, rt.sd, rt.ro, rt.op, rt.fr, rt.trAndBdMerged,
                rt.universalPrefixTemplate,
                rt.kv132LineTemplate, rt.kv33LineTemplate, rt.otherKvLineTemplate
            ) + ruleTpls + customColTexts + extraTexts,
            tokens = state.config.customTokens,
            context = buildTokenContext(state),
            builtInKeysLower = setOf(
                "range", "se", "tak", "dur", "flagfull", "flag",
                "sideend", "side", "typefull", "type", "cb", "feeder", "kv", "remark",
                "remarkse", "remarktak", "remarkdur", "remarkflag",
                "remarkside", "remarktype", "remarkkv",
                "date", "totalrows"
            ) + rt.customPlaceholders.map { it.key.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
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

    fun loadSampleDayEvents() {
        _uiState.update { state ->
            state.copy(events = DefaultConfig.sampleDayEvents(state.config.eventsDefaultRows))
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
            val oldFeeder = state.feeders.firstOrNull { it.id == feederId }
            val updated = state.feeders.map { fd ->
                if (fd.id == feederId) updater(fd) else fd
            }
            val newFeeder = updated.firstOrNull { it.id == feederId }
            val oldCb = oldFeeder?.cbNo?.trim().orEmpty()
            val newCb = newFeeder?.cbNo?.trim().orEmpty()
            val cbRenamed = oldCb.isNotEmpty() && newCb.isNotEmpty() && oldCb != newCb &&
                updated.count { it.cbNo.trim().equals(newCb, ignoreCase = true) } == 1
            if (cbRenamed) {
                val (syncedEvents, syncedR33Cells, syncedTokens) = ReferenceSyncEngine.propagateFeederCbRename(
                    events = state.events,
                    report33CustomCells = state.report33CustomCells,
                    customTokens = state.config.customTokens,
                    oldCb = oldCb,
                    newCb = newCb
                )
                state.copy(
                    feeders = updated,
                    events = syncedEvents,
                    report33CustomCells = syncedR33Cells,
                    config = state.config.copy(customTokens = syncedTokens)
                )
            } else {
                state.copy(feeders = updated)
            }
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
                savedAtIso = savedAt,
                report33CustomCells = state.report33CustomCells,
                customTabData = state.customTabData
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
                report33CustomCells = entry.report33CustomCells,
                customTabData = entry.customTabData,
                activeTab = MainTab.EVENTS,
                activeCustomTabId = null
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

    suspend fun buildBackupExportJson(): String = withContext(Dispatchers.IO) {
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
            preservedRawJson = state.preservedBackupRawJson,
            report33CustomCells = state.report33CustomCells,
            customTabData = state.customTabData
        )
        val baseJson = BackupCodec.exportBackup(payload, now)
        val rootObj = PureJson.parse(baseJson).asObj() ?: return@withContext baseJson

        val meta = templateStore.loadSavedTemplateMeta()
        val bytes = templateStore.loadSavedTemplateBytes()
        rootObj.entries["savedTemplate"] = if (meta != null && bytes != null && bytes.isNotEmpty()) {
            JsonVal.Obj(
                linkedMapOf(
                    "fileName" to JsonVal.Str(meta.fileName),
                    "base64Data" to JsonVal.Str(Base64.encodeToString(bytes, Base64.NO_WRAP)),
                    "selectedSheetPath" to JsonVal.Str(meta.selectedSheetPath),
                    "selectedSheetName" to JsonVal.Str(meta.selectedSheetName),
                    "savedAt" to JsonVal.Str(meta.savedAt)
                )
            )
        } else {
            JsonVal.Null
        }
        PureJson.stringify(rootObj)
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
                preservedBackupRawJson = p.preservedRawJson,
                report33CustomCells = p.report33CustomCells,
                customTabData = p.customTabData,
                activeCustomTabId = state.activeCustomTabId?.takeIf { id -> p.config.customTabs.any { it.id == id } }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val root = PureJson.parse(p.preservedRawJson).asObj() ?: return@launch
                val tplObj = root.entries["savedTemplate"]?.asObj() ?: return@launch
                val fileName = tplObj.entries["fileName"]?.asStr()?.trim().orEmpty()
                val base64 = tplObj.entries["base64Data"]?.asStr()?.trim().orEmpty()
                if (fileName.isNotEmpty() && base64.isNotEmpty()) {
                    val bytes = Base64.decode(base64, Base64.DEFAULT)
                    if (bytes.isNotEmpty()) {
                        templateStore.saveTemplate(
                            fileName = fileName,
                            bytes = bytes,
                            selectedSheetName = tplObj.entries["selectedSheetName"]?.asStr().orEmpty(),
                            selectedSheetPath = tplObj.entries["selectedSheetPath"]?.asStr().orEmpty()
                        )
                    }
                }
            } catch (_: Exception) {
                // Keep backup restore non-fatal if savedTemplate payload is malformed
            }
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
            val list = state.config.effectiveTextTemplates().map {
                if (it.id == template.id) template else it
            }.ifEmpty { listOf(template) }
            state.copy(
                config = state.config.copy(
                    textTemplate = template,
                    textTemplates = list,
                    activeTextTemplateId = template.id
                )
            )
        }
    }

    fun updateTextTemplates(templates: List<TextTemplateConfig>, activeId: String) {
        if (templates.isEmpty()) return
        val active = templates.firstOrNull { it.id == activeId } ?: templates.first()
        _uiState.update { state ->
            state.copy(
                config = state.config.copy(
                    textTemplate = active,
                    textTemplates = templates,
                    activeTextTemplateId = active.id
                )
            )
        }
    }

    fun updateReport33Headers(headers: List<Report33HeaderConfig>) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(report33Headers = headers))
        }
    }

    fun updateRegisterHeaders(headers: List<RegisterHeaderConfig>) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(registerHeaders = headers))
        }
    }

    fun updateCustomRegisterColumns(columns: List<CustomRegisterColumnConfig>) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(customRegisterColumns = columns))
        }
    }

    fun updateEventsLayout(layout: TableLayoutConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(eventsLayout = layout))
        }
    }

    fun updateFeedersLayout(layout: TableLayoutConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(feedersLayout = layout))
        }
    }

    fun updateRegisterLayout(layout: TableLayoutConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(registerLayout = layout))
        }
    }

    fun updateReport33Layout(layout: TableLayoutConfig) {
        _uiState.update { state ->
            state.copy(config = state.config.copy(report33Layout = layout))
        }
    }

    fun restoreDefaultRegisterHeaders() {
        _uiState.update { state ->
            state.copy(config = state.config.copy(registerHeaders = DefaultConfig.defaultRegisterHeaders()))
        }
    }

    fun restoreDefaultReport33Headers() {
        _uiState.update { state ->
            state.copy(config = state.config.copy(report33Headers = DefaultConfig.defaultReport33Headers()))
        }
    }

    fun updateManualTokenValue(tokenId: String, value: String) {
        _uiState.update { state ->
            val nextTokens = state.config.customTokens.map { t ->
                if (t.id == tokenId) t.copy(value = value) else t
            }
            state.copy(config = state.config.copy(customTokens = nextTokens))
        }
    }

    fun updateRowLimits(defaultRows: Int, maxEvents: Int, maxFeeders: Int) {
        val safeMaxEv = maxEvents.coerceIn(1, 500)
        val safeDefEv = defaultRows.coerceIn(1, safeMaxEv)
        val safeMaxFd = maxFeeders.coerceIn(1, 100)
        _uiState.update { state ->
            val currentEv = state.events
            val adjustedEvents = when {
                currentEv.size > safeMaxEv -> currentEv.take(safeMaxEv)
                currentEv.size < safeDefEv -> currentEv + List(safeDefEv - currentEv.size) { i ->
                    DefaultConfig.createEmptyEventRow(currentEv.size + i)
                }
                else -> currentEv
            }
            state.copy(
                events = adjustedEvents,
                config = state.config.copy(
                    eventsDefaultRows = safeDefEv,
                    eventsMaxRows = safeMaxEv,
                    feedersMaxRows = safeMaxFd
                )
            )
        }
    }

    // ---- Extra Columns & Highlight Rules (Phase 9) ----

    fun updateEventCustomCell(rowId: String, colId: String, value: String) {
        _uiState.update { state ->
            val updated = state.events.map { row ->
                if (row.id != rowId) return@map row
                val next = LinkedHashMap(row.customValues)
                if (value.isEmpty()) next.remove(colId) else next[colId] = value
                row.copy(customValues = next)
            }
            state.copy(events = updated)
        }
    }

    fun updateFeederCustomCell(feederId: String, colId: String, value: String) {
        _uiState.update { state ->
            val updated = state.feeders.map { fd ->
                if (fd.id != feederId) return@map fd
                val next = LinkedHashMap(fd.customValues)
                if (value.isEmpty()) next.remove(colId) else next[colId] = value
                fd.copy(customValues = next)
            }
            state.copy(feeders = updated)
        }
    }

    fun updateReport33CustomCell(cbNo: String, colId: String, value: String) {
        val cleanCb = cbNo.trim()
        if (cleanCb.isEmpty()) return
        _uiState.update { state ->
            val outer = LinkedHashMap(state.report33CustomCells)
            val inner = LinkedHashMap(outer[cleanCb].orEmpty())
            if (value.isEmpty()) inner.remove(colId) else inner[colId] = value
            if (inner.isEmpty()) outer.remove(cleanCb) else outer[cleanCb] = inner
            state.copy(report33CustomCells = outer)
        }
    }

    fun updateExtraColumns(target: ExtraTarget, columns: List<ExtraColumnConfig>) {
        _uiState.update { state ->
            val cfg = state.config
            val nextCfg = when (target) {
                ExtraTarget.EVENTS -> cfg.copy(eventsExtraColumns = columns)
                ExtraTarget.FEEDERS -> cfg.copy(feedersExtraColumns = columns)
                ExtraTarget.REGISTER -> cfg
                ExtraTarget.REPORT33 -> cfg.copy(report33ExtraColumns = columns)
            }
            state.copy(config = nextCfg)
        }
    }

    fun updateHighlightRules(target: ExtraTarget, rules: List<HighlightRuleConfig>) {
        _uiState.update { state ->
            val cfg = state.config
            val nextCfg = when (target) {
                ExtraTarget.EVENTS -> cfg.copy(eventsHighlightRules = rules)
                ExtraTarget.FEEDERS -> cfg.copy(feedersHighlightRules = rules)
                ExtraTarget.REGISTER -> cfg.copy(registerHighlightRules = rules)
                ExtraTarget.REPORT33 -> cfg.copy(report33HighlightRules = rules)
            }
            state.copy(config = nextCfg)
        }
    }

    // ---- Custom Tabs (Phase 10) ----

    fun updateCustomTabs(tabs: List<CustomTabConfig>) {
        _uiState.update { state ->
            val nextData = LinkedHashMap<String, List<CustomTabRow>>(state.customTabData)
            val validIds = tabs.map { it.id }.toSet()
            nextData.keys.retainAll(validIds)
            for (tab in tabs) {
                val existing = nextData[tab.id].orEmpty()
                nextData[tab.id] = CustomTabEngine.padRows(existing, tab)
            }
            val nextActiveId = state.activeCustomTabId?.takeIf { it in validIds }
            state.copy(
                config = state.config.copy(customTabs = tabs),
                customTabData = nextData,
                activeCustomTabId = nextActiveId
            )
        }
    }

    fun deleteCustomTab(tabId: String) {
        _uiState.update { state ->
            val nextTabs = state.config.customTabs.filterNot { it.id == tabId }
            val nextData = LinkedHashMap(state.customTabData)
            nextData.remove(tabId)
            val nextActive = if (state.activeCustomTabId == tabId) null else state.activeCustomTabId
            state.copy(
                config = state.config.copy(customTabs = nextTabs),
                customTabData = nextData,
                activeCustomTabId = nextActive,
                tabZoomScales = state.tabZoomScales - "custom:$tabId"
            )
        }
    }

    fun updateCustomTabCell(tabId: String, rowId: String, colId: String, value: String) {
        _uiState.update { state ->
            val tab = state.config.customTabs.firstOrNull { it.id == tabId } ?: return@update state
            val rows = CustomTabEngine.padRows(state.customTabData[tabId].orEmpty(), tab)
            val updated = rows.map { r ->
                if (r.id != rowId) return@map r
                val nextCells = LinkedHashMap(r.cells)
                if (value.isEmpty()) nextCells.remove(colId) else nextCells[colId] = value
                r.copy(cells = nextCells)
            }
            val nextData = LinkedHashMap(state.customTabData)
            nextData[tabId] = updated
            state.copy(customTabData = nextData)
        }
    }

    fun addCustomTabRow(tabId: String) {
        _uiState.update { state ->
            val tab = state.config.customTabs.firstOrNull { it.id == tabId } ?: return@update state
            val rows = CustomTabEngine.padRows(state.customTabData[tabId].orEmpty(), tab)
            val nextData = LinkedHashMap(state.customTabData)
            nextData[tabId] = CustomTabEngine.addRow(rows, tab)
            state.copy(customTabData = nextData)
        }
    }

    fun clearCustomTabRows(tabId: String) {
        _uiState.update { state ->
            val tab = state.config.customTabs.firstOrNull { it.id == tabId } ?: return@update state
            val nextData = LinkedHashMap(state.customTabData)
            nextData[tabId] = CustomTabEngine.clearRows(tab)
            state.copy(customTabData = nextData)
        }
    }

    fun deleteCustomTabRow(tabId: String, rowId: String) {
        _uiState.update { state ->
            val tab = state.config.customTabs.firstOrNull { it.id == tabId } ?: return@update state
            val rows = CustomTabEngine.padRows(state.customTabData[tabId].orEmpty(), tab)
            val filtered = CustomTabEngine.deleteRow(rows, rowId)
            val nextData = LinkedHashMap(state.customTabData)
            nextData[tabId] = if (filtered.isEmpty()) CustomTabEngine.clearRows(tab).take(1) else filtered
            state.copy(customTabData = nextData)
        }
    }

    fun fillCustomTabColumn(tabId: String, colId: String, valueOrTemplate: String) {
        _uiState.update { state ->
            val tab = state.config.customTabs.firstOrNull { it.id == tabId } ?: return@update state
            val rows = CustomTabEngine.padRows(state.customTabData[tabId].orEmpty(), tab)
            val filled = CustomTabEngine.fillColumn(
                rows = rows,
                tab = tab,
                colId = colId,
                valueOrTemplate = valueOrTemplate,
                customTokens = state.config.customTokens,
                tokenContext = buildTokenContext(state)
            )
            val nextData = LinkedHashMap(state.customTabData)
            nextData[tabId] = filled
            state.copy(customTabData = nextData)
        }
    }

    fun findTokensUsingCustomTab(tabId: String): List<CustomTokenConfig> =
        CustomTabEngine.findTokensUsingTab(tabId, _uiState.value.config.customTokens)

    fun findTokensUsingCustomTabColumn(tabId: String, colId: String): List<CustomTokenConfig> =
        CustomTabEngine.findTokensUsingColumn(tabId, colId, _uiState.value.config.customTokens)

    // ---- Custom Tokens (Phase 7) ----

    fun saveCustomToken(token: CustomTokenConfig): String? {
        val state = _uiState.value
        val cleanKey = token.key.trim()
        if (!TokenEngine.isValidKey(cleanKey)) {
            return "Token naam me sirf letters, digits aur _ rakhein (number se shuru na ho)."
        }
        val duplicate = state.config.customTokens.firstOrNull {
            it.key.equals(cleanKey, ignoreCase = true) && it.id != token.id
        }
        if (duplicate != null) {
            val dupSource = when {
                duplicate.manualSpec != null -> "Manual Inputs"
                duplicate.conditionalSpec != null -> "Conditional Token"
                duplicate.scriptSpec != null -> "Python Script Token"
                else -> TokenEngine.buildPlainSourceLabel(duplicate.spec, state.feeders, state.config.customTabs)
            }
            return "\"{$cleanKey}\" token pehle se \"$dupSource\" me bana hua hai. Do alag data source me same token nahi bana sakte — alag naam rakhein."
        }
        val reservedSource = TokenEngine.findReservedBuiltInSource(
            cleanKey,
            state.config.remarksTemplates.customPlaceholders
        )
        if (reservedSource != null) {
            return "\"{$cleanKey}\" token pehle se \"$reservedSource\" data source me defined hai. Do alag data source me same token nahi bana sakte — alag naam rakhein."
        }
        val cycle = TokenEngine.detectCycle(token.copy(key = cleanKey), state.config.customTokens)
        if (cycle != null) {
            return "Circular reference mila: ${cycle.joinToString(" -> ")}"
        }
        val saved = token.copy(key = cleanKey)
        _uiState.update { s ->
            val list = s.config.customTokens.toMutableList()
            val idx = list.indexOfFirst { it.id == saved.id }
            val oldKey = if (idx >= 0) list[idx].key else ""
            if (idx >= 0) list[idx] = saved else list.add(saved)
            val baseConfig = s.config.copy(customTokens = list)
            if (oldKey.isNotBlank() && oldKey != cleanKey) {
                val (syncedConfig, syncedTabData) = ReferenceSyncEngine.propagateTokenRename(
                    config = baseConfig,
                    customTabData = s.customTabData,
                    oldKey = oldKey,
                    newKey = cleanKey
                )
                s.copy(config = syncedConfig, customTabData = syncedTabData)
            } else {
                s.copy(config = baseConfig)
            }
        }
        return null
    }

    fun deleteCustomToken(tokenId: String) {
        _uiState.update { state ->
            state.copy(
                config = state.config.copy(
                    customTokens = state.config.customTokens.filterNot { it.id == tokenId }
                )
            )
        }
    }

    fun findTokensUsingFeeder(feeder: FeederRow): List<CustomTokenConfig> =
        TokenEngine.findTokensUsingFeeder(_uiState.value.config.customTokens, feeder)

    fun findTokenUsages(tokenKey: String): List<String> {
        val state = _uiState.value
        val clean = tokenKey.trim()
        val ref = "{$clean}"
        val callRx = Regex("\\{\\s*${Regex.escape(clean)}\\s*(?:\\}|\\()", RegexOption.IGNORE_CASE)
        fun hasRef(text: String): Boolean = text.contains('{') && callRx.containsMatchIn(text)
        val places = ArrayList<String>()
        for (tpl in state.config.effectiveTextTemplates()) {
            val inSec = tpl.extraSections.any {
                hasRef(it.title) || hasRef(it.itemTemplate) || hasRef(it.filterValue) || hasRef(it.skipValue)
            }
            if (hasRef(tpl.headerTemplate) ||
                hasRef(tpl.itemTemplate) ||
                hasRef(tpl.simpleTextTemplate) ||
                hasRef(tpl.footerTemplate) ||
                hasRef(tpl.skipValue) ||
                inSec
            ) {
                places.add("Text Report: ${tpl.name.ifBlank { tpl.id }}")
            }
        }
        val rt = state.config.remarksTemplates
        if (listOf(
                rt.tr, rt.bd, rt.trbd, rt.sd, rt.ro, rt.op, rt.fr, rt.trAndBdMerged,
                rt.universalPrefixTemplate, rt.kv132LineTemplate, rt.kv33LineTemplate, rt.otherKvLineTemplate
            ).any { hasRef(it) }
        ) {
            places.add("Remarks template")
        }
        if (hasRef(state.config.registerLayout.pdfSummaryTitle) ||
            hasRef(state.config.registerLayout.pdfSummaryTemplate) ||
            hasRef(state.config.registerLayout.pdfSummaryFilterValue)
        ) {
            places.add("Register PDF Summary")
        }
        if (hasRef(state.config.report33Layout.pdfSummaryTitle) ||
            hasRef(state.config.report33Layout.pdfSummaryTemplate) ||
            hasRef(state.config.report33Layout.pdfSummaryFilterValue)
        ) {
            places.add("33 kV PDF Summary")
        }
        for (tab in state.config.customTabs) {
            if (hasRef(tab.exportHeader) || hasRef(tab.exportItemTemplate)) {
                places.add("My Tab export: ${tab.name.ifBlank { tab.id }}")
            }
        }
        for (rule in rt.customRules) {
            if (hasRef(rule.template)) {
                places.add("Remarks rule: ${rule.name.ifBlank { rule.id }}")
            }
        }
        for (col in state.config.customRegisterColumns) {
            if (hasRef(col.staticText)) {
                places.add("Register column: ${col.header.ifBlank { col.id }}")
            }
        }
        for (rh in state.config.registerHeaders) {
            if (hasRef(rh.staticOverride)) {
                places.add("Register built-in col: ${rh.label.ifBlank { rh.id }}")
            }
        }
        for (h in state.config.report33Headers) {
            val inCond = h.conditionalRules.any { br ->
                hasRef(br.resultValue) ||
                    (br.resultSource.equals("TOKEN", true) && br.resultColumn.equals(tokenKey, true)) ||
                    br.clauses.any { cl ->
                        hasRef(cl.compareValue) ||
                            (cl.source.equals("TOKEN", true) && cl.column.equals(tokenKey, true)) ||
                            (cl.compareSource.equals("TOKEN", true) && cl.compareColumn.equals(tokenKey, true))
                    }
            }
            if (hasRef(h.overrideExpr) || inCond) {
                places.add("33 kV built-in col: ${h.label.ifBlank { h.id }}")
            }
        }
        for (other in state.config.customTokens) {
            if (other.key.equals(tokenKey, ignoreCase = true)) continue
            if (hasRef(other.value) ||
                hasRef(other.spec?.fallbackText.orEmpty()) ||
                hasRef(other.spec?.lineTemplate.orEmpty())
            ) {
                places.add("Token {${other.key}}")
            }
            other.conditionalSpec?.let { cs ->
                val hit = hasRef(cs.elseValue) ||
                    (cs.elseSource.equals("TOKEN", true) && cs.elseColumn.equals(tokenKey, true)) ||
                    cs.branches.any { b ->
                        hasRef(b.resultValue) ||
                            (b.resultSource.equals("TOKEN", true) && b.resultColumn.equals(tokenKey, true)) ||
                            b.clauses.any { c ->
                                (c.source.equals("TOKEN", true) && c.column.equals(tokenKey, true)) ||
                                    (c.compareSource.equals("TOKEN", true) && c.compareColumn.equals(tokenKey, true))
                            }
                    }
                if (hit) places.add("Conditional Token {${other.key}}")
            }
            other.scriptSpec?.let { ss ->
                val fnCallRx = Regex("\\b${Regex.escape(tokenKey)}\\s*\\(", RegexOption.IGNORE_CASE)
                val hit = hasRef(ss.code) ||
                    ss.code.contains("\"$tokenKey\"", ignoreCase = true) ||
                    ss.code.contains("'$tokenKey'", ignoreCase = true) ||
                    fnCallRx.containsMatchIn(ss.code)
                if (hit) places.add("Script Token {${other.key}}")
            }
        }
        val cleanKey = tokenKey.trim()
        listOf(
            "Events extra col" to state.config.eventsExtraColumns,
            "Feeders extra col" to state.config.feedersExtraColumns,
            "33 kV extra col" to state.config.report33ExtraColumns
        ).forEach { (prefix, cols) ->
            for (c in cols) {
                val calc = c.calc ?: continue
                if (calc.operandBMode == com.example.core.model.CalcOperandMode.TOKEN &&
                    calc.tokenKeyB.trim().removePrefix("{").removeSuffix("}").equals(cleanKey, ignoreCase = true)
                ) {
                    places.add("$prefix: ${c.label.ifBlank { c.id }}")
                }
            }
        }
        for (tab in state.config.customTabs) {
            for (c in tab.columns) {
                val calc = c.calc ?: continue
                if (calc.operandBMode == com.example.core.model.CalcOperandMode.TOKEN &&
                    calc.tokenKeyB.trim().removePrefix("{").removeSuffix("}").equals(cleanKey, ignoreCase = true)
                ) {
                    places.add("Tab ${tab.name} col: ${c.label.ifBlank { c.id }}")
                }
            }
            for (btn in tab.buttons) {
                if (hasRef(btn.fillValue)) {
                    places.add("Tab ${tab.name} button: ${btn.label}")
                }
            }
            val rows = state.customTabData[tab.id].orEmpty()
            if (rows.any { r -> r.cells.values.any { hasRef(it) } }) {
                places.add("Tab ${tab.name} cells")
            }
        }
        return places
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
                    textTemplates = defaults.textTemplates,
                    activeTextTemplateId = defaults.activeTextTemplateId,
                    report33Headers = defaults.report33Headers,
                    registerHeaders = defaults.registerHeaders,
                    customRegisterColumns = defaults.customRegisterColumns,
                    eventsLayout = defaults.eventsLayout,
                    feedersLayout = defaults.feedersLayout,
                    registerLayout = defaults.registerLayout,
                    report33Layout = defaults.report33Layout,
                    eventsExtraColumns = defaults.eventsExtraColumns,
                    feedersExtraColumns = defaults.feedersExtraColumns,
                    report33ExtraColumns = defaults.report33ExtraColumns,
                    eventsHighlightRules = defaults.eventsHighlightRules,
                    feedersHighlightRules = defaults.feedersHighlightRules,
                    registerHighlightRules = defaults.registerHighlightRules,
                    report33HighlightRules = defaults.report33HighlightRules,
                    customTokens = defaults.customTokens
                )
            )
        }
    }
}
