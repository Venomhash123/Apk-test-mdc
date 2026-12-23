package com.example.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CustomizeFixTarget
import com.example.ui.theme.LocalToolkitColors

enum class GuideCategory(
    val label: String,
    val keywords: String,
    val target: CustomizeFixTarget
) {
    REMARKS("Remarks", "remark custom conditional rule placeholder skip separator trbd merge flagfull sideend", CustomizeFixTarget.REMARKS),
    UNIVERSAL_REMARKS("Universal Remarks", "132kv 132 33 11 220 universal feeder allremarks kv132remarks kv33remarks otherkvremarks fdremark evremark merge window sort skip prefix", CustomizeFixTarget.REMARKS),
    TEXT_TPL("Text Tpl", "text tpl template skip row if operator multi source header item footer replace kv132remarks", CustomizeFixTarget.TEXT_TEMPLATE),
    DROPDOWNS_RULES("Dropdowns & Rules", "dropdown flag type side rule validation regex error message manual digits hhmm required", CustomizeFixTarget.DROPDOWNS),
    REG_COLS("Reg Cols", "register custom column scope per feeder per row sum subtract count format built in", CustomizeFixTarget.REG_COLS),
    EXTRA_33KV("Extra & 33kV Cols", "extra column calculated time diff join number checkbox dropdown 33kv header override", CustomizeFixTarget.EXTRA_COLS),
    HIGHLIGHTS("Highlights", "highlight rule color red amber green blue and or operator count as error register note", CustomizeFixTarget.HIGHLIGHTS),
    MY_TABS("My Tabs", "custom tab my tab icon button action fill column open tab add delete rows", CustomizeFixTarget.CUSTOM_TABS),
    TOKENS("Tokens & Inputs", "token picked manual input conditional cross tab fallback join scope pick combine integer decimal", CustomizeFixTarget.TOKENS),
    LAYOUT_BACKUP("Layout & Backup", "layout pdf excel wrap heading notes totals health zoom backup json history duplicate cycle", CustomizeFixTarget.LAYOUT)
}

@Composable
fun GuideScreen(
    onOpenCustomize: (CustomizeFixTarget) -> Unit
) {
    val extra = LocalToolkitColors.current
    var selectedCategory by remember { mutableStateOf(GuideCategory.REMARKS) }
    var search by remember { mutableStateOf("") }

    val matchingCategories = remember(search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) GuideCategory.entries
        else GuideCategory.entries.filter {
            it.label.lowercase().contains(q) || it.keywords.contains(q)
        }
    }

    val activeCategory = if (selectedCategory in matchingCategories) {
        selectedCategory
    } else {
        matchingCategories.firstOrNull() ?: GuideCategory.REMARKS
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header banner
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, extra.gridBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Interactive Customization Guide",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Har option ko tap karke live example aur real-time asar dekhein (koi data change nahi hoga).",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick search
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            placeholder = { Text("Search: skip, rule, highlight, my tab, register...", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("guide_search_input")
        )

        // Category chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            matchingCategories.forEach { cat ->
                FilterChip(
                    selected = activeCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label, fontSize = 11.sp, fontWeight = if (activeCategory == cat) FontWeight.Bold else FontWeight.Normal) },
                    modifier = Modifier.testTag("guide_cat_${cat.name.lowercase()}")
                )
            }
        }

        // Active live guide content
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Button(
                    onClick = { onOpenCustomize(activeCategory.target) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guide_open_customize_btn")
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${activeCategory.label} setting ko abhi kholo", fontSize = 12.sp)
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (activeCategory) {
                        GuideCategory.REMARKS -> RemarksGuideSection()
                        GuideCategory.UNIVERSAL_REMARKS -> UniversalRemarksGuideSection()
                        GuideCategory.TEXT_TPL -> {
                            TextTplGuideSection()
                            TextTplReplaceAndUniversalCard()
                        }
                        GuideCategory.DROPDOWNS_RULES -> {
                            DropdownsRulesGuideSection()
                            ColumnRulesLiveTesterCard()
                        }
                        GuideCategory.REG_COLS -> RegisterColsGuideSection()
                        GuideCategory.EXTRA_33KV -> ExtraColsGuideSection()
                        GuideCategory.HIGHLIGHTS -> HighlightsGuideSection()
                        GuideCategory.MY_TABS -> MyTabsGuideSection()
                        GuideCategory.TOKENS -> {
                            TokensGuideSection()
                            ManualAndConditionalTokenGuideCard()
                        }
                        GuideCategory.LAYOUT_BACKUP -> {
                            LayoutHealthBackupGuideSection()
                            HealthExcelBackupLiveGuideCards()
                        }
                    }
                }
            }
        }
    }
}
