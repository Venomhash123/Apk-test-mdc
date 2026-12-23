package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.core.model.BackupPreview
import com.example.core.model.HistoryEntry
import com.example.ui.ToolkitUiState
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun HistoryBackupDialog(
    state: ToolkitUiState,
    onSaveCurrentDate: () -> Unit,
    onLoadHistory: (HistoryEntry) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    onToggleAskSaveHistory: (Boolean) -> Unit,
    onBuildBackupJson: suspend () -> String,
    backupFileName: String,
    onParseBackupJson: suspend (String) -> Result<BackupPreview>,
    onApplyBackup: (BackupPreview) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.dialog_history_backup_title),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            HistoryBackupContent(
                state = state,
                onSaveCurrentDate = onSaveCurrentDate,
                onLoadHistory = onLoadHistory,
                onDeleteHistory = onDeleteHistory,
                onClearAllHistory = onClearAllHistory,
                onToggleAskSaveHistory = onToggleAskSaveHistory,
                onBuildBackupJson = onBuildBackupJson,
                backupFileName = backupFileName,
                onParseBackupJson = onParseBackupJson,
                onApplyBackup = onApplyBackup,
                onActionCompleted = onDismiss
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("history_dialog_close")
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryBackupContent(
    state: ToolkitUiState,
    onSaveCurrentDate: () -> Unit,
    onLoadHistory: (HistoryEntry) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    onToggleAskSaveHistory: (Boolean) -> Unit,
    onBuildBackupJson: suspend () -> String,
    backupFileName: String,
    onParseBackupJson: suspend (String) -> Result<BackupPreview>,
    onApplyBackup: (BackupPreview) -> Unit,
    onActionCompleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extra = LocalToolkitColors.current

    var pendingLoad by remember { mutableStateOf<HistoryEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<HistoryEntry?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<BackupPreview?>(null) }

    val exportedMsg = stringResource(R.string.msg_backup_exported)
    val importedMsg = stringResource(R.string.msg_backup_imported)
    val saveFailedMsg = stringResource(R.string.msg_save_failed)

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val json = onBuildBackupJson()
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: return@withContext false
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                Toast.makeText(
                    context,
                    if (ok) exportedMsg else saveFailedMsg,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun shareBackupJson() {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val json = onBuildBackupJson()
                    val dir = File(context.cacheDir, "backups").apply { mkdirs() }
                    val safeName = backupFileName.trim().ifEmpty { "toolkit-backup.json" }
                        .let { if (it.endsWith(".json", ignoreCase = true)) it else "$it.json" }
                    val file = File(dir, safeName)
                    file.writeText(json, Charsets.UTF_8)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            }
            res.fold(
                onSuccess = { uri ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Full Backup"))
                },
                onFailure = {
                    Toast.makeText(context, saveFailedMsg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    // Use */* so Android 7.0 does not grey out .json files in the system picker
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val rawResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: throw IllegalStateException("File open nahi ho saki.")
                    }
                }
                rawResult.fold(
                    onSuccess = { text ->
                        onParseBackupJson(text).fold(
                            onSuccess = { preview -> pendingImport = preview },
                            onFailure = { err ->
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.msg_backup_failed, err.message ?: "Unknown error"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    },
                    onFailure = { err ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_backup_failed, err.message ?: "Read error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Full Backup Card
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.section_backup),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { exportLauncher.launch(backupFileName) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_export_backup),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { shareBackupJson() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("share_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_share),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("import_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_import_backup),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Ask to save history switch
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.switch_ask_save_history),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = state.askSaveHistory,
                    onCheckedChange = onToggleAskSaveHistory,
                    modifier = Modifier.testTag("ask_save_history_switch")
                )
            }
        }

        item { HorizontalDivider(color = extra.gridBorder) }

        // History Header + Save Current + Clear All
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.section_history, state.history.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (state.history.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearAllConfirm = true },
                            modifier = Modifier.testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.btn_clear_all_history),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        onSaveCurrentDate()
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_history_saved, state.date),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_current_date_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_save_current_date, state.date))
                }
            }
        }

        if (state.history.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            items(
                items = state.history,
                key = { it.id }
            ) { entry ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, extra.gridBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = entry.date,
                                    fontFamily = JetBrainsMonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (entry.mode == "R") extra.validBadgeBg
                                    else MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = entry.mode,
                                        fontFamily = JetBrainsMonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = if (entry.mode == "R") extra.validBadgeText
                                        else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Events: ${entry.eventCount} · Valid: ${entry.validEventCount}",
                                fontFamily = JetBrainsMonoFont,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (entry.savedAt.isNotBlank()) {
                                Text(
                                    text = entry.savedAt.replace("T", " ").removeSuffix("Z").take(16),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }
                        }

                        TextButton(
                            onClick = { pendingLoad = entry },
                            modifier = Modifier.testTag("history_load_${entry.date}")
                        ) {
                            Text(stringResource(R.string.btn_load), fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(
                            onClick = { pendingDelete = entry },
                            modifier = Modifier.testTag("history_delete_${entry.date}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingLoad?.let { entry ->
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_load_history_title),
            message = stringResource(R.string.dialog_load_history_msg, entry.date),
            confirmLabel = stringResource(R.string.btn_load),
            isDestructive = false,
            onConfirm = {
                pendingLoad = null
                onLoadHistory(entry)
                Toast.makeText(
                    context,
                    context.getString(R.string.msg_history_loaded, entry.date),
                    Toast.LENGTH_SHORT
                ).show()
                onActionCompleted()
            },
            onDismiss = { pendingLoad = null }
        )
    }

    pendingDelete?.let { entry ->
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_delete_history_title),
            message = stringResource(R.string.dialog_delete_history_msg, entry.date),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                onDeleteHistory(entry.id)
            },
            onDismiss = { pendingDelete = null }
        )
    }

    if (showClearAllConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_clear_history_title),
            message = stringResource(R.string.dialog_clear_history_msg, state.history.size),
            confirmLabel = stringResource(R.string.btn_clear_all_history),
            isDestructive = true,
            onConfirm = {
                showClearAllConfirm = false
                onClearAllHistory()
            },
            onDismiss = { showClearAllConfirm = false }
        )
    }

    pendingImport?.let { preview ->
        ConfirmActionDialog(
            title = stringResource(R.string.dialog_import_confirm_title),
            message = stringResource(
                R.string.dialog_import_confirm_msg,
                preview.date.ifBlank { "—" },
                preview.mode,
                preview.eventCount,
                preview.feederCount,
                preview.historyCount
            ),
            confirmLabel = stringResource(R.string.action_confirm),
            isDestructive = true,
            onConfirm = {
                pendingImport = null
                onApplyBackup(preview)
                Toast.makeText(context, importedMsg, Toast.LENGTH_SHORT).show()
                onActionCompleted()
            },
            onDismiss = { pendingImport = null }
        )
    }
}
