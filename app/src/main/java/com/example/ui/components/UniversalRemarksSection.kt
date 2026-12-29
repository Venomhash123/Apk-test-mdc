package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.UniversalRemarksEngine
import com.example.core.model.DropdownConfig
import com.example.core.model.FeederRow
import com.example.core.model.RemarksTemplateConfig
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private val KV_PRESETS = listOf("132", "33", "11", "220")
private val SKIP_TYPE_PRESETS = listOf("TR", "BD", "TRBD", "SD", "RO", "OP", "FR", "JB")
private val SORT_OPTIONS = listOf("TIME" to "Time Order", "REVERSE" to "Latest First", "TYPE" to "By Type")
private val SUMMARY_OUTPUT_TOKENS = listOf(
    "{allRemarks}", "{kv132Remarks}", "{kv33Remarks}", "{otherKvRemarks}"
)
private val ROW_OUTPUT_TOKENS = listOf(
    "{fdRemark}", "{evRemark}"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalRemarksSettingsSection(
    templates: RemarksTemplateConfig,
    feeders: List<FeederRow>,
    dropdowns: DropdownConfig,
    tokenContext: TokenEvalContext?,
    onUpdate: (RemarksTemplateConfig) -> Unit
) {
    val extra = LocalToolkitColors.current
    val clipboard = LocalClipboardManager.current
    var copiedToken by remember { mutableStateOf<String?>(null) }
    var customKvText by remember { mutableStateOf(templates.enabledKvLevels.filterNot { it in KV_PRESETS }.joinToString(",")) }
    var previewFilter by remember { mutableStateOf("132") }

    val summary = remember(templates, feeders, dropdowns, tokenContext) {
        if (tokenContext != null && templates.universalEnabled) {
            val entries = UniversalRemarksEngine.buildFeedersRemarks(
                validEvents = tokenContext.parsedValidEvents,
                feeders = feeders,
                remarksTemplates = templates,
                dropdowns = dropdowns
            )
            UniversalRemarksEngine.buildSummaryTokens(entries, templates)
        } else {
            emptyMap()
        }
    }

    val previewText = when (previewFilter) {
        "132" -> summary["kv132Remarks"].orEmpty()
        "33" -> summary["kv33Remarks"].orEmpty()
        "OTHER" -> summary["otherKvRemarks"].orEmpty()
        else -> summary["allRemarks"].orEmpty()
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("universal_remarks_card")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Universal Remarks (132 kV & All Feeders)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "132, 33, 11, 220 kV ya kisi bhi feeder ke remarks banao aur kahin bhi token se use karo",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = templates.universalEnabled,
                    onCheckedChange = { onUpdate(templates.copy(universalEnabled = it)) },
                    modifier = Modifier.testTag("universal_remarks_toggle")
                )
            }

            if (templates.universalEnabled) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Remarks kaise bante hain: Events (CB, SE, TAK, Flag, Type, Side, Remark, JB) + Feeders (Name, kV) + Rules/Templates = Remarks.\n• Events Col G (Remark) ko kisi bhi template/rule me {remarkReason} se use karein.\n• Header / Footer / Excel: {allRemarks}, {kv132Remarks}, {kv33Remarks}, {otherKvRemarks}\n• Item line: {evRemark} (Events source) ya {fdRemark} (Feeders source)\n• Sirf 1 feeder ka remark: Tokens tab → Single → Feeders → Feeder Remark",
                        fontSize = 9.5.sp,
                        lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                // Active kV levels
                Text("Active kV Levels (khali = sab feeders)", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = templates.enabledKvLevels.isEmpty(),
                        onClick = {
                            customKvText = ""
                            onUpdate(templates.copy(enabledKvLevels = emptyList()))
                        },
                        label = { Text("ALL kV", fontSize = 10.sp) }
                    )
                    KV_PRESETS.forEach { kv ->
                        val sel = templates.enabledKvLevels.any { it.equals(kv, true) }
                        FilterChip(
                            selected = sel,
                            onClick = {
                                val next = if (sel) templates.enabledKvLevels.filterNot { it.equals(kv, true) }
                                else templates.enabledKvLevels + kv
                                onUpdate(templates.copy(enabledKvLevels = next))
                            },
                            label = { Text("$kv kV", fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customKvText,
                    onValueChange = { raw ->
                        customKvText = raw
                        val keptPresets = templates.enabledKvLevels.filter { it in KV_PRESETS }
                        val extras = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        onUpdate(templates.copy(enabledKvLevels = (keptPresets + extras).distinctBy { it.lowercase() }))
                    },
                    label = { Text("Extra custom kV (e.g. 66,400)", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Merge TR+BD + Window
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Merge TR + BD automatically", fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = templates.universalMergeTrBd,
                        onCheckedChange = { onUpdate(templates.copy(universalMergeTrBd = it)) }
                    )
                }
                if (templates.universalMergeTrBd) {
                    OutlinedTextField(
                        value = if (templates.universalMergeWindowMin <= 0) "" else templates.universalMergeWindowMin.toString(),
                        onValueChange = { raw ->
                            val v = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                            onUpdate(templates.copy(universalMergeWindowMin = v))
                        },
                        label = { Text("TR+BD Merge Window (min, 0 = exact same time)", fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Feed note
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Include JB Feed Note (fed by ...)", fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = templates.universalIncludeFeedNote,
                        onCheckedChange = { onUpdate(templates.copy(universalIncludeFeedNote = it)) }
                    )
                }

                // Skip types
                Text("Skip Event Types (jo remark me nahi chahiye)", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SKIP_TYPE_PRESETS.forEach { t ->
                        val sel = templates.universalSkipTypes.any { it.equals(t, true) }
                        FilterChip(
                            selected = sel,
                            onClick = {
                                val next = if (sel) templates.universalSkipTypes.filterNot { it.equals(t, true) }
                                else templates.universalSkipTypes + t
                                onUpdate(templates.copy(universalSkipTypes = next))
                            },
                            label = { Text(t, fontSize = 10.sp) }
                        )
                    }
                }

                // Sort order
                Text("Event Order in Remark", fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    SORT_OPTIONS.forEach { (key, lbl) ->
                        FilterChip(
                            selected = templates.universalSortOrder.equals(key, true),
                            onClick = { onUpdate(templates.copy(universalSortOrder = key)) },
                            label = { Text(lbl, fontSize = 10.sp) }
                        )
                    }
                }

                // Formatting fields
                OutlinedTextField(
                    value = templates.universalPrefixTemplate,
                    onValueChange = { onUpdate(templates.copy(universalPrefixTemplate = it)) },
                    label = { Text("Feeder line prefix (e.g. {feeder} ({kv}kV, CB-{cb}): )", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = templates.universalSeparator,
                        onValueChange = { onUpdate(templates.copy(universalSeparator = it)) },
                        label = { Text("Phrase sep (\", \" / \\n)", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = templates.universalRowSeparator,
                        onValueChange = { onUpdate(templates.copy(universalRowSeparator = it)) },
                        label = { Text("Feeder sep (\\n / \" | \")", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = templates.universalEmptyText,
                    onValueChange = { onUpdate(templates.copy(universalEmptyText = it)) },
                    label = { Text("No-event fallback text (khali chhodein ya \"Nil\")", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Per-kV Line Format (optional — khali = upar wala Prefix). Placeholders: {feeder}, {cb}, {kv}, {remark}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = templates.kv132LineTemplate,
                    onValueChange = { onUpdate(templates.copy(kv132LineTemplate = it)) },
                    label = { Text("132 kV line format (e.g. CB NO {cb} {feeder} - {remark})", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ur_kv132_line_tpl")
                )
                OutlinedTextField(
                    value = templates.kv33LineTemplate,
                    onValueChange = { onUpdate(templates.copy(kv33LineTemplate = it)) },
                    label = { Text("33 kV line format (e.g. CB-{cb} {feeder}: {remark})", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ur_kv33_line_tpl")
                )
                OutlinedTextField(
                    value = templates.otherKvLineTemplate,
                    onValueChange = { onUpdate(templates.copy(otherKvLineTemplate = it)) },
                    label = { Text("Other kV line format (11/220 etc.)", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ur_other_kv_line_tpl")
                )

                // Copyable output tokens (clearly separated by where they work)
                Text(
                    text = "Summary tokens — Header / Footer / Item / Excel / Meta token (tap karke copy karein):",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SUMMARY_OUTPUT_TOKENS.forEach { tok ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            onClick = {
                                clipboard.setText(AnnotatedString(tok))
                                copiedToken = tok
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(tok, fontFamily = JetBrainsMonoFont, fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $tok", modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                Text(
                    text = "Row-only tokens — Sirf Item line ya Token me (Text Tpl Header/Footer me NAHI chalte):",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ROW_OUTPUT_TOKENS.forEach { tok ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            onClick = {
                                clipboard.setText(AnnotatedString(tok))
                                copiedToken = tok
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(tok, fontFamily = JetBrainsMonoFont, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $tok", modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                }
                copiedToken?.let { tok ->
                    val hint = when (tok) {
                        "{fdRemark}" -> "Copied: $tok — Sirf Text Tpl Item line (Feeders source) ya Single Token (Feeders → Feeder Remark) me use karein. Header/Footer me nahi chalega."
                        "{evRemark}" -> "Copied: $tok — Sirf Text Tpl Item line (Events source) ya Events Token me use karein. Header/Footer me nahi chalega."
                        else -> "Copied: $tok — Text Tpl Header/Item/Footer, Meta Token ya Excel me paste karein."
                    }
                    Text(hint, fontSize = 9.5.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.primary)
                }

                // Live summary preview
                Text(
                    text = "Live Output Preview (neeche kaunse token ka output dekhna hai):",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("132" to "132 kV", "33" to "33 kV", "OTHER" to "Other kV", "ALL" to "All").forEach { (k, lbl) ->
                        FilterChip(
                            selected = previewFilter == k,
                            onClick = { previewFilter = k },
                            label = { Text(lbl, fontSize = 9.5.sp) }
                        )
                    }
                }
                val hasPreviewText = previewText.isNotBlank()
                UniversalMonospaceBox(
                    text = previewText.ifBlank { "(Abhi selected kV me koi remark nahi hai — Events enter karein ya No-event fallback set karein)" },
                    minHeight = 40.dp,
                    maxHeight = 180.dp,
                    fontSize = 10.sp,
                    lineHeight = 14.5.sp,
                    textColor = if (hasPreviewText) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = extra.gridBorder,
                    cornerRadius = 8.dp,
                    softWrap = !hasPreviewText
                )
            }
        }
    }
}
