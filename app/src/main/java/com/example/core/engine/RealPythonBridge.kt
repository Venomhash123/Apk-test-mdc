package com.example.core.engine

import android.content.Context
import android.os.Build
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * Bridge to Real CPython 3.11 (`app/src/main/python/toolkit_runner.py`).
 *
 * - On Android devices / emulators: runs embedded CPython 3.11 in-process via Chaquopy.
 * - On host JVM / Robolectric unit tests: runs the exact same `toolkit_runner.py`
 *   through a persistent local `python3` (CPython 3.11) worker process.
 */
internal object RealPythonBridge {

    private val execLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var chaquopyInitError: String? = null

    @Volatile
    private var workerProcess: Process? = null
    private var workerIn: BufferedWriter? = null
    private var workerOut: BufferedReader? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!isHostJvmOrRobolectric()) {
            ensureChaquopyModule()
        }
    }

    private fun isHostJvmOrRobolectric(): Boolean {
        val vmName = try {
            System.getProperty("java.vm.name").orEmpty()
        } catch (_: Throwable) {
            ""
        }
        if (!vmName.contains("Dalvik", ignoreCase = true) && !vmName.contains("ART", ignoreCase = true)) {
            return true
        }
        val fp = try {
            Build.FINGERPRINT.orEmpty()
        } catch (_: Throwable) {
            ""
        }
        return fp.equals("robolectric", ignoreCase = true)
    }

    private fun ensureChaquopyModule(): PyObject? {
        val ctx = appContext ?: return null
        return try {
            if (!Python.isStarted()) {
                Python.start(AndroidPlatform(ctx))
            }
            Python.getInstance().getModule("toolkit_runner")
        } catch (t: Throwable) {
            chaquopyInitError = t.message ?: t::class.java.simpleName
            null
        }
    }

    fun checkSyntax(
        code: String,
        selectedSources: List<String>,
        params: List<String>
    ): List<PythonSyntaxChecker.Diagnostic> {
        val payloadObj = JsonVal.Obj(
            linkedMapOf(
                "op" to JsonVal.Str("check"),
                "code" to JsonVal.Str(code),
                "selectedSources" to JsonVal.Arr(selectedSources.mapTo(ArrayList()) { JsonVal.Str(it) }),
                "params" to JsonVal.Arr(params.mapTo(ArrayList()) { JsonVal.Str(it) })
            )
        )
        val payloadJson = PureJson.stringify(payloadObj)
        val rawJson = callCheck(payloadJson)
        val parsed = PureJson.parse(rawJson).asArr() ?: return emptyList()
        return parsed.items.mapNotNull { item ->
            val obj = item.asObj()?.entries ?: return@mapNotNull null
            val line = (obj["line"]?.asInt() ?: 1).coerceAtLeast(1)
            val col = (obj["column"]?.asInt() ?: 1).coerceAtLeast(1)
            val sevStr = obj["severity"]?.asStr().orEmpty()
            val sev = if (sevStr.equals("WARNING", ignoreCase = true)) {
                PythonSyntaxChecker.Severity.WARNING
            } else {
                PythonSyntaxChecker.Severity.ERROR
            }
            val msg = obj["message"]?.asStr().orEmpty()
            val hint = obj["hint"]?.asStr().orEmpty()
            PythonSyntaxChecker.Diagnostic(
                line = line,
                column = col,
                severity = sev,
                message = msg,
                hint = hint
            )
        }
    }

    data class PythonExecOutcome(
        val runResult: PythonMiniScriptEngine.RunResult,
        val typedValueJson: JsonVal? = null
    )

    fun runScript(
        code: String,
        maxSteps: Int,
        params: List<String>,
        args: List<String>,
        sourcesJson: JsonVal.Obj
    ): PythonExecOutcome {
        val payloadObj = JsonVal.Obj(
            linkedMapOf(
                "op" to JsonVal.Str("run"),
                "code" to JsonVal.Str(code),
                "maxSteps" to JsonVal.Num(maxSteps.toString()),
                "params" to JsonVal.Arr(params.mapTo(ArrayList()) { JsonVal.Str(it) }),
                "args" to JsonVal.Arr(args.mapTo(ArrayList()) { JsonVal.Str(it) }),
                "sources" to sourcesJson
            )
        )
        val payloadJson = PureJson.stringify(payloadObj)
        val rawJson = callRun(payloadJson)
        val obj = PureJson.parse(rawJson).asObj()?.entries
            ?: return PythonExecOutcome(
                PythonMiniScriptEngine.RunResult(ok = false, output = "", error = "Invalid Python runner response")
            )
        val ok = obj["ok"]?.asBool() ?: false
        val output = obj["output"]?.asStr().orEmpty()
        val error = obj["error"]?.asStr().orEmpty()
        val stepsUsed = obj["stepsUsed"]?.asInt() ?: 0
        val typedVal = obj["typedValue"]
        return PythonExecOutcome(
            runResult = PythonMiniScriptEngine.RunResult(
                ok = ok,
                output = output,
                error = error,
                stepsUsed = stepsUsed
            ),
            typedValueJson = typedVal
        )
    }

    private fun callCheck(payloadJson: String): String {
        synchronized(execLock) {
            if (!isHostJvmOrRobolectric()) {
                val mod = ensureChaquopyModule()
                if (mod != null) {
                    return mod.callAttr("check_code_json", payloadJson).toString()
                }
                val errMsg = chaquopyInitError ?: "Python runtime initialized nahi hua"
                val fallback = JsonVal.Arr(
                    arrayListOf(
                        JsonVal.Obj(
                            linkedMapOf(
                                "line" to JsonVal.Num("1"),
                                "column" to JsonVal.Num("1"),
                                "severity" to JsonVal.Str("ERROR"),
                                "message" to JsonVal.Str("Python 3.11 runtime error: $errMsg"),
                                "hint" to JsonVal.Str("App restart karke dubara try karein.")
                            )
                        )
                    )
                )
                return PureJson.stringify(fallback)
            }
            val resp = callJvmWorker(payloadJson)
            val root = PureJson.parse(resp).asObj()?.entries
            val err = root?.get("error")?.asStr()
            if (!err.isNullOrBlank()) {
                throw IllegalStateException(err)
            }
            val resArr = root?.get("result") ?: JsonVal.Arr(arrayListOf())
            return PureJson.stringify(resArr)
        }
    }

    private fun callRun(payloadJson: String): String {
        synchronized(execLock) {
            if (!isHostJvmOrRobolectric()) {
                val mod = ensureChaquopyModule()
                if (mod != null) {
                    return mod.callAttr("run_script_json", payloadJson).toString()
                }
                val errMsg = chaquopyInitError ?: "Python runtime initialized nahi hua"
                return PureJson.stringify(
                    JsonVal.Obj(
                        linkedMapOf(
                            "ok" to JsonVal.Bool(false),
                            "output" to JsonVal.Str(""),
                            "error" to JsonVal.Str("Python 3.11 runtime error: $errMsg"),
                            "stepsUsed" to JsonVal.Num("0")
                        )
                    )
                )
            }
            val resp = callJvmWorker(payloadJson)
            val root = PureJson.parse(resp).asObj()?.entries
            val err = root?.get("error")?.asStr()
            if (!err.isNullOrBlank()) {
                return PureJson.stringify(
                    JsonVal.Obj(
                        linkedMapOf(
                            "ok" to JsonVal.Bool(false),
                            "output" to JsonVal.Str(""),
                            "error" to JsonVal.Str(err),
                            "stepsUsed" to JsonVal.Num("0")
                        )
                    )
                )
            }
            val resObj = root?.get("result") ?: JsonVal.Obj(linkedMapOf())
            return PureJson.stringify(resObj)
        }
    }

    private fun findRunnerScriptFile(): File {
        val candidates = listOf(
            File("src/main/python/toolkit_runner.py"),
            File("app/src/main/python/toolkit_runner.py"),
            File("../app/src/main/python/toolkit_runner.py")
        )
        return candidates.firstOrNull { it.isFile }
            ?: throw IllegalStateException(
                "Could not locate app/src/main/python/toolkit_runner.py from ${File(".").absolutePath}"
            )
    }

    private fun ensureJvmWorkerStarted() {
        val existing = workerProcess
        if (existing != null && existing.isAlive && workerIn != null && workerOut != null) {
            return
        }
        destroyWorker()
        val scriptFile = findRunnerScriptFile()
        val pythonBin = if (File("/usr/bin/python3").canExecute()) "/usr/bin/python3" else "python3"
        val pb = ProcessBuilder(pythonBin, "-u", scriptFile.absolutePath, "--worker")
        pb.redirectErrorStream(false)
        val proc = pb.start()
        workerProcess = proc
        workerIn = BufferedWriter(OutputStreamWriter(proc.outputStream, StandardCharsets.UTF_8))
        workerOut = BufferedReader(InputStreamReader(proc.inputStream, StandardCharsets.UTF_8))
    }

    private fun destroyWorker() {
        try {
            workerIn?.close()
        } catch (_: Throwable) {
        }
        try {
            workerOut?.close()
        } catch (_: Throwable) {
        }
        try {
            workerProcess?.destroyForcibly()
        } catch (_: Throwable) {
        }
        workerProcess = null
        workerIn = null
        workerOut = null
    }

    private fun callJvmWorker(requestLine: String): String {
        val sanitized = requestLine.replace("\n", " ").replace("\r", " ")
        repeat(2) { attempt ->
            try {
                ensureJvmWorkerStarted()
                val writer = workerIn ?: throw IllegalStateException("Worker writer missing")
                val reader = workerOut ?: throw IllegalStateException("Worker reader missing")
                writer.write(sanitized)
                writer.newLine()
                writer.flush()
                val resp = reader.readLine()
                if (resp != null) return resp
            } catch (e: Throwable) {
                destroyWorker()
                if (attempt == 1) throw e
            }
        }
        throw IllegalStateException("Python worker did not respond")
    }
}
