package com.kubrobe.kubrocards.data

import android.content.Context
import com.kubrobe.kubrocards.BuildConfig
import com.kubrobe.kubrocards.core.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true; explicitNulls = false }

/** The phone's copy of your cards and progress: one JSON file, so the widget works offline. */
class Store private constructor(context: Context) {
    private val file = File(context.filesDir, "kubro_state.json")
    private val prefs = context.getSharedPreferences("kubro_settings", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state

    private fun load(): AppState = runCatching {
        if (file.exists()) AppJson.decodeFromString<AppState>(file.readText()) else AppState()
    }.getOrElse { AppState() }

    suspend fun update(change: (AppState) -> AppState): AppState = mutex.withLock {
        val next = change(_state.value)
        if (next != _state.value) {
            withContext(Dispatchers.IO) {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(AppJson.encodeToString(AppState.serializer(), next))
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            }
            _state.value = next
        }
        next
    }

    // ---------- settings: the sync link and app key ----------
    var syncUrl: String
        get() = prefs.getString("url", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.SYNC_URL
        set(v) = prefs.edit().putString("url", v.trim()).apply()
    var appKey: String
        get() = prefs.getString("key", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.APP_KEY
        set(v) = prefs.edit().putString("key", v.trim()).apply()
    val isSetUp: Boolean get() = syncUrl.startsWith("https://") && appKey.isNotBlank()

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store =
            instance ?: synchronized(this) { instance ?: Store(context.applicationContext).also { instance = it } }
    }
}
