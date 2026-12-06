package dev.sevenmod.higurashi.data

import kotlinx.serialization.Serializable

@Serializable
data class GameEntry(
    val id: String,
    val treeUri: String,
    val label: String,
    val chapterId: Int,
    val fileCount: Int = 0,
    val scriptCount: Int = 0,
    val playTimeMs: Long = 0L,
    val lastPlayed: Long = 0L,
    val lastScript: String = "",
    val finished: Boolean = false,
    val direct: Boolean = false
) {
    val chapter: ChapterDef get() = Chapters.byId(chapterId)
}

@Serializable
data class AppSettings(
    val english: Boolean = true,
    val textSpeedCps: Int = 45,
    val autoDelayMs: Int = 1400,
    val masterVolume: Float = 1.0f,
    val bgmVolume: Float = 0.65f,
    val seVolume: Float = 0.8f,
    val voiceVolume: Float = 1.0f,
    val scaleMode: String = "fit",
    val spriteZoom: Float = 1.0f,
    val spriteSpread: Float = 1.0f,
    val textBoxOpacity: Float = 0.62f,
    val fontScale: Float = 1.0f,
    val showQuickButton: Boolean = true,
    val keepScreenOn: Boolean = true
)

@Serializable
data class BacklogLine(val speaker: String, val text: String, val voice: String = "")
