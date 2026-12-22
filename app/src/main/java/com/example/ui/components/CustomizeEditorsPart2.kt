package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.RemarksTemplateConfig
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.TextTemplateConfig
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun RemarksTemplatesEditor(
    templates: RemarksTemplateConfig,
    onUpdate: (RemarksTemplateConfig) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.hint_remarks_placeholders),
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        item { TemplateField("TR", templates.tr, "cust_rt_tr") { onUpdate(templates.copy(tr = it)) } }
        item { TemplateField("BD", templates.bd, "cust_rt_bd") { onUpdate(templates.copy(bd = it)) } }
        item { TemplateField("TRBD", templates.trbd, "cust_rt_trbd") { onUpdate(templates.copy(trbd = it)) } }
        item { TemplateField("SD", templates.sd, "cust_rt_sd") { onUpdate(templates.copy(sd = it)) } }
        item { TemplateField("RO", templates.ro, "cust_rt_ro") { onUpdate(templates.copy(ro = it)) } }
        item { TemplateField("OP", templates.op, "cust_rt_op") { onUpdate(templates.copy(op = it)) } }
        item { TemplateField("FR", templates.fr, "cust_rt_fr") { onUpdate(templates.copy(fr = it)) } }
        item {
            TemplateField("TR + BD Merged", templates.trAndBdMerged, "cust_rt_merged") {
                onUpdate(templates.copy(trAndBdMerged = it))
            }
        }
        item {
            TemplateField(stringResource(R.string.label_separator), templates.separator, "cust_rt_sep") {
                onUpdate(templates.copy(separator = it))
            }
        }
    }
}

@Composable
private fun TemplateField(
    label: String,
    value: String,
    tag: String,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}

@Composable
fun TextTemplateEditor(
    template: TextTemplateConfig,
    onUpdate: (TextTemplateConfig) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.hint_text_placeholders),
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        item {
            OutlinedTextField(
                value = template.name,
                onValueChange = { onUpdate(template.copy(name = it)) },
                label = { Text(stringResource(R.string.label_tpl_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_name")
            )
        }
        item {
            OutlinedTextField(
                value = template.headerTemplate,
                onValueChange = { onUpdate(template.copy(headerTemplate = it)) },
                label = { Text(stringResource(R.string.label_tpl_header)) },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_header")
            )
        }
        item {
            OutlinedTextField(
                value = template.itemTemplate,
                onValueChange = { onUpdate(template.copy(itemTemplate = it)) },
                label = { Text(stringResource(R.string.label_tpl_item)) },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_item")
            )
        }
        item {
            OutlinedTextField(
                value = template.itemSeparator,
                onValueChange = { onUpdate(template.copy(itemSeparator = it)) },
                label = { Text(stringResource(R.string.label_tpl_item_sep)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_sep")
            )
        }
        item {
            OutlinedTextField(
                value = template.skipCondition,
                onValueChange = { onUpdate(template.copy(skipCondition = it)) },
                label = { Text(stringResource(R.string.label_tpl_skip)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_skip")
            )
        }
        item {
            OutlinedTextField(
                value = template.footerTemplate,
                onValueChange = { onUpdate(template.copy(footerTemplate = it)) },
                label = { Text(stringResource(R.string.label_tpl_footer)) },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cust_txt_footer")
            )
        }
    }
}

@Composable
fun Report33HeadersEditor(
    headers: List<Report33HeaderConfig>,
    onUpdate: (List<Report33HeaderConfig>) -> Unit
) {
    val extra = LocalToolkitColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp, max = 380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(
            items = headers,
            key = { _, h -> h.id }
        ) { idx, header ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extra.gridBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = header.id,
                            fontFamily = JetBrainsMonoFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = header.label,
                            onValueChange = { newLabel ->
                                val next = headers.toMutableList()
                                next[idx] = header.copy(label = newLabel)
                                onUpdate(next)
                            },
                            singleLine = true,
                            label = { Text(stringResource(R.string.label_col_header), fontSize = 10.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_hdr_label_${header.id}")
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.label_visible),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = header.visible,
                            onCheckedChange = { isVis ->
                                val next = headers.toMutableList()
                                next[idx] = header.copy(visible = isVis)
                                onUpdate(next)
                            },
                            modifier = Modifier.testTag("cust_hdr_vis_${header.id}")
                        )
                    }
                }
            }
        }
    }
}
