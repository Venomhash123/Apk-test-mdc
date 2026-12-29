package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.engine.CustomizeFixTarget
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.model.BackupPreview
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.ExtraTarget
import com.example.core.model.FeederRow
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.HistoryEntry
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.ToolkitConfig
import com.example.ui.ToolkitUiState
import com.example.ui.theme.LocalToolkitColors

private enum class CustomizeTab(val labelRes: Int?, val rawLabel: String, val tag: String) {
    HEALTH(null, "Health", "cust_tab_health"),
    DROPDOWNS(R.string.cust_tab_dropdowns, "", "cust_tab_dropdowns"),
    RULES(R.string.cust_tab_rules, "", "cust_tab_rules"),
    REMARKS(R.string.cust_tab_remarks, "", "cust_tab_remarks"),
    TEXT_TEMPLATE(R.string.cust_tab_text, "", "cust_tab_text"),
    HEADERS(R.string.cust_tab_headers, "", "cust_tab_headers"),
    REG_COLS(null, "Reg Cols", "cust_tab_reg_cols"),
    REPORT33_COLS(null, "33kV Cols", "cust_tab_report33_cols"),
    EXTRA_COLS(null, "Extra Cols", "cust_tab_extra_cols"),
    HIGHLIGHTS(null, "Highlights", "cust_tab_highlights"),
    LAYOUT(null, "Layout", "cust_tab_layout"),
    TOKENS(null, "Tokens", "cust_tab_tokens"),
    CUSTOM_TABS(null, "My Tabs", "cust_tab_custom_tabs"),
    HISTORY(null, "History & Backup", "cust_tab_history");

    companion object {
        fun fromFixTarget(target: CustomizeFixTarget): CustomizeTab = when (target) {
            CustomizeFixTarget.HEALTH -> HEALTH
            CustomizeFixTarget.DROPDOWNS -> DROPDOWNS
            CustomizeFixTarget.RULES -> RULES
            CustomizeFixTarget.REMARKS -> REMARKS
            CustomizeFixTarget.TEXT_TEMPLATE -> TEXT_TEMPLATE
            CustomizeFixTarget.HEADERS -> HEADERS
            CustomizeFixTarget.REG_COLS -> REG_COLS
            CustomizeFixTarget.REPORT33_COLS -> REPORT33_COLS
            CustomizeFixTarget.EXTRA_COLS -> EXTRA_COLS
            CustomizeFixTarget.HIGHLIGHTS -> HIGHLIGHTS
            CustomizeFixTarget.LAYOUT -> LAYOUT
            CustomizeFixTarget.TOKENS -> TOKENS
            CustomizeFixTarget.MANUAL_INPUTS -> TOKENS
            CustomizeFixTarget.CUSTOM_TABS -> CUSTOM_TABS
            CustomizeFixTarget.HISTORY -> HISTORY
        }
    }
}

@Composable
fun CustomizeDialog(
    state: ToolkitUiState,
    tokenContext: TokenEvalContext,
    initialTarget: CustomizeFixTarget = CustomizeFixTarget.DROPDOWNS,
    initialOpenTokensTab: Boolean = false,
    onStartScreenPick: (reselectTokenId: String?) -> Unit,
    onSaveToken: (CustomTokenConfig) -> String?,
    onDeleteToken: (String) -> Unit,
    onFindTokenUsages: (String) -> List<String>,
    onUpdateDropdowns: (DropdownConfig) -> Unit,
    onUpdateColumnRules: (ColumnRulesConfig) -> Unit,
    onUpdateEngineRules: (com.example.core.model.EngineRulesConfig) -> Unit = {},
    onUpdateRemarksTemplates: (RemarksTemplateConfig) -> Unit,
    onUpdateTextTemplate: (TextTemplateConfig) -> Unit,
    onUpdateTextTemplates: (List<TextTemplateConfig>, String) -> Unit = { _, _ -> },
    onUpdateReport33Headers: (List<Report33HeaderConfig>) -> Unit,
    onUpdateRegisterHeaders: (List<RegisterHeaderConfig>) -> Unit = {},
    onUpdateCustomRegisterColumns: (List<CustomRegisterColumnConfig>) -> Unit = {},
    onUpdateEventsLayout: (TableLayoutConfig) -> Unit = {},
    onUpdateFeedersLayout: (TableLayoutConfig) -> Unit = {},
    onUpdateRegisterLayout: (TableLayoutConfig) -> Unit = {},
    onUpdateReport33Layout: (TableLayoutConfig) -> Unit = {},
    onJumpToManualInputs: () -> Unit = {},
    onUpdateRowLimits: (defaultRows: Int, maxEvents: Int, maxFeeders: Int) -> Unit = { _, _, _ -> },
    onUpdateExtraColumns: (ExtraTarget, List<ExtraColumnConfig>) -> Unit = { _, _ -> },
    onUpdateHighlightRules: (ExtraTarget, List<HighlightRuleConfig>) -> Unit = { _, _ -> },
    onUpdateCustomTabs: (List<CustomTabConfig>) -> Unit = {},
    onSaveHistory: () -> Unit = {},
    onLoadHistory: (HistoryEntry) -> Unit = {},
    onDeleteHistory: (String) -> Unit = {},
    onClearAllHistory: () -> Unit = {},
    onToggleAskSaveHistory: (Boolean) -> Unit = {},
    onBuildBackupJson: suspend () -> String = { "{}" },
    backupFileName: String = "toolkit-backup.json",
    onParseBackupJson: suspend (String) -> Result<BackupPreview> = { Result.failure(IllegalStateException("Not configured")) },
    onApplyBackup: (BackupPreview) -> Unit = {},
    onResetToDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extra = LocalToolkitColors.current
    val config = state.config
    val feeders = state.feeders
    var activeTab by remember(initialOpenTokensTab, initialTarget) {
        mutableStateOf(
            if (initialOpenTokensTab) CustomizeTab.TOKENS else CustomizeTab.fromFixTarget(initialTarget)
        )
    }
    var showResetConfirm by remember { mutableStateOf(false) }
    val resetDoneMsg = stringResource(R.string.msg_config_reset)
    var healthIssues by remember { mutableStateOf<List<com.example.core.engine.HealthIssue>>(emptyList()) }
    var showHealthLoading by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab, config, state.events, tokenContext) {
        if (activeTab != CustomizeTab.HEALTH) {
            showHealthLoading = false
            return@LaunchedEffect
        }
        var active = true
        val spinnerJob = launch {
            delay(160L)
            if (active) showHealthLoading = true
        }
        try {
            val found = withContext(Dispatchers.Default) {
                HealthInspector.inspectAll(config, state.events, tokenContext)
            }
            healthIssues = found
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Keep UI responsive without crashing
        } finally {
            active = false
            spinnerJob.cancel()
            showHealthLoading = false
        }
    }

    if (showHealthLoading) {
        ScriptLoadingDialog(
            title = "Health check chal raha hai...",
            subtitle = "Sabhi rules aur script tokens check ho rahe hain."
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.dialog_customize_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                PrimaryScrollableTabRow(
                    selectedTabIndex = activeTab.ordinal,
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    CustomizeTab.entries.forEach { tab ->
                        val title = when (tab) {
                            CustomizeTab.HEALTH -> if (healthIssues.isEmpty()) "Health" else "Health (${healthIssues.size})"
                            CustomizeTab.HISTORY -> if (state.history.isEmpty()) "History & Backup" else "History (${state.history.size})"
                            else -> tab.labelRes?.let { stringResource(it) } ?: tab.rawLabel
                        }
                        Tab(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (activeTab == tab) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (tab == CustomizeTab.HEALTH && healthIssues.isNotEmpty() && activeTab != tab) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
                HorizontalDivider(color = extra.gridBorder)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                when (activeTab) {
                    CustomizeTab.HEALTH -> HealthInspectorTab(
                        issues = healthIssues,
                        onJumpToFix = { target ->
                            if (target == CustomizeFixTarget.MANUAL_INPUTS) {
                                onDismiss()
                                onJumpToManualInputs()
                            } else {
                                activeTab = CustomizeTab.fromFixTarget(target)
                            }
                        }
                    )
                    CustomizeTab.DROPDOWNS -> DropdownsEditor(
                        dropdowns = config.dropdowns,
                        events = state.events,
                        remarks = config.remarksTemplates,
                        customRegisterCols = config.customRegisterColumns,
                        onUpdate = onUpdateDropdowns
                    )
                    CustomizeTab.RULES -> ColumnRulesEditor(
                        rules = config.columnRules,
                        onUpdate = onUpdateColumnRules,
                        engineRules = config.engineRules,
                        onUpdateEngineRules = onUpdateEngineRules,
                        dropdowns = config.dropdowns,
                        feeders = feeders
                    )
                    CustomizeTab.REMARKS -> RemarksTemplatesEditor(
                        templates = config.remarksTemplates,
                        onUpdate = onUpdateRemarksTemplates,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        dropdowns = config.dropdowns,
                        feeders = feeders,
                        engineRules = config.engineRules
                    )
                    CustomizeTab.TEXT_TEMPLATE -> TextTemplateEditor(
                        template = config.activeTextTemplate(),
                        onUpdate = onUpdateTextTemplate,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        templates = config.effectiveTextTemplates(),
                        activeTemplateId = config.activeTextTemplate().id,
                        date = state.date,
                        customTabs = config.customTabs,
                        eventsExtraColumns = config.eventsExtraColumns,
                        feedersExtraColumns = config.feedersExtraColumns,
                        report33ExtraColumns = config.report33ExtraColumns,
                        onUpdateTemplates = onUpdateTextTemplates
                    )
                    CustomizeTab.HEADERS -> Report33HeadersEditor(
                        headers = config.report33Headers,
                        onUpdate = onUpdateReport33Headers,
                        registerHeaders = config.registerHeaders,
                        onUpdateRegisterHeaders = onUpdateRegisterHeaders
                    )
                    CustomizeTab.REG_COLS -> CustomRegisterColumnsEditor(
                        columns = config.customRegisterColumns,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        registerBlocks = state.registerBlocks,
                        feeders = feeders,
                        textTemplates = config.effectiveTextTemplates(),
                        onUpdate = onUpdateCustomRegisterColumns,
                        registerHeaders = config.registerHeaders,
                        onUpdateRegisterHeaders = onUpdateRegisterHeaders
                    )
                    CustomizeTab.REPORT33_COLS -> Report33ColumnsEditor(
                        headers = config.report33Headers,
                        extraColumns = config.report33ExtraColumns,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        onUpdateHeaders = onUpdateReport33Headers,
                        onJumpToExtraCols = { activeTab = CustomizeTab.EXTRA_COLS }
                    )
                    CustomizeTab.EXTRA_COLS -> ExtraColumnsEditor(
                        eventsColumns = config.eventsExtraColumns,
                        feedersColumns = config.feedersExtraColumns,
                        report33Columns = config.report33ExtraColumns,
                        eventsRules = config.eventsHighlightRules,
                        feedersRules = config.feedersHighlightRules,
                        report33Rules = config.report33HighlightRules,
                        customTokens = config.customTokens,
                        events = state.events,
                        feeders = feeders,
                        validationById = state.validationById,
                        report33Rows = state.report33Rows,
                        tokenContext = tokenContext,
                        onUpdateColumns = onUpdateExtraColumns
                    )
                    CustomizeTab.HIGHLIGHTS -> HighlightRulesEditor(
                        eventsRules = config.eventsHighlightRules,
                        feedersRules = config.feedersHighlightRules,
                        report33Rules = config.report33HighlightRules,
                        eventsExtraCols = config.eventsExtraColumns,
                        feedersExtraCols = config.feedersExtraColumns,
                        report33ExtraCols = config.report33ExtraColumns,
                        registerRules = config.registerHighlightRules,
                        registerBlocks = state.registerBlocks,
                        customRegisterCols = config.customRegisterColumns,
                        events = state.events,
                        feeders = feeders,
                        validationById = state.validationById,
                        report33Rows = state.report33Rows,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        onUpdateRules = onUpdateHighlightRules
                    )
                    CustomizeTab.LAYOUT -> TableLayoutEditor(
                        eventsLayout = config.eventsLayout,
                        feedersLayout = config.feedersLayout,
                        onUpdateEventsLayout = onUpdateEventsLayout,
                        onUpdateFeedersLayout = onUpdateFeedersLayout,
                        events = state.events,
                        feeders = feeders,
                        eventsDefaultRows = config.eventsDefaultRows,
                        eventsMaxRows = config.eventsMaxRows,
                        feedersMaxRows = config.feedersMaxRows,
                        onUpdateRowLimits = onUpdateRowLimits,
                        registerLayout = config.registerLayout,
                        report33Layout = config.report33Layout,
                        onUpdateRegisterLayout = onUpdateRegisterLayout,
                        onUpdateReport33Layout = onUpdateReport33Layout
                    )
                    CustomizeTab.TOKENS -> TokensEditor(
                        tokens = config.customTokens,
                        feeders = feeders,
                        tokenContext = tokenContext,
                        onStartScreenPick = onStartScreenPick,
                        onSaveToken = onSaveToken,
                        onDeleteToken = onDeleteToken,
                        onFindTokenUsages = onFindTokenUsages
                    )
                    CustomizeTab.CUSTOM_TABS -> CustomTabsEditor(
                        tabs = config.customTabs,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        customTabData = state.customTabData,
                        textTemplates = config.effectiveTextTemplates(),
                        onUpdateTabs = onUpdateCustomTabs
                    )
                    CustomizeTab.HISTORY -> HistoryBackupContent(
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
                        onActionCompleted = onDismiss
                    )
                }
                }

                HorizontalDivider(color = extra.gridBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("cust_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = stringResource(R.string.btn_reset_config),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cust_close_button")
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_reset_config_title),
            message = stringResource(R.string.dialog_reset_config_msg),
            confirmLabel = stringResource(R.string.action_reset),
            isDestructive = true,
            onConfirm = {
                showResetConfirm = false
                onResetToDefaults()
                Toast.makeText(context, resetDoneMsg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showResetConfirm = false }
        )
    }
}
