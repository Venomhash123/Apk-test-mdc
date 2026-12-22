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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.core.engine.TokenEvalContext
import com.example.core.model.ColumnRulesConfig
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.ExtraTarget
import com.example.core.model.FeederRow
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.ToolkitConfig
import com.example.ui.theme.LocalToolkitColors

private enum class CustomizeTab(val labelRes: Int?, val rawLabel: String, val tag: String) {
    DROPDOWNS(R.string.cust_tab_dropdowns, "", "cust_tab_dropdowns"),
    RULES(R.string.cust_tab_rules, "", "cust_tab_rules"),
    REMARKS(R.string.cust_tab_remarks, "", "cust_tab_remarks"),
    TEXT_TEMPLATE(R.string.cust_tab_text, "", "cust_tab_text"),
    HEADERS(R.string.cust_tab_headers, "", "cust_tab_headers"),
    REG_COLS(null, "Reg Cols", "cust_tab_reg_cols"),
    EXTRA_COLS(null, "Extra Cols", "cust_tab_extra_cols"),
    HIGHLIGHTS(null, "Highlights", "cust_tab_highlights"),
    LAYOUT(null, "Layout", "cust_tab_layout"),
    TOKENS(null, "Tokens", "cust_tab_tokens"),
    CUSTOM_TABS(null, "My Tabs", "cust_tab_custom_tabs")
}

@Composable
fun CustomizeDialog(
    config: ToolkitConfig,
    feeders: List<FeederRow>,
    tokenContext: TokenEvalContext,
    initialOpenTokensTab: Boolean = false,
    onStartScreenPick: (reselectTokenId: String?) -> Unit,
    onSaveToken: (CustomTokenConfig) -> String?,
    onDeleteToken: (String) -> Unit,
    onFindTokenUsages: (String) -> List<String>,
    onUpdateDropdowns: (DropdownConfig) -> Unit,
    onUpdateColumnRules: (ColumnRulesConfig) -> Unit,
    onUpdateRemarksTemplates: (RemarksTemplateConfig) -> Unit,
    onUpdateTextTemplate: (TextTemplateConfig) -> Unit,
    onUpdateTextTemplates: (List<TextTemplateConfig>, String) -> Unit = { _, _ -> },
    onUpdateReport33Headers: (List<Report33HeaderConfig>) -> Unit,
    onUpdateRegisterHeaders: (List<RegisterHeaderConfig>) -> Unit = {},
    onUpdateCustomRegisterColumns: (List<CustomRegisterColumnConfig>) -> Unit = {},
    onUpdateEventsLayout: (TableLayoutConfig) -> Unit = {},
    onUpdateFeedersLayout: (TableLayoutConfig) -> Unit = {},
    onUpdateExtraColumns: (ExtraTarget, List<ExtraColumnConfig>) -> Unit = { _, _ -> },
    onUpdateHighlightRules: (ExtraTarget, List<HighlightRuleConfig>) -> Unit = { _, _ -> },
    onUpdateCustomTabs: (List<CustomTabConfig>) -> Unit = {},
    onResetToDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extra = LocalToolkitColors.current
    var activeTab by remember(initialOpenTokensTab) {
        mutableStateOf(if (initialOpenTokensTab) CustomizeTab.TOKENS else CustomizeTab.DROPDOWNS)
    }
    var showResetConfirm by remember { mutableStateOf(false) }
    val resetDoneMsg = stringResource(R.string.msg_config_reset)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 620.dp)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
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
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = activeTab.ordinal,
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    CustomizeTab.entries.forEach { tab ->
                        Tab(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            text = {
                                Text(
                                    text = tab.labelRes?.let { stringResource(it) } ?: tab.rawLabel,
                                    fontWeight = if (activeTab == tab) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag(tab.tag)
                        )
                    }
                }
                HorizontalDivider(color = extra.gridBorder)

                when (activeTab) {
                    CustomizeTab.DROPDOWNS -> DropdownsEditor(
                        dropdowns = config.dropdowns,
                        onUpdate = onUpdateDropdowns
                    )
                    CustomizeTab.RULES -> ColumnRulesEditor(
                        rules = config.columnRules,
                        onUpdate = onUpdateColumnRules
                    )
                    CustomizeTab.REMARKS -> RemarksTemplatesEditor(
                        templates = config.remarksTemplates,
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        onUpdate = onUpdateRemarksTemplates
                    )
                    CustomizeTab.TEXT_TEMPLATE -> TextTemplateEditor(
                        template = config.activeTextTemplate(),
                        customTokens = config.customTokens,
                        tokenContext = tokenContext,
                        templates = config.effectiveTextTemplates(),
                        activeTemplateId = config.activeTextTemplate().id,
                        onUpdate = onUpdateTextTemplate,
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
                        onUpdate = onUpdateCustomRegisterColumns
                    )
                    CustomizeTab.EXTRA_COLS -> ExtraColumnsEditor(
                        eventsColumns = config.eventsExtraColumns,
                        feedersColumns = config.feedersExtraColumns,
                        report33Columns = config.report33ExtraColumns,
                        eventsRules = config.eventsHighlightRules,
                        feedersRules = config.feedersHighlightRules,
                        report33Rules = config.report33HighlightRules,
                        customTokens = config.customTokens,
                        onUpdateColumns = onUpdateExtraColumns
                    )
                    CustomizeTab.HIGHLIGHTS -> HighlightRulesEditor(
                        eventsRules = config.eventsHighlightRules,
                        feedersRules = config.feedersHighlightRules,
                        report33Rules = config.report33HighlightRules,
                        eventsExtraCols = config.eventsExtraColumns,
                        feedersExtraCols = config.feedersExtraColumns,
                        report33ExtraCols = config.report33ExtraColumns,
                        onUpdateRules = onUpdateHighlightRules
                    )
                    CustomizeTab.LAYOUT -> TableLayoutEditor(
                        eventsLayout = config.eventsLayout,
                        feedersLayout = config.feedersLayout,
                        onUpdateEventsLayout = onUpdateEventsLayout,
                        onUpdateFeedersLayout = onUpdateFeedersLayout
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
                        onUpdateTabs = onUpdateCustomTabs
                    )
                }
            }
        },
        dismissButton = {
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
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cust_close_button")
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    )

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
