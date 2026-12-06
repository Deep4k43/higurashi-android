package dev.sevenmod.higurashi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val s = vm.settings
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            SettingsCard("Text") {
                ToggleRow("English script", s.english) { v -> vm.update { it.copy(english = v) } }
                SliderRow("Text speed", "${s.textSpeedCps} chars/sec", s.textSpeedCps.toFloat(), 5f, 200f) { v ->
                    vm.update { it.copy(textSpeedCps = v.roundToInt()) }
                }
                SliderRow("Auto-read delay", "${s.autoDelayMs} ms", s.autoDelayMs.toFloat(), 300f, 5000f) { v ->
                    vm.update { it.copy(autoDelayMs = v.roundToInt()) }
                }
                SliderRow("Font size", "${(s.fontScale * 100).roundToInt()}%", s.fontScale, 0.7f, 1.8f) { v ->
                    vm.update { it.copy(fontScale = v) }
                }
                SliderRow("Text box opacity", "${(s.textBoxOpacity * 100).roundToInt()}%", s.textBoxOpacity, 0.2f, 1f) { v ->
                    vm.update { it.copy(textBoxOpacity = v) }
                }
            }

            SettingsCard("Screen") {
                Text("Scaling", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((key, label) in listOf("fit" to "Pillarbox", "crop" to "Fill", "stretch" to "Stretch")) {
                        FilterChip(
                            selected = s.scaleMode == key,
                            onClick = { vm.update { it.copy(scaleMode = key) } },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                SliderRow("Sprite size", "${(s.spriteZoom * 100).roundToInt()}%", s.spriteZoom, 0.6f, 1.6f) { v ->
                    vm.update { it.copy(spriteZoom = v) }
                }
                SliderRow("Sprite spread", "${(s.spriteSpread * 100).roundToInt()}%", s.spriteSpread, 0.4f, 1.6f) { v ->
                    vm.update { it.copy(spriteSpread = v) }
                }
                ToggleRow("Keep screen on", s.keepScreenOn) { v -> vm.update { it.copy(keepScreenOn = v) } }
                ToggleRow("Show quick menu button", s.showQuickButton) { v -> vm.update { it.copy(showQuickButton = v) } }
            }

            SettingsCard("Audio") {
                SliderRow("Master", "${(s.masterVolume * 100).roundToInt()}%", s.masterVolume, 0f, 1f) { v ->
                    vm.update { it.copy(masterVolume = v) }
                }
                SliderRow("Music", "${(s.bgmVolume * 100).roundToInt()}%", s.bgmVolume, 0f, 1f) { v ->
                    vm.update { it.copy(bgmVolume = v) }
                }
                SliderRow("Sound effects", "${(s.seVolume * 100).roundToInt()}%", s.seVolume, 0f, 1f) { v ->
                    vm.update { it.copy(seVolume = v) }
                }
                SliderRow("Voices", "${(s.voiceVolume * 100).roundToInt()}%", s.voiceVolume, 0f, 1f) { v ->
                    vm.update { it.copy(voiceVolume = v) }
                }
            }

            SettingsCard("Touch controls") {
                HelpLine("One finger tap", "advance text, or finish the line instantly")
                HelpLine("Two finger tap", "open the backlog")
                HelpLine("Long press and hold", "fast forward while held")
                HelpLine("Swipe right", "toggle skip mode, tap once to stop")
                HelpLine("Swipe left", "hide or show the text box")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    min: Float,
    max: Float,
    onChange: (Float) -> Unit
) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                valueLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(value = value.coerceIn(min, max), onValueChange = onChange, valueRange = min..max)
    }
}

@Composable
private fun HelpLine(gesture: String, what: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            gesture,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth(0.42f)
        )
        Text(
            what,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
