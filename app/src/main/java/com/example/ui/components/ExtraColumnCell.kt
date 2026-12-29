package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

/**
 * Compact, lag-free inline table cell for Phase 9 extra columns across Events, Feeders, and 33 kV Report.
 */
@Composable
fun ExtraColumnTableCell(
    cellKey: String,
    column: ExtraColumnConfig,
    value: String,
    width: Dp,
    height: Dp,
    fontSp: TextUnit,
    cellPad: Dp,
    hairline: Dp,
    borderColor: Color,
    maxLines: Int = 1,
    isEditing: Boolean,
    onStartEdit: () -> Unit,
    onStopEdit: () -> Unit,
    onValueChange: (String) -> Unit,
    selection: TextRange? = null,
    onSelectionChange: ((TextRange) -> Unit)? = null
) {
    val extra = LocalToolkitColors.current
    val useMono = column.kind == ExtraColKind.NUMBER ||
        column.kind == ExtraColKind.TIME ||
        column.kind == ExtraColKind.CHECKBOX ||
        column.kind == ExtraColKind.CALCULATED

    when (column.kind) {
        ExtraColKind.CALCULATED -> {
            Box(
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .background(extra.frozenColBg.copy(alpha = 0.5f))
                    .border(hairline, borderColor)
                    .padding(horizontal = cellPad),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = value,
                    fontFamily = if (useMono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                    fontSize = fontSp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ExtraColKind.CHECKBOX -> {
            val isYes = value.trim().equals("Y", ignoreCase = true)
            Box(
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .border(hairline, borderColor)
                    .clickable {
                        onStopEdit()
                        onValueChange(if (isYes) "N" else "Y")
                    }
                    .padding(horizontal = cellPad),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isYes) "Y" else if (value.trim().equals("N", ignoreCase = true)) "N" else "",
                    fontFamily = JetBrainsMonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = fontSp,
                    color = if (isYes) extra.validBadgeText else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        ExtraColKind.DROPDOWN -> {
            var menuOpen by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .border(hairline, borderColor)
                    .clickable {
                        onStopEdit()
                        menuOpen = true
                    }
                    .padding(horizontal = cellPad),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = value,
                    fontSize = fontSp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("(Blank)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = {
                            menuOpen = false
                            onValueChange("")
                        }
                    )
                    column.options.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt, fontSize = 12.sp) },
                            onClick = {
                                menuOpen = false
                                onValueChange(opt)
                            }
                        )
                    }
                }
            }
        }

        ExtraColKind.TEXT, ExtraColKind.NUMBER, ExtraColKind.TIME -> {
            if (!isEditing) {
                Box(
                    modifier = Modifier
                        .width(width)
                        .height(height)
                        .border(hairline, borderColor)
                        .clickable { onStartEdit() }
                        .padding(horizontal = cellPad),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = value,
                        fontFamily = if (useMono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                        fontSize = fontSp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = maxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                val requester = remember(cellKey) { FocusRequester() }
                var hadFocus by remember(cellKey) { mutableStateOf(false) }
                LaunchedEffect(cellKey) {
                    try {
                        requester.requestFocus()
                    } catch (_: Exception) {
                        // ignore transient focus issues
                    }
                }
                val kbType = when (column.kind) {
                    ExtraColKind.NUMBER -> KeyboardType.Decimal
                    ExtraColKind.TIME -> KeyboardType.Number
                    else -> KeyboardType.Text
                }
                Box(
                    modifier = Modifier
                        .width(width)
                        .height(height)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary)
                        .padding(horizontal = cellPad),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val safeSel = selection?.let {
                        TextRange(it.start.coerceIn(0, value.length), it.end.coerceIn(0, value.length))
                    } ?: TextRange(value.length)
                    BasicTextField(
                        value = TextFieldValue(text = value, selection = safeSel),
                        onValueChange = { fv ->
                            val filtered = if (column.kind == ExtraColKind.TIME) {
                                fv.text.filter { it.isDigit() }.take(4)
                            } else {
                                fv.text
                            }
                            onSelectionChange?.invoke(
                                TextRange(
                                    fv.selection.start.coerceIn(0, filtered.length),
                                    fv.selection.end.coerceIn(0, filtered.length)
                                )
                            )
                            if (filtered != value) {
                                onValueChange(filtered)
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = if (useMono) JetBrainsMonoFont else MaterialTheme.typography.bodyMedium.fontFamily,
                            fontSize = fontSp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = kbType, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onStopEdit() }),
                        modifier = Modifier
                            .width(width - cellPad * 2)
                            .focusRequester(requester)
                            .onFocusChanged { fs ->
                                if (fs.isFocused) {
                                    hadFocus = true
                                } else if (hadFocus) {
                                    onStopEdit()
                                }
                            }
                    )
                }
            }
        }
    }
}
