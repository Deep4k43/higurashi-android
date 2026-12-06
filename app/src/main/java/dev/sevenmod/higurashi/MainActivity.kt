package dev.sevenmod.higurashi

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.compose.BackHandler
import dev.sevenmod.higurashi.ui.AppViewModel
import dev.sevenmod.higurashi.ui.HigurashiTheme
import dev.sevenmod.higurashi.ui.LibraryScreen
import dev.sevenmod.higurashi.ui.PlayerScreen
import dev.sevenmod.higurashi.ui.Route
import dev.sevenmod.higurashi.ui.SettingsScreen

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        setContent {
            HigurashiTheme {
                Surface(
                    Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppRoot(vm)
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        vm.session?.audio?.pauseAll()
    }

    override fun onResume() {
        super.onResume()
        if (vm.settings.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        vm.session?.audio?.resumeAll()
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

@Composable
private fun AppRoot(vm: AppViewModel) {
    val snackbar = remember { SnackbarHostState() }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) vm.addFolder(uri) }

    val allFilesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* result is read back through Environment.isExternalStorageManager */ }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    BackHandler(enabled = vm.route != Route.Library) {
        when (vm.route) {
            Route.Settings -> vm.route = if (vm.session != null) Route.Player else Route.Library
            Route.Player -> Unit // the in-game exit dialog handles leaving
            Route.Library -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(if (vm.route == Route.Player) androidx.compose.foundation.layout.PaddingValues(0.dp) else pad)
        ) {
            when (vm.route) {
                Route.Library -> LibraryScreen(
                    vm = vm,
                    onPickFolder = { folderPicker.launch(null) },
                    onRequestAllFiles = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                allFilesPicker.launch(vm.allFilesIntent())
                            } catch (t: Throwable) {
                                vm.message = "This device has no all-files access screen. Use the folder picker."
                            }
                        } else {
                            vm.message = "All-files access needs Android 11 or newer."
                        }
                    }
                )
                Route.Player -> {
                    val session = vm.session
                    if (session == null) {
                        LaunchedEffect(Unit) { vm.route = Route.Library }
                    } else {
                        PlayerScreen(vm, session)
                    }
                }
                Route.Settings -> SettingsScreen(vm) {
                    vm.route = if (vm.session != null) Route.Player else Route.Library
                }
            }
        }
    }
}
