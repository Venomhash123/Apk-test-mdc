package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.engine.CustomizeFixTarget
import com.example.core.engine.TokenEvalContext
import com.example.core.model.BackupPreview
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.FeederRow
import com.example.core.model.HistoryEntry
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenIssue
import com.example.ui.MainTab
import com.example.ui.ReportSubTab
import com.example.ui.ToolkitUiState
import com.example.ui.ToolkitViewModel
import com.example.ui.ZoomTarget
import com.example.ui.components.CustomizeDialog
import com.example.ui.components.LocalTokenPickController
import com.example.ui.components.TokenCreateDialog
import com.example.ui.components.TokenDataAddress
import com.example.ui.components.TokenPickBar
import com.example.ui.components.TokenPickController
import com.example.ui.components.customTabIconVector
import com.example.ui.components.rememberHairlineDp
import com.example.ui.guide.GuideScreen
import com.example.ui.screens.CustomTabScreen
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.FeedersScreen
import com.example.ui.screens.ManualInputsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TextReportDialog
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import com.example.ui.theme.LocalToolkitScale
import com.example.ui.theme.ToolkitScale
import com.example.ui.theme.ToolkitTheme
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: ToolkitViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner, vm) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP) {
                        vm.flushSaveNow()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            ToolkitTheme(darkTheme = state.isDarkTheme) {
                ToolkitApp(
                    state = state,
                    onSelectTab = vm::selectTab,
                    onSelectCustomTab = vm::selectCustomTab,
                    onSelectReportTab = vm::selectReportTab,
                    onGenerateText = { vm.buildTextReport() },
                    onGenerateTextForTemplate = { id -> vm.buildTextReport(id) },
                    onZoomTargetChange = vm::setZoomTarget,
                    onZoomOut = vm::zoomOut,
                    onZoomIn = vm::zoomIn,
                    onSheetZoomChange = { scale, tabKey -> vm.setZoomScale(scale, tabKey) },
                    onToggleTheme = vm::toggleTheme,
                    onDateChange = vm::updateDate,
                    onTodayClick = vm::resetDateToToday,
                    onModeChange = vm::setMode,
                    onCellChange = vm::updateEventCell,
                    onAddEventRow = vm::addEventRow,
                    onClearEvents = vm::clearEvents,
                    onLoadSampleDay = vm::loadSampleDayEvents,
                    onMoveEventUp = vm::moveEventUp,
                    onMoveEventDown = vm::moveEventDown,
                    onDeleteEventRow = vm::deleteEventRow,
                    onAddFeeder = vm::addFeederRow,
                    onUpdateFeeder = vm::updateFeederField,
                    onDeleteFeeder = vm::deleteFeederRow,
                    onResetFeeders = vm::resetFeedersToDefaults,
                    countEventsUsingCb = vm::countEventsUsingCb,
                    onSaveHistory = vm::saveCurrentDateToHistory,
                    onLoadHistory = vm::loadHistoryEntry,
                    onDeleteHistory = vm::deleteHistoryEntry,
                    onClearAllHistory = vm::clearAllHistory,
                    onToggleAskSaveHistory = vm::setAskSaveHistory,
                    onBuildBackupJson = vm::buildBackupExportJson,
                    backupFileName = vm.getBackupFileName(),
                    onParseBackupJson = vm::parseBackupJson,
                    onApplyBackup = vm::applyImportedBackup,
                    onUpdateDropdowns = vm::updateDropdowns,
                    onUpdateColumnRules = vm::updateColumnRules,
                    onUpdateEngineRules = vm::updateEngineRules,
                    onUpdateRemarksTemplates = vm::updateRemarksTemplates,
                    onUpdateTextTemplate = vm::updateTextTemplate,
                    onUpdateTextTemplates = vm::updateTextTemplates,
                    onUpdateReport33Headers = vm::updateReport33Headers,
                    onUpdateRegisterHeaders = vm::updateRegisterHeaders,
                    onUpdateCustomRegisterColumns = vm::updateCustomRegisterColumns,
                    onUpdateEventsLayout = vm::updateEventsLayout,
                    onUpdateFeedersLayout = vm::updateFeedersLayout,
                    onUpdateRegisterLayout = vm::updateRegisterLayout,
                    onUpdateReport33Layout = vm::updateReport33Layout,
                    onUpdateRowLimits = vm::updateRowLimits,
                    onEventCustomCellChange = vm::updateEventCustomCell,
                    onFeederCustomCellChange = vm::updateFeederCustomCell,
                    onReport33CustomCellChange = vm::updateReport33CustomCell,
                    onUpdateExtraColumns = vm::updateExtraColumns,
                    onUpdateHighlightRules = vm::updateHighlightRules,
                    onUpdateCustomTabs = vm::updateCustomTabs,
                    onCustomTabCellChange = vm::updateCustomTabCell,
                    onAddCustomTabRow = vm::addCustomTabRow,
                    onClearCustomTabRows = vm::clearCustomTabRows,
                    onDeleteCustomTabRow = vm::deleteCustomTabRow,
                    onFillCustomTabColumn = vm::fillCustomTabColumn,
                    onResetCustomization = vm::resetCustomizationToDefaults,
                    tokenContext = vm.buildTokenContext(state),
                    onSaveToken = vm::saveCustomToken,
                    onUpdateManualTokenValue = vm::updateManualTokenValue,
                    onDeleteToken = vm::deleteCustomToken,
                    onFindTokenUsages = vm::findTokenUsages,
                    onFindTokensUsingFeeder = vm::findTokensUsingFeeder,
                    onCheckTextExportIssues = { vm.checkTextExportIssues() },
                    onCheckTextExportIssuesForTemplate = { id -> vm.checkTextExportIssues(id) },
                    onCheckExportIssues = vm::checkExportIssues
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolkitApp(
    state: ToolkitUiState,
    onSelectTab: (MainTab) -> Unit,
    onSelectCustomTab: (String) -> Unit,
    onSelectReportTab: (ReportSubTab) -> Unit,
    onGenerateText: () -> String,
    onGenerateTextForTemplate: (String) -> String,
    onZoomTargetChange: (ZoomTarget) -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onSheetZoomChange: (Float, String?) -> Unit,
    onToggleTheme: () -> Unit,
    onDateChange: (String) -> Unit,
    onTodayClick: () -> Unit,
    onModeChange: (String) -> Unit,
    onCellChange: (String, com.example.core.model.EventColumnKey, String) -> Unit,
    onAddEventRow: () -> Unit,
    onClearEvents: () -> Unit,
    onLoadSampleDay: () -> Unit,
    onMoveEventUp: (String) -> Unit,
    onMoveEventDown: (String) -> Unit,
    onDeleteEventRow: (String) -> Unit,
    onAddFeeder: () -> Unit,
    onUpdateFeeder: (String, (com.example.core.model.FeederRow) -> com.example.core.model.FeederRow) -> Unit,
    onDeleteFeeder: (String) -> Unit,
    onResetFeeders: () -> Unit,
    countEventsUsingCb: (String) -> Int,
    onSaveHistory: () -> Unit,
    onLoadHistory: (HistoryEntry) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    onToggleAskSaveHistory: (Boolean) -> Unit,
    onBuildBackupJson: suspend () -> String,
    backupFileName: String,
    onParseBackupJson: suspend (String) -> Result<BackupPreview>,
    onApplyBackup: (BackupPreview) -> Unit,
    onUpdateDropdowns: (DropdownConfig) -> Unit,
    onUpdateColumnRules: (ColumnRulesConfig) -> Unit,
    onUpdateEngineRules: (com.example.core.model.EngineRulesConfig) -> Unit = {},
    onUpdateRemarksTemplates: (RemarksTemplateConfig) -> Unit,
    onUpdateTextTemplate: (TextTemplateConfig) -> Unit,
    onUpdateTextTemplates: (List<TextTemplateConfig>, String) -> Unit,
    onUpdateReport33Headers: (List<Report33HeaderConfig>) -> Unit,
    onUpdateRegisterHeaders: (List<RegisterHeaderConfig>) -> Unit,
    onUpdateCustomRegisterColumns: (List<CustomRegisterColumnConfig>) -> Unit,
    onUpdateEventsLayout: (TableLayoutConfig) -> Unit,
    onUpdateFeedersLayout: (TableLayoutConfig) -> Unit,
    onUpdateRegisterLayout: (TableLayoutConfig) -> Unit,
    onUpdateReport33Layout: (TableLayoutConfig) -> Unit,
    onUpdateRowLimits: (Int, Int, Int) -> Unit,
    onEventCustomCellChange: (String, String, String) -> Unit,
    onFeederCustomCellChange: (String, String, String) -> Unit,
    onReport33CustomCellChange: (String, String, String) -> Unit,
    onUpdateExtraColumns: (com.example.core.model.ExtraTarget, List<com.example.core.model.ExtraColumnConfig>) -> Unit,
    onUpdateHighlightRules: (com.example.core.model.ExtraTarget, List<com.example.core.model.HighlightRuleConfig>) -> Unit,
    onUpdateCustomTabs: (List<CustomTabConfig>) -> Unit,
    onCustomTabCellChange: (String, String, String, String) -> Unit,
    onAddCustomTabRow: (String) -> Unit,
    onClearCustomTabRows: (String) -> Unit,
    onDeleteCustomTabRow: (String, String) -> Unit,
    onFillCustomTabColumn: (String, String, String) -> Unit,
    onResetCustomization: () -> Unit,
    tokenContext: TokenEvalContext,
    onSaveToken: (CustomTokenConfig) -> String?,
    onUpdateManualTokenValue: (String, String) -> Unit,
    onDeleteToken: (String) -> Unit,
    onFindTokenUsages: (String) -> List<String>,
    onFindTokensUsingFeeder: (FeederRow) -> List<CustomTokenConfig>,
    onCheckTextExportIssues: () -> List<TokenIssue>,
    onCheckTextExportIssuesForTemplate: (String) -> List<TokenIssue>,
    onCheckExportIssues: (List<String>) -> List<TokenIssue>
) {
    val pickController = remember { TokenPickController() }
    var pickedAddress by remember { mutableStateOf<TokenDataAddress?>(null) }
    var reselectTargetToken by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var customizeInitialTarget by remember { mutableStateOf(CustomizeFixTarget.DROPDOWNS) }
    var customTabTextReportPreview by remember { mutableStateOf<String?>(null) }

    when {
        pickController.isPicking -> BackHandler {
            pickController.cancel()
            reselectTargetToken = null
        }
        pickedAddress != null -> BackHandler {
            pickedAddress = null
            reselectTargetToken = null
        }
        customTabTextReportPreview != null -> BackHandler {
            customTabTextReportPreview = null
        }
        showCustomizeDialog -> BackHandler {
            showCustomizeDialog = false
        }
        state.activeCustomTabId != null || state.activeTab != MainTab.EVENTS -> BackHandler {
            onSelectTab(MainTab.EVENTS)
        }
    }

    val extra = LocalToolkitColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val screenScale = (maxWidth.value / 360f).coerceIn(0.85f, 1.45f)
        val useRail = maxWidth >= 600.dp
        val activeSheetZoom = state.currentSheetZoom
        val activeSheetLabel = state.activeSheetZoomLabel()
        val toolkitScale = remember(screenScale, state.appZoomScale, activeSheetZoom) {
            ToolkitScale(
                screenScale = screenScale,
                appZoom = state.appZoomScale,
                sheetZoom = activeSheetZoom
            )
        }

        CompositionLocalProvider(
            LocalToolkitScale provides toolkitScale,
            LocalTokenPickController provides pickController
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Column {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                            ToolkitTopHeader(
                                zoomTarget = state.zoomTarget,
                                appZoomScale = state.appZoomScale,
                                sheetZoomScale = activeSheetZoom,
                                sheetZoomLabel = activeSheetLabel,
                                isDarkTheme = state.isDarkTheme,
                                onZoomTargetChange = onZoomTargetChange,
                                onZoomOut = onZoomOut,
                                onZoomIn = onZoomIn,
                                onToggleTheme = onToggleTheme,
                                onOpenCustomize = {
                                    customizeInitialTarget = CustomizeFixTarget.DROPDOWNS
                                    showCustomizeDialog = true
                                }
                            )
                        }
                        if (pickController.isPicking) {
                            TokenPickBar(
                                onCancel = {
                                    pickController.cancel()
                                    reselectTargetToken = null
                                }
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                            ToolkitCompactBottomBar(
                                activeTab = state.activeTab,
                                activeCustomTabId = state.activeCustomTabId,
                                customTabs = state.config.customTabs,
                                onSelectTab = onSelectTab,
                                onSelectCustomTab = onSelectCustomTab
                            )
                        }
                    }
                }
            ) { innerPadding ->
                if (!state.isLoaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .then(
                                if (useRail) Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                                else Modifier
                            )
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = state.activeCustomTabId == null && state.activeTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { onSelectTab(tab) },
                                        icon = { TabIcon(tab = tab, selected = selected, sizeDp = 18.dp) },
                                        label = { Text(tabLabel(tab), fontSize = 10.sp) },
                                        modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                    )
                                }
                                state.config.customTabs.forEach { cTab ->
                                    val selected = state.activeCustomTabId == cTab.id
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { onSelectCustomTab(cTab.id) },
                                        icon = { Icon(customTabIconVector(cTab.icon), contentDescription = cTab.name, modifier = Modifier.size(18.dp)) },
                                        label = { Text(cTab.name, fontSize = 10.sp, maxLines = 1) },
                                        modifier = Modifier.testTag("rail_ctab_${cTab.id}")
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                                val activeCustomTab = state.activeCustomTabId?.let { cid ->
                                    state.config.customTabs.firstOrNull { it.id == cid }
                                }
                                if (activeCustomTab != null) {
                                    CustomTabScreen(
                                        tab = activeCustomTab,
                                        rows = state.customTabData[activeCustomTab.id].orEmpty(),
                                        customTokens = state.config.customTokens,
                                        tokenContext = tokenContext,
                                        onCellChange = { rId, cId, v -> onCustomTabCellChange(activeCustomTab.id, rId, cId, v) },
                                        onAddRow = { onAddCustomTabRow(activeCustomTab.id) },
                                        onClearRows = { onClearCustomTabRows(activeCustomTab.id) },
                                        onDeleteRow = { rId -> onDeleteCustomTabRow(activeCustomTab.id, rId) },
                                        onFillColumn = { cId, v -> onFillCustomTabColumn(activeCustomTab.id, cId, v) },
                                        onOpenTextReport = { customTabTextReportPreview = onGenerateText() },
                                        onOpenTabTarget = { targetId ->
                                            when (targetId.uppercase()) {
                                                "EVENTS" -> onSelectTab(MainTab.EVENTS)
                                                "REPORTS" -> onSelectTab(MainTab.REPORTS)
                                                "FEEDERS" -> onSelectTab(MainTab.FEEDERS)
                                                "INPUTS" -> onSelectTab(MainTab.INPUTS)
                                                "GUIDE" -> onSelectTab(MainTab.GUIDE)
                                                else -> onSelectCustomTab(targetId)
                                            }
                                        },
                                        onZoomChange = { z -> onSheetZoomChange(z, "custom:${activeCustomTab.id}") }
                                    )
                                } else when (state.activeTab) {
                                    MainTab.EVENTS -> EventsScreen(
                                        state = state,
                                        onDateChange = onDateChange,
                                        onTodayClick = onTodayClick,
                                        onModeChange = onModeChange,
                                        onCellChange = onCellChange,
                                        onCustomCellChange = onEventCustomCellChange,
                                        onAddRow = onAddEventRow,
                                        onClearEvents = onClearEvents,
                                        onLoadSampleDay = onLoadSampleDay,
                                        onMoveUp = onMoveEventUp,
                                        onMoveDown = onMoveEventDown,
                                        onDeleteRow = onDeleteEventRow,
                                        onZoomChange = { z -> onSheetZoomChange(z, "events") }
                                    )
                                    MainTab.REPORTS -> ReportsScreen(
                                        state = state,
                                        tokenContext = tokenContext,
                                        onSelectReportTab = onSelectReportTab,
                                        onSwitchToReportMode = { onModeChange("R") },
                                        onGenerateText = onGenerateText,
                                        onGenerateTextForTemplate = onGenerateTextForTemplate,
                                        onCheckTextExportIssues = onCheckTextExportIssues,
                                        onCheckTextExportIssuesForTemplate = onCheckTextExportIssuesForTemplate,
                                        onCheckExportIssues = onCheckExportIssues,
                                        onOpenTokensFix = {
                                            customizeInitialTarget = CustomizeFixTarget.TOKENS
                                            showCustomizeDialog = true
                                        },
                                        onOpenRemarksFix = {
                                            customizeInitialTarget = CustomizeFixTarget.REMARKS
                                            showCustomizeDialog = true
                                        },
                                        onSaveHistory = onSaveHistory,
                                        onReport33CustomCellChange = onReport33CustomCellChange,
                                        onZoomChange = { z -> onSheetZoomChange(z, null) },
                                        registerZoom = state.zoomForKey("register"),
                                        report33Zoom = state.zoomForKey("report33"),
                                        onRegisterZoomChange = { z -> onSheetZoomChange(z, "register") },
                                        onReport33ZoomChange = { z -> onSheetZoomChange(z, "report33") }
                                    )
                                    MainTab.FEEDERS -> FeedersScreen(
                                        state = state,
                                        onAddFeeder = onAddFeeder,
                                        onUpdateFeeder = onUpdateFeeder,
                                        onCustomCellChange = onFeederCustomCellChange,
                                        onDeleteFeeder = onDeleteFeeder,
                                        onResetDefaults = onResetFeeders,
                                        countEventsUsingCb = countEventsUsingCb,
                                        findTokensUsingFeeder = onFindTokensUsingFeeder,
                                        onZoomChange = { z -> onSheetZoomChange(z, "feeders") }
                                    )
                                    MainTab.INPUTS -> ManualInputsScreen(
                                        tokens = state.config.customTokens,
                                        onUpdateValue = onUpdateManualTokenValue,
                                        onOpenTokensManager = {
                                            customizeInitialTarget = CustomizeFixTarget.TOKENS
                                            showCustomizeDialog = true
                                        },
                                        sheetZoom = state.zoomForKey("inputs"),
                                        onZoomChange = { z -> onSheetZoomChange(z, "inputs") }
                                    )
                                    MainTab.GUIDE -> GuideScreen(
                                        onOpenCustomize = { target ->
                                            customizeInitialTarget = target
                                            showCustomizeDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        CustomizeDialog(
            state = state,
            tokenContext = tokenContext,
            initialTarget = customizeInitialTarget,
            onStartScreenPick = { reselectId ->
                reselectTargetToken = state.config.customTokens.firstOrNull { it.id == reselectId }
                showCustomizeDialog = false
                pickController.startPick(reselectId = reselectId) { addr ->
                    pickedAddress = addr
                }
            },
            onSaveToken = onSaveToken,
            onDeleteToken = onDeleteToken,
            onFindTokenUsages = onFindTokenUsages,
            onUpdateDropdowns = onUpdateDropdowns,
            onUpdateColumnRules = onUpdateColumnRules,
            onUpdateEngineRules = onUpdateEngineRules,
            onUpdateRemarksTemplates = onUpdateRemarksTemplates,
            onUpdateTextTemplate = onUpdateTextTemplate,
            onUpdateTextTemplates = onUpdateTextTemplates,
            onUpdateReport33Headers = onUpdateReport33Headers,
            onUpdateRegisterHeaders = onUpdateRegisterHeaders,
            onUpdateCustomRegisterColumns = onUpdateCustomRegisterColumns,
            onUpdateEventsLayout = onUpdateEventsLayout,
            onUpdateFeedersLayout = onUpdateFeedersLayout,
            onUpdateRegisterLayout = onUpdateRegisterLayout,
            onUpdateReport33Layout = onUpdateReport33Layout,
            onJumpToManualInputs = { onSelectTab(MainTab.INPUTS) },
            onUpdateRowLimits = onUpdateRowLimits,
            onUpdateExtraColumns = onUpdateExtraColumns,
            onUpdateHighlightRules = onUpdateHighlightRules,
            onUpdateCustomTabs = onUpdateCustomTabs,
            onSaveHistory = onSaveHistory,
            onLoadHistory = onLoadHistory,
            onDeleteHistory = onDeleteHistory,
            onClearAllHistory = onClearAllHistory,
            onToggleAskSaveHistory = onToggleAskSaveHistory,
            onBuildBackupJson = onBuildBackupJson,
            backupFileName = backupFileName,
            onParseBackupJson = onParseBackupJson,
            onApplyBackup = onApplyBackup,
            onResetToDefaults = onResetCustomization,
            onDismiss = { showCustomizeDialog = false }
        )
    }

    customTabTextReportPreview?.let { text ->
        TextReportDialog(
            date = state.date,
            initialText = text,
            templates = state.config.effectiveTextTemplates(),
            activeTemplateId = state.config.activeTextTemplate().id,
            onGenerateTextForTemplate = onGenerateTextForTemplate,
            onCheckIssuesForTemplate = onCheckTextExportIssuesForTemplate,
            onOpenTokensFix = {
                customTabTextReportPreview = null
                customizeInitialTarget = CustomizeFixTarget.TOKENS
                showCustomizeDialog = true
            },
            onReportActionCompleted = {},
            onDismiss = { customTabTextReportPreview = null }
        )
    }

    pickedAddress?.let { addr ->
        TokenCreateDialog(
            feeders = state.feeders,
            existingTokens = state.config.customTokens,
            tokenContext = tokenContext,
            initialToken = reselectTargetToken,
            pickedAddress = addr,
            onSave = onSaveToken,
            onDismiss = {
                pickedAddress = null
                reselectTargetToken = null
            }
        )
    }
}

@Composable
private fun ToolkitTopHeader(
    zoomTarget: ZoomTarget,
    appZoomScale: Float,
    sheetZoomScale: Float,
    sheetZoomLabel: String,
    isDarkTheme: Boolean,
    onZoomTargetChange: (ZoomTarget) -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenCustomize: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val s = LocalToolkitScale.current.app
    val hairline = rememberHairlineDp()
    val activeZoom = if (zoomTarget == ZoomTarget.APP) appZoomScale else sheetZoomScale
    val zoomPercent = (activeZoom * 100f).roundToInt()
    var targetMenuOpen by remember { mutableStateOf(false) }

    val barH = (32f * s).dp
    val logoSize = (20f * s).dp
    val ctrlH = (22f * s).dp
    val ctrlCorner = (6f * s).dp
    val titleFont = (11f * s).sp
    val ctrlFont = (8.5f * s).sp
    val iconSize = (12.5f * s).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(extra.topBarBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barH)
                .padding(horizontal = (8f * s).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Logo 20dp + Title "Toolkit" 11sp bold
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((6f * s).dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(logoSize)
                        .clip(RoundedCornerShape((5f * s).dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0EA5E9), Color(0xFF1447E6))
                            )
                        )
                        .border(hairline, Color(0xFF38BDF8).copy(alpha = 0.5f), RoundedCornerShape((5f * s).dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size((13f * s).dp)
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    fontWeight = FontWeight.Bold,
                    fontSize = titleFont,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
            }

            // Right: Compact Zoom pill (App/Sheet ▾ | - | 100% | +) + Theme + Customize
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((4f * s).dp)
            ) {
                // Zoom container
                Row(
                    modifier = Modifier
                        .height(ctrlH)
                        .clip(RoundedCornerShape(ctrlCorner))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(ctrlCorner)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Target dropdown button: App / Sheet
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable { targetMenuOpen = true }
                                .padding(horizontal = (5f * s).dp)
                                .testTag("zoom_target_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (zoomTarget == ZoomTarget.APP) "App" else "Sheet",
                                fontSize = ctrlFont,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.action_zoom_target),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size((10f * s).dp)
                            )
                        }
                        DropdownMenu(
                            expanded = targetMenuOpen,
                            onDismissRequest = { targetMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "App (${(appZoomScale * 100f).roundToInt()}%)",
                                        fontSize = 11.sp,
                                        fontWeight = if (zoomTarget == ZoomTarget.APP) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    targetMenuOpen = false
                                    onZoomTargetChange(ZoomTarget.APP)
                                },
                                modifier = Modifier.testTag("zoom_target_app")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Sheet · $sheetZoomLabel (${(sheetZoomScale * 100f).roundToInt()}%)",
                                        fontSize = 11.sp,
                                        fontWeight = if (zoomTarget == ZoomTarget.SHEET) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    targetMenuOpen = false
                                    onZoomTargetChange(ZoomTarget.SHEET)
                                },
                                modifier = Modifier.testTag("zoom_target_sheet")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(hairline)
                            .fillMaxHeight()
                            .background(extra.gridBorder)
                    )

                    // Zoom Out
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width((20f * s).dp)
                            .alpha(if (activeZoom > 0.7f) 1f else 0.4f)
                            .clickable(enabled = activeZoom > 0.7f, onClick = onZoomOut)
                            .testTag("zoom_out_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomOut,
                            contentDescription = stringResource(R.string.action_zoom_out),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size((11.5f * s).dp)
                        )
                    }

                    // Percentage label
                    Text(
                        text = "$zoomPercent%",
                        fontFamily = JetBrainsMonoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (8f * s).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = (2f * s).dp)
                    )

                    // Zoom In
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width((20f * s).dp)
                            .alpha(if (activeZoom < 1.6f) 1f else 0.4f)
                            .clickable(enabled = activeZoom < 1.6f, onClick = onZoomIn)
                            .testTag("zoom_in_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomIn,
                            contentDescription = stringResource(R.string.action_zoom_in),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size((11.5f * s).dp)
                        )
                    }
                }

                // Theme button (22dp)
                Box(
                    modifier = Modifier
                        .size(ctrlH)
                        .clip(RoundedCornerShape(ctrlCorner))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(ctrlCorner))
                        .clickable(onClick = onToggleTheme)
                        .testTag("theme_toggle_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = stringResource(R.string.action_toggle_theme),
                        tint = if (isDarkTheme) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(iconSize)
                    )
                }

                // Customize button (22dp)
                Box(
                    modifier = Modifier
                        .size(ctrlH)
                        .clip(RoundedCornerShape(ctrlCorner))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(BorderStroke(1.dp, extra.gridBorder), RoundedCornerShape(ctrlCorner))
                        .clickable(onClick = onOpenCustomize)
                        .testTag("customize_config_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.action_customize),
                        tint = extra.activeNavAccent,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
        HorizontalDivider(thickness = hairline, color = extra.gridBorder)
    }
}

@Composable
private fun ToolkitCompactBottomBar(
    activeTab: MainTab,
    activeCustomTabId: String?,
    customTabs: List<CustomTabConfig>,
    onSelectTab: (MainTab) -> Unit,
    onSelectCustomTab: (String) -> Unit
) {
    val extra = LocalToolkitColors.current
    val s = LocalToolkitScale.current.app
    val hairline = rememberHairlineDp()
    val barH = (36f * s).dp
    var moreOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(extra.topBarBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = hairline, color = extra.gridBorder)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val totalSlots = MainTab.entries.size + if (customTabs.isNotEmpty()) 1 else 0
            val minSlotW = (64f * s).dp
            val fitSlotW = if (totalSlots > 0) maxWidth / totalSlots else maxWidth
            val slotW = if (fitSlotW > minSlotW) fitSlotW else minSlotW
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .height(barH),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = activeCustomTabId == null && activeTab == tab
                    val tint = if (selected) extra.activeNavAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        modifier = Modifier
                            .width(slotW)
                            .fillMaxHeight()
                            .clickable { onSelectTab(tab) }
                            .testTag("tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .width((26f * s).dp)
                                    .height((2f * s).dp)
                                    .background(
                                        color = extra.activeNavAccent,
                                        shape = RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy((1.5f * s).dp)
                        ) {
                            TabIcon(tab = tab, selected = selected, sizeDp = (11f * s).dp, tint = tint)
                            Text(
                                text = tabLabel(tab),
                                fontSize = (8f * s).sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (customTabs.isNotEmpty()) {
                    val moreSelected = activeCustomTabId != null
                    val moreTint = if (moreSelected) extra.activeNavAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    val activeLabel = customTabs.firstOrNull { it.id == activeCustomTabId }?.name ?: "More"
                    Box(
                        modifier = Modifier
                            .width(slotW)
                            .fillMaxHeight()
                            .clickable { moreOpen = true }
                            .testTag("tab_more"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (moreSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .width((26f * s).dp)
                                    .height((2f * s).dp)
                                    .background(
                                        color = extra.activeNavAccent,
                                        shape = RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)
                                    )
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy((1.5f * s).dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "More tabs",
                                tint = moreTint,
                                modifier = Modifier.size((11f * s).dp)
                            )
                            Text(
                                text = activeLabel,
                                fontSize = (8f * s).sp,
                                fontWeight = if (moreSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = moreTint,
                                maxLines = 1
                            )
                        }
                        DropdownMenu(
                            expanded = moreOpen,
                            onDismissRequest = { moreOpen = false }
                        ) {
                            customTabs.forEach { cTab ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = customTabIconVector(cTab.icon),
                                            contentDescription = null,
                                            tint = if (activeCustomTabId == cTab.id) extra.activeNavAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = cTab.name,
                                            fontWeight = if (activeCustomTabId == cTab.id) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 12.sp
                                        )
                                    },
                                    onClick = {
                                        moreOpen = false
                                        onSelectCustomTab(cTab.id)
                                    },
                                    modifier = Modifier.testTag("more_ctab_${cTab.id}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: MainTab,
    selected: Boolean,
    sizeDp: androidx.compose.ui.unit.Dp,
    tint: Color = Color.Unspecified
) {
    val icon = when (tab) {
        MainTab.EVENTS -> if (selected) Icons.Rounded.Assignment else Icons.Outlined.Assignment
        MainTab.REPORTS -> if (selected) Icons.Rounded.Description else Icons.Outlined.Description
        MainTab.FEEDERS -> if (selected) Icons.Rounded.ElectricBolt else Icons.Outlined.ElectricBolt
        MainTab.INPUTS -> if (selected) Icons.Rounded.EditNote else Icons.Outlined.EditNote
        MainTab.GUIDE -> if (selected) Icons.AutoMirrored.Rounded.MenuBook else Icons.AutoMirrored.Outlined.MenuBook
    }
    Icon(
        imageVector = icon,
        contentDescription = tabLabel(tab),
        tint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint,
        modifier = Modifier.size(sizeDp)
    )
}

@Composable
private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.EVENTS -> stringResource(R.string.tab_events)
    MainTab.REPORTS -> stringResource(R.string.tab_reports)
    MainTab.FEEDERS -> stringResource(R.string.tab_feeders)
    MainTab.INPUTS -> stringResource(R.string.tab_inputs)
    MainTab.GUIDE -> stringResource(R.string.tab_guide)
}
