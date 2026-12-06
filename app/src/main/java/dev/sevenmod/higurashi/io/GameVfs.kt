package dev.sevenmod.higurashi.io

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset

/**
 * A read-only view over one StreamingAssets folder.
 * Keys are lowercase paths relative to StreamingAssets, e.g. "scripts/onikakushi1.txt".
 * Values are either an absolute file path (direct = true) or a document uri string.
 */
class GameVfs(
    private val context: Context,
    val entries: Map<String, String>,
    val direct: Boolean
) {
    companion object {
        val IMAGE_EXT = listOf("png", "jpg", "jpeg", "webp", "bmp")
        val AUDIO_EXT = listOf("ogg", "mp3", "wav", "m4a", "flac")
    }

    /** basename without extension -> key, CGAlt and Update win over the plain folders. */
    private val byBase: Map<String, String> = run {
        val m = HashMap<String, String>(entries.size)
        for ((k, _) in entries) {
            val slash = k.lastIndexOf('/')
            val file = if (slash >= 0) k.substring(slash + 1) else k
            val dot = file.lastIndexOf('.')
            val base = if (dot > 0) file.substring(0, dot) else file
            val existing = m[base]
            if (existing == null || priority(k) > priority(existing)) m[base] = k
        }
        m
    }

    private fun priority(key: String): Int = when {
        key.startsWith("cgalt/") -> 3
        key.startsWith("update/") -> 3
        key.startsWith("cg/") -> 2
        else -> 1
    }

    fun has(key: String) = entries.containsKey(key)

    fun open(key: String): InputStream? {
        val loc = entries[key] ?: return null
        return try {
            if (direct) File(loc).inputStream()
            else context.contentResolver.openInputStream(Uri.parse(loc))
        } catch (t: Throwable) {
            null
        }
    }

    fun uriOf(key: String): Uri? {
        val loc = entries[key] ?: return null
        return if (direct) Uri.fromFile(File(loc)) else Uri.parse(loc)
    }

    fun pathOf(key: String): String? = if (direct) entries[key] else null

    fun readText(key: String): String? {
        val bytes = open(key)?.use { it.readBytes() } ?: return null
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8.removePrefix("\uFEFF")
        return try {
            String(bytes, Charset.forName("Shift_JIS"))
        } catch (t: Throwable) {
            utf8
        }
    }

    // ---- lookups ---------------------------------------------------------

    fun findScript(name: String): String? {
        val n = name.lowercase().removeSuffix(".txt")
        val candidates = listOf("update/$n.txt", "scripts/$n.txt", "$n.txt", "update/$n.utf", "scripts/$n.utf")
        candidates.firstOrNull { entries.containsKey(it) }?.let { return it }
        val base = byBase[n] ?: return null
        return if (base.endsWith(".txt") || base.endsWith(".utf")) base else null
    }

    fun listScripts(): List<String> =
        entries.keys.asSequence()
            .filter { (it.startsWith("scripts/") || it.startsWith("update/")) && it.endsWith(".txt") }
            .map { it.substringAfterLast('/').removeSuffix(".txt") }
            .distinct()
            .sorted()
            .toList()

    fun findImage(name: String): String? {
        val n = name.lowercase().replace('\\', '/').trim('/')
        for (root in listOf("cgalt/", "cg/", "")) {
            for (ext in IMAGE_EXT) {
                val k = "$root$n.$ext"
                if (entries.containsKey(k)) return k
            }
        }
        val base = n.substringAfterLast('/')
        val hit = byBase[base] ?: return null
        return if (IMAGE_EXT.any { hit.endsWith(".$it") }) hit else null
    }

    fun findAudio(kind: String, name: String): String? {
        val n = name.lowercase().replace('\\', '/').trim('/')
        val roots = when (kind) {
            "bgm" -> listOf("bgm/", "update/bgm/", "")
            "se" -> listOf("se/", "sound/", "update/se/", "")
            else -> listOf("voice/", "voices/", "update/voice/", "")
        }
        for (root in roots) {
            for (ext in AUDIO_EXT) {
                val k = "$root$n.$ext"
                if (entries.containsKey(k)) return k
            }
        }
        val base = n.substringAfterLast('/')
        val hit = byBase[base] ?: return null
        return if (AUDIO_EXT.any { hit.endsWith(".$it") }) hit else null
    }

    /** Something usable as a library cover. */
    fun coverKey(): String? {
        val keys = entries.keys
        val wanted = listOf("title", "logo", "menu", "bg_", "background/")
        for (w in wanted) {
            val hit = keys.firstOrNull { k ->
                k.contains(w) && IMAGE_EXT.any { k.endsWith(".$it") } &&
                    (k.startsWith("cgalt/") || k.startsWith("cg/"))
            }
            if (hit != null) return hit
        }
        return keys.firstOrNull { k -> k.startsWith("cg") && IMAGE_EXT.any { k.endsWith(".$it") } }
    }
}
