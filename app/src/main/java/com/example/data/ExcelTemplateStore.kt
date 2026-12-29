package com.example.data

import android.content.Context
import com.example.core.engine.ColumnMapping
import com.example.core.engine.JsonVal
import com.example.core.engine.PureJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SavedTemplateMeta(
    val fileName: String,
    val selectedSheetName: String,
    val selectedSheetPath: String,
    val savedAt: String
)

/**
 * Local storage for saved 33 kV Excel template (.xlsx) and per-(file + sheet) column mappings.
 */
class ExcelTemplateStore(context: Context) {
    private val appCtx = context.applicationContext
    private val templateFile = File(appCtx.filesDir, "saved_33kv_template.xlsx")
    private val templateMetaFile = File(appCtx.filesDir, "saved_33kv_template_meta.json")
    private val mappingsFile = File(appCtx.filesDir, "excel_column_mappings.json")
    private val tokenMappingsFile = File(appCtx.filesDir, "excel_token_mappings.json")

    suspend fun loadSavedTemplateMeta(): SavedTemplateMeta? = withContext(Dispatchers.IO) {
        if (!templateFile.exists() || !templateMetaFile.exists()) return@withContext null
        try {
            val obj = PureJson.parse(templateMetaFile.readText(Charsets.UTF_8)).asObj() ?: return@withContext null
            val name = obj.entries["fileName"]?.asStr()?.takeIf { it.isNotBlank() } ?: return@withContext null
            SavedTemplateMeta(
                fileName = name,
                selectedSheetName = obj.entries["selectedSheetName"]?.asStr().orEmpty(),
                selectedSheetPath = obj.entries["selectedSheetPath"]?.asStr().orEmpty(),
                savedAt = obj.entries["savedAt"]?.asStr().orEmpty()
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadSavedTemplateBytes(): ByteArray? = withContext(Dispatchers.IO) {
        if (!templateFile.exists()) return@withContext null
        try {
            templateFile.readBytes()
        } catch (_: Exception) {
            null
        }
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        java.io.FileOutputStream(tmp).use { fos ->
            fos.write(bytes)
            fos.flush()
            runCatching { fos.fd.sync() }
        }
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

    suspend fun saveTemplate(
        fileName: String,
        bytes: ByteArray,
        selectedSheetName: String,
        selectedSheetPath: String
    ): SavedTemplateMeta = withContext(Dispatchers.IO) {
        val now = currentIsoTimestamp()
        writeAtomic(templateFile, bytes)
        val metaObj = JsonVal.Obj(linkedMapOf(
            "fileName" to JsonVal.Str(fileName),
            "selectedSheetName" to JsonVal.Str(selectedSheetName),
            "selectedSheetPath" to JsonVal.Str(selectedSheetPath),
            "savedAt" to JsonVal.Str(now)
        ))
        writeAtomic(templateMetaFile, PureJson.stringify(metaObj).toByteArray(Charsets.UTF_8))
        SavedTemplateMeta(fileName, selectedSheetName, selectedSheetPath, now)
    }

    suspend fun clearSavedTemplate() = withContext(Dispatchers.IO) {
        templateFile.delete()
        templateMetaFile.delete()
    }

    private fun mappingKey(fileName: String, sheetName: String): String =
        "${fileName.trim().lowercase()}::${sheetName.trim().lowercase()}"

    suspend fun loadMapping(fileName: String, sheetName: String): ColumnMapping? = withContext(Dispatchers.IO) {
        if (!mappingsFile.exists()) return@withContext null
        try {
            val root = PureJson.parse(mappingsFile.readText(Charsets.UTF_8)).asObj() ?: return@withContext null
            val obj = root.entries[mappingKey(fileName, sheetName)]?.asObj() ?: return@withContext null
            ColumnMapping(
                feederCol = obj.entries["feederCol"]?.asStr().orEmpty(),
                scheduledCol = obj.entries["scheduledCol"]?.asStr().orEmpty(),
                actualSupplyCol = obj.entries["actualSupplyCol"]?.asStr().orEmpty(),
                reasonCol = obj.entries["reasonCol"]?.asStr().orEmpty(),
                remarksCol = obj.entries["remarksCol"]?.asStr().orEmpty(),
                dateCell = obj.entries["dateCell"]?.asStr().orEmpty()
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveMapping(fileName: String, sheetName: String, mapping: ColumnMapping) = withContext(Dispatchers.IO) {
        try {
            val root = if (mappingsFile.exists()) {
                PureJson.parse(mappingsFile.readText(Charsets.UTF_8)).asObj()?.entries ?: LinkedHashMap()
            } else {
                LinkedHashMap()
            }
            val map = LinkedHashMap<String, JsonVal>(root)
            map[mappingKey(fileName, sheetName)] = JsonVal.Obj(linkedMapOf(
                "feederCol" to JsonVal.Str(mapping.feederCol),
                "scheduledCol" to JsonVal.Str(mapping.scheduledCol),
                "actualSupplyCol" to JsonVal.Str(mapping.actualSupplyCol),
                "reasonCol" to JsonVal.Str(mapping.reasonCol),
                "remarksCol" to JsonVal.Str(mapping.remarksCol),
                "dateCell" to JsonVal.Str(mapping.dateCell)
            ))
            writeAtomic(mappingsFile, PureJson.stringify(JsonVal.Obj(map)).toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            // Keep UI responsive
        }
    }

    suspend fun loadTokenMappings(fileName: String, sheetName: String): Map<String, String> = withContext(Dispatchers.IO) {
        if (!tokenMappingsFile.exists()) return@withContext emptyMap()
        try {
            val root = PureJson.parse(tokenMappingsFile.readText(Charsets.UTF_8)).asObj() ?: return@withContext emptyMap()
            val obj = root.entries[mappingKey(fileName, sheetName)]?.asObj() ?: return@withContext emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((k, v) in obj.entries) {
                val str = v.asStr()
                if (!str.isNullOrBlank()) out[k] = str
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun saveTokenMappings(fileName: String, sheetName: String, mappings: Map<String, String>) = withContext(Dispatchers.IO) {
        try {
            val root = if (tokenMappingsFile.exists()) {
                PureJson.parse(tokenMappingsFile.readText(Charsets.UTF_8)).asObj()?.entries ?: LinkedHashMap()
            } else {
                LinkedHashMap()
            }
            val map = LinkedHashMap<String, JsonVal>(root)
            val entryObj = LinkedHashMap<String, JsonVal>()
            for ((cell, expr) in mappings) {
                val cleanCell = cell.trim().uppercase()
                val cleanExpr = expr.trim()
                if (cleanCell.isNotEmpty() && cleanExpr.isNotEmpty()) {
                    entryObj[cleanCell] = JsonVal.Str(cleanExpr)
                }
            }
            map[mappingKey(fileName, sheetName)] = JsonVal.Obj(entryObj)
            writeAtomic(tokenMappingsFile, PureJson.stringify(JsonVal.Obj(map)).toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            // Keep UI responsive
        }
    }
}
