package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.core.config.DefaultConfig
import com.example.core.engine.BUILTIN_REMARK_PLACEHOLDERS
import com.example.core.engine.HealthInspector
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.ValidationFeedback
import com.example.core.engine.previewRemarkPhrase
import com.example.core.engine.validateRemarkTemplate
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.DropdownConfig
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TextTemplateConfig
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private val TEXT_SOURCES = listOf(
    "report33" to "33 kV Report",
    "register" to "Register",
    "events" to "Events",
    "feeders" to "Feeders",
    "inputs" to "Inputs",
    "tokens" to "Tokens",
    "meta" to "Meta"
)

private val SKIP_OPS = com.example.core.engine.ROW_FILTER_OPS

private enum class RemarkFieldTarget(val label: String) {
    TR("TR"),
    BD("BD"),
    TRBD("TRBD"),
    SD("SD"),
    RO("RO"),
    OP("OP"),
    FR("FR"),
    MERGED("TR+BD")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemarksTemplatesEditor(
    templates: RemarksTemplateConfig,
    onUpdate: (RemarksTemplateConfig) -> Unit,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    dropdowns: DropdownConfig = DefaultConfig.defaultDropdowns(),
    feeders: List<FeederRow> = emptyList()
) {
    val extra = LocalToolkitColors.current
    var activeTarget by remember { mutableStateOf(RemarkFieldTarget.TR) }
    var sampleType by remember { mutableStateOf("TR") }
    var sampleFlag by remember { mutableStateOf(dropdowns.flag.firstOrNull()?.code ?: "oc") }
    var sampleSide by remember { mutableStateOf(dropdowns.side.firstOrNull()?.code ?: "D") }
    var sampleDurMin by remember { mutableStateOf("30") }
    var sampleKv by remember { mutableStateOf("33") }
    var sampleCb by remember { mutableStateOf(feeders.firstOrNull { it.kv.trim() == "33" }?.cbNo ?: "1") }

    val preview = remember(templates, dropdowns, feeders, customTokens, tokenContext, sampleType, sampleFlag, sampleSide, sampleDurMin, sampleCb, sampleKv) {
        previewRemarkPhrase(
            sampleTypeCode = sampleType,
            sampleFlag = sampleFlag,
            sampleSide = sampleSide,
            sampleDurationMin = sampleDurMin.toIntOrNull() ?: 30,
            sampleCbNo = sampleCb,
            remarksTemplates = templates,
            dropdowns = dropdowns,
            feeders = feeders,
            customTokens = customTokens,
            tokenContext = tokenContext,
            sampleKv = sampleKv
        )
    }
    val hiddenSet = remember(templates.hiddenPlaceholders) {
        templates.hiddenPlaceholders.map { it.trim().lowercase() }.toSet()
    }

    fun insertPlaceholderIntoActive(key: String) {
        val ref = "{$key}"
        val next = when (activeTarget) {
            RemarkFieldTarget.TR -> templates.copy(tr = appendSpacer(templates.tr, ref))
            RemarkFieldTarget.BD -> templates.copy(bd = appendSpacer(templates.bd, ref))
            RemarkFieldTarget.TRBD -> templates.copy(trbd = appendSpacer(templates.trbd, ref))
            RemarkFieldTarget.SD -> templates.copy(sd = appendSpacer(templates.sd, ref))
            RemarkFieldTarget.RO -> templates.copy(ro = appendSpacer(templates.ro, ref))
            RemarkFieldTarget.OP -> templates.copy(op = appendSpacer(templates.op, ref))
            RemarkFieldTarget.FR -> templates.copy(fr = appendSpacer(templates.fr, ref))
            RemarkFieldTarget.MERGED -> templates.copy(trAndBdMerged = appendSpacer(templates.trAndBdMerged, ref))
        }
        onUpdate(next)
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 140.dp),
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Interactive Live Preview Card
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Interactive Remark Preview",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf("33", "132", "11", "220").forEach { kv ->
                            FilterChip(
                                selected = sampleKv == kv,
                                onClick = {
                                    sampleKv = kv
                                    feeders.firstOrNull { it.kv.trim() == kv }?.cbNo?.let { sampleCb = it }
                                },
                                label = { Text("$kv kV", fontSize = 10.sp) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf("TR", "BD", "TRBD", "SD", "RO", "OP", "FR").forEach { t ->
                            FilterChip(
                                selected = sampleType.equals(t, true),
                                onClick = { sampleType = t },
                                label = { Text(t, fontSize = 10.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = sampleFlag,
                            onValueChange = { sampleFlag = it },
                            label = { Text("Flag", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sampleSide,
                            onValueChange = { sampleSide = it },
                            label = { Text("Side", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                        OutlinedTextField(
                            value = sampleDurMin,
                            onValueChange = { sampleDurMin = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Min", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = sampleCb,
                            onValueChange = { sampleCb = it },
                            label = { Text("CB", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    LivePreviewFeedbackCard(
                        feedback = ValidationFeedback(
                            previewText = "${preview.output.ifBlank { "(khali)" }}\nSource: ${preview.usedRuleName ?: preview.templateSource}",
                            isSuccess = preview.issues.isEmpty(),
                            errors = preview.issues.map { it.reason }
                        ),
                        title = "Output Preview"
                    )
                }
            }
        }

        // Clickable & hideable Available Placeholders
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Placeholders (Tap karke \"${activeTarget.label}\" me daalein)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RemarkFieldTarget.entries.forEach { tgt ->
                            FilterChip(
                                selected = activeTarget == tgt,
                                onClick = { activeTarget = tgt },
                                label = { Text(tgt.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BUILTIN_REMARK_PLACEHOLDERS.filterNot { it.trim('{', '}').lowercase() in hiddenSet }.forEach { rawKey ->
                            val cleanKey = rawKey.trim('{', '}')
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, extra.gridBorder)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 7.dp, end = 3.dp, top = 3.dp, bottom = 3.dp)
                                ) {
                                    Text(
                                        text = "{$cleanKey}",
                                        fontFamily = JetBrainsMonoFont,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable { insertPlaceholderIntoActive(cleanKey) }
                                            .padding(end = 4.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hide $cleanKey",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clickable {
                                                onUpdate(templates.copy(hiddenPlaceholders = templates.hiddenPlaceholders + cleanKey))
                                            }
                                    )
                                }
                            }
                        }
                        templates.customPlaceholders.filter { it.key.isNotBlank() }.forEach { cp ->
                            val cleanKey = cp.key.trim()
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier.clickable { insertPlaceholderIntoActive(cleanKey) }
                            ) {
                                Text(
                                    text = "{$cleanKey}",
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (templates.hiddenPlaceholders.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Chhupe hue: ${templates.hiddenPlaceholders.joinToString { "{$it}" }}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onUpdate(templates.copy(hiddenPlaceholders = emptyList())) }) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Sab dikhayein", fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            }
        }

        item { TemplateFieldWithToken("TR", templates.tr, "cust_rt_tr", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.TR }) { onUpdate(templates.copy(tr = it)) } }
        item { TemplateFieldWithToken("BD", templates.bd, "cust_rt_bd", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.BD }) { onUpdate(templates.copy(bd = it)) } }
        item { TemplateFieldWithToken("TRBD", templates.trbd, "cust_rt_trbd", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.TRBD }) { onUpdate(templates.copy(trbd = it)) } }
        item { TemplateFieldWithToken("SD", templates.sd, "cust_rt_sd", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.SD }) { onUpdate(templates.copy(sd = it)) } }
        item { TemplateFieldWithToken("RO", templates.ro, "cust_rt_ro", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.RO }) { onUpdate(templates.copy(ro = it)) } }
        item { TemplateFieldWithToken("OP", templates.op, "cust_rt_op", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.OP }) { onUpdate(templates.copy(op = it)) } }
        item { TemplateFieldWithToken("FR", templates.fr, "cust_rt_fr", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.FR }) { onUpdate(templates.copy(fr = it)) } }
        item {
            TemplateFieldWithToken("TR + BD Merged", templates.trAndBdMerged, "cust_rt_merged", templates, customTokens, tokenContext, true, { activeTarget = RemarkFieldTarget.MERGED }) {
                onUpdate(templates.copy(trAndBdMerged = it))
            }
        }
        item {
            TemplateField(stringResource(R.string.label_separator), templates.separator, "cust_rt_sep") {
                onUpdate(templates.copy(separator = it))
            }
        }
        item { HorizontalDivider(color = extra.gridBorder, modifier = Modifier.padding(vertical = 4.dp)) }
        item {
            UniversalRemarksSettingsSection(
                templates = templates,
                feeders = feeders,
                dropdowns = dropdowns,
                tokenContext = tokenContext,
                onUpdate = onUpdate
            )
        }
        item { HorizontalDivider(color = extra.gridBorder, modifier = Modifier.padding(vertical = 4.dp)) }
        item {
            RemarksCustomRulesSection(
                templates = templates,
                customTokens = customTokens,
                tokenContext = tokenContext,
                onUpdate = onUpdate
            )
        }
    }
}

private fun appendSpacer(cur: String, ref: String): String =
    if (cur.isBlank()) ref else "$cur $ref"

@Composable
private fun TemplateFieldWithToken(
    label: String,
    value: String,
    tag: String,
    templates: RemarksTemplateConfig,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    disallowReasonRemarks: Boolean,
    onFocused: () -> Unit = {},
    onChange: (String) -> Unit
) {
    val fieldIssues = remember(value, templates.customPlaceholders, customTokens, tokenContext) {
        validateRemarkTemplate(value, templates, customTokens, tokenContext)
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onFocused()
                onChange(it)
            },
            label = { Text(label) },
            isError = fieldIssues.isNotEmpty(),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
        fieldIssues.forEach { iss ->
            Text(
                text = "⚠ ${iss.reason}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (tokenContext != null && customTokens.isNotEmpty()) {
            InsertTokenButton(
                tokens = customTokens,
                tokenContext = tokenContext,
                disallowReasonRemarks = disallowReasonRemarks,
                onInsert = { ref -> onChange(if (value.isBlank()) ref else "$value $ref") }
            )
        }
    }
}

@Composable
private fun TemplateField(
    label: String,
    value: String,
    tag: String,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}

@Composable
fun TextTemplateEditor(
    template: TextTemplateConfig,
    onUpdate: (TextTemplateConfig) -> Unit,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null,
    templates: List<TextTemplateConfig> = listOf(template),
    activeTemplateId: String = template.id,
    date: String = "",
    customTabs: List<CustomTabConfig> = emptyList(),
    eventsExtraColumns: List<ExtraColumnConfig> = emptyList(),
    feedersExtraColumns: List<ExtraColumnConfig> = emptyList(),
    report33ExtraColumns: List<ExtraColumnConfig> = emptyList(),
    onUpdateTemplates: ((List<TextTemplateConfig>, String) -> Unit)? = null
) {
    val list = if (templates.isNotEmpty()) templates else listOf(template)
    val active = list.firstOrNull { it.id == activeTemplateId } ?: list.first()
    val extra = LocalToolkitColors.current
    var pendingDeleteTpl by remember { mutableStateOf<Pair<TextTemplateConfig, List<String>>?>(null) }

    fun commitActive(updated: TextTemplateConfig) {
        if (onUpdateTemplates != null) {
            onUpdateTemplates(list.map { if (it.id == active.id) updated else it }, updated.id)
        } else {
            onUpdate(updated)
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val headerBring = remember { BringIntoViewRequester() }
    val itemBring = remember { BringIntoViewRequester() }
    val simpleBring = remember { BringIntoViewRequester() }
    val footerBring = remember { BringIntoViewRequester() }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 220.dp),
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onUpdateTemplates != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        list.forEach { tpl ->
                            val chipLbl = tpl.name.ifBlank { "Untitled" }
                            FilterChip(
                                selected = tpl.id == active.id,
                                onClick = { onUpdateTemplates(list, tpl.id) },
                                label = { Text(if (tpl.isSimpleMode()) "$chipLbl [Simple]" else chipLbl, fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val id = "tpl-${System.currentTimeMillis()}"
                                val created = TextTemplateConfig(
                                    id = id,
                                    name = "Template ${list.size + 1}",
                                    source = "report33",
                                    sources = listOf("report33"),
                                    headerTemplate = "*Date: {date}*",
                                    itemTemplate = "{feederDisplay}: {actualSupply}",
                                    skipCondition = "",
                                    itemSeparator = "\\n",
                                    footerTemplate = ""
                                )
                                onUpdateTemplates(list + created, id)
                            },
                            modifier = Modifier.testTag("cust_txt_new")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text("New", fontSize = 11.sp, modifier = Modifier.padding(start = 3.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                val id = "tpl-${System.currentTimeMillis()}"
                                val copy = active.copy(id = id, name = "${active.name} Copy")
                                onUpdateTemplates(list + copy, id)
                            },
                            modifier = Modifier.testTag("cust_txt_copy")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text("Copy", fontSize = 11.sp, modifier = Modifier.padding(start = 3.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                val usages = HealthInspector.findTextTemplateUsages(
                                    template = active,
                                    customTabs = customTabs,
                                    isActive = active.id == activeTemplateId
                                )
                                pendingDeleteTpl = active to usages
                            },
                            enabled = list.size > 1,
                            modifier = Modifier.testTag("cust_txt_delete")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text("Delete", fontSize = 11.sp, modifier = Modifier.padding(start = 3.dp))
                        }
                    }
                }
            }
        }

        if (tokenContext != null) {
            item {
                val hasScriptTokens = remember(customTokens) { customTokens.any { it.scriptSpec != null } }
                var txtFeedback by remember {
                    mutableStateOf(
                        com.example.core.engine.ValidationFeedback(
                            previewText = if (hasScriptTokens) "Preview load ho raha hai..." else "",
                            isSuccess = true
                        )
                    )
                }
                var showPreviewLoading by remember { mutableStateOf(false) }

                LaunchedEffect(active, date, tokenContext, customTokens, customTabs, eventsExtraColumns, feedersExtraColumns, report33ExtraColumns, hasScriptTokens) {
                    if (!hasScriptTokens) {
                        showPreviewLoading = false
                        txtFeedback = try {
                            HealthInspector.previewTextTemplate(
                                template = active,
                                date = date,
                                context = tokenContext,
                                customTokens = customTokens,
                                customTabs = customTabs,
                                eventsExtraColumns = eventsExtraColumns,
                                feedersExtraColumns = feedersExtraColumns,
                                report33ExtraColumns = report33ExtraColumns
                            )
                        } catch (e: Exception) {
                            com.example.core.engine.ValidationFeedback(
                                previewText = "",
                                isSuccess = false,
                                errors = listOf(e.message ?: "Preview error")
                            )
                        }
                        return@LaunchedEffect
                    }
                    delay(180L)
                    var stillRunning = true
                    val spinnerJob = launch {
                        delay(180L)
                        if (stillRunning) showPreviewLoading = true
                    }
                    try {
                        txtFeedback = withContext(Dispatchers.Default) {
                            HealthInspector.previewTextTemplate(
                                template = active,
                                date = date,
                                context = tokenContext,
                                customTokens = customTokens,
                                customTabs = customTabs,
                                eventsExtraColumns = eventsExtraColumns,
                                feedersExtraColumns = feedersExtraColumns,
                                report33ExtraColumns = report33ExtraColumns
                            )
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        txtFeedback = com.example.core.engine.ValidationFeedback(
                            previewText = "",
                            isSuccess = false,
                            errors = listOf("Preview error: ${e.message ?: "Unexpected failure"}")
                        )
                    } finally {
                        stillRunning = false
                        spinnerJob.cancel()
                        showPreviewLoading = false
                    }
                }

                if (showPreviewLoading) {
                    ScriptLoadingDialog(
                        title = "Preview ban raha hai...",
                        subtitle = "Text template aur script tokens calculate ho rahe hain."
                    )
                }

                LivePreviewFeedbackCard(
                    feedback = txtFeedback,
                    title = if (active.isSimpleMode()) "Live Simple Text Preview" else "Live Text Report Preview"
                )
            }
        }

        item {
            val isSimple = active.isSimpleMode()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Template Mode",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isSimple,
                            onClick = { commitActive(active.copy(mode = TextTemplateConfig.MODE_ITEM)) },
                            label = { Text("Item Template (Auto-Loop)", fontSize = 11.sp) },
                            modifier = Modifier.testTag("cust_txt_mode_item")
                        )
                        FilterChip(
                            selected = isSimple,
                            onClick = { commitActive(active.copy(mode = TextTemplateConfig.MODE_SIMPLE)) },
                            label = { Text("Simple Text (Fixed)", fontSize = 11.sp) },
                            modifier = Modifier.testTag("cust_txt_mode_simple")
                        )
                    }
                    Text(
                        text = if (isSimple) {
                            "No iteration: Ye text sirf 1 baar banega. Yahan fixed/SINGLE/ALL/Python script ya meta tokens chalte hain. Agar koi iterating table column ya ROW token daalenge to Health warning aa jayegi."
                        } else {
                            "Auto-iteration: Selected primary data source ki har row par Item Template repeat hoga — yahan iterating aur fixed dono type ke tokens chalte hain."
                        },
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!active.isSimpleMode()) {
        item {
            val allSourceOptions = remember(customTabs) {
                TEXT_SOURCES + customTabs.map { tab ->
                    "${com.example.core.engine.CustomTabEngine.SOURCE_PREFIX}${tab.id}" to tab.name.ifBlank { tab.id }
                }
            }
            val selectedSources = active.effectiveSources()
            val primaryKey = selectedSources.first()
            val linkedKeys = selectedSources.drop(1)
            val labelByKey = remember(allSourceOptions) {
                allSourceOptions.associate { (k, v) -> k.lowercase() to v }
            }
            val primaryLabel = labelByKey[primaryKey.lowercase()] ?: primaryKey
            val linkedLabels = linkedKeys.map { labelByKey[it.lowercase()] ?: it }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (linkedLabels.isEmpty()) {
                            "Primary row: $primaryLabel"
                        } else {
                            "Primary row: $primaryLabel · Linked: ${linkedLabels.joinToString(", ")}"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Primary row chunein (Item Template iske har row par chalega):",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .testTag("cust_txt_primary_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allSourceOptions.forEach { (key, lbl) ->
                            val isPrimary = primaryKey.equals(key, ignoreCase = true)
                            FilterChip(
                                selected = isPrimary,
                                onClick = {
                                    if (!isPrimary) {
                                        val alreadyLinked = linkedKeys.any { it.equals(key, ignoreCase = true) }
                                        val next = if (alreadyLinked) {
                                            listOf(key) + selectedSources.filterNot { it.equals(key, ignoreCase = true) }
                                        } else {
                                            listOf(key) + linkedKeys
                                        }
                                        commitActive(active.copy(source = next.first(), sources = next))
                                    }
                                },
                                label = { Text(lbl, fontSize = 11.sp) },
                                modifier = Modifier.testTag("cust_txt_primary_${key.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = "Linked sources (optional — CB number se saath jodein):",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .testTag("cust_txt_linked_sources"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allSourceOptions
                            .filterNot { (key, _) -> primaryKey.equals(key, ignoreCase = true) }
                            .forEach { (key, lbl) ->
                                val isLinked = linkedKeys.any { it.equals(key, ignoreCase = true) }
                                FilterChip(
                                    selected = isLinked,
                                    onClick = {
                                        val updatedLinked = if (isLinked) {
                                            linkedKeys.filterNot { it.equals(key, ignoreCase = true) }
                                        } else {
                                            linkedKeys + key
                                        }
                                        val next = listOf(primaryKey) + updatedLinked
                                        commitActive(active.copy(source = next.first(), sources = next))
                                    },
                                    label = { Text(lbl, fontSize = 11.sp) },
                                    modifier = Modifier.testTag("cust_txt_linked_${key.lowercase()}")
                                )
                            }
                    }
                }
            }
        }

        item {
            val selectedSources = active.effectiveSources()
            val tokensList = remember(selectedSources, customTabs) {
                sourcePlaceholdersList(selectedSources, customTabs)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Available tokens (tap karke Item line me dalein):",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    tokensList.forEach { tk ->
                        val ref = "{$tk}"
                        FilterChip(
                            selected = false,
                            onClick = {
                                val cur = active.itemTemplate
                                commitActive(active.copy(itemTemplate = if (cur.isEmpty()) ref else "$cur $ref"))
                            },
                            label = {
                                Text(
                                    text = ref,
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 10.sp
                                )
                            }
                        )
                    }
                }
            }
        }
        }

        item {
            OutlinedTextField(
                value = active.name,
                onValueChange = { commitActive(active.copy(name = it)) },
                label = { Text(stringResource(R.string.label_tpl_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_name")
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedTextField(
                    value = active.headerTemplate,
                    onValueChange = { commitActive(active.copy(headerTemplate = it)) },
                    label = { Text(stringResource(R.string.label_tpl_header)) },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(headerBring)
                        .onFocusEvent { fs ->
                            if (fs.isFocused) scope.launch {
                                delay(220)
                                headerBring.bringIntoView()
                            }
                        }
                        .testTag("cust_txt_header")
                )
                SummaryUniversalTokenChips(
                    targetLabel = "Header",
                    onInsert = { ref ->
                        commitActive(active.copy(headerTemplate = active.headerTemplate + if (active.headerTemplate.isEmpty()) ref else "\n$ref"))
                    }
                )
                if (tokenContext != null && customTokens.isNotEmpty()) {
                    InsertTokenButton(
                        tokens = customTokens,
                        tokenContext = tokenContext,
                        onInsert = { ref ->
                            commitActive(active.copy(headerTemplate = active.headerTemplate + if (active.headerTemplate.isEmpty()) ref else "\n$ref"))
                        }
                    )
                }
            }
        }
        if (active.isSimpleMode()) {
            item {
                val metaKeys = listOf(
                    "date", "totalRows", "mode", "validCount", "errorCount", "historyCount",
                    "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks"
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Fixed meta tokens (tap karke Simple Text me dalein):",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        metaKeys.forEach { mk ->
                            val ref = "{$mk}"
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val cur = active.simpleTextTemplate
                                    commitActive(active.copy(simpleTextTemplate = if (cur.isEmpty()) ref else "$cur $ref"))
                                },
                                label = {
                                    Text(
                                        text = ref,
                                        fontFamily = JetBrainsMonoFont,
                                        fontSize = 10.sp
                                    )
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = active.simpleTextTemplate,
                        onValueChange = { commitActive(active.copy(simpleTextTemplate = it)) },
                        label = { Text("Simple Text Template (no auto-loop)") },
                        placeholder = { Text("Example:\nDate: {date}\n{allRemarks}\n{my_fixed_token}") },
                        minLines = 4,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(simpleBring)
                            .onFocusEvent { fs ->
                                if (fs.isFocused) scope.launch {
                                    delay(220)
                                    simpleBring.bringIntoView()
                                }
                            }
                            .testTag("cust_txt_simple")
                    )
                    SummaryUniversalTokenChips(
                        targetLabel = "Simple Text",
                        onInsert = { ref ->
                            commitActive(active.copy(simpleTextTemplate = active.simpleTextTemplate + if (active.simpleTextTemplate.isEmpty()) ref else "\n$ref"))
                        }
                    )
                    if (tokenContext != null && customTokens.isNotEmpty()) {
                        InsertTokenButton(
                            tokens = customTokens,
                            tokenContext = tokenContext,
                            onInsert = { ref ->
                                commitActive(active.copy(simpleTextTemplate = active.simpleTextTemplate + if (active.simpleTextTemplate.isEmpty()) ref else " $ref"))
                            }
                        )
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    OutlinedTextField(
                        value = active.itemTemplate,
                        onValueChange = { commitActive(active.copy(itemTemplate = it)) },
                        label = { Text(stringResource(R.string.label_tpl_item)) },
                        minLines = 2,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(itemBring)
                            .onFocusEvent { fs ->
                                if (fs.isFocused) scope.launch {
                                    delay(220)
                                    itemBring.bringIntoView()
                                }
                            }
                            .testTag("cust_txt_item")
                    )
                    if (tokenContext != null && customTokens.isNotEmpty()) {
                        InsertTokenButton(
                            tokens = customTokens,
                            tokenContext = tokenContext,
                            onInsert = { ref ->
                                commitActive(active.copy(itemTemplate = active.itemTemplate + if (active.itemTemplate.isEmpty()) ref else " $ref"))
                            }
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = active.itemSeparator,
                    onValueChange = { commitActive(active.copy(itemSeparator = it)) },
                    label = { Text(stringResource(R.string.label_tpl_item_sep)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cust_txt_sep")
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Skip row if (visual)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = active.skipField,
                            onValueChange = { commitActive(active.copy(skipField = it)) },
                            label = { Text("Field (e.g. actualSupply, remarks)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_txt_skip_field")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SKIP_OPS.forEach { (opKey, lbl) ->
                                FilterChip(
                                    selected = active.skipOp.equals(opKey, ignoreCase = true),
                                    onClick = { commitActive(active.copy(skipOp = opKey)) },
                                    label = { Text(lbl, fontSize = 10.5.sp) }
                                )
                            }
                        }
                        if (com.example.core.engine.rowFilterOpNeedsValue(active.skipOp)) {
                            OutlinedTextField(
                                value = active.skipValue,
                                onValueChange = { commitActive(active.copy(skipValue = it)) },
                                label = { Text("Value (between: 1800..2359 | list: 72,74)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cust_txt_skip_value")
                            )
                        }
                    }
                }
            }
            item {
                TextTemplateExtraSectionsCard(
                    sections = active.extraSections,
                    baseSources = TEXT_SOURCES,
                    customTabs = customTabs,
                    placeholdersFor = ::sourcePlaceholdersList,
                    onChange = { nextSections ->
                        commitActive(active.copy(extraSections = nextSections))
                    }
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedTextField(
                    value = active.footerTemplate,
                    onValueChange = { commitActive(active.copy(footerTemplate = it)) },
                    label = { Text(stringResource(R.string.label_tpl_footer)) },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(footerBring)
                        .onFocusEvent { fs ->
                            if (fs.isFocused) scope.launch {
                                delay(220)
                                footerBring.bringIntoView()
                            }
                        }
                        .testTag("cust_txt_footer")
                )
                SummaryUniversalTokenChips(
                    targetLabel = "Footer",
                    onInsert = { ref ->
                        commitActive(active.copy(footerTemplate = active.footerTemplate + if (active.footerTemplate.isEmpty()) ref else "\n$ref"))
                    }
                )
                if (tokenContext != null && customTokens.isNotEmpty()) {
                    InsertTokenButton(
                        tokens = customTokens,
                        tokenContext = tokenContext,
                        onInsert = { ref ->
                            commitActive(active.copy(footerTemplate = active.footerTemplate + if (active.footerTemplate.isEmpty()) ref else "\n$ref"))
                        }
                    )
                }
            }
        }
    }

    pendingDeleteTpl?.let { (tpl, usages) ->
        val msg = if (usages.isEmpty()) {
            "Template \"${tpl.name.ifBlank { tpl.id }}\" ko delete karein?"
        } else {
            "Template \"${tpl.name.ifBlank { tpl.id }}\" abhi use me hai:\n• ${usages.joinToString("\n• ")}\nDelete karne par active text format badal jayega. Phir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Text Template delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeleteTpl = null
                val remaining = list.filterNot { it.id == tpl.id }
                if (remaining.isNotEmpty() && onUpdateTemplates != null) {
                    onUpdateTemplates(remaining, remaining.first().id)
                }
            },
            onDismiss = { pendingDeleteTpl = null }
        )
    }
}

private val UNIVERSAL_AND_META_HEADER_FOOTER_TOKENS = listOf(
    "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks",
    "date", "totalRows", "mode", "validCount", "errorCount", "historyCount"
)

@Composable
private fun SummaryUniversalTokenChips(
    targetLabel: String,
    onInsert: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "$targetLabel me jodein (Universal & Summary tokens):",
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            UNIVERSAL_AND_META_HEADER_FOOTER_TOKENS.forEach { tk ->
                val ref = "{$tk}"
                val isUniversal = tk.endsWith("Remarks")
                FilterChip(
                    selected = isUniversal,
                    onClick = { onInsert(ref) },
                    label = {
                        Text(
                            text = ref,
                            fontFamily = JetBrainsMonoFont,
                            fontSize = 10.sp
                        )
                    }
                )
            }
        }
    }
}

private fun sourcePlaceholdersList(
    sources: List<String>,
    customTabs: List<CustomTabConfig>
): List<String> {
    val out = LinkedHashSet<String>()
    out.addAll(listOf("rowIndex", "date", "totalRows", "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks"))
    for (source in sources) {
        val raw = source.trim()
        val low = raw.lowercase()
        when {
            low == "report33" -> out.addAll(
                listOf("cbNo", "substation", "feederDisplay", "scheduledSupply", "actualSupply", "compensated", "reason", "remarks")
            )
            low == "register" -> out.addAll(
                listOf("regCbNo", "feederName", "heading", "note", "tripSe", "tripTak", "tripDur", "bdSe", "bdTak", "bdDur", "bdFlag", "sdSe", "sdTak", "sdDur", "sdReason", "roSe", "roTak", "roDur", "roType", "totalWithRo", "totalWithoutRo", "usefulSupply")
            )
            low == "events" -> out.addAll(
                listOf("evCbNo", "se", "tak", "dur", "flag", "type", "side", "jackBusCb", "evRemark")
            )
            low == "feeders" -> out.addAll(
                listOf("fdCbNo", "kv", "name", "hideIn33kV", "isJackBus", "fdRemark")
            )
            low == "meta" -> out.addAll(
                listOf("date", "mode", "validCount", "errorCount", "historyCount", "totalRows", "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks")
            )
            low == "inputs" -> out.addAll(
                listOf("inputKey", "inputLabel", "inputValue", "inputUnit")
            )
            low == "tokens" -> out.addAll(
                listOf("tokenKey", "tokenLabel", "tokenValue", "tokenSource")
            )
            low.startsWith(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX.lowercase()) -> {
                val tabId = raw.substring(com.example.core.engine.CustomTabEngine.SOURCE_PREFIX.length)
                val tab = customTabs.firstOrNull { it.id.equals(tabId, ignoreCase = true) }
                tab?.columns?.forEach { out.add(it.id) }
            }
        }
    }
    return out.toList()
}

@Composable
fun Report33HeadersEditor(
    headers: List<Report33HeaderConfig>,
    onUpdate: (List<Report33HeaderConfig>) -> Unit,
    registerHeaders: List<RegisterHeaderConfig> = emptyList(),
    onUpdateRegisterHeaders: ((List<RegisterHeaderConfig>) -> Unit)? = null
) {
    val extra = LocalToolkitColors.current
    LazyColumn(
        contentPadding = PaddingValues(bottom = 140.dp),
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onUpdateRegisterHeaders != null && registerHeaders.isNotEmpty()) {
            item {
                Text(
                    text = "Register & 33 kV headers yahan ya 'Reg Cols' / '33kV Cols' tab me edit karne par poori app (screen + PDF) me automatically sync hote hain.",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Text(
                    text = "Register Headers (screen + PDF)",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            itemsIndexed(items = registerHeaders, key = { _, h -> "reg_${h.id}" }) { idx, header ->
                HeaderEditCard(
                    id = header.id,
                    label = header.label,
                    visible = header.visible,
                    labelTag = "cust_reghdr_label_${header.id}",
                    visTag = "cust_reghdr_vis_${header.id}",
                    borderColor = extra.gridBorder,
                    onLabelChange = { newLabel ->
                        val next = registerHeaders.toMutableList()
                        next[idx] = header.copy(label = newLabel)
                        onUpdateRegisterHeaders(next)
                    },
                    onVisibleChange = { isVis ->
                        val next = registerHeaders.toMutableList()
                        next[idx] = header.copy(visible = isVis)
                        onUpdateRegisterHeaders(next)
                    }
                )
            }
            item { HorizontalDivider(color = extra.gridBorder, modifier = Modifier.padding(vertical = 4.dp)) }
        }

        item {
            Text(
                text = "33 kV Report Headers (screen + PDF)",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        itemsIndexed(items = headers, key = { _, h -> "r33_${h.id}" }) { idx, header ->
            HeaderEditCard(
                id = header.id,
                label = header.label,
                visible = header.visible,
                labelTag = "cust_hdr_label_${header.id}",
                visTag = "cust_hdr_vis_${header.id}",
                borderColor = extra.gridBorder,
                onLabelChange = { newLabel ->
                    val next = headers.toMutableList()
                    next[idx] = header.copy(label = newLabel)
                    onUpdate(next)
                },
                onVisibleChange = { isVis ->
                    val next = headers.toMutableList()
                    next[idx] = header.copy(visible = isVis)
                    onUpdate(next)
                }
            )
        }
    }
}

@Composable
private fun HeaderEditCard(
    id: String,
    label: String,
    visible: Boolean,
    labelTag: String,
    visTag: String,
    borderColor: androidx.compose.ui.graphics.Color,
    onLabelChange: (String) -> Unit,
    onVisibleChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = id,
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = onLabelChange,
                    singleLine = true,
                    label = { Text(stringResource(R.string.label_col_header), fontSize = 10.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(labelTag)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.label_visible),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = visible,
                    onCheckedChange = onVisibleChange,
                    modifier = Modifier.testTag(visTag)
                )
            }
        }
    }
}
