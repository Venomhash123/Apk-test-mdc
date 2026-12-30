package com.example.core.engine

/**
 * Offline Python syntax & semantic diagnostic checker for the Python Token Editor.
 *
 * Uses the embedded Real CPython 3.11 (`ast.parse` + `compile` + AST semantic pass)
 * via [RealPythonBridge] so every real Python syntax error and semantic warning
 * is caught with accurate line and column numbers.
 */
object PythonSyntaxChecker {

    enum class Severity { ERROR, WARNING }

    data class Diagnostic(
        val line: Int,
        val column: Int,
        val severity: Severity,
        val message: String,
        val hint: String = ""
    )

    fun check(
        code: String,
        selectedSources: List<String> = emptyList(),
        params: List<String> = emptyList()
    ): List<Diagnostic> {
        if (code.isBlank()) {
            return listOf(
                Diagnostic(1, 1, Severity.ERROR, "Code empty hai — kam se kam ek expression ya `return ...` likhein.")
            )
        }
        return RealPythonBridge.checkSyntax(code, selectedSources, params)
    }

    fun firstErrorMessage(
        code: String,
        selectedSources: List<String> = emptyList(),
        params: List<String> = emptyList()
    ): String? {
        val err = check(code, selectedSources, params).firstOrNull { it.severity == Severity.ERROR }
        return err?.let { "Line ${it.line}: ${it.message}" }
    }
}
