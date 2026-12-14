package com.wusper.floatpet.data

import android.content.Context
import com.wusper.floatpet.model.LogicLogEntry
import com.wusper.floatpet.model.LogicRule
import com.wusper.floatpet.model.LogicVariable
import com.wusper.floatpet.model.MediaRecord
import com.wusper.floatpet.model.MediaRecordSource
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.PetConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class FloatRepository(private val context: Context) {

    private val stateFile: File get() = File(context.filesDir, "wusper_float_state.json")

    private val _pets = MutableStateFlow<List<PetConfig>>(emptyList())
    val pets: StateFlow<List<PetConfig>> = _pets.asStateFlow()

    private val _rules = MutableStateFlow<List<LogicRule>>(emptyList())
    val rules: StateFlow<List<LogicRule>> = _rules.asStateFlow()

    private val _variables = MutableStateFlow<List<LogicVariable>>(emptyList())
    val variables: StateFlow<List<LogicVariable>> = _variables.asStateFlow()

    private val _records = MutableStateFlow<List<MediaRecord>>(emptyList())
    val records: StateFlow<List<MediaRecord>> = _records.asStateFlow()

    private val _darkTheme = MutableStateFlow(false)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _logs = MutableStateFlow<List<LogicLogEntry>>(emptyList())
    val logs: StateFlow<List<LogicLogEntry>> = _logs.asStateFlow()

    private val _foregroundPackage = MutableStateFlow("")
    val foregroundPackage: StateFlow<String> = _foregroundPackage.asStateFlow()

    init {
        loadFromDisk()
    }

    @Synchronized
    private fun loadFromDisk() {
        if (!stateFile.exists()) return
        try {
            val root = JSONObject(stateFile.readText(Charsets.UTF_8))
            _darkTheme.value = root.optBoolean("darkTheme", false)

            val petsList = mutableListOf<PetConfig>()
            root.optJSONArray("pets")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { petsList.add(PetConfig.fromJson(it)) }
                }
            }
            _pets.value = petsList

            val rulesList = mutableListOf<LogicRule>()
            root.optJSONArray("rules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { rulesList.add(LogicRule.fromJson(it)) }
                }
            }
            _rules.value = rulesList

            val varsList = mutableListOf<LogicVariable>()
            root.optJSONArray("variables")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { varsList.add(LogicVariable.fromJson(it)) }
                }
            }
            _variables.value = varsList

            val recList = mutableListOf<MediaRecord>()
            root.optJSONArray("records")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let {
                        val rec = MediaRecord.fromJson(it)
                        if (rec.path.isNotBlank() && File(rec.path).exists()) {
                            recList.add(rec)
                        }
                    }
                }
            }
            _records.value = recList.take(MAX_RECORDS)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    private fun saveToDisk() {
        try {
            val root = JSONObject().apply {
                put("darkTheme", _darkTheme.value)
                put("pets", JSONArray().apply { _pets.value.forEach { put(it.toJson()) } })
                put("rules", JSONArray().apply { _rules.value.forEach { put(it.toJson()) } })
                put("variables", JSONArray().apply { _variables.value.forEach { put(it.toJson()) } })
                put("records", JSONArray().apply { _records.value.forEach { put(it.toJson()) } })
            }
            val tmp = File(context.filesDir, "wusper_float_state.json.tmp")
            tmp.writeText(root.toString(2), Charsets.UTF_8)
            tmp.renameTo(stateFile)
        } catch (_: Exception) {
        }
    }

    fun setDarkTheme(dark: Boolean) {
        _darkTheme.value = dark
        saveToDisk()
    }

    fun upsertPet(pet: PetConfig) {
        _pets.update { list ->
            val idx = list.indexOfFirst { it.id == pet.id }
            if (idx >= 0) list.toMutableList().apply { this[idx] = pet }
            else list + pet
        }
        saveToDisk()
    }

    fun updatePet(petId: String, transform: (PetConfig) -> PetConfig) {
        _pets.update { list ->
            list.map { if (it.id == petId) transform(it) else it }
        }
        saveToDisk()
    }

    fun deletePet(petId: String) {
        val target = _pets.value.firstOrNull { it.id == petId }
        _pets.update { it.filterNot { p -> p.id == petId } }
        saveToDisk()
        if (target != null) {
            deleteFileIfUnreferenced(target.mediaPath)
        }
    }

    fun getPet(petId: String): PetConfig? = _pets.value.firstOrNull { it.id == petId }

    /**
     * Records a media or cutout item (newest first) and automatically deletes oldest
     * items exceeding MAX_RECORDS (100), cleaning up orphaned local files.
     */
    fun addMediaRecord(
        path: String,
        mediaType: MediaType,
        source: MediaRecordSource,
        title: String? = null,
    ) {
        if (path.isBlank()) return
        val label = title?.takeIf { it.isNotBlank() }
            ?: if (source == MediaRecordSource.CUTOUT) "摳圖" else mediaType.label
        val entry = MediaRecord(
            title = label,
            path = path,
            mediaType = mediaType,
            source = source,
        )
        var evicted: List<MediaRecord> = emptyList()
        _records.update { current ->
            val deduped = current.filterNot { it.path == path }
            val combined = listOf(entry) + deduped
            if (combined.size > MAX_RECORDS) {
                evicted = combined.drop(MAX_RECORDS)
                combined.take(MAX_RECORDS)
            } else {
                combined
            }
        }
        saveToDisk()
        evicted.forEach { deleteFileIfUnreferenced(it.path) }
    }

    fun deleteMediaRecord(recordId: String) {
        val target = _records.value.firstOrNull { it.id == recordId }
        _records.update { it.filterNot { r -> r.id == recordId } }
        saveToDisk()
        if (target != null) {
            deleteFileIfUnreferenced(target.path)
        }
    }

    fun clearRecords() {
        val old = _records.value
        _records.value = emptyList()
        saveToDisk()
        old.forEach { deleteFileIfUnreferenced(it.path) }
    }

    private fun deleteFileIfUnreferenced(path: String) {
        if (path.isBlank()) return
        if (!path.startsWith(context.filesDir.absolutePath)) return
        val usedByPet = _pets.value.any { it.mediaPath == path }
        val usedByRecord = _records.value.any { it.path == path }
        if (!usedByPet && !usedByRecord) {
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
    }

    fun upsertRule(rule: LogicRule) {
        _rules.update { list ->
            val idx = list.indexOfFirst { it.id == rule.id }
            if (idx >= 0) list.toMutableList().apply { this[idx] = rule }
            else list + rule
        }
        saveToDisk()
    }

    fun deleteRule(ruleId: String) {
        _rules.update { it.filterNot { r -> r.id == ruleId } }
        saveToDisk()
    }

    fun upsertVariable(variable: LogicVariable) {
        _variables.update { list ->
            val idx = list.indexOfFirst { it.id == variable.id || it.name == variable.name }
            if (idx >= 0) list.toMutableList().apply { this[idx] = variable }
            else list + variable
        }
        saveToDisk()
    }

    fun setVariableValueByName(name: String, newValue: String) {
        val existing = _variables.value.firstOrNull { it.name == name }
        if (existing != null) {
            upsertVariable(existing.copy(value = newValue))
        } else {
            upsertVariable(LogicVariable(name = name, value = newValue))
        }
    }

    fun deleteVariable(variableId: String) {
        _variables.update { it.filterNot { v -> v.id == variableId } }
        saveToDisk()
    }

    fun updateForegroundPackage(pkg: String) {
        _foregroundPackage.value = pkg
    }

    fun appendLog(ruleName: String, summary: String) {
        _logs.update { current ->
            (listOf(LogicLogEntry(ruleName = ruleName, summary = summary)) + current).take(60)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    companion object {
        const val MAX_RECORDS = 100
    }
}
