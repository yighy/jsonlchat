package com.yighy.jsonlchat.monitor

import android.util.AtomicFile
import android.util.Log
import com.yighy.jsonlchat.model.MonitorState
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException

/** Keeps [MonitorState] in a private file. Not thread-safe: [MessageWatcher] serialises access. */
class MonitorStore(file: File) {
    private val file = AtomicFile(file)
    private val json = Json { ignoreUnknownKeys = true }
    private var cached: MonitorState? = null

    fun load(): MonitorState? {
        cached?.let { return it }
        cached = try {
            json.decodeFromString<MonitorState>(file.readFully().decodeToString())
        } catch (e: FileNotFoundException) {
            null
        } catch (e: Exception) {
            Log.w("MonitorStore", "Unreadable state, starting over")
            null
        }
        return cached
    }

    fun save(state: MonitorState) {
        if (state == cached) return
        cached = state
        val out = file.startWrite()
        try {
            out.write(json.encodeToString(MonitorState.serializer(), state).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            Log.e("MonitorStore", "State not saved", e)
            file.failWrite(out)
        }
    }
}
