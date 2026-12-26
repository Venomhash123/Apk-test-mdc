package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CustomTabEngine
import com.example.core.model.CustomTabConfig
import com.example.core.model.TextTemplateSection
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private val SECTION_FILTER_OPS = com.example.core.engine.ROW_FILTER_OPS

@Composable
fun TextTemplateExtraSectionsCard(
    sections: List<TextTemplateSection>,
    baseSources: List<Pair<String, String>>,
    customTabs: List<CustomTabConfig>,
    placeholdersFor: (List<String>, List<CustomTabConfig>) -> List<String>,
    onChange: (List<TextTemplateSection>) -> Unit
) {
    val extra = LocalToolkitColors.current
    val allSources = remember(baseSources, customTabs) {
        baseSources + customTabs.map { tab ->
            "${CustomTabEngine.SOURCE_PREFIX}${tab.id}" to tab.name.ifBlank { tab.id }
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Extra Item Sections (${sections.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "33 kV feeders, Transformers, 132 kV lines etc. ke alag-alag format ek hi report me jodein.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            sections.forEachIndexed { idx, sec ->
                val secTokens = remember(sec.source, customTabs) {
                    placeholdersFor(listOf(sec.source), customTabs)
                }
                fun updateSec(updated: TextTemplateSection) {
                    onChange(sections.toMutableList().apply { set(idx, updated) })
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Section ${idx + 1}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onChange(sections.filterIndexed { i, _ -> i != idx })
                                },
                                modifier = Modifier.testTag("cust_txt_sec_del_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete section ${idx + 1}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = sec.title,
                            onValueChange = { updateSec(sec.copy(title = it)) },
                            label = { Text("Section heading (optional, e.g. *Transformers:*)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_txt_sec_title_$idx")
                        )

                        Text(
                            text = "Data source (loop kiske rows par):",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            allSources.forEach { (key, lbl) ->
                                FilterChip(
                                    selected = sec.source.equals(key, ignoreCase = true),
                                    onClick = { updateSec(sec.copy(source = key)) },
                                    label = { Text(lbl, fontSize = 10.5.sp) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            secTokens.forEach { tk ->
                                val ref = "{$tk}"
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val cur = sec.itemTemplate
                                        updateSec(sec.copy(itemTemplate = if (cur.isEmpty()) ref else "$cur $ref"))
                                    },
                                    label = { Text(ref, fontFamily = JetBrainsMonoFont, fontSize = 9.5.sp) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = sec.itemTemplate,
                            onValueChange = { updateSec(sec.copy(itemTemplate = it)) },
                            label = { Text("Section Item Template") },
                            minLines = 2,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_txt_sec_item_$idx")
                        )

                        OutlinedTextField(
                            value = sec.itemSeparator,
                            onValueChange = { updateSec(sec.copy(itemSeparator = it)) },
                            label = { Text("Item separator (\\n = nayi line)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "Include filter (optional — sirf matching rows dikhayega):",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = sec.filterField,
                            onValueChange = { updateSec(sec.copy(filterField = it)) },
                            label = { Text("Filter field (e.g. kv, cbNo, feederName)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SECTION_FILTER_OPS.forEach { (opKey, lbl) ->
                                FilterChip(
                                    selected = sec.filterOp.equals(opKey, ignoreCase = true),
                                    onClick = { updateSec(sec.copy(filterOp = opKey)) },
                                    label = { Text(lbl, fontSize = 10.sp) }
                                )
                            }
                        }
                        if (com.example.core.engine.rowFilterOpNeedsValue(sec.filterOp)) {
                            OutlinedTextField(
                                value = sec.filterValue,
                                onValueChange = { updateSec(sec.copy(filterValue = it)) },
                                label = { Text("Filter value (between: 1800..2359 | list: 72,74)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text(
                            text = "Skip row if (optional — matching row hata dega):",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = sec.skipField,
                            onValueChange = { updateSec(sec.copy(skipField = it)) },
                            label = { Text("Skip field (e.g. actualSupply, remarks)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SECTION_FILTER_OPS.forEach { (opKey, lbl) ->
                                FilterChip(
                                    selected = sec.skipOp.equals(opKey, ignoreCase = true),
                                    onClick = { updateSec(sec.copy(skipOp = opKey)) },
                                    label = { Text(lbl, fontSize = 10.sp) }
                                )
                            }
                        }
                        if (com.example.core.engine.rowFilterOpNeedsValue(sec.skipOp)) {
                            OutlinedTextField(
                                value = sec.skipValue,
                                onValueChange = { updateSec(sec.copy(skipValue = it)) },
                                label = { Text("Skip value (between: 1800..2359 | list: 72,74)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val next = sections + com.example.core.model.TextTemplateSection(
                        id = "sec_${System.currentTimeMillis()}_${sections.size}",
                        title = "",
                        source = "feeders",
                        itemTemplate = "CB-{cbNo} {name}",
                        itemSeparator = "\\n"
                    )
                    onChange(next)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_add_section")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Extra Item Section")
            }
        }
    }
}
