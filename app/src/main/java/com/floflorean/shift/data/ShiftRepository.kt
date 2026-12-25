package com.floflorean.shift.data

import android.content.Context
import com.floflorean.shift.domain.FormatCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic Mutex-guarded JSON repository for Shift presets, history, and preferences.
 */
class ShiftRepository(context: Context) {

    private val appContext = context.applicationContext
    private val stateFile = File(appContext.filesDir, "shift_state.json")
    private val writeMutex = Mutex()

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun load(): ShiftState = withContext(Dispatchers.IO) {
        if (!stateFile.exists()) {
            val initial = ShiftState(presets = FormatCatalog.defaultPresets())
            saveInternal(initial)
            return@withContext initial
        }
        val parsed = runCatching {
            json.decodeFromString<ShiftState>(stateFile.readText(Charsets.UTF_8))
        }.getOrNull()

        if (parsed == null) {
            val fallback = ShiftState(presets = FormatCatalog.defaultPresets())
            saveInternal(fallback)
            fallback
        } else if (parsed.presets.isEmpty()) {
            parsed.copy(presets = FormatCatalog.defaultPresets())
        } else {
            parsed
        }
    }

    suspend fun save(state: ShiftState) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            saveInternal(state)
        }
    }

    private fun saveInternal(state: ShiftState) {
        val payload = json.encodeToString(state)
        val tmp = File(stateFile.parentFile, "${stateFile.name}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(stateFile)) {
            stateFile.writeText(payload, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
