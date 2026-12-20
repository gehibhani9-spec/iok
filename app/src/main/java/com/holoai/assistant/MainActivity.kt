package com.holoai.assistant

import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.WindowManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.holoai.assistant.ui.screens.BrowserScreen
import com.holoai.assistant.ui.screens.HoloChatScreen
import com.holoai.assistant.ui.screens.PhoneControlScreen
import com.holoai.assistant.ui.screens.SettingsScreen
import com.holoai.assistant.ui.theme.HoloColors
import com.holoai.assistant.ui.theme.HoloTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HoloViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashLogger()
        super.onCreate(savedInstanceState)
        // Keep the screen on while HoloAI is in the foreground so it does not
        // auto-lock mid-task/wake-word session. Released automatically when
        // the app leaves the foreground (window flag).
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            HoloTheme {
                HoloApp(viewModel)
            }
        }
    }

    /** Last-resort diagnostics: record the stack trace, then let the default handler run. */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = "\n=== $stamp thread=${thread.name} ===\n" +
                    Log.getStackTraceString(error) + "\n"
                val dirs = listOfNotNull(
                    getExternalFilesDir(null),
                    File(Environment.getExternalStorageDirectory(), "HoloAI")
                )
                dirs.distinctBy { it.absolutePath }.forEach { dir ->
                    try {
                        dir.mkdirs()
                        File(dir, "crash-log.txt").appendText(text)
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

@Composable
private fun HoloApp(viewModel: HoloViewModel) {
    val activeTab by viewModel.activeTab.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val orbState by viewModel.orbState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val fetchedModels by viewModel.fetchedModels.collectAsState()
    val settingsStatus by viewModel.settingsStatus.collectAsState()
    val settingsBusy by viewModel.settingsBusy.collectAsState()

    val tabs = listOf(
        "HoloAI" to Icons.Default.AutoAwesome,
        "Browser" to Icons.Default.Language,
        "Phone" to Icons.Default.PhoneAndroid,
        "Settings" to Icons.Default.Settings
    )

    Scaffold(
        containerColor = HoloColors.DeepSpace,
        bottomBar = {
            NavigationBar(containerColor = HoloColors.GlassSurface) {
                tabs.forEachIndexed { index, (label, icon) ->
                    NavigationBarItem(
                        selected = activeTab == index,
                        onClick = { viewModel.selectTab(index) },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = HoloColors.HoloCyan,
                            selectedTextColor = HoloColors.HoloCyan,
                            unselectedIconColor = HoloColors.TextMuted,
                            unselectedTextColor = HoloColors.TextMuted,
                            indicatorColor = HoloColors.GlassCard
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                0 -> HoloChatScreen(
                    messages = messages,
                    orbState = orbState,
                    providerLabel = settings.provider.displayName,
                    hasApiKey = settings.activeApiKey().isNotEmpty() || !settings.provider.requiresKey,
                    onSend = { text, attachments -> viewModel.sendMessage(text, attachments) },
                    onClear = viewModel::clearChat,
                    onOpenSettings = { viewModel.selectTab(3) }
                )
                1 -> BrowserScreen(
                    browserController = viewModel.browserController,
                    onAskAiAboutPage = viewModel::askAboutCurrentPage
                )
                2 -> PhoneControlScreen()
                3 -> SettingsScreen(
                    config = settings,
                    fetchedModels = fetchedModels,
                    statusMessage = settingsStatus,
                    isBusy = settingsBusy,
                    onSave = viewModel::updateSettings,
                    onFetchModels = viewModel::fetchModels,
                    onTestConnection = viewModel::testConnection
                )
            }
        }
    }
}
