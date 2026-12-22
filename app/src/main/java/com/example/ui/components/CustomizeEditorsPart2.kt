package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomTokenConfig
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
    "feeders" to "Feeders"
)

private val SKIP_OPS = listOf(
    "" to "None",
    "eq" to "=",
    "neq" to "not =",
    "gt" to ">",
    "lt" to "<",
    "empty" to "empty",
    "not_empty" to "not empty",
    "contains" to "contains"
)

@Composable
fun RemarksTemplatesEditor(
    templates: RemarksTemplateConfig,
    onUpdate: (RemarksTemplateConfig) -> Unit,
    customTokens: List<CustomTokenConfig> = emptyList(),
    tokenContext: TokenEvalContext? = null
) {
    val extra = LocalToolkitColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.hint_remarks_placeholders),
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        item { TemplateFieldWithToken("TR", templates.tr, "cust_rt_tr", customTokens, tokenContext, true) { onUpdate(templates.copy(tr = it)) } }
        item { TemplateFieldWithToken("BD", templates.bd, "cust_rt_bd", customTokens, tokenContext, true) { onUpdate(templates.copy(bd = it)) } }
        item { TemplateFieldWithToken("TRBD", templates.trbd, "cust_rt_trbd", customTokens, tokenContext, true) { onUpdate(templates.copy(trbd = it)) } }
        item { TemplateFieldWithToken("SD", templates.sd, "cust_rt_sd", customTokens, tokenContext, true) { onUpdate(templates.copy(sd = it)) } }
        item { TemplateFieldWithToken("RO", templates.ro, "cust_rt_ro", customTokens, tokenContext, true) { onUpdate(templates.copy(ro = it)) } }
        item { TemplateFieldWithToken("OP", templates.op, "cust_rt_op", customTokens, tokenContext, true) { onUpdate(templates.copy(op = it)) } }
        item { TemplateFieldWithToken("FR", templates.fr, "cust_rt_fr", customTokens, tokenContext, true) { onUpdate(templates.copy(fr = it)) } }
        item {
            TemplateFieldWithToken("TR + BD Merged", templates.trAndBdMerged, "cust_rt_merged", customTokens, tokenContext, true) {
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
            RemarksCustomRulesSection(
                templates = templates,
                customTokens = customTokens,
                tokenContext = tokenContext,
                onUpdate = onUpdate
            )
        }
    }
}

@Composable
private fun TemplateFieldWithToken(
    label: String,
    value: String,
    tag: String,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    disallowReasonRemarks: Boolean,
    onChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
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
    onUpdateTemplates: ((List<TextTemplateConfig>, String) -> Unit)? = null
) {
    val list = if (templates.isNotEmpty()) templates else listOf(template)
    val active = list.firstOrNull { it.id == activeTemplateId } ?: list.first()
    val extra = LocalToolkitColors.current

    fun commitActive(updated: TextTemplateConfig) {
        if (onUpdateTemplates != null) {
            onUpdateTemplates(list.map { if (it.id == active.id) updated else it }, updated.id)
        } else {
            onUpdate(updated)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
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
                            FilterChip(
                                selected = tpl.id == active.id,
                                onClick = { onUpdateTemplates(list, tpl.id) },
                                label = { Text(tpl.name.ifBlank { "Untitled" }, fontSize = 11.sp) }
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
                                val remaining = list.filterNot { it.id == active.id }
                                if (remaining.isNotEmpty()) {
                                    onUpdateTemplates(remaining, remaining.first().id)
                                }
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

        item {
            Text(
                text = "Data source",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TEXT_SOURCES.forEach { (key, lbl) ->
                    val sel = active.source.ifBlank { "report33" }.equals(key, ignoreCase = true)
                    FilterChip(
                        selected = sel,
                        onClick = { commitActive(active.copy(source = key)) },
                        label = { Text(lbl, fontSize = 11.sp) }
                    )
                }
            }
        }

        item {
            Text(
                text = sourcePlaceholdersHint(active.source),
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp,
                lineHeight = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cust_txt_header")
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
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedTextField(
                    value = active.itemTemplate,
                    onValueChange = { commitActive(active.copy(itemTemplate = it)) },
                    label = { Text(stringResource(R.string.label_tpl_item)) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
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
                    if (active.skipOp.isNotBlank() &&
                        !active.skipOp.equals("empty", true) &&
                        !active.skipOp.equals("not_empty", true)
                    ) {
                        OutlinedTextField(
                            value = active.skipValue,
                            onValueChange = { commitActive(active.copy(skipValue = it)) },
                            label = { Text("Value") },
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
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedTextField(
                    value = active.footerTemplate,
                    onValueChange = { commitActive(active.copy(footerTemplate = it)) },
                    label = { Text(stringResource(R.string.label_tpl_footer)) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cust_txt_footer")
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
}

private fun sourcePlaceholdersHint(source: String): String = when (source.trim().lowercase()) {
    "register" -> "{cbNo} {feederName} {tripSe} {tripTak} {tripDur} {bdSe} {bdTak} {bdDur} {bdFlag} {sdSe} {sdTak} {sdDur} {sdReason} {roSe} {roTak} {roDur} {roType} {totalWithRo} {totalWithoutRo} {usefulSupply}"
    "events" -> "{cbNo} {se} {tak} {dur} {flag} {type} {side} {jackBusCb}"
    "feeders" -> "{cbNo} {kv} {name} {hideIn33kV} {isJackBus}"
    else -> "{rowIndex} {date} {cbNo} {substation} {feederDisplay} {scheduledSupply} {actualSupply} {compensated} {reason} {remarks}"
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onUpdateRegisterHeaders != null && registerHeaders.isNotEmpty()) {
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
