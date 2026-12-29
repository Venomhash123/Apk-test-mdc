package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.engine.PythonMiniScriptEngine
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

/**
 * Dedicated popup window to inspect all selected data sources (type, count,
 * complete list/dict shape, exact key chips, and sample loop snippet) while
 * keeping the Python editor open underneath.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PythonDataSourcesDialog(
    sourcePreviews: List<PythonMiniScriptEngine.DataSourcePreview>,
    onInsertSnippet: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var lastInserted by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 620.dp)
                .testTag("py_sources_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = "Data sources",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Selected Data Sources (${sourcePreviews.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = lastInserted?.let { "Inserted: $it" }
                                ?: "Key ya loop chip tap karke seedha code me insert karein.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lastInserted != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("py_sources_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close data sources popup"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (sourcePreviews.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Abhi koi data source select nahi kiya gaya hai. Token dialog se Register, Report33, Events, Feeders, Tabs ya Remarks select karein.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        sourcePreviews.forEach { sp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Source Name + Type + Count + Insert Source Name
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = sp.sourceName,
                                            fontFamily = JetBrainsMonoFont,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val isEmptySrc = sp.countLabel == "0"
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isEmptySrc) {
                                                MaterialTheme.colorScheme.errorContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = "${sp.structureLabel} · len=${sp.countLabel}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isEmptySrc) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    // Exact Key Chips (Tap to insert ["key"])
                                    if (sp.keys.isNotEmpty()) {
                                        Text(
                                            text = "Exact Keys (tap to insert):",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            sp.keys.forEach { key ->
                                                FilterChip(
                                                    selected = false,
                                                    onClick = {
                                                        val snippet = "[\"$key\"]"
                                                        onInsertSnippet(snippet)
                                                        lastInserted = snippet
                                                    },
                                                    label = {
                                                        Text(
                                                            text = key,
                                                            fontSize = 10.sp,
                                                            fontFamily = JetBrainsMonoFont
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("py_src_key_${sp.sourceName}_$key")
                                                )
                                            }
                                        }
                                    }

                                    // Two-tab viewer: Actual Value (green, live) vs Preview Value (structure template)
                                    DataSourceValueTabs(
                                        sourcePreview = sp,
                                        tagPrefix = "popup",
                                        maxHeightDp = 220
                                    )

                                    // Quick action buttons: insert source variable & insert sample loop
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onInsertSnippet(sp.sourceName)
                                                lastInserted = sp.sourceName
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("py_src_name_${sp.sourceName}")
                                        ) {
                                            Text(
                                                text = "Insert ${sp.sourceName}",
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                        if (sp.loopSnippet.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    onInsertSnippet(sp.loopSnippet)
                                                    lastInserted = "${sp.sourceName} loop"
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("py_src_loop_${sp.sourceName}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Code,
                                                    contentDescription = "Insert sample loop",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "Sample Loop",
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer Close button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("py_sources_close_btn")
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

/**
 * Shared two-tab data source viewer used in both the inline Python token builder
 * and the full-screen Data Sources popup:
 * - Tab 0: Actual Value (green) — real live data fed to the script at runtime.
 * - Tab 1: Preview Value — clean structure/type template (list[dict], etc.) to base code on.
 */
@Composable
internal fun DataSourceValueTabs(
    sourcePreview: PythonMiniScriptEngine.DataSourcePreview,
    tagPrefix: String,
    maxHeightDp: Int = 240
) {
    val extra = LocalToolkitColors.current
    var selectedTab by remember(sourcePreview.sourceName) { mutableStateOf(0) }
    val isActual = selectedTab == 0

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Actual Value Tab (GREEN)
            Surface(
                onClick = { selectedTab = 0 },
                shape = RoundedCornerShape(8.dp),
                color = if (isActual) extra.validBadgeBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (isActual) 1.5.dp else 1.dp,
                    color = if (isActual) extra.excelBtnBorder else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("py_tab_actual_${tagPrefix}_${sourcePreview.sourceName}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Actual value tab",
                        tint = if (isActual) extra.validBadgeText else extra.excelBtnText.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Actual Value",
                        fontSize = 11.sp,
                        fontWeight = if (isActual) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActual) extra.validBadgeText else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            // Preview Value Tab (Structure / Schema)
            Surface(
                onClick = { selectedTab = 1 },
                shape = RoundedCornerShape(8.dp),
                color = if (!isActual) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (!isActual) 1.5.dp else 1.dp,
                    color = if (!isActual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("py_tab_preview_${tagPrefix}_${sourcePreview.sourceName}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = "Preview value tab",
                        tint = if (!isActual) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Preview Value",
                        fontSize = 11.sp,
                        fontWeight = if (!isActual) FontWeight.Bold else FontWeight.Medium,
                        color = if (!isActual) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // Caption explaining what the active tab represents
        Text(
            text = if (isActual) {
                "Live data (len=${sourcePreview.countLabel}) — script ki live output isi se milegi."
            } else {
                "Structure: ${sourcePreview.previewStructureLabel} — code likhne ka base (live output Actual Value se milegi)."
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = if (isActual) extra.validBadgeText else MaterialTheme.colorScheme.primary
        )

        // Scrollable code/value display box
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isActual) {
                extra.validBadgeBg.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isActual) extra.excelBtnBorder else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeightDp.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = if (isActual) {
                            sourcePreview.sampleText
                        } else {
                            sourcePreview.previewText.ifBlank { sourcePreview.sampleText }
                        },
                        fontFamily = JetBrainsMonoFont,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        softWrap = false,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * Dedicated popup window showing the live calculated output (or error) of the Python token
 * with smooth bi-directional scrolling (up, down, left, right) and one-tap copy.
 */
@Composable
fun PythonLiveOutputDialog(
    tokenTitle: String,
    preview: PythonMiniScriptEngine.RunResult,
    maxSteps: Int,
    isCalculating: Boolean,
    onDismiss: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val displayText = if (preview.ok) preview.output.ifBlank { "(khali output)" } else preview.error

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 600.dp)
                .testTag("py_live_output_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (preview.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = if (preview.ok) "Live output valid" else "Script error",
                        tint = if (preview.ok) extra.validBadgeText else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (preview.ok) "Live Output: {$tokenTitle}" else "Script Error: {$tokenTitle}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                append(if (preview.ok) "${preview.stepsUsed} / $maxSteps steps" else "Execution failed")
                                if (isCalculating) append(" · Updating...")
                                if (copied) append(" · Copied!")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (copied) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(displayText))
                            copied = true
                        },
                        modifier = Modifier.testTag("py_live_copy_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy live output"
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("py_live_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close live output popup"
                        )
                    }
                }

                HorizontalDivider()

                // Bi-directionally scrollable live output viewer (up/down & left/right, no wrapping)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (preview.ok) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        extra.errorRowBg
                    },
                    border = BorderStroke(
                        1.dp,
                        if (preview.ok) extra.gridBorder else MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 420.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                            .testTag("py_live_output_scroll_box")
                    ) {
                        SelectionContainer {
                            Text(
                                text = displayText,
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                softWrap = false,
                                color = if (preview.ok) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(displayText))
                            copied = true
                        },
                        modifier = Modifier.testTag("py_live_copy_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (copied) "Copied" else "Copy")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("py_live_done_btn")
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}


