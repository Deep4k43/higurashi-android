package dev.sevenmod.higurashi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.sevenmod.higurashi.data.ChapterDef
import dev.sevenmod.higurashi.data.Chapters
import dev.sevenmod.higurashi.data.GameEntry

fun formatPlayTime(ms: Long): String {
    val mins = ms / 60000
    return if (mins < 60) "${mins}m played" else "${mins / 60}h ${mins % 60}m played"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    vm: AppViewModel,
    onPickFolder: () -> Unit,
    onRequestAllFiles: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf<GameEntry?>(null) }
    var slotFor by remember { mutableStateOf<GameEntry?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Higurashi", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${vm.games.size} folder(s) linked",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.route = Route.Settings }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onPickFolder,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add game folder") }
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 220.dp),
                contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (!vm.hasAllFilesAccess()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text("Faster loading available", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Grant all-files access and the app reads real file paths instead of " +
                                        "going through the storage picker. Scenes and voices load several " +
                                        "times faster.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = onRequestAllFiles) { Text("Grant access") }
                            }
                        }
                    }
                }

                items(Chapters.ALL, key = { it.id }) { def ->
                    val entry = vm.games.firstOrNull { it.chapterId == def.id }
                    if (entry != null) LaunchedEffect(entry.id) { vm.ensureCover(entry) }
                    ChapterCard(
                        def = def,
                        entry = entry,
                        cover = entry?.let { vm.covers[it.id] },
                        hasSave = entry != null && vm.hasAnySave(entry),
                        onPlay = { entry?.let { vm.openGame(it, null) } },
                        onContinue = { entry?.let { slotFor = it } },
                        onLongPress = { entry?.let { confirmDelete = it } },
                        onAdd = onPickFolder
                    )
                }

                val extras = vm.games.filter { g -> Chapters.ALL.none { it.id == g.chapterId } }
                items(extras, key = { it.id }) { entry ->
                    LaunchedEffect(entry.id) { vm.ensureCover(entry) }
                    ChapterCard(
                        def = Chapters.UNKNOWN.copy(title = entry.label),
                        entry = entry,
                        cover = vm.covers[entry.id],
                        hasSave = vm.hasAnySave(entry),
                        onPlay = { vm.openGame(entry, null) },
                        onContinue = { slotFor = entry },
                        onLongPress = { confirmDelete = entry },
                        onAdd = onPickFolder
                    )
                }
            }

            if (vm.busy) {
                Box(
                    Modifier.fillMaxSize().background(Color(0xCC0E0B10)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(vm.busyText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    confirmDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove ${entry.label}?") },
            text = { Text("This only removes the link and its saves from the app. Your game files are untouched.") },
            confirmButton = {
                TextButton(onClick = { vm.removeGame(entry); confirmDelete = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }

    slotFor?.let { entry ->
        AlertDialog(
            onDismissRequest = { slotFor = null },
            title = { Text("Load ${entry.label}") },
            text = {
                Column {
                    for ((slot, snap) in vm.saves.slots(entry.id)) {
                        val label = if (snap == null) "Slot $slot - empty"
                        else "Slot $slot - ${snap.script} - ${formatPlayTime(snap.playTimeMs)}"
                        TextButton(
                            enabled = snap != null,
                            onClick = { slotFor = null; vm.openGame(entry, slot) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label, maxLines = 1) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { slotFor = null; vm.openGame(entry, null) }) { Text("Start over") }
            },
            dismissButton = { TextButton(onClick = { slotFor = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ChapterCard(
    def: ChapterDef,
    entry: GameEntry?,
    cover: androidx.compose.ui.graphics.ImageBitmap?,
    hasSave: Boolean,
    onPlay: () -> Unit,
    onContinue: () -> Unit,
    onLongPress: () -> Unit,
    onAdd: () -> Unit
) {
    val accent = Color(def.accent)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), Color(0xFF14111A))))
                .clickable(enabled = entry != null) { if (hasSave) onContinue() else onPlay() }
        ) {
            if (cover != null) {
                Image(
                    bitmap = cover,
                    contentDescription = def.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC0E0B10)))
                    )
                )
            }
            Text(
                if (def.id in 1..8) "0${def.id}" else "",
                color = Color.White.copy(alpha = 0.35f),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            )
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                Text(def.title, color = Color.White, style = MaterialTheme.typography.titleMedium)
                if (def.jp.isNotEmpty()) {
                    Text(def.jp, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                }
            }
            if (entry == null) {
                Box(Modifier.fillMaxSize().background(Color(0xAA0E0B10)), contentAlignment = Alignment.Center) {
                    Text("Not added", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Column(Modifier.padding(12.dp)) {
            Text(def.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            if (entry == null) {
                OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("Add folder") }
            } else {
                Text(
                    "${entry.scriptCount} scripts - ${formatPlayTime(entry.playTimeMs)}" +
                        if (entry.finished) " - finished" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (hasSave) onContinue() else onPlay() }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasSave) "Continue" else "Play")
                    }
                    IconButton(onClick = onLongPress) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove")
                    }
                }
            }
        }
    }
}
