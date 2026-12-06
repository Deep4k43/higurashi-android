package dev.sevenmod.higurashi.io

import android.content.Context
import dev.sevenmod.higurashi.data.AppSettings
import dev.sevenmod.higurashi.data.GameEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class LibraryStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("higurashi", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val indexDir = File(context.filesDir, "index").apply { mkdirs() }
    val saveDir = File(context.filesDir, "saves").apply { mkdirs() }

    fun loadGames(): List<GameEntry> {
        val raw = prefs.getString("games", null) ?: return emptyList()
        return try {
            json.decodeFromString<List<GameEntry>>(raw)
        } catch (t: Throwable) {
            emptyList()
        }
    }

    fun saveGames(games: List<GameEntry>) {
        prefs.edit().putString("games", json.encodeToString(games)).apply()
    }

    fun loadSettings(): AppSettings {
        val raw = prefs.getString("settings", null) ?: return AppSettings()
        return try {
            json.decodeFromString<AppSettings>(raw)
        } catch (t: Throwable) {
            AppSettings()
        }
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit().putString("settings", json.encodeToString(s)).apply()
    }

    fun writeIndex(id: String, entries: Map<String, String>) {
        File(indexDir, "$id.tsv").bufferedWriter().use { w ->
            for ((k, v) in entries) {
                w.write(k); w.write("\t"); w.write(v); w.write("\n")
            }
        }
    }

    fun readIndex(id: String): Map<String, String>? {
        val f = File(indexDir, "$id.tsv")
        if (!f.exists()) return null
        val map = LinkedHashMap<String, String>()
        f.forEachLine { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) map[line.substring(0, tab)] = line.substring(tab + 1)
        }
        return map
    }

    fun deleteIndex(id: String) {
        File(indexDir, "$id.tsv").delete()
        saveDir.listFiles()?.filter { it.name.startsWith("$id.") }?.forEach { it.delete() }
    }
}
