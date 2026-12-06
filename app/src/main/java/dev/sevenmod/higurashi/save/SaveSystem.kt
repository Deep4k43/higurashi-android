package dev.sevenmod.higurashi.save

import dev.sevenmod.higurashi.data.BacklogLine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SavedFrame(val script: String, val ip: Int)

@Serializable
data class SavedSprite(val layer: Int, val name: String, val x: Float)

@Serializable
data class SaveSnapshot(
    val gameId: String,
    val script: String,
    val frames: List<SavedFrame>,
    val globals: Map<String, Int>,
    val bg: String,
    val sprites: List<SavedSprite>,
    val speaker: String,
    val text: String,
    val backlog: List<BacklogLine>,
    val savedAt: Long,
    val playTimeMs: Long
)

class SaveSystem(private val dir: File) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun slotFile(gameId: String, slot: String): File = File(dir, "$gameId.$slot.json")

    fun write(gameId: String, slot: String, snap: SaveSnapshot): Boolean = try {
        slotFile(gameId, slot).writeText(json.encodeToString(snap))
        true
    } catch (t: Throwable) {
        false
    }

    fun read(gameId: String, slot: String): SaveSnapshot? = try {
        val f = slotFile(gameId, slot)
        if (!f.exists()) null else json.decodeFromString<SaveSnapshot>(f.readText())
    } catch (t: Throwable) {
        null
    }

    fun exists(gameId: String, slot: String) = slotFile(gameId, slot).exists()

    fun slots(gameId: String): List<Pair<String, SaveSnapshot?>> =
        listOf("quick", "1", "2", "3", "4").map { it to read(gameId, it) }
}
