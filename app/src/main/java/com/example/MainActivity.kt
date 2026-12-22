package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.model.BackupPreview
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.HistoryEntry
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TextTemplateConfig
import com.example.ui.MainTab
import com.example.ui.ReportSubTab
import com.example.ui.ToolkitUiState
import com.example.ui.ToolkitViewModel
import com.example.ui.components.CustomizeDialog
import com.example.ui.components.HistoryBackupDialog
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.FeedersScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import com.example.ui.theme.ToolkitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: ToolkitViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()

            ToolkitTheme(darkTheme = state.isDarkTheme) {
                ToolkitApp(
                    state = state,
                    onSelectTab = vm::selectTab,
                    onSelectReportTab = vm::selectReportTab,
                    onGenerateText = vm::buildTextReport,
                    onZoomOut = vm::zoomOut,
                    onZoomIn = vm::zoomIn,
                    onToggleTheme = vm::toggleTheme,
                    onDateChange = vm::updateDate,
                    onTodayClick = vm::resetDateToToday,
                    onModeChange = vm::setMode,
                    onCellChange = vm::updateEventCell,
                    onAddEventRow = vm::addEventRow,
                    onClearEvents = vm::clearEvents,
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
                    onUpdateRemarksTemplates = vm::updateRemarksTemplates,
                    onUpdateTextTemplate = vm::updateTextTemplate,
                    onUpdateReport33Headers = vm::updateReport33Headers,
                    onResetCustomization = vm::resetCustomizationToDefaults
                )
            }
        }
    }
}

@Composable
private fun ToolkitApp(
    state: ToolkitUiState,
    onSelectTab: (MainTab) -> Unit,
    onSelectReportTab: (ReportSubTab) -> Unit,
    onGenerateText: () -> String,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleTheme: () -> Unit,
    onDateChange: (String) -> Unit,
    onTodayClick: () -> Unit,
    onModeChange: (String) -> Unit,
    onCellChange: (String, com.example.core.model.EventColumnKey, String) -> Unit,
    onAddEventRow: () -> Unit,
    onClearEvents: () -> Unit,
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
    onBuildBackupJson: () -> String,
    backupFileName: String,
    onParseBackupJson: suspend (String) -> Result<BackupPreview>,
    onApplyBackup: (BackupPreview) -> Unit,
    onUpdateDropdowns: (DropdownConfig) -> Unit,
    onUpdateColumnRules: (ColumnRulesConfig) -> Unit,
    onUpdateRemarksTemplates: (RemarksTemplateConfig) -> Unit,
    onUpdateTextTemplate: (TextTemplateConfig) -> Unit,
    onUpdateReport33Headers: (List<Report33HeaderConfig>) -> Unit,
    onResetCustomization: () -> Unit
) {
    // Return to Events tab on back press from secondary tabs
    if (state.activeTab != MainTab.EVENTS) {
        BackHandler { onSelectTab(MainTab.EVENTS) }
    }

    var showHistoryDialog by remember { mutableStateOf(false) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    val extra = LocalToolkitColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                ToolkitTopHeader(
                    zoomScale = state.zoomScale,
                    isDarkTheme = state.isDarkTheme,
                    mode = state.mode,
                    onZoomOut = onZoomOut,
                    onZoomIn = onZoomIn,
                    onToggleTheme = onToggleTheme,
                    onOpenHistoryBackup = { showHistoryDialog = true },
                    onOpenCustomize = { showCustomizeDialog = true }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = selected) },
                                label = { Text(tabLabel(tab), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                                modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                            )
                        }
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
                    CircularProgressIndicator()
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { onSelectTab(tab) },
                                    icon = { TabIcon(tab = tab, selected = selected) },
                                    label = { Text(tabLabel(tab)) },
                                    modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        HorizontalDivider(color = extra.gridBorder)
                        when (state.activeTab) {
                            MainTab.EVENTS -> EventsScreen(
                                state = state,
                                onDateChange = onDateChange,
                                onTodayClick = onTodayClick,
                                onModeChange = onModeChange,
                                onCellChange = onCellChange,
                                onAddRow = onAddEventRow,
                                onClearEvents = onClearEvents,
                                onMoveUp = onMoveEventUp,
                                onMoveDown = onMoveEventDown,
                                onDeleteRow = onDeleteEventRow
                            )
                            MainTab.REPORTS -> ReportsScreen(
                                state = state,
                                onSelectReportTab = onSelectReportTab,
                                onSwitchToReportMode = { onModeChange("R") },
                                onGenerateText = onGenerateText,
                                onSaveHistory = onSaveHistory
                            )
                            MainTab.FEEDERS -> FeedersScreen(
                                state = state,
                                onAddFeeder = onAddFeeder,
                                onUpdateFeeder = onUpdateFeeder,
                                onDeleteFeeder = onDeleteFeeder,
                                onResetDefaults = onResetFeeders,
                                countEventsUsingCb = countEventsUsingCb
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHistoryDialog) {
        HistoryBackupDialog(
            state = state,
            onSaveCurrentDate = onSaveHistory,
            onLoadHistory = onLoadHistory,
            onDeleteHistory = onDeleteHistory,
            onClearAllHistory = onClearAllHistory,
            onToggleAskSaveHistory = onToggleAskSaveHistory,
            onBuildBackupJson = onBuildBackupJson,
            backupFileName = backupFileName,
            onParseBackupJson = onParseBackupJson,
            onApplyBackup = onApplyBackup,
            onDismiss = { showHistoryDialog = false }
        )
    }

    if (showCustomizeDialog) {
        CustomizeDialog(
            config = state.config,
            onUpdateDropdowns = onUpdateDropdowns,
            onUpdateColumnRules = onUpdateColumnRules,
            onUpdateRemarksTemplates = onUpdateRemarksTemplates,
            onUpdateTextTemplate = onUpdateTextTemplate,
            onUpdateReport33Headers = onUpdateReport33Headers,
            onResetToDefaults = onResetCustomization,
            onDismiss = { showCustomizeDialog = false }
        )
    }
}

@Composable
private fun ToolkitTopHeader(
    zoomScale: Float,
    isDarkTheme: Boolean,
    mode: String,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenHistoryBackup: () -> Unit,
    onOpenCustomize: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val zoomPercent = (zoomScale * 100).toInt()

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "${if (mode == "R") "R" else "E"} · $zoomPercent%",
                        fontFamily = JetBrainsMonoFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (mode == "R") extra.validBadgeText else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenCustomize,
                    modifier = Modifier.testTag("customize_config_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.action_customize),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenHistoryBackup,
                    modifier = Modifier.testTag("history_backup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.action_history_backup),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onZoomOut,
                    enabled = zoomScale > 0.8f,
                    modifier = Modifier.testTag("zoom_out_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TextDecrease,
                        contentDescription = stringResource(R.string.action_zoom_out),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onZoomIn,
                    enabled = zoomScale < 1.4f,
                    modifier = Modifier.testTag("zoom_in_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TextIncrease,
                        contentDescription = stringResource(R.string.action_zoom_in),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = stringResource(R.string.action_toggle_theme),
                        tint = if (isDarkTheme) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean) {
    val icon = when (tab) {
        MainTab.EVENTS -> if (selected) Icons.Rounded.TableRows else Icons.Outlined.TableRows
        MainTab.REPORTS -> if (selected) Icons.Rounded.Assessment else Icons.Outlined.Assessment
        MainTab.FEEDERS -> if (selected) Icons.Rounded.ElectricBolt else Icons.Outlined.ElectricBolt
    }
    Icon(imageVector = icon, contentDescription = tabLabel(tab))
}

@Composable
private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.EVENTS -> stringResource(R.string.tab_events)
    MainTab.REPORTS -> stringResource(R.string.tab_reports)
    MainTab.FEEDERS -> stringResource(R.string.tab_feeders)
}
