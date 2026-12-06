package dev.sevenmod.higurashi

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

data class Chapter(val id: Int, val title: String, val jp: String, val keywords: List<String>, val accent: Long)

private val CHAPTERS = listOf(
    Chapter(1, "Onikakushi", "鬼隠し編", listOf("onikakushi"), 0xFFC2303B),
    Chapter(2, "Watanagashi", "綿流し編", listOf("watanagashi"), 0xFF2F7BC2),
    Chapter(3, "Tatarigoroshi", "祟殺し編", listOf("tatarigoroshi"), 0xFF3F9D62),
    Chapter(4, "Himatsubushi", "暇潰し編", listOf("himatsubushi"), 0xFFB07A2A),
    Chapter(5, "Meakashi", "目明し編", listOf("meakashi"), 0xFF8B3FB0),
    Chapter(6, "Tsumihoroboshi", "罪滅し編", listOf("tsumihoroboshi"), 0xFFC25B2F),
    Chapter(7, "Minagoroshi", "皆殺し編", listOf("minagoroshi"), 0xFF2F9FB0),
    Chapter(8, "Matsuribayashi", "祭囃し編", listOf("matsuribayashi"), 0xFFB0962F),
    Chapter(9, "Console Arcs", "Rei / Hou+", listOf("rei", "saikoroshi", "hou"), 0xFF6A6F7A),
)

class PickerActivity : ComponentActivity() {

    private var pendingChapter: Chapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PickerUi() }
    }

    @Composable
    private fun PickerUi() {
        val found = remember { mutableStateOf(scanRoots()) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                val path = treeToPath(uri)
                val ch = pendingChapter
                if (path != null && ch != null) launchUnity(path) else found.value = scanRoots()
            }
        }

        MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE2606B), background = Color(0xFF0E0B10))) {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF0E0B10)) {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Text("Higurashi", color = Color(0xFFEDE6E8), fontSize = 26.sp)
                    Text("Pick a chapter folder. Nothing is copied into the app.",
                        color = Color(0xFFCFC4CC), fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(columns = GridCells.Adaptive(220.dp)) {
                        items(CHAPTERS) { ch ->
                            val entry = found.value.firstOrNull { matches(it, ch) }
                            ChapterCard(ch, entry) {
                                if (entry != null) launchUnity(entry.second)
                                else { pendingChapter = ch; picker.launch(null) }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ChapterCard(ch: Chapter, entry: Pair<String, String>?, onClick: () -> Unit) {
        Card(Modifier.padding(6.dp).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF17131A)),
            shape = RoundedCornerShape(10.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text(if (ch.id <= 8) "%02d  %s".format(ch.id, ch.title) else ch.title,
                    color = Color(ch.accent), fontSize = 18.sp)
                Text(ch.jp, color = Color(0xFFCFC4CC), fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = onClick, Modifier.fillMaxWidth()) {
                    Text(if (entry != null) "Play" else "Choose folder")
                }
            }
        }
    }

    private fun matches(entry: Pair<String, String>, ch: Chapter): Boolean {
        val low = entry.first.lowercase()
        if (ch.keywords.any { low.contains(it) }) return true
        Regex("ep0*(\\d+)").find(low)?.let { return it.groupValues[1].toIntOrNull() == ch.id }
        return false
    }

    private fun scanRoots(): List<Pair<String, String>> {
        val bases = listOf(
            "/storage/emulated/0/Higurashi",
            "/storage/emulated/0/Download/Higurashi",
            "/sdcard/Higurashi"
        )
        val out = ArrayList<Pair<String, String>>()
        for (b in bases) {
            val dir = File(b)
            if (!dir.isDirectory) continue
            dir.listFiles()?.forEach { c ->
                if (c.isDirectory) {
                    val sa = File(c, "StreamingAssets")
                    if (sa.isDirectory) out.add(c.name to sa.absolutePath)
                    else if (c.name.equals("StreamingAssets", true)) out.add(dir.name to c.absolutePath)
                }
            }
        }
        return out
    }

    private fun treeToPath(uri: Uri): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !Environment.isExternalStorageManager()) {
            requestAllFiles(); return null
        }
        return try {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val parts = docId.split(":", limit = 2)
            if (parts.size != 2) return null
            val base = if (parts[0] == "primary") Environment.getExternalStorageDirectory().absolutePath
                       else "/storage/${parts[0]}"
            File(base, parts[1]).absolutePath
        } catch (t: Throwable) { null }
    }

    private fun requestAllFiles() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (t: Throwable) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun launchUnity(gameRoot: String) {
        try {
            val intent = Intent()
            intent.setClassName(packageName, "com.unity3d.player.UnityPlayerActivity")
            intent.putExtra("gameRoot", gameRoot)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (t: Throwable) {
            // Unity library not linked yet (shell-only CI build). Write a fallback file.
            File(getExternalFilesDir(null), "gameroot.txt").writeText(gameRoot)
        }
    }
}
