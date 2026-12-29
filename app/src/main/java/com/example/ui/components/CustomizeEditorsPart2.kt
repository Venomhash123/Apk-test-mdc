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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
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
import com.example.core.model.TextTemplateBlock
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
    feeders: List<FeederRow> = emptyList(),
    engineRules: com.example.core.model.EngineRulesConfig = com.example.core.model.EngineRulesConfig()
) {
    val extra = LocalToolkitColors.current
    var activeTarget by remember { mutableStateOf(RemarkFieldTarget.TR) }
    var sampleType by remember { mutableStateOf("TR") }
    var sampleFlag by remember { mutableStateOf(dropdowns.flag.firstOrNull()?.code ?: "oc") }
    var sampleSide by remember { mutableStateOf(dropdowns.side.firstOrNull()?.code ?: "D") }
    var sampleReason by remember { mutableStateOf("") }
    var sampleDurMin by remember { mutableStateOf("30") }
    var sampleKv by remember { mutableStateOf("33") }
    var sampleCb by remember { mutableStateOf(feeders.firstOrNull { it.kv.trim() == "33" }?.cbNo ?: "1") }

    val preview = remember(templates, dropdowns, feeders, customTokens, tokenContext, sampleType, sampleFlag, sampleSide, sampleReason, sampleDurMin, sampleCb, sampleKv, engineRules) {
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
            sampleKv = sampleKv,
            sampleReason = sampleReason,
            engineRules = engineRules
        )
    }
    val hiddenSet = remember(templates.hiddenPlaceholders) {
        templates.hiddenPlaceholders.map { it.trim().lowercase() }.toSet()
    }

    fun currentRawTemplate(target: RemarkFieldTarget): String = when (target) {
        RemarkFieldTarget.TR -> templates.tr
        RemarkFieldTarget.BD -> templates.bd
        RemarkFieldTarget.TRBD -> templates.trbd
        RemarkFieldTarget.SD -> templates.sd
        RemarkFieldTarget.RO -> templates.ro
        RemarkFieldTarget.OP -> templates.op
        RemarkFieldTarget.FR -> templates.fr
        RemarkFieldTarget.MERGED -> templates.trAndBdMerged
    }

    fun applyRawTemplate(target: RemarkFieldTarget, text: String) {
        val next = when (target) {
            RemarkFieldTarget.TR -> templates.copy(tr = text)
            RemarkFieldTarget.BD -> templates.copy(bd = text)
            RemarkFieldTarget.TRBD -> templates.copy(trbd = text)
            RemarkFieldTarget.SD -> templates.copy(sd = text)
            RemarkFieldTarget.RO -> templates.copy(ro = text)
            RemarkFieldTarget.OP -> templates.copy(op = text)
            RemarkFieldTarget.FR -> templates.copy(fr = text)
            RemarkFieldTarget.MERGED -> templates.copy(trAndBdMerged = text)
        }
        onUpdate(next)
    }

    val fieldSelections = remember { androidx.compose.runtime.mutableStateMapOf<RemarkFieldTarget, TextRange>() }

    fun insertPlaceholderIntoActive(key: String) {
        val ref = "{$key}"
        val curText = currentRawTemplate(activeTarget)
        val curSel = fieldSelections[activeTarget]
        val (updated, newSel) = insertStringAtSelection(curText, curSel, ref)
        fieldSelections[activeTarget] = newSel
        applyRawTemplate(activeTarget, updated)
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
                            label = { Text("कारण", fontSize = 10.sp) },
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
                    OutlinedTextField(
                        value = sampleReason,
                        onValueChange = { sampleReason = it },
                        label = { Text("Event Remark (Sample {remarkReason})", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("remarks_preview_sample_reason")
                    )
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
                        text = "Placeholders (Cursor par \"${activeTarget.label}\" me daalein · {remarkReason} = Events col G Remark)",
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

        item { TemplateFieldWithToken("TR", templates.tr, "cust_rt_tr", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.TR], { fieldSelections[RemarkFieldTarget.TR] = it }, { activeTarget = RemarkFieldTarget.TR }) { onUpdate(templates.copy(tr = it)) } }
        item { TemplateFieldWithToken("BD", templates.bd, "cust_rt_bd", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.BD], { fieldSelections[RemarkFieldTarget.BD] = it }, { activeTarget = RemarkFieldTarget.BD }) { onUpdate(templates.copy(bd = it)) } }
        item { TemplateFieldWithToken("TRBD", templates.trbd, "cust_rt_trbd", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.TRBD], { fieldSelections[RemarkFieldTarget.TRBD] = it }, { activeTarget = RemarkFieldTarget.TRBD }) { onUpdate(templates.copy(trbd = it)) } }
        item { TemplateFieldWithToken("SD", templates.sd, "cust_rt_sd", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.SD], { fieldSelections[RemarkFieldTarget.SD] = it }, { activeTarget = RemarkFieldTarget.SD }) { onUpdate(templates.copy(sd = it)) } }
        item { TemplateFieldWithToken("RO", templates.ro, "cust_rt_ro", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.RO], { fieldSelections[RemarkFieldTarget.RO] = it }, { activeTarget = RemarkFieldTarget.RO }) { onUpdate(templates.copy(ro = it)) } }
        item { TemplateFieldWithToken("OP", templates.op, "cust_rt_op", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.OP], { fieldSelections[RemarkFieldTarget.OP] = it }, { activeTarget = RemarkFieldTarget.OP }) { onUpdate(templates.copy(op = it)) } }
        item { TemplateFieldWithToken("FR", templates.fr, "cust_rt_fr", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.FR], { fieldSelections[RemarkFieldTarget.FR] = it }, { activeTarget = RemarkFieldTarget.FR }) { onUpdate(templates.copy(fr = it)) } }
        item {
            TemplateFieldWithToken("TR + BD Merged", templates.trAndBdMerged, "cust_rt_merged", templates, customTokens, tokenContext, true, fieldSelections[RemarkFieldTarget.MERGED], { fieldSelections[RemarkFieldTarget.MERGED] = it }, { activeTarget = RemarkFieldTarget.MERGED }) {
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
    selection: TextRange? = null,
    onSelectionChange: (TextRange) -> Unit = {},
    onFocused: () -> Unit = {},
    onChange: (String) -> Unit
) {
    val fieldIssues = remember(value, templates.customPlaceholders, customTokens, tokenContext) {
        validateRemarkTemplate(value, templates, customTokens, tokenContext)
    }
    val safeSel = selection?.let {
        TextRange(it.start.coerceIn(0, value.length), it.end.coerceIn(0, value.length))
    } ?: TextRange(value.length)
    val tfv = TextFieldValue(text = value, selection = safeSel)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        OutlinedTextField(
            value = tfv,
            onValueChange = { next ->
                onFocused()
                onSelectionChange(next.selection)
                if (next.text != value) {
                    onChange(next.text)
                }
            },
            label = { Text(label) },
            isError = fieldIssues.isNotEmpty(),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusEvent { fs -> if (fs.isFocused) onFocused() }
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
                onInsert = { ref ->
                    onFocused()
                    val (updated, newSel) = insertStringAtSelection(value, safeSel, ref)
                    onSelectionChange(newSel)
                    onChange(updated)
                }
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
    val editableBlocks = remember(active) { active.toEditableBlocks() }
    val evalTemplate = remember(active, editableBlocks) {
        if (active.blocks.isNotEmpty()) active else active.copy(blocks = editableBlocks)
    }

    fun commitBlocks(nextBlocks: List<TextTemplateBlock>) {
        if (nextBlocks.isEmpty()) return
        commitActive(active.copy(blocks = nextBlocks))
    }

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
                                label = { Text(chipLbl, fontSize = 11.sp) }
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
                                    headerTemplate = "",
                                    itemTemplate = "",
                                    skipCondition = "",
                                    itemSeparator = "\\n",
                                    footerTemplate = "",
                                    blocks = listOf(
                                        com.example.core.model.TextTemplateBlock(
                                            id = "blk_${System.currentTimeMillis()}_0",
                                            type = com.example.core.model.TextBlockType.SIMPLE.raw,
                                            text = "*Date: {date}*"
                                        )
                                    )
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
                                val copy = active.copy(id = id, name = "${active.name} Copy", blocks = editableBlocks)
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

                LaunchedEffect(evalTemplate, date, tokenContext, customTokens, customTabs, eventsExtraColumns, feedersExtraColumns, report33ExtraColumns, hasScriptTokens) {
                    if (!hasScriptTokens) {
                        showPreviewLoading = false
                        txtFeedback = try {
                            HealthInspector.previewTextTemplate(
                                template = evalTemplate,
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
                                template = evalTemplate,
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
                    title = "Live Text Report Preview"
                )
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
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Ek hi Text Tpl me jitne chahein Simple Box (fixed, 1 baar) aur Item Box (auto-loop) upar-neeche jodkar apni poori report banayein. Output isi kram (top → bottom) me banega.",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        itemsIndexed(
            items = editableBlocks,
            key = { idx, blk -> "${blk.id}_$idx" }
        ) { idx, block ->
            TextTemplateBlockCard(
                index = idx,
                totalCount = editableBlocks.size,
                block = block,
                baseSources = TEXT_SOURCES,
                customTabs = customTabs,
                customTokens = customTokens,
                tokenContext = tokenContext,
                placeholdersFor = ::sourcePlaceholdersList,
                onUpdate = { updated ->
                    val next = editableBlocks.toMutableList()
                    next[idx] = updated
                    commitBlocks(next)
                },
                onMoveUp = {
                    if (idx > 0) {
                        val next = editableBlocks.toMutableList()
                        val item = next.removeAt(idx)
                        next.add(idx - 1, item)
                        commitBlocks(next)
                    }
                },
                onMoveDown = {
                    if (idx < editableBlocks.lastIndex) {
                        val next = editableBlocks.toMutableList()
                        val item = next.removeAt(idx)
                        next.add(idx + 1, item)
                        commitBlocks(next)
                    }
                },
                onDelete = {
                    if (editableBlocks.size > 1) {
                        commitBlocks(editableBlocks.filterIndexed { i, _ -> i != idx })
                    }
                }
            )
        }

        item {
            TextTemplateAddBoxBar(
                blocks = editableBlocks,
                onAddSimple = { commitBlocks(editableBlocks + newSimpleBlock(editableBlocks.size)) },
                onAddItem = { commitBlocks(editableBlocks + newItemBlock(editableBlocks.size)) }
            )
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
                listOf("regCbNo", "feederName", "heading", "note", "tripSe", "tripTak", "tripDur", "tripFlag", "bdSe", "bdTak", "bdDur", "bdReason", "sdSe", "sdTak", "sdDur", "sdReason", "roSe", "roTak", "roDur", "roType", "roReason", "totalWithRo", "totalWithoutRo", "usefulSupply")
            )
            low == "events" -> out.addAll(
                listOf("evCbNo", "se", "tak", "dur", "flag", "type", "side", "evReason", "jackBusCb", "evRemark")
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
