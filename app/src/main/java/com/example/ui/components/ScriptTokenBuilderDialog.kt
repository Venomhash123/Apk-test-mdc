package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.core.engine.ComboSeverity
import com.example.core.engine.PythonMiniScriptEngine
import com.example.core.engine.PythonSyntaxChecker
import com.example.core.engine.TokenCombinationValidator
import com.example.core.engine.TokenEvalContext
import com.example.core.model.CustomTokenConfig
import com.example.core.model.ScriptTokenSpec
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalToolkitColors
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScriptTokenBuilderDialog(
    existingToken: CustomTokenConfig?,
    allTokens: List<CustomTokenConfig>,
    tokenContext: TokenEvalContext?,
    onDismiss: () -> Unit,
    onSave: (CustomTokenConfig) -> String?
) {
    val extra = LocalToolkitColors.current
    val initSpec = existingToken?.scriptSpec ?: ScriptTokenSpec(
        code = "out = []\nfor r in register:\n    if r[\"tripSe\"] != \"\":\n        out.append(f\"CB-{r['regCbNo']} {r['feederName']}: {r['tripSe']}-{r['tripTak']} ({r['tripDur']})\")\nreturn \"\\n\".join(out)",
        selectedSources = listOf("register"),
        maxSteps = PythonMiniScriptEngine.DEFAULT_MAX_STEPS
    )

    var keyText by remember { mutableStateOf(existingToken?.key.orEmpty()) }
    var descText by remember { mutableStateOf(existingToken?.description.orEmpty()) }
    var paramsRaw by remember { mutableStateOf(initSpec.params.joinToString(", ")) }
    var codeField by remember {
        mutableStateOf(TextFieldValue(initSpec.code, TextRange(initSpec.code.length)))
    }
    val codeText = codeField.text
    var maxStepsText by remember { mutableStateOf(initSpec.maxSteps.toString()) }
    var selectedSources by remember {
        mutableStateOf(initSpec.selectedSources.ifEmpty { listOf("register") })
    }
    var testArgsRaw by remember {
        mutableStateOf(initSpec.testArgs.joinToString(" | "))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedParams = remember(paramsRaw) {
        paramsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
    var liveDiagnostics by remember {
        mutableStateOf<List<PythonSyntaxChecker.Diagnostic>>(emptyList())
    }
    LaunchedEffect(codeText, selectedSources, parsedParams) {
        if (codeText.isBlank()) {
            liveDiagnostics = emptyList()
            return@LaunchedEffect
        }
        delay(80L)
        liveDiagnostics = withContext(Dispatchers.Default) {
            PythonSyntaxChecker.check(codeText, selectedSources, parsedParams)
        }
    }
    val liveSyntaxError = remember(liveDiagnostics) {
        liveDiagnostics
            .firstOrNull { it.severity == PythonSyntaxChecker.Severity.ERROR }
            ?.let { "Line ${it.line}: ${it.message}" }
    }
    val liveErrorCount = liveDiagnostics.count { it.severity == PythonSyntaxChecker.Severity.ERROR }
    val liveWarnCount = liveDiagnostics.count { it.severity == PythonSyntaxChecker.Severity.WARNING }
    val liveFirstWarning = remember(liveDiagnostics) {
        liveDiagnostics.firstOrNull { it.severity == PythonSyntaxChecker.Severity.WARNING }?.let {
            "Line ${it.line}: ${it.message}"
        }
    }
    val parsedTestArgs = remember(testArgsRaw) {
        if (testArgsRaw.isEmpty()) emptyList()
        else testArgsRaw.split("|").map { it.trim() }
    }
    val parsedMaxSteps = remember(maxStepsText) {
        PythonMiniScriptEngine.clampMaxSteps(
            maxStepsText.trim().toIntOrNull() ?: PythonMiniScriptEngine.DEFAULT_MAX_STEPS
        )
    }
    val liveSpec = remember(codeText, parsedParams, selectedSources, parsedMaxSteps, parsedTestArgs) {
        ScriptTokenSpec(
            code = codeText,
            params = parsedParams,
            selectedSources = selectedSources,
            maxSteps = parsedMaxSteps,
            testArgs = parsedTestArgs
        )
    }
    val liveScriptCandidate = remember(existingToken?.id, keyText, descText, liveSpec) {
        CustomTokenConfig(
            id = existingToken?.id ?: "script_preview",
            key = keyText.trim().removePrefix("{").removeSuffix("}"),
            value = "",
            description = descText.trim(),
            scriptSpec = liveSpec
        )
    }
    val scriptComboIssues = remember(liveScriptCandidate, allTokens, tokenContext) {
        TokenCombinationValidator.validate(
            candidate = liveScriptCandidate,
            existingTokens = allTokens,
            context = tokenContext,
            allowEmptyKeyHint = true
        )
    }
    val allTokensByKey = remember(allTokens) { allTokens.associateBy { it.key.lowercase() } }
    var preview by remember {
        mutableStateOf(
            PythonMiniScriptEngine.RunResult(ok = true, output = "", error = "", stepsUsed = 0)
        )
    }
    var showLoadingPopup by remember { mutableStateOf(false) }
    var isCalculating by remember { mutableStateOf(false) }
    var sourcePreviews by remember { mutableStateOf<List<PythonMiniScriptEngine.DataSourcePreview>>(emptyList()) }

    LaunchedEffect(liveSpec, tokenContext, allTokensByKey, keyText) {
        delay(220L)
        isCalculating = true
        val spinnerJob = launch {
            delay(150L)
            if (isCalculating) showLoadingPopup = true
        }
        try {
            val result = withContext(Dispatchers.Default) {
                PythonMiniScriptEngine.evaluate(
                    spec = liveSpec,
                    context = tokenContext,
                    allTokensByKey = allTokensByKey,
                    callArgs = if (parsedParams.isNotEmpty()) parsedTestArgs else null,
                    selfKeyLower = keyText.trim().lowercase().takeIf { it.isNotEmpty() }
                )
            }
            preview = result
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            preview = PythonMiniScriptEngine.RunResult(
                ok = false,
                output = "",
                error = e.message ?: "Script error"
            )
        } finally {
            spinnerJob.cancel()
            isCalculating = false
            showLoadingPopup = false
        }
    }

    LaunchedEffect(selectedSources, tokenContext, allTokens) {
        try {
            val built = withContext(Dispatchers.Default) {
                selectedSources.map { src ->
                    PythonMiniScriptEngine.buildDataSourcePreview(src, tokenContext, allTokens)
                }
            }
            sourcePreviews = built
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            sourcePreviews = emptyList()
        }
    }

    if (showLoadingPopup) {
        ScriptLoadingDialog(
            title = "Script calculate ho rahi hai...",
            subtitle = "Python-style token output generate ho raha hai."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (existingToken == null) "Python-Style Script Token" else "Edit Script Token: {${existingToken.key}}",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            val dialogVScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawScrollIndicators(vScroll = dialogVScroll)
                    .verticalScroll(dialogVScroll),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live output preview
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (preview.ok) MaterialTheme.colorScheme.surfaceContainerHigh else extra.errorRowBg,
                    border = BorderStroke(
                        1.dp,
                        if (preview.ok) extra.gridBorder else MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (preview.ok) "Aaj ka Live Output" else "Script Error",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (preview.ok) extra.validBadgeText else MaterialTheme.colorScheme.error
                            )
                            if (preview.ok) {
                                Text(
                                    text = "${preview.stepsUsed} / $parsedMaxSteps steps",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        UniversalMonospaceBox(
                            text = if (preview.ok) preview.output.ifEmpty { "(khali output)" } else preview.error,
                            minHeight = 36.dp,
                            maxHeight = 160.dp,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            textColor = if (preview.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            borderColor = null,
                            cornerRadius = 6.dp,
                            modifier = Modifier.testTag("script_preview_scroll_box")
                        )
                        if (!preview.ok && preview.error.isNotBlank()) {
                            Text(
                                text = "Kaise theek karein: ${TokenCombinationValidator.scriptRuntimeFixHint(preview.error)}",
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (scriptComboIssues.isNotEmpty()) {
                    TokenComboIssuesCard(issues = scriptComboIssues)
                }

                // Key + Description
                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it; errorMsg = null },
                    label = { Text("Token naam (letters, digits, _)") },
                    prefix = { Text("{", fontFamily = JetBrainsMonoFont) },
                    suffix = {
                        Text(
                            if (parsedParams.isNotEmpty()) "(${parsedParams.joinToString(", ")})}" else "}",
                            fontFamily = JetBrainsMonoFont
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("script_token_key_input")
                )

                OutlinedTextField(
                    value = descText,
                    onValueChange = { descText = it },
                    label = { Text("Short note / description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Optional Function Parameters + Max Steps
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = paramsRaw,
                        onValueChange = { paramsRaw = it },
                        label = { Text("Parameters (optional)") },
                        placeholder = { Text("khali = simple, ya x, y", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("script_token_params_input")
                    )
                    OutlinedTextField(
                        value = maxStepsText,
                        onValueChange = { maxStepsText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Max steps") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("script_token_max_steps_input")
                    )
                }

                if (parsedParams.isNotEmpty()) {
                    OutlinedTextField(
                        value = testArgsRaw,
                        onValueChange = { testArgsRaw = it },
                        label = { Text("Test inputs (${parsedParams.joinToString(" | ")})") },
                        placeholder = { Text("e.g. 40 mva t/f 1 | TR", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Call anywhere: {${keyText.trim().ifBlank { "fn" }}(${parsedParams.joinToString(", ")})}",
                        fontSize = 10.5.sp,
                        fontFamily = JetBrainsMonoFont,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Multi Data Source chips
                Text(
                    text = "Data Sources chunein (multi-select — chip naam = Python variable):",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PythonMiniScriptEngine.SOURCE_NAMES.forEach { (pyName, label) ->
                        val isSel = pyName in selectedSources
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                selectedSources = if (isSel) {
                                    selectedSources - pyName
                                } else {
                                    selectedSources + pyName
                                }
                            },
                            label = {
                                Text(
                                    text = "$pyName ($label)",
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFont
                                )
                            },
                            modifier = Modifier.testTag("script_src_chip_$pyName")
                        )
                    }
                }

                // Complete list/dict shape returned by EACH selected data source
                sourcePreviews.forEach { sp ->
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
                            val isEmptySrc = sp.countLabel == "0"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${sp.sourceName} =",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFont,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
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
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isEmptySrc) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            DataSourceValueTabs(
                                sourcePreview = sp,
                                tagPrefix = "inline",
                                maxHeightDp = 260
                            )
                        }
                    }
                }

                // Quick keyword chips
                Text(
                    text = "Quick Insert:",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "if " to "if",
                        "elif " to "elif",
                        "else:\n    " to "else",
                        "for r in register:\n    " to "for",
                        "while " to "while",
                        "def helper(x):\n    return x" to "def",
                        "return " to "return",
                        " and " to "and",
                        " or " to "or",
                        " in " to "in",
                        "time_diff(se, tak)" to "time_diff",
                        "re_find(\"\\\\d+\", s)" to "re_find"
                    ).forEach { (ins, lbl) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                codeField = PythonEditorUtils.insertSmartKeyword(codeField, ins)
                                errorMsg = null
                            },
                            label = { Text(lbl, fontSize = 10.sp, fontFamily = JetBrainsMonoFont) }
                        )
                    }
                }

                // Python Code Editor (syntax highlight + line numbers + auto-indent + Fix Indent)
                Text(
                    text = "Python-Style Code (return value = token output):",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val autoCompleteKeys = remember(sourcePreviews) {
                    sourcePreviews.flatMap { it.keys }.distinct()
                }
                val autoCompleteSources = remember(sourcePreviews) {
                    sourcePreviews.map { it.sourceName }.distinct()
                }
                PythonCodeEditor(
                    value = codeField,
                    onValueChange = { codeField = it; errorMsg = null },
                    syntaxError = liveSyntaxError,
                    syntaxWarning = liveFirstWarning,
                    autoCompleteKeys = autoCompleteKeys,
                    autoCompleteSources = autoCompleteSources,
                    sourcePreviews = sourcePreviews,
                    editorTitle = keyText.trim().removePrefix("{").removeSuffix("}").ifEmpty { "Python" },
                    livePreview = preview,
                    liveMaxSteps = parsedMaxSteps,
                    isPreviewLoading = isCalculating,
                    modifier = Modifier.fillMaxWidth()
                )

                if (liveDiagnostics.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (liveErrorCount > 0) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (liveErrorCount > 0) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("python_diagnostics_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Syntax Check: $liveErrorCount error(s), $liveWarnCount warning(s) · Tap karke jump karein",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (liveErrorCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                            UniversalScrollBox(
                                maxHeight = 190.dp,
                                enableVertical = true,
                                enableHorizontal = true,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    liveDiagnostics.take(50).forEach { d ->
                                        val isErr = d.severity == PythonSyntaxChecker.Severity.ERROR
                                        val tagLabel = if (isErr) "ERR" else "WARN"
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(1.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val linesArr = codeText.split("\n")
                                                    val targetLineIdx = (d.line - 1).coerceIn(0, (linesArr.size - 1).coerceAtLeast(0))
                                                    var offset = 0
                                                    for (li in 0 until targetLineIdx) {
                                                        offset += linesArr[li].length + 1
                                                    }
                                                    val colOffset = (d.column - 1).coerceIn(0, linesArr.getOrNull(targetLineIdx)?.length ?: 0)
                                                    val pos = (offset + colOffset).coerceIn(0, codeText.length)
                                                    codeField = codeField.copy(selection = TextRange(pos), composition = null)
                                                }
                                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                                .testTag("python_diag_item_${d.line}_${d.column}")
                                        ) {
                                            Text(
                                                text = "[$tagLabel · Line ${d.line}, Col ${d.column}] ${d.message}",
                                                fontFamily = JetBrainsMonoFont,
                                                fontSize = 9.5.sp,
                                                softWrap = false,
                                                color = if (isErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (d.hint.isNotBlank()) {
                                                Text(
                                                    text = "  Hint: ${d.hint}",
                                                    fontSize = 9.sp,
                                                    softWrap = false,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    if (liveDiagnostics.size > 50) {
                                        Text(
                                            text = "+${liveDiagnostics.size - 50} more diagnostics...",
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (codeText.isNotBlank()) {
                    Text(
                        text = "✓ Syntax OK (0 errors, 0 warnings)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = extra.validBadgeText,
                        modifier = Modifier.testTag("python_diagnostics_ok")
                    )
                }

                Text(
                    text = "Safety: maxSteps=$parsedMaxSteps (100–200000) infinite while/loop rokta hai. Sheets read-only hain, import/file/net band hai.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                errorMsg?.let { err ->
                    Text(text = err, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanKey = keyText.trim().removePrefix("{").removeSuffix("}")
                    val token = CustomTokenConfig(
                        id = existingToken?.id ?: "script-${UUID.randomUUID().toString().take(8)}",
                        key = cleanKey,
                        value = "",
                        description = descText.trim(),
                        spec = null,
                        manualSpec = null,
                        conditionalSpec = null,
                        scriptSpec = liveSpec
                    )
                    val saveIssues = TokenCombinationValidator.validate(
                        candidate = token,
                        existingTokens = allTokens,
                        context = tokenContext,
                        allowEmptyKeyHint = false
                    )
                    val comboErr = TokenCombinationValidator.firstBlockingErrorText(saveIssues)
                    if (comboErr != null) {
                        errorMsg = comboErr
                        return@Button
                    }
                    val saveErr = onSave(token)
                    if (saveErr != null) {
                        errorMsg = saveErr
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("script_token_save_btn")
            ) {
                Text("Save Script Token")
            }
        }
    )
}
