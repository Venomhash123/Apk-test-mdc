package com.example.data

import android.content.Context
import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.JsonVal
import com.example.core.engine.PureJson
import com.example.core.model.BackupPayload
import com.example.core.model.CustomTabRow
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.HistoryEntry
import com.example.core.model.ToolkitConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class PersistedToolkitState(
    val mode: String = "E",
    val isDarkTheme: Boolean = true,
    val zoomScale: Float = 1.0f,
    val appZoomScale: Float = 1.0f,
    val sheetZoomScale: Float = 1.0f,
    val tabZoomScales: Map<String, Float> = emptyMap(),
    val zoomTarget: String = "APP",
    val events: List<EventRow> = DefaultConfig.createEmptyEvents(12),
    val feeders: List<FeederRow> = DefaultConfig.defaultFeeders(),
    val config: ToolkitConfig = DefaultConfig.create(),
    val history: List<HistoryEntry> = emptyList(),
    val askSaveHistory: Boolean = true,
    val preservedBackupRawJson: String = "{}",
    val report33CustomCells: Map<String, Map<String, String>> = emptyMap(),
    val customTabData: Map<String, List<CustomTabRow>> = emptyMap()
)

fun currentIsoTimestamp(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date())
}

class ToolkitStorage(context: Context) {
    private val stateFile = File(context.applicationContext.filesDir, "toolkit_state_v1.json")
    private val backupFile = File(context.applicationContext.filesDir, "toolkit_state_v1.bak.json")
    private val corruptFile = File(context.applicationContext.filesDir, "toolkit_state_v1.corrupt.json")
    private val tempFile = File(context.applicationContext.filesDir, "toolkit_state_v1.tmp")
    private val ioMutex = Mutex()

    private companion object {
        private const val CURRENT_SCHEMA_VERSION = 2
        private val LEGACY_DEFAULT_TOKEN_IDS = setOf(
            "tok-1798032623819--1863108988",
            "tok-1798032696303-1456230278",
            "tok-1798032763547--1427123633",
            "tok-1798032808928--1427123632",
            "tok-1798032838428--1367094766"
        )
    }

    suspend fun load(): PersistedToolkitState = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (!stateFile.exists() && !backupFile.exists()) {
                return@withLock PersistedToolkitState()
            }
            // 1) Try primary state file
            if (stateFile.exists()) {
                val primaryResult = parseStateFile(stateFile)
                if (primaryResult != null) {
                    val (loaded, needsSave) = primaryResult
                    if (needsSave) saveLocked(loaded)
                    return@withLock loaded
                }
                // Preserve unreadable non-empty primary file so raw user data is never silently lost
                preserveCorruptCopy(stateFile)
            }
            // 2) Fallback to last-known-good backup file
            if (backupFile.exists()) {
                val backupResult = parseStateFile(backupFile)
                if (backupResult != null) {
                    val (loaded, _) = backupResult
                    saveLocked(loaded)
                    return@withLock loaded
                }
            }
            PersistedToolkitState()
        }
    }

    private fun preserveCorruptCopy(file: File) {
        try {
            if (file.exists() && file.length() > 0L) {
                file.copyTo(corruptFile, overwrite = true)
            }
        } catch (_: Exception) {
            // Best-effort safety copy
        }
    }

    private fun parseStateFile(file: File): Pair<PersistedToolkitState, Boolean>? {
        return try {
            val raw = file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            if (raw.isBlank()) return null
            val root = PureJson.parse(raw).asObj() ?: return null
            val zoom = root.entries["zoomScale"]?.let { (it as? JsonVal.Num)?.toFloatOrDefault(1.0f) } ?: 1.0f
            val appZoom = root.entries["appZoomScale"]?.let { (it as? JsonVal.Num)?.toFloatOrDefault(1.0f) } ?: 1.0f
            val sheetZoom = root.entries["sheetZoomScale"]?.let { (it as? JsonVal.Num)?.toFloatOrDefault(zoom) } ?: zoom
            val zoomTarget = root.entries["zoomTarget"]?.asStr()?.uppercase()?.let { if (it == "SHEET") "SHEET" else "APP" } ?: "APP"
            val tabZoomScales = LinkedHashMap<String, Float>()
            root.entries["tabZoomScales"]?.asObj()?.entries?.forEach { (k, v) ->
                val f = (v as? JsonVal.Num)?.toFloatOrDefault(1.0f) ?: return@forEach
                tabZoomScales[k] = f.coerceIn(0.7f, 1.6f)
            }

            // Re-use BackupCodec to parse events, feeders, customization, history, theme, mode, askSaveHistory.
            // Wrap legacy v1 `config` key into `customization` if upgrading from Phase 1/2 saves.
            val normalizedObj = LinkedHashMap<String, JsonVal>(root.entries)
            val savedSchemaVersion = (root.entries["schemaVersion"] as? JsonVal.Num)?.toIntOrDefault(1) ?: 1
            if (!normalizedObj.containsKey("customization") && normalizedObj.containsKey("config")) {
                val legacyConfig = normalizedObj["config"]?.asObj()
                if (legacyConfig != null) {
                    val cust = LinkedHashMap<String, JsonVal>(legacyConfig.entries)
                    val studio = LinkedHashMap<String, JsonVal>()
                    legacyConfig.entries["textTemplate"]?.let {
                        studio["textTemplates"] = JsonVal.Arr(arrayListOf(it))
                    }
                    legacyConfig.entries["report33Headers"]?.let {
                        studio["report33BuiltInHeaders"] = it
                    }
                    legacyConfig.entries["eventsDefaultRows"]?.let { studio["eventsDefaultRows"] = it }
                    legacyConfig.entries["eventsMaxRows"]?.let { studio["eventsMaxRows"] = it }
                    legacyConfig.entries["feedersMaxRows"]?.let { studio["feedersMaxRows"] = it }
                    cust["studio"] = JsonVal.Obj(studio)
                    normalizedObj["customization"] = JsonVal.Obj(cust)
                }
            }

            // Use preserved backup object if previously imported so unknown future/web keys stay intact
            val preservedStr = root.entries["preservedBackupRawJson"]?.asStr()
            val decoded = BackupCodec.importBackup(PureJson.stringify(JsonVal.Obj(normalizedObj))).getOrNull()
                ?: return null

            val payload = decoded.payload
            val cleanedPreserved = if (!preservedStr.isNullOrBlank()) {
                preservedStr
            } else {
                payload.preservedRawJson
            }

            val alreadyClearedDefaults =
                (root.entries["clearedDefaultTokensV1"] as? JsonVal.Bool)?.value == true
            val migratedConfig = if (!alreadyClearedDefaults) {
                val filteredTokens = payload.config.customTokens.filterNot { it.id in LEGACY_DEFAULT_TOKEN_IDS }
                payload.config.copy(customTokens = filteredTokens)
            } else {
                payload.config
            }

            val loaded = PersistedToolkitState(
                mode = payload.mode,
                isDarkTheme = payload.isDarkTheme,
                zoomScale = zoom.coerceIn(0.7f, 1.6f),
                appZoomScale = appZoom.coerceIn(0.7f, 1.6f),
                sheetZoomScale = sheetZoom.coerceIn(0.7f, 1.6f),
                tabZoomScales = tabZoomScales,
                zoomTarget = zoomTarget,
                events = payload.events,
                feeders = payload.feeders,
                config = migratedConfig,
                history = payload.history,
                askSaveHistory = payload.askSaveHistory,
                preservedBackupRawJson = cleanedPreserved,
                report33CustomCells = payload.report33CustomCells,
                customTabData = payload.customTabData
            )
            val needsSave = !alreadyClearedDefaults || savedSchemaVersion < CURRENT_SCHEMA_VERSION
            loaded to needsSave
        } catch (_: Exception) {
            null
        }
    }

    suspend fun save(state: PersistedToolkitState) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            saveLocked(state)
        }
    }

    private fun saveLocked(state: PersistedToolkitState) {
        try {
            val payload = BackupPayload(
                exportedAt = currentIsoTimestamp(),
                date = "",
                mode = state.mode,
                isDarkTheme = state.isDarkTheme,
                events = state.events,
                feeders = state.feeders,
                config = state.config,
                history = state.history,
                askSaveHistory = state.askSaveHistory,
                preservedRawJson = state.preservedBackupRawJson,
                report33CustomCells = state.report33CustomCells,
                customTabData = state.customTabData
            )
            val baseJson = BackupCodec.exportBackup(payload, currentIsoTimestamp())
            val obj = PureJson.parse(baseJson).asObj() ?: return
            obj.entries["schemaVersion"] = JsonVal.Num(CURRENT_SCHEMA_VERSION.toString())
            obj.entries["zoomScale"] = JsonVal.Num(state.sheetZoomScale.toString())
            obj.entries["appZoomScale"] = JsonVal.Num(state.appZoomScale.toString())
            obj.entries["sheetZoomScale"] = JsonVal.Num(state.sheetZoomScale.toString())
            val tabZoomMap = LinkedHashMap<String, JsonVal>()
            state.tabZoomScales.forEach { (k, v) ->
                tabZoomMap[k] = JsonVal.Num(v.coerceIn(0.7f, 1.6f).toString())
            }
            obj.entries["tabZoomScales"] = JsonVal.Obj(tabZoomMap)
            obj.entries["zoomTarget"] = JsonVal.Str(state.zoomTarget)
            obj.entries["preservedBackupRawJson"] = JsonVal.Str(state.preservedBackupRawJson)
            obj.entries["clearedDefaultTokensV1"] = JsonVal.Bool(true)

            val bytes = PureJson.stringify(obj).toByteArray(Charsets.UTF_8)
            // Keep last-known-good copy before replacing primary state file
            if (stateFile.exists() && stateFile.length() > 0L) {
                runCatching {
                    val prevRaw = stateFile.readText(Charsets.UTF_8).removePrefix("\uFEFF")
                    if (PureJson.parse(prevRaw).asObj() != null) {
                        stateFile.copyTo(backupFile, overwrite = true)
                    }
                }
            }
            java.io.FileOutputStream(tempFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tempFile.renameTo(stateFile)) {
                stateFile.writeBytes(bytes)
                tempFile.delete()
            }
        } catch (_: Exception) {
            // Keep UI responsive even if disk write fails temporarily
        }
    }
}
