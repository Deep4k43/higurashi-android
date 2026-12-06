package dev.sevenmod.higurashi.io

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

/** One StreamingAssets folder found inside a picked tree. */
data class FoundGame(
    val label: String,
    val entries: Map<String, String>,
    val direct: Boolean
)

object FolderScanner {

    private const val MAX_FILES = 400_000

    /** Turns a tree uri into a real path when we have all-files access, else null. */
    fun directPathFor(context: Context, treeUri: Uri): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (!Environment.isExternalStorageManager()) return null
        val docId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (t: Throwable) {
            return null
        }
        val parts = docId.split(":", limit = 2)
        if (parts.size != 2) return null
        val base = when (parts[0]) {
            "primary" -> Environment.getExternalStorageDirectory().absolutePath
            else -> "/storage/${parts[0]}"
        }
        val f = File(base, parts[1])
        return if (f.isDirectory) f.absolutePath else null
    }

    fun scan(context: Context, treeUri: Uri, progress: (String) -> Unit): List<FoundGame> {
        val direct = directPathFor(context, treeUri)
        val flat = LinkedHashMap<String, String>()
        val rootLabel: String
        if (direct != null) {
            rootLabel = File(direct).name
            scanFiles(File(direct), "", flat, progress)
        } else {
            rootLabel = treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/') ?: "Games"
            scanSaf(context, treeUri, flat, progress)
        }
        return group(flat, rootLabel, direct != null)
    }

    private fun scanFiles(dir: File, rel: String, out: MutableMap<String, String>, progress: (String) -> Unit) {
        if (out.size > MAX_FILES) return
        val children = dir.listFiles() ?: return
        for (c in children) {
            if (out.size > MAX_FILES) return
            val name = c.name
            if (name.startsWith(".")) continue
            val childRel = if (rel.isEmpty()) name else "$rel/$name"
            if (c.isDirectory) {
                if (name.equals("Android", true) && rel.isEmpty()) continue
                scanFiles(c, childRel, out, progress)
            } else {
                out[childRel.lowercase()] = c.absolutePath
                if (out.size % 2000 == 0) progress("Indexing ${out.size} files")
            }
        }
    }

    private fun scanSaf(context: Context, treeUri: Uri, out: MutableMap<String, String>, progress: (String) -> Unit) {
        val resolver = context.contentResolver
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(DocumentsContract.getTreeDocumentId(treeUri) to "")
        while (queue.isNotEmpty()) {
            if (out.size > MAX_FILES) return
            val (docId, rel) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2) ?: ""
                        if (name.startsWith(".")) continue
                        val childRel = if (rel.isEmpty()) name else "$rel/$name"
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(id to childRel)
                        } else {
                            out[childRel.lowercase()] =
                                DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString()
                            if (out.size % 500 == 0) progress("Indexing ${out.size} files")
                        }
                    }
                }
            } catch (t: Throwable) {
                // unreadable subtree, keep going
            }
        }
    }

    /** Splits one flat index into one entry map per StreamingAssets folder. */
    private fun group(flat: Map<String, String>, rootLabel: String, direct: Boolean): List<FoundGame> {
        val marker = "streamingassets/"
        val buckets = LinkedHashMap<String, LinkedHashMap<String, String>>()
        for ((k, v) in flat) {
            val idx = k.indexOf(marker)
            if (idx < 0) continue
            val prefix = k.substring(0, idx)
            val sub = k.substring(idx + marker.length)
            if (sub.isEmpty()) continue
            buckets.getOrPut(prefix) { LinkedHashMap() }[sub] = v
        }
        if (buckets.isEmpty()) {
            // The user may have picked a StreamingAssets folder directly.
            val looksLikeGame = flat.keys.any { it.startsWith("scripts/") || it.startsWith("update/") }
            if (looksLikeGame) return listOf(FoundGame(rootLabel, flat, direct))
            return emptyList()
        }
        return buckets.map { (prefix, map) ->
            val label = prefix.trim('/').substringAfterLast('/')
                .ifEmpty { rootLabel }
                .removeSuffix("_data")
            FoundGame(label, map, direct)
        }
    }
}
