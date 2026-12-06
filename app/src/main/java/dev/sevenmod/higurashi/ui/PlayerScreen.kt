package dev.sevenmod.higurashi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

@Composable
fun PlayerScreen(vm: AppViewModel, session: Session) {
    val state = session.state
    val runtime = session.runtime
    val settings = vm.settings

    var menuOpen by remember { mutableStateOf(false) }
    var backlogOpen by remember { mutableStateOf(false) }
    var jumpOpen by remember { mutableStateOf(false) }
    var slotsOpen by remember { mutableStateOf<String?>(null) }
    var exitOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.skipMode) {
        while (state.skipMode) { runtime.advance(); delay(25) }
    }
    LaunchedEffect(state.holdFastForward) {
        while (state.holdFastForward) { runtime.advance(); delay(30) }
    }
    LaunchedEffect(state.autoMode) {
        if (state.autoMode) runtime.advance()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = System.currentTimeMillis()
                    var maxPointers = 1
                    var dx = 0f
                    var dy = 0f
                    var holding = false
                    var released = false
                    while (!released) {
                        val ev = withTimeoutOrNull(60L) { awaitPointerEvent() }
                        if (ev != null) {
                            val pressed = ev.changes.count { it.pressed }
                            if (pressed > maxPointers) maxPointers = pressed
                            ev.changes.forEach { c ->
                                if (c.id == down.id) {
                                    dx += c.positionChange().x
                                    dy += c.positionChange().y
                                }
                            }
                            if (ev.changes.none { it.pressed }) released = true
                        }
                        val elapsed = System.currentTimeMillis() - start
                        if (!holding && !released && maxPointers == 1 &&
                            elapsed > 420 && abs(dx) < 30f && abs(dy) < 30f
                        ) {
                            holding = true
                            state.holdFastForward = true
                        }
                    }
                    if (holding) state.holdFastForward = false
                    val elapsed = System.currentTimeMillis() - start
                    val swipe = abs(dx) > 100f && abs(dx) > abs(dy) * 1.4f
                    when {
                        swipe && dx > 0 -> {
                            state.skipMode = !state.skipMode
                            if (state.skipMode) runtime.advance()
                        }
                        swipe && dx < 0 -> state.textBoxVisible = !state.textBoxVisible
                        holding -> Unit
                        maxPointers >= 2 -> backlogOpen = true
                        elapsed < 600 && abs(dx) < 30f && abs(dy) < 30f -> {
                            when {
                                menuOpen -> menuOpen = false
                                state.skipMode -> state.skipMode = false
                                state.choices.isEmpty() -> runtime.advance()
                            }
                        }
                    }
                }
            }
    ) {
        StageCanvas(state, settings, Modifier.fillMaxSize())

        AnimatedVisibility(
            visible = state.textBoxVisible && state.choices.isEmpty() &&
                (state.text.isNotEmpty() || state.speaker.isNotEmpty()),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF0B0910).copy(alpha = settings.textBoxOpacity)
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    if (state.speaker.isNotEmpty()) {
                        Text(
                            state.speaker,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (15 * settings.fontScale).sp
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        state.text.take(state.visibleChars),
                        color = Color(0xFFF2ECEE),
                        fontSize = (18 * settings.fontScale).sp,
                        lineHeight = (26 * settings.fontScale).sp
                    )
                }
            }
        }

        if (state.choices.isNotEmpty()) {
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth(0.72f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (c in state.choices) {
                    Button(
                        onClick = { runtime.chooseOption(c.target) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xE6241E28),
                            contentColor = Color.White
                        )
                    ) { Text(c.text, fontSize = (16 * settings.fontScale).sp) }
                }
            }
        }

        Row(
            Modifier.align(Alignment.TopStart).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (state.skipMode) StatusChip("SKIP")
            if (state.autoMode) StatusChip("AUTO")
            if (state.holdFastForward) StatusChip("FF")
        }

        if (settings.showQuickButton) {
            Column(
                Modifier.align(Alignment.BottomEnd).padding(14.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(menuOpen) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MenuItem("Quick save", Icons.Filled.Save) { vm.quickSave("quick"); menuOpen = false }
                        MenuItem("Quick load", Icons.Filled.PlayArrow) { vm.loadSlot("quick"); menuOpen = false }
                        MenuItem("Save to slot", Icons.Filled.Save) { slotsOpen = "save"; menuOpen = false }
                        MenuItem("Load from slot", Icons.Filled.History) { slotsOpen = "load"; menuOpen = false }
                        MenuItem(
                            if (state.autoMode) "Auto read: on" else "Auto read: off",
                            Icons.Filled.FastForward
                        ) {
                            state.autoMode = !state.autoMode
                            if (state.autoMode) runtime.advance()
                            menuOpen = false
                        }
                        MenuItem("Backlog", Icons.Filled.History) { backlogOpen = true; menuOpen = false }
                        MenuItem(
                            if (state.textBoxVisible) "Hide text box" else "Show text box",
                            Icons.Filled.VisibilityOff
                        ) { state.textBoxVisible = !state.textBoxVisible; menuOpen = false }
                        MenuItem("Chapter jump", Icons.Filled.Menu) { jumpOpen = true; menuOpen = false }
                        MenuItem("Settings", Icons.Filled.Settings) { vm.route = Route.Settings; menuOpen = false }
                        MenuItem("Exit to library", Icons.Filled.Close) { exitOpen = true; menuOpen = false }
                    }
                }
                FloatingActionButton(
                    onClick = { menuOpen = !menuOpen },
                    containerColor = Color(0xCC53161C),
                    contentColor = Color.White
                ) {
                    Icon(
                        if (menuOpen) Icons.Filled.Close else Icons.Filled.Menu,
                        contentDescription = "Quick menu"
                    )
                }
            }
        }

        if (state.status.isNotEmpty()) {
            Text(
                state.status,
                color = Color(0x99FFFFFF),
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
            )
        }
    }

    if (backlogOpen) {
        BacklogSheet(session) { backlogOpen = false }
    }

    if (jumpOpen) {
        val scripts = remember(session.game.id) { session.vfs.listScripts() }
        AlertDialog(
            onDismissRequest = { jumpOpen = false },
            title = { Text("Jump to script") },
            text = {
                LazyColumn(Modifier.fillMaxHeight(0.6f)) {
                    items(scripts) { s ->
                        TextButton(
                            onClick = { jumpOpen = false; vm.jumpToScript(s) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(s, maxLines = 1) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { jumpOpen = false }) { Text("Close") } }
        )
    }

    slotsOpen?.let { mode ->
        AlertDialog(
            onDismissRequest = { slotsOpen = null },
            title = { Text(if (mode == "save") "Save to slot" else "Load from slot") },
            text = {
                Column {
                    for ((slot, snap) in vm.saves.slots(session.game.id)) {
                        val label = if (snap == null) "Slot $slot - empty"
                        else "Slot $slot - ${snap.script} - ${formatPlayTime(snap.playTimeMs)}"
                        TextButton(
                            enabled = mode == "save" || snap != null,
                            onClick = {
                                slotsOpen = null
                                if (mode == "save") vm.quickSave(slot) else vm.loadSlot(slot)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label, maxLines = 1) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { slotsOpen = null }) { Text("Close") } }
        )
    }

    if (exitOpen) {
        AlertDialog(
            onDismissRequest = { exitOpen = false },
            title = { Text("Exit to library?") },
            text = { Text("Progress that is not saved to a slot will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    exitOpen = false
                    vm.quickSave("quick")
                    vm.exitToLibrary()
                }) { Text("Save and exit") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { exitOpen = false; vm.exitToLibrary() }) { Text("Exit") }
                    TextButton(onClick = { exitOpen = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun StatusChip(label: String) {
    Surface(
        color = Color(0xAA53161C),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun MenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xE6191420),
        shape = RoundedCornerShape(10.dp),
        onClick = onClick
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFFE2606B), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(label, color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
private fun BacklogSheet(session: Session, onClose: () -> Unit) {
    val lines = session.state.backlog
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.scrollToItem(lines.size - 1)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Backlog") },
        text = {
            if (lines.isEmpty()) {
                Text("Nothing read yet.")
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxHeight(0.65f)) {
                    items(lines) { line ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            if (line.speaker.isNotEmpty()) {
                                Text(
                                    line.speaker,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(line.text, fontSize = 14.sp)
                            if (line.voice.isNotEmpty()) {
                                TextButton(onClick = {
                                    session.audio.play("voice", 9, line.voice, 256, false)
                                }) { Text("Replay voice", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
