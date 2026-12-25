package com.transcribestudio.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

class HistoryStore(private val context: Context) {
    private val gson = Gson()
    private val indexFile: File = File(context.filesDir, "history_index.json")
    private val transcriptsDir: File = File(context.filesDir, "transcripts").apply { mkdirs() }

    fun loadAll(): List<LocalTranscript> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<LocalTranscript>>() {}.type
            gson.fromJson<List<LocalTranscript>>(indexFile.readText(Charsets.UTF_8), type)
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun save(item: LocalTranscript): List<LocalTranscript> {
        val current = loadAll().filterNot { it.id == item.id }.toMutableList()
        current.add(0, item)
        persist(current)
        // Also persist a plain .txt copy locally for offline sharing
        runCatching {
            val out = File(transcriptsDir, "${item.id}.txt")
            out.writeText(item.textForDisplay(item.includeTimestamps), Charsets.UTF_8)
        }
        return current
    }

    fun delete(id: String): List<LocalTranscript> {
        val updated = loadAll().filterNot { it.id == id }
        persist(updated)
        runCatching { File(transcriptsDir, "$id.txt").delete() }
        return updated
    }

    fun writeShareableTxt(item: LocalTranscript, showTimestamps: Boolean): File {
        val cacheDir = File(context.cacheDir, "transcripts").apply { mkdirs() }
        val file = File(cacheDir, item.suggestedFileName())
        file.writeText(item.textForDisplay(showTimestamps), Charsets.UTF_8)
        return file
    }

    private fun persist(items: List<LocalTranscript>) {
        val tmp = File(context.filesDir, "history_index.tmp")
        tmp.writeText(gson.toJson(items), Charsets.UTF_8)
        tmp.renameTo(indexFile)
    }
}
