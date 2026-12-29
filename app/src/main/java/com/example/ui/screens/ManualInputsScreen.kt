package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.onFocusChanged
import com.example.ui.components.SheetKeyboardAutoScroller
import com.example.ui.components.rememberSheetBottomClearance
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.ManualTokenValidator
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ManualInputType
import com.example.ui.components.pinchToZoom
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun ManualInputsScreen(
    tokens: List<CustomTokenConfig>,
    onUpdateValue: (tokenId: String, value: String) -> Unit,
    onOpenTokensManager: () -> Unit,
    modifier: Modifier = Modifier,
    sheetZoom: Float = 1f,
    onZoomChange: (Float) -> Unit = {}
) {
    val extra = LocalToolkitColors.current
    val manualTokens = remember(tokens) { tokens.filter { it.manualSpec != null } }
    val invalidCount = remember(manualTokens) {
        manualTokens.count { tok ->
            val spec = tok.manualSpec ?: return@count false
            val eff = tok.value.trim().ifBlank { spec.defaultValue.trim() }
            !ManualTokenValidator.validate(eff, spec).isValid
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pinchToZoom(currentZoom = sheetZoom, onZoomChange = onZoomChange)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = "Manual Inputs",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "Manual Global Inputs",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (manualTokens.isEmpty()) {
                                    "Bahri data ke liye custom manual tokens yahan dikhenge."
                                } else {
                                    "${manualTokens.size} field(s) · " + if (invalidCount > 0) "$invalidCount error" else "Sab valid"
                                },
                                fontSize = 11.sp,
                                color = if (invalidCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenTokensManager,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("manual_inputs_manage_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Manage manual tokens",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Manage", fontSize = 11.sp)
                    }
                }
            }

            if (manualTokens.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Abhi koi Manual Entry Token nahi bana hai",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Aisa data jo is app ke scope ke bahar se aata hai (e.g. Operator naam, Peak load MW, Rainfall, Weather, Grid frequency), uske liye Customize > Tokens me Manual Entry Token banayein. Phir aap unki values yahan kabhi bhi update kar sakte hain.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = onOpenTokensManager,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("manual_inputs_add_empty_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manual Token Banayein", fontSize = 12.sp)
                        }
                    }
                }
            } else {
                val listState = rememberLazyListState()
                var focusedTokenId by remember { mutableStateOf<String?>(null) }
                val bottomClearance = rememberSheetBottomClearance(minFreeScroll = 260.dp)
                val focusedIdx = remember(focusedTokenId, manualTokens) {
                    val fid = focusedTokenId ?: return@remember null
                    manualTokens.indexOfFirst { it.id == fid }.takeIf { it >= 0 }
                }
                SheetKeyboardAutoScroller(listState = listState, activeRowIndex = focusedIdx, rowBuffer = 36.dp)

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = bottomClearance)
                ) {
                    items(manualTokens, key = { it.id }) { token ->
                        ManualTokenInputCard(
                            token = token,
                            onUpdateValue = { onUpdateValue(token.id, it) },
                            onFocusChanged = { focused ->
                                if (focused) focusedTokenId = token.id
                                else if (focusedTokenId == token.id) focusedTokenId = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualTokenInputCard(
    token: CustomTokenConfig,
    onUpdateValue: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    val extra = LocalToolkitColors.current
    val spec = token.manualSpec ?: return
    var userCleared by remember(token.id, spec.defaultValue) { mutableStateOf(false) }
    LaunchedEffect(token.id, spec.defaultValue) {
        if (!userCleared && token.value.isBlank() && spec.defaultValue.isNotBlank()) {
            onUpdateValue(spec.defaultValue)
        }
    }
    val effective = token.value.trim().ifBlank { spec.defaultValue.trim() }
    val validation = remember(effective, spec) { ManualTokenValidator.validate(effective, spec) }
    val title = token.description.ifBlank { token.key }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (!validation.isValid) MaterialTheme.colorScheme.error else extra.gridBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_card_${token.key}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (spec.required) {
                            Text(
                                text = "*",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "{${token.key}}",
                            fontFamily = JetBrainsMonoFont,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = spec.inputType.label,
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (validation.isValid) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                    contentDescription = if (validation.isValid) "Valid" else "Invalid",
                    tint = if (validation.isValid) extra.validBadgeText else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }

            when (spec.inputType) {
                ManualInputType.YES_NO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Yes", "No").forEach { opt ->
                            FilterChip(
                                selected = token.value.equals(opt, ignoreCase = true) ||
                                    (token.value.isBlank() && spec.defaultValue.equals(opt, ignoreCase = true)),
                                onClick = { onUpdateValue(opt) },
                                label = { Text(opt, fontSize = 12.sp) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("manual_yn_${token.key}_$opt")
                            )
                        }
                    }
                }
                ManualInputType.DROPDOWN -> {
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
                    ) {
                        OutlinedTextField(
                            value = token.value.ifBlank { spec.defaultValue },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Select value") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("manual_dd_${token.key}")
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            spec.options.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt) },
                                    onClick = {
                                        onUpdateValue(opt)
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                else -> {
                    val kbType = when (spec.inputType) {
                        ManualInputType.INTEGER, ManualInputType.TIME_HHMM, ManualInputType.DURATION_HHMM -> KeyboardType.Number
                        ManualInputType.DECIMAL, ManualInputType.PERCENTAGE -> KeyboardType.Decimal
                        ManualInputType.PHONE -> KeyboardType.Phone
                        ManualInputType.EMAIL -> KeyboardType.Email
                        else -> KeyboardType.Text
                    }
                    OutlinedTextField(
                        value = token.value,
                        onValueChange = { incoming ->
                            if (incoming.isEmpty() && token.value.isNotEmpty()) {
                                userCleared = true
                            } else if (incoming.isNotEmpty()) {
                                userCleared = false
                            }
                            onUpdateValue(incoming)
                        },
                        singleLine = spec.inputType != ManualInputType.MULTILINE_TEXT,
                        minLines = if (spec.inputType == ManualInputType.MULTILINE_TEXT) 2 else 1,
                        maxLines = if (spec.inputType == ManualInputType.MULTILINE_TEXT) 5 else 1,
                        isError = !validation.isValid,
                        placeholder = {
                            Text(
                                spec.defaultValue.ifBlank { spec.helperHint.ifBlank { spec.inputType.hint } },
                                fontSize = 12.sp
                            )
                        },
                        suffix = spec.unit.takeIf { it.isNotBlank() }?.let { u ->
                            { Text(u, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = kbType),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onFocusChanged(it.isFocused) }
                            .testTag("manual_input_${token.key}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ManualTokenValidator.typeHint(spec),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (spec.defaultValue.isNotBlank() && token.value != spec.defaultValue) {
                    OutlinedButton(
                        onClick = {
                            userCleared = false
                            onUpdateValue(spec.defaultValue)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset", modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Default", fontSize = 10.sp)
                    }
                }
            }

            if (!validation.isValid) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = extra.errorRowBg.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Error: ${validation.error}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                        if (validation.cause.isNotBlank()) {
                            Text(
                                text = "Karan: ${validation.cause}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (validation.solution.isNotBlank()) {
                            Text(
                                text = "Solution: ${validation.solution}",
                                fontSize = 10.sp,
                                color = extra.validBadgeText
                            )
                        }
                    }
                }
            }
        }
    }
}
