package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomTokenConfig
import com.example.core.model.FeederRow
import com.example.core.model.TokenStatus
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun TokensEditor(
    tokens: List<CustomTokenConfig>,
    feeders: List<FeederRow>,
    tokenContext: TokenEvalContext,
    onStartScreenPick: (reselectTokenId: String?) -> Unit,
    onSaveToken: (CustomTokenConfig) -> String?,
    onDeleteToken: (String) -> Unit,
    onFindTokenUsages: (String) -> List<String>
) {
    val extra = LocalToolkitColors.current
    val results = remember(tokens, tokenContext) {
        TokenEngine.evaluateAllTokens(tokens, tokenContext)
    }

    var showNewModeChooser by remember { mutableStateOf(false) }
    var editingToken by remember { mutableStateOf<CustomTokenConfig?>(null) }
    var showListBuilder by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<CustomTokenConfig?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Custom Tokens (${tokens.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { showNewModeChooser = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .testTag("add_new_token_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Naya Token", fontSize = 11.5.sp)
            }
        }

        if (tokens.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Abhi koi custom token nahi hai.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "\"+ Naya Token\" daba kar kisi bhi value par tap karke ya list se apna token banayein (bina formula ke).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(tokens, key = { it.id }) { tok ->
                    val eval = results[tok.key.lowercase()]
                    val isBroken = eval?.status == TokenStatus.BROKEN || eval?.status == TokenStatus.CYCLE
                    val isModeE = eval?.status == TokenStatus.MODE_E
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isBroken) extra.errorRowBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (isBroken) MaterialTheme.colorScheme.error else extra.gridBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_card_${tok.key}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "{${tok.key}}",
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBroken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = eval?.displayValue.orEmpty(),
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = when {
                                        isBroken -> MaterialTheme.colorScheme.error
                                        isModeE -> extra.jackBusBadgeText
                                        else -> extra.validBadgeText
                                    }
                                )
                            }
                            Text(
                                text = eval?.sourceLabel ?: tok.description,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (eval != null && eval.reason.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = if (isBroken) MaterialTheme.colorScheme.error else extra.jackBusBadgeText,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = eval.reason,
                                        fontSize = 10.sp,
                                        color = if (isBroken) MaterialTheme.colorScheme.error else extra.jackBusBadgeText
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isBroken) {
                                    OutlinedButton(
                                        onClick = { onStartScreenPick(tok.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .heightIn(min = 30.dp)
                                            .testTag("token_reselect_${tok.key}")
                                    ) {
                                        Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("Dobara chuno", fontSize = 10.5.sp)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { editingToken = tok },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .heightIn(min = 30.dp)
                                        .testTag("token_edit_${tok.key}")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Edit", fontSize = 10.5.sp)
                                }
                                OutlinedButton(
                                    onClick = { deleteCandidate = tok },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .heightIn(min = 30.dp)
                                        .testTag("token_del_${tok.key}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewModeChooser) {
        AlertDialog(
            onDismissRequest = { showNewModeChooser = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Naya Token kaise banayein?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showNewModeChooser = false
                            onStartScreenPick(null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_screen_pick")
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Screen se chuno (Tap karke)")
                    }
                    OutlinedButton(
                        onClick = {
                            showNewModeChooser = false
                            showListBuilder = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_mode_list_build")
                    ) {
                        Icon(Icons.Rounded.FormatListBulleted, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("List se banao")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewModeChooser = false }) { Text("Cancel") }
            }
        )
    }

    if (showListBuilder) {
        TokenCreateDialog(
            feeders = feeders,
            existingTokens = tokens,
            tokenContext = tokenContext,
            onSave = onSaveToken,
            onDismiss = { showListBuilder = false }
        )
    }

    editingToken?.let { tok ->
        TokenCreateDialog(
            feeders = feeders,
            existingTokens = tokens,
            tokenContext = tokenContext,
            initialToken = tok,
            onSave = onSaveToken,
            onDismiss = { editingToken = null }
        )
    }

    deleteCandidate?.let { tok ->
        val usages = onFindTokenUsages(tok.key)
        val msg = if (usages.isEmpty()) {
            "{${tok.key}} token ko delete karein?"
        } else {
            "{${tok.key}} in jagah use ho raha hai: ${usages.joinToString(", ")}. Delete karne par wahan value nahi aayegi. Phir bhi delete karein?"
        }
        ConfirmActionDialog(
            title = "Token delete karein?",
            message = msg,
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteToken(tok.id)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}
