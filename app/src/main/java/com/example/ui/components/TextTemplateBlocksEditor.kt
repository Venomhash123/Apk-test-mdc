package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CustomTabEngine
import com.example.core.engine.ROW_FILTER_OPS
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.rowFilterOpNeedsValue
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.TextBlockType
import com.example.core.model.TextTemplateBlock
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

private val FIXED_META_AND_UNIVERSAL_TOKENS = listOf(
    "allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks",
    "date", "totalRows", "mode", "validCount", "errorCount", "historyCount"
)

@Composable
fun TextTemplateBlockCard(
    index: Int,
    totalCount: Int,
    block: TextTemplateBlock,
    baseSources: List<Pair<String, String>>,
    customTabs: List<CustomTabConfig>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    placeholdersFor: (List<String>, List<CustomTabConfig>) -> List<String>,
    onUpdate: (TextTemplateBlock) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val isSimple = block.isSimple()
    val accentBg = if (isSimple) extra.validBadgeBg.copy(alpha = 0.72f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    val accentText = if (isSimple) extra.validBadgeText else MaterialTheme.colorScheme.primary
    val cardBorder = if (isSimple) extra.validBadgeText.copy(alpha = 0.35f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cust_txt_block_$index")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isSimple) Icons.AutoMirrored.Rounded.Article else Icons.Rounded.Repeat,
                            contentDescription = if (isSimple) "Simple Box" else "Item Box",
                            tint = accentText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isSimple) "Simple Box #${index + 1} · Fixed" else "Item Box #${index + 1} · Auto-Loop",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentText
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onMoveUp,
                    enabled = index > 0,
                    modifier = Modifier.testTag("cust_txt_block_up_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = "Move box ${index + 1} up",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = index < totalCount - 1,
                    modifier = Modifier.testTag("cust_txt_block_down_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = "Move box ${index + 1} down",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    enabled = totalCount > 1,
                    modifier = Modifier.testTag("cust_txt_block_del_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete box ${index + 1}",
                        tint = if (totalCount > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (isSimple) {
                SimpleBoxBody(
                    index = index,
                    block = block,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    onUpdate = onUpdate
                )
            } else {
                ItemBoxBody(
                    index = index,
                    block = block,
                    baseSources = baseSources,
                    customTabs = customTabs,
                    customTokens = customTokens,
                    tokenContext = tokenContext,
                    placeholdersFor = placeholdersFor,
                    onUpdate = onUpdate
                )
            }
        }
    }
}

@Composable
private fun SimpleBoxBody(
    index: Int,
    block: TextTemplateBlock,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    onUpdate: (TextTemplateBlock) -> Unit
) {
    var textField by remember(block.id) {
        mutableStateOf(TextFieldValue(block.text, TextRange(block.text.length)))
    }
    val syncedTextField = syncTextFieldValue(textField, block.text)
    if (syncedTextField !== textField) {
        textField = syncedTextField
    }
    Text(
        text = "1 baar fixed print hota hai (Header, Summary, Notes, Footer). Iterable column/token daalne par ERROR aayega.",
        fontSize = 10.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    OutlinedTextField(
        value = textField,
        onValueChange = { fv ->
            textField = fv
            if (fv.text != block.text) {
                onUpdate(block.copy(text = fv.text))
            }
        },
        label = { Text("Simple Box Text (fixed, no loop)") },
        placeholder = { Text("Example:\n*Date: {date}*\n{allRemarks}\n{my_fixed_token}") },
        minLines = 3,
        maxLines = 12,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cust_txt_simple_text_$index")
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "Fixed meta & universal tokens (cursor par jodein):",
            fontSize = 9.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FIXED_META_AND_UNIVERSAL_TOKENS.forEach { tk ->
                val ref = "{$tk}"
                val isUniversal = tk.endsWith("Remarks")
                FilterChip(
                    selected = isUniversal,
                    onClick = {
                        val inserted = insertTextAtCursor(textField, ref)
                        textField = inserted
                        onUpdate(block.copy(text = inserted.text))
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
    if (tokenContext != null && customTokens.isNotEmpty()) {
        InsertTokenButton(
            tokens = customTokens,
            tokenContext = tokenContext,
            onInsert = { ref ->
                val inserted = insertTextAtCursor(textField, ref)
                textField = inserted
                onUpdate(block.copy(text = inserted.text))
            }
        )
    }
}

@Composable
private fun ItemBoxBody(
    index: Int,
    block: TextTemplateBlock,
    baseSources: List<Pair<String, String>>,
    customTabs: List<CustomTabConfig>,
    customTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    placeholdersFor: (List<String>, List<CustomTabConfig>) -> List<String>,
    onUpdate: (TextTemplateBlock) -> Unit
) {
    val extra = LocalToolkitColors.current
    val allSourceOptions = remember(baseSources, customTabs) {
        baseSources + customTabs.map { tab ->
            "${CustomTabEngine.SOURCE_PREFIX}${tab.id}" to tab.name.ifBlank { tab.id }
        }
    }
    val selectedSources = block.effectiveSources()
    val primaryKey = selectedSources.first()
    val linkedKeys = selectedSources.drop(1)
    val labelByKey = remember(allSourceOptions) {
        allSourceOptions.associate { (k, v) -> k.lowercase() to v }
    }
    val primaryLabel = labelByKey[primaryKey.lowercase()] ?: primaryKey
    val linkedLabels = linkedKeys.map { labelByKey[it.lowercase()] ?: it }
    val tokensList = remember(selectedSources, customTabs) {
        placeholdersFor(selectedSources, customTabs)
    }

    val hasInclude = block.filterField.isNotBlank() && block.filterOp.isNotBlank()
    val hasSkip = block.skipField.isNotBlank() && block.skipOp.isNotBlank()
    val activeFilterCount = (if (hasInclude) 1 else 0) + (if (hasSkip) 1 else 0)
    var showFilters by remember(block.id) { mutableStateOf(activeFilterCount > 0) }

    Text(
        text = "Primary row ki har row par repeat hoga (unique keys: cbNo, regCbNo, evCbNo, fdCbNo). Heading fixed hai.",
        fontSize = 10.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    OutlinedTextField(
        value = block.title,
        onValueChange = { onUpdate(block.copy(title = it)) },
        label = { Text("Heading / Title (optional · fixed, no loop)") },
        placeholder = { Text("e.g. *33 kV Feeders:*") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cust_txt_item_title_$index")
    )

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (linkedLabels.isEmpty()) {
                    "Primary row: $primaryLabel"
                } else {
                    "Primary row: $primaryLabel · Linked: ${linkedLabels.joinToString(", ")}"
                },
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .testTag("cust_txt_item_primary_$index"),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                                onUpdate(block.copy(source = next.first(), sources = next))
                            }
                        },
                        label = { Text(lbl, fontSize = 10.5.sp) }
                    )
                }
            }
            Text(
                text = "Linked sources (CB number se saath jodein):",
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .testTag("cust_txt_item_linked_$index"),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                                onUpdate(block.copy(source = next.first(), sources = next))
                            },
                            label = { Text(lbl, fontSize = 10.5.sp) }
                        )
                    }
            }
        }
    }

    var itemTplField by remember(block.id) {
        mutableStateOf(TextFieldValue(block.itemTemplate, TextRange(block.itemTemplate.length)))
    }
    val syncedItemTplField = syncTextFieldValue(itemTplField, block.itemTemplate)
    if (syncedItemTplField !== itemTplField) {
        itemTplField = syncedItemTplField
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "Available tokens (cursor par Item line me dalein):",
            fontSize = 9.5.sp,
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
                        val inserted = insertTextAtCursor(itemTplField, ref)
                        itemTplField = inserted
                        onUpdate(block.copy(itemTemplate = inserted.text))
                    },
                    label = { Text(ref, fontFamily = JetBrainsMonoFont, fontSize = 9.5.sp) }
                )
            }
        }
    }

    OutlinedTextField(
        value = itemTplField,
        onValueChange = { fv ->
            itemTplField = fv
            if (fv.text != block.itemTemplate) {
                onUpdate(block.copy(itemTemplate = fv.text))
            }
        },
        label = { Text("Item Template (repeats per row)") },
        minLines = 2,
        maxLines = 8,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cust_txt_item_tpl_$index")
    )

    if (tokenContext != null && customTokens.isNotEmpty()) {
        InsertTokenButton(
            tokens = customTokens,
            tokenContext = tokenContext,
            onInsert = { ref ->
                val inserted = insertTextAtCursor(itemTplField, ref)
                itemTplField = inserted
                onUpdate(block.copy(itemTemplate = inserted.text))
            }
        )
    }

    OutlinedTextField(
        value = block.itemSeparator,
        onValueChange = { onUpdate(block.copy(itemSeparator = it)) },
        label = { Text("Item Separator (\\n = nayi line)") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cust_txt_item_sep_$index")
    )

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (activeFilterCount > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            TextButton(
                onClick = { showFilters = !showFilters },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_item_filters_toggle_$index")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FilterList,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (activeFilterCount > 0) {
                        "Include / Skip Filters ($activeFilterCount active)"
                    } else {
                        "Include / Skip Filters (optional)"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (showFilters) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (showFilters) "Hide filters" else "Show filters",
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = showFilters) {
                Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Include filter (sirf matching rows dikhayega):",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = block.filterField,
                        onValueChange = { onUpdate(block.copy(filterField = it)) },
                        label = { Text("Filter field (e.g. kv, fdCbNo, feederName)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cust_txt_item_filter_field_$index")
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ROW_FILTER_OPS.forEach { (opKey, lbl) ->
                            FilterChip(
                                selected = block.filterOp.equals(opKey, ignoreCase = true),
                                onClick = {
                                    val nextOp = if (block.filterOp.equals(opKey, ignoreCase = true)) "" else opKey
                                    onUpdate(block.copy(filterOp = nextOp))
                                },
                                label = { Text(lbl, fontSize = 10.sp) }
                            )
                        }
                    }
                    if (rowFilterOpNeedsValue(block.filterOp)) {
                        OutlinedTextField(
                            value = block.filterValue,
                            onValueChange = { onUpdate(block.copy(filterValue = it)) },
                            label = { Text("Filter value (between: 1800..2359 | list: 72,74)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_txt_item_filter_val_$index")
                        )
                    }

                    Text(
                        text = "Skip row if (matching row hata dega):",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = block.skipField,
                        onValueChange = { onUpdate(block.copy(skipField = it)) },
                        label = { Text("Skip field (e.g. actualSupply, remarks)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cust_txt_item_skip_field_$index")
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ROW_FILTER_OPS.forEach { (opKey, lbl) ->
                            FilterChip(
                                selected = block.skipOp.equals(opKey, ignoreCase = true),
                                onClick = {
                                    val nextOp = if (block.skipOp.equals(opKey, ignoreCase = true)) "" else opKey
                                    onUpdate(block.copy(skipOp = nextOp))
                                },
                                label = { Text(lbl, fontSize = 10.sp) }
                            )
                        }
                    }
                    if (rowFilterOpNeedsValue(block.skipOp)) {
                        OutlinedTextField(
                            value = block.skipValue,
                            onValueChange = { onUpdate(block.copy(skipValue = it)) },
                            label = { Text("Skip value (between: 1800..2359 | list: 72,74)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_txt_item_skip_val_$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TextTemplateAddBoxBar(
    blocks: List<TextTemplateBlock>,
    onAddSimple: () -> Unit,
    onAddItem: () -> Unit
) {
    val extra = LocalToolkitColors.current
    val simpleCount = blocks.count { it.isSimple() }
    val itemCount = blocks.count { it.isItem() }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extra.gridBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Boxes: ${blocks.size} total ($simpleCount Simple · $itemCount Item) — kam se kam 1 box zaroori hai",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAddSimple,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extra.validBadgeText),
                    border = BorderStroke(1.dp, extra.validBadgeText.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cust_txt_add_simple_box")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simple Box", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onAddItem,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cust_txt_add_item_box")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Item Box", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

fun newSimpleBlock(seed: Int): TextTemplateBlock = TextTemplateBlock(
    id = "blk_s_${System.currentTimeMillis()}_$seed",
    type = TextBlockType.SIMPLE.raw,
    text = ""
)

fun newItemBlock(seed: Int): TextTemplateBlock = TextTemplateBlock(
    id = "blk_i_${System.currentTimeMillis()}_$seed",
    type = TextBlockType.ITEM.raw,
    title = "",
    source = "report33",
    sources = listOf("report33"),
    itemTemplate = "{feederDisplay}: {actualSupply}",
    itemSeparator = "\\n"
)
