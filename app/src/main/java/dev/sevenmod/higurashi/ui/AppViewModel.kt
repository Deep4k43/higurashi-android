package dev.sevenmod.higurashi.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.sevenmod.higurashi.data.AppSettings
import dev.sevenmod.higurashi.data.Chapters
import dev.sevenmod.higurashi.data.GameEntry
import dev.sevenmod.higurashi.engine.AudioEngine
import dev.sevenmod.higurashi.engine.ImageCache
import dev.sevenmod.higurashi.engine.VnRuntime
import dev.sevenmod.higurashi.engine.VnState
import dev.sevenmod.higurashi.io.FolderScanner
import dev.sevenmod.higurashi.io.GameVfs
import dev.sevenmod.higurashi.io.LibraryStore
import dev.sevenmod.higurashi.save.SaveSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

enum class Route { Library, Player, Settings }

class Session(
    val game: GameEntry,
    val vfs: GameVfs,
    val images: ImageCache,
    val audio: AudioEngine,
    val state: VnState,
    val runtime: VnRuntime,
    val startedAt: Long = System.currentTimeMillis()
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app
    private val store = LibraryStore(app)
    val saves = SaveSystem(store.saveDir)

    var route by mutableStateOf(Route.Library)
    var games by mutableStateOf(store.loadGames())
        private set
    var settings by mutableStateOf(store.loadSettings())
        private set

    var busy by mutableStateOf(false)
        private set
    var busyText by mutableStateOf("")
    var message by mutableStateOf<String?>(null)

    val covers = mutableStateMapOf<String, ImageBitmap?>()

    var session by mutableStateOf<Session?>(null)
        private set
    private var loopJob: Job? = null

    // ---------------------------------------------------------------- settings

    fun update(block: (AppSettings) -> AppSettings) {
        settings = block(settings)
        store.saveSettings(settings)
        session?.audio?.let {
            it.masterVolume = settings.masterVolume
            it.bgmVolume = settings.bgmVolume
            it.seVolume = settings.seVolume
            it.voiceVolume = settings.voiceVolume
            it.applyVolumes()
        }
        session?.state?.sprites?.values?.forEach { it.scale = settings.spriteZoom }
    }

    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    fun allFilesIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName))

    // ---------------------------------------------------------------- library

    fun addFolder(uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (t: Throwable) {
            // some providers do not allow persisting, the scan still works this session
        }
        busy = true
        busyText = "Scanning folder"
        viewModelScope.launch(Dispatchers.IO) {
            val found = try {
                FolderScanner.scan(ctx, uri) { busyText = it }
            } catch (t: Throwable) {
                emptyList()
            }
            if (found.isEmpty()) {
                withContext(Dispatchers.Main) {
                    busy = false
                    message = "No StreamingAssets folder found there. Pick the folder that holds HigurashiEpXX_Data."
                }
                return@launch
            }
            val added = ArrayList<GameEntry>()
            for (g in found) {
                val scripts = g.entries.keys
                    .filter { (it.startsWith("scripts/") || it.startsWith("update/")) && it.endsWith(".txt") }
                    .map { it.substringAfterLast('/') }
                val def = Chapters.detect(scripts, g.label)
                val id = "g" + abs((uri.toString() + "|" + g.label).hashCode()).toString()
                busyText = "Indexing ${g.label}"
                store.writeIndex(id, g.entries)
                val old = games.firstOrNull { it.id == id }
                added.add(
                    GameEntry(
                        id = id,
                        treeUri = uri.toString(),
                        label = g.label,
                        chapterId = def.id,
                        fileCount = g.entries.size,
                        scriptCount = scripts.size,
                        playTimeMs = old?.playTimeMs ?: 0L,
                        lastPlayed = old?.lastPlayed ?: 0L,
                        lastScript = old?.lastScript ?: "",
                        direct = g.direct
                    )
                )
            }
            val merged = games.filter { e -> added.none { it.id == e.id } } + added
            withContext(Dispatchers.Main) {
                games = merged.sortedBy { it.chapterId }
                store.saveGames(games)
                busy = false
                message = "Added ${added.size} chapter folder(s)"
                added.forEach { covers.remove(it.id) }
            }
        }
    }

    fun removeGame(entry: GameEntry) {
        games = games.filter { it.id != entry.id }
        store.saveGames(games)
        store.deleteIndex(entry.id)
        covers.remove(entry.id)
    }

    fun ensureCover(entry: GameEntry) {
        if (covers.containsKey(entry.id)) return
        covers[entry.id] = null
        viewModelScope.launch(Dispatchers.IO) {
            val idx = store.readIndex(entry.id) ?: return@launch
            val vfs = GameVfs(ctx, idx, entry.direct)
            val key = vfs.coverKey() ?: return@launch
            val bmp = ImageCache(vfs, 8 * 1024 * 1024).thumbByKey(key, 8)
            withContext(Dispatchers.Main) { covers[entry.id] = bmp }
        }
    }

    fun hasAnySave(entry: GameEntry): Boolean =
        listOf("quick", "1", "2", "3", "4").any { saves.exists(entry.id, it) }

    // ---------------------------------------------------------------- play

    fun openGame(entry: GameEntry, slot: String? = null) {
        busy = true
        busyText = "Loading ${entry.label}"
        viewModelScope.launch {
            val idx = withContext(Dispatchers.IO) { store.readIndex(entry.id) }
            if (idx == null || idx.isEmpty()) {
                busy = false
                message = "Index missing. Remove the entry and add the folder again."
                return@launch
            }
            val vfs = GameVfs(ctx, idx, entry.direct)
            val images = ImageCache(vfs)
            val audio = AudioEngine(ctx, vfs, viewModelScope).also {
                it.masterVolume = settings.masterVolume
                it.bgmVolume = settings.bgmVolume
                it.seVolume = settings.seVolume
                it.voiceVolume = settings.voiceVolume
            }
            val state = VnState()
            val runtime = VnRuntime(
                vfs = vfs,
                state = state,
                audio = audio,
                images = images,
                scope = viewModelScope,
                settingsProvider = { settings },
                onFinished = { onStoryEnded() }
            )
            val s = Session(entry, vfs, images, audio, state, runtime)
            session = s

            val snap = if (slot != null) saves.read(entry.id, slot) else null
            withContext(Dispatchers.Default) {
                if (snap != null) runtime.restore(snap)
                else runtime.start(VnRuntime.entryScript(vfs, entry.chapter))
            }
            if (snap == null && state.currentScript.isEmpty()) {
                busy = false
                session = null
                message = "No readable scripts in ${entry.label}"
                return@launch
            }
            busy = false
            route = Route.Player
            startLoop()
        }
    }

    private fun startLoop() {
        val s = session ?: return
        loopJob?.cancel()
        loopJob = viewModelScope.launch(Dispatchers.Main.immediate) { s.runtime.run() }
    }

    private fun onStoryEnded() {
        message = "Chapter finished"
        exitToLibrary(markFinished = true)
    }

    fun quickSave(slot: String = "quick") {
        val s = session ?: return
        val elapsed = System.currentTimeMillis() - s.startedAt
        val ok = saves.write(s.game.id, slot, s.runtime.snapshot(s.game.id, s.game.playTimeMs + elapsed))
        message = if (ok) "Saved to slot $slot" else "Save failed"
    }

    fun loadSlot(slot: String) {
        val s = session ?: return
        val snap = saves.read(s.game.id, slot) ?: run { message = "Slot $slot is empty"; return }
        viewModelScope.launch {
            loopJob?.cancel()
            loopJob = null
            s.audio.releaseAll()
            withContext(Dispatchers.Default) { s.runtime.restore(snap) }
            startLoop()
            message = "Loaded slot $slot"
        }
    }

    fun jumpToScript(name: String) {
        val s = session ?: return
        s.runtime.jumpToScript(name)
        if (loopJob?.isActive != true) startLoop()
        message = "Jumped to $name"
    }

    fun exitToLibrary(markFinished: Boolean = false) {
        val s = session ?: run { route = Route.Library; return }
        loopJob?.cancel()
        loopJob = null
        s.runtime.stop()
        s.audio.releaseAll()
        s.images.clear()
        val elapsed = System.currentTimeMillis() - s.startedAt
        games = games.map {
            if (it.id == s.game.id) it.copy(
                playTimeMs = it.playTimeMs + elapsed,
                lastPlayed = System.currentTimeMillis(),
                lastScript = s.state.currentScript,
                finished = it.finished || markFinished
            ) else it
        }
        store.saveGames(games)
        session = null
        route = Route.Library
    }

    override fun onCleared() {
        super.onCleared()
        session?.audio?.releaseAll()
    }
}
