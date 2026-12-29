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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CustomizeFixTarget
import com.example.core.engine.HealthIssue
import com.example.core.engine.HealthSeverity
import com.example.core.engine.ValidationFeedback
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors

@Composable
fun LivePreviewFeedbackCard(
    feedback: ValidationFeedback,
    title: String = "Live Preview",
    modifier: Modifier = Modifier
) {
    val extra = LocalToolkitColors.current
    val hasErrors = feedback.errors.isNotEmpty() || !feedback.isSuccess
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (hasErrors) extra.errorRowBg.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (hasErrors) MaterialTheme.colorScheme.error else extra.gridBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (hasErrors) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (hasErrors) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else extra.validBadgeBg
                ) {
                    Text(
                        text = if (hasErrors) "${feedback.errors.size.coerceAtLeast(1)} Error" else "Sahi hai",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasErrors) MaterialTheme.colorScheme.error else extra.validBadgeText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (feedback.previewText.isNotBlank()) {
                UniversalMonospaceBox(
                    text = feedback.previewText,
                    minHeight = 28.dp,
                    maxHeight = 200.dp,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    borderColor = extra.gridBorder.copy(alpha = 0.65f),
                    cornerRadius = 6.dp
                )
            }
            if (feedback.errors.isNotEmpty()) {
                UniversalScrollBox(
                    maxHeight = 140.dp,
                    enableVertical = true,
                    enableHorizontal = true,
                    selectable = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        feedback.errors.forEach { err ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(13.dp)
                                )
                                Text(
                                    text = err,
                                    fontSize = 10.5.sp,
                                    softWrap = false,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HealthInspectorTab(
    issues: List<HealthIssue>,
    onJumpToFix: (CustomizeFixTarget) -> Unit
) {
    val extra = LocalToolkitColors.current
    val errorCount = issues.count { it.severity == HealthSeverity.ERROR }
    val warningCount = issues.count { it.severity == HealthSeverity.WARNING }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (issues.isEmpty()) extra.validBadgeBg else if (errorCount > 0) extra.errorRowBg else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (issues.isEmpty()) extra.validBadgeText.copy(alpha = 0.4f)
                else if (errorCount > 0) MaterialTheme.colorScheme.error
                else extra.jackBusBadgeText
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (issues.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                    contentDescription = null,
                    tint = if (issues.isEmpty()) extra.validBadgeText else if (errorCount > 0) MaterialTheme.colorScheme.error else extra.jackBusBadgeText,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (issues.isEmpty()) "App Health: Sab theek hai!" else "Health Check: ${issues.size} samasya mili",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (issues.isEmpty()) {
                            "Koi broken token, galat regex, unknown placeholder ya missing link nahi mila."
                        } else {
                            "$errorCount Error · $warningCount Warning — neeche har error ki wajah aur \"Theek karein\" button hai."
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (issues.isNotEmpty()) {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 80.dp),
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(issues, key = { it.id }) { issue ->
                    val isErr = issue.severity == HealthSeverity.ERROR
                    val accent = if (isErr) MaterialTheme.colorScheme.error else extra.jackBusBadgeText
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isErr) extra.errorRowBg.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("health_issue_${issue.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accent.copy(alpha = 0.14f),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = "${if (isErr) "ERROR" else "WARN"} · ${issue.category}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Button(
                                    onClick = { onJumpToFix(issue.fixTarget) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .testTag("health_fix_${issue.id}")
                                ) {
                                    Text(
                                        if (issue.fixTarget == CustomizeFixTarget.MANUAL_INPUTS) "Value bharein" else "Theek karein",
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Error: ${issue.title}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Karan (Cause): ${issue.reason}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (issue.solution.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = extra.validBadgeBg.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Solution (Upay): ${issue.solution}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = extra.validBadgeText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
