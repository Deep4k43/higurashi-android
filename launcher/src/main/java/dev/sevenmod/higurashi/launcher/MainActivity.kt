package dev.sevenmod.higurashi.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Small Compose front door; game files remain in the user's own install folder. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = getPreferences(MODE_PRIVATE).getString("streaming_assets", "") ?: ""
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var path by remember { mutableStateOf(saved) }
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("Higurashi · 07th-Mod", style = MaterialTheme.typography.headlineSmall)
                        Text("Enter the path to your own StreamingAssets folder. No game data is included in this app.")
                        OutlinedTextField(
                            value = path,
                            onValueChange = { path = it },
                            label = { Text("StreamingAssets path") },
                            singleLine = true
                        )
                        Button(onClick = {
                            val root = path.trim()
                            if (root.isNotEmpty()) {
                                getPreferences(MODE_PRIVATE).edit().putString("streaming_assets", root).apply()
                                val player = Class.forName("com.unity3d.player.UnityPlayerActivity")
                                startActivity(Intent(this@MainActivity, player).putExtra("gameRoot", root))
                            }
                        }) { Text("Start game") }
                    }
                }
            }
        }
    }
}
