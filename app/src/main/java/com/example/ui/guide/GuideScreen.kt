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
    val target: CustomizeFixTarget,
    val hasSandbox: Boolean = true
) {
    EVENTS(
        "इवेंट्स (Events)",
        "events event cb se tak flag type side jack bus jb check mode e r date zoom इवेंट ट्रिपिंग ब्रेकडाउन शटडाउन रोस्टिंग जैक बस",
        CustomizeFixTarget.RULES,
        hasSandbox = false
    ),
    FEEDERS(
        "फीडर्स (Feeders)",
        "feeders feeder kv 132 33 11 220 hidein33kv jack bus transformer tf फीडर वोल्टेज जैक बस ट्रांसफार्मर",
        CustomizeFixTarget.EXTRA_COLS,
        hasSandbox = false
    ),
    REPORTS(
        "रिपोर्ट्स (Reports)",
        "reports report register 33kv pdf excel xlsx text whatsapp export रिपोर्ट रजिस्टर एक्सपोर्ट पीडीएफ एक्सेल",
        CustomizeFixTarget.LAYOUT,
        hasSandbox = false
    ),
    INPUTS(
        "इनपुट्स (Inputs)",
        "inputs input manual integer decimal percentage time date regex required unit hint इनपुट मैनुअल संख्या प्रतिशत",
        CustomizeFixTarget.TOKENS,
        hasSandbox = false
    ),
    HEALTH(
        "हेल्थ (Health)",
        "health error warning duplicate cycle broken prefix fix हेल्थ एरर वार्निंग डुप्लीकेट लूप जांच",
        CustomizeFixTarget.HEALTH,
        hasSandbox = false
    ),
    REMARKS(
        "रिमार्क्स (Remarks)",
        "remark custom conditional rule placeholder skip separator trbd merge flagfull sideend रिमार्क नियम प्लेसहोल्डर",
        CustomizeFixTarget.REMARKS
    ),
    UNIVERSAL_REMARKS(
        "यूनिवर्सल रिमार्क्स",
        "132kv 132 33 11 220 universal feeder allremarks kv132remarks kv33remarks otherkvremarks fdremark evremark merge window sort skip prefix यूनिवर्सल रिमार्क मर्ज विंडो",
        CustomizeFixTarget.REMARKS
    ),
    TEXT_TPL(
        "टेक्स्ट टेम्पलेट",
        "text tpl template skip row if operator multi source header item footer replace kv132remarks whatsapp टेक्स्ट टेम्पलेट हेडर फुटर आइटम स्किप",
        CustomizeFixTarget.TEXT_TEMPLATE
    ),
    DROPDOWNS_RULES(
        "ड्रॉपडाउन व नियम",
        "dropdown flag type side rule validation regex error message manual digits hhmm required ड्रॉपडाउन नियम वैलिडेशन",
        CustomizeFixTarget.DROPDOWNS
    ),
    REG_COLS(
        "रजिस्टर कॉलम",
        "register custom column scope per feeder per row sum subtract count format built in usefulsupply raw hhmm dot minutes रजिस्टर कॉलम ओवरराइड फॉर्मेट",
        CustomizeFixTarget.REG_COLS
    ),
    EXTRA_33KV(
        "33kV व Extra Cols",
        "extra column calculated time diff join number checkbox dropdown 33kv header override एक्स्ट्रा कॉलम गणना ओवरराइड",
        CustomizeFixTarget.EXTRA_COLS
    ),
    HIGHLIGHTS(
        "हाइलाइट्स",
        "highlight rule color red amber green blue and or operator count as error register note हाइलाइट रंग लाल पीला हरा नीला",
        CustomizeFixTarget.HIGHLIGHTS
    ),
    TOKENS(
        "टोकन्स (Tokens)",
        "token picked manual input conditional cross tab fallback join scope pick combine remove_line single row all टोकन स्कोप फॉलबैक कस्टम",
        CustomizeFixTarget.TOKENS
    ),
    MY_TABS(
        "माई टैब्स (My Tabs)",
        "custom tab my tab icon button action fill column open tab add delete rows कस्टम टैब माई टैब",
        CustomizeFixTarget.CUSTOM_TABS
    ),
    LAYOUT_BACKUP(
        "हेडर, लेआउट व बैकअप",
        "headers layout pdf excel wrap heading notes totals health zoom backup json history duplicate cycle हेडर लेआउट बैकअप इतिहास शेयर",
        CustomizeFixTarget.LAYOUT
    )
}

private enum class GuideViewMode(val label: String) {
    BOTH("विस्तृत + लाइव"),
    MANUAL("सिर्फ विस्तृत गाइड"),
    SANDBOX("सिर्फ लाइव सैंडबॉक्स")
}

@Composable
fun GuideScreen(
    onOpenCustomize: (CustomizeFixTarget) -> Unit
) {
    val extra = LocalToolkitColors.current
    var selectedCategory by remember { mutableStateOf(GuideCategory.EVENTS) }
    var search by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf(GuideViewMode.BOTH) }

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
        matchingCategories.firstOrNull() ?: GuideCategory.EVENTS
    }

    val showManual = !activeCategory.hasSandbox || viewMode != GuideViewMode.SANDBOX
    val showSandbox = activeCategory.hasSandbox && viewMode != GuideViewMode.MANUAL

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
                        text = "संपूर्ण ऐप गाइड (देवनागरी + लाइव टेस्ट)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "हर टैब, हर बटन, हर चिप, कॉम्बिनेशन और उदाहरण विस्तार में देखें — साथ ही लाइव सैंडबॉक्स से तुरंत आज़माएँ।",
                        fontSize = 10.5.sp,
                        lineHeight = 14.5.sp,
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
            placeholder = { Text("खोजें: इवेंट, फीडर, रिमार्क, टोकन, skip, merge, excel...", fontSize = 12.sp) },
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
                    label = {
                        Text(
                            cat.label,
                            fontSize = 11.sp,
                            fontWeight = if (activeCategory == cat) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    modifier = Modifier.testTag("guide_cat_${cat.name.lowercase()}")
                )
            }
        }

        // View mode toggle when selected tab also has interactive sandboxes
        if (activeCategory.hasSandbox) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GuideViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewMode = mode },
                        label = { Text(mode.label, fontSize = 10.5.sp) },
                        modifier = Modifier.testTag("guide_mode_${mode.name.lowercase()}")
                    )
                }
            }
        }

        // Active guide content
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
                    Text("${activeCategory.label} की सेटिंग खोलें", fontSize = 12.sp)
                }
            }

            if (showManual) {
                item {
                    when (activeCategory) {
                        GuideCategory.EVENTS -> DevanagariEventsManual()
                        GuideCategory.FEEDERS -> DevanagariFeedersManual()
                        GuideCategory.REPORTS -> DevanagariReportsManual()
                        GuideCategory.INPUTS -> DevanagariInputsManual()
                        GuideCategory.HEALTH -> DevanagariHealthManual()
                        GuideCategory.REMARKS -> DevanagariRemarksManual()
                        GuideCategory.UNIVERSAL_REMARKS -> DevanagariUniversalRemarksManual()
                        GuideCategory.TEXT_TPL -> DevanagariTextTplManual()
                        GuideCategory.DROPDOWNS_RULES -> DevanagariDropdownsAndRulesManual()
                        GuideCategory.REG_COLS -> DevanagariRegColsManual()
                        GuideCategory.EXTRA_33KV -> DevanagariExtra33KvManual()
                        GuideCategory.HIGHLIGHTS -> DevanagariHighlightsManual()
                        GuideCategory.TOKENS -> DevanagariTokensManual()
                        GuideCategory.MY_TABS -> DevanagariLayoutMyTabsBackupManual()
                        GuideCategory.LAYOUT_BACKUP -> DevanagariLayoutMyTabsBackupManual()
                    }
                }
            }

            if (showSandbox) {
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
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
