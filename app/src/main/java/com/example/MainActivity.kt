package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.FelikTheme
import com.example.wordmind.settings.KeyboardThemeMode
import com.example.wordmind.ui.DictionaryScreen
import com.example.wordmind.ui.PreferencesScreen
import com.example.wordmind.ui.SettingsTab
import com.example.wordmind.ui.SetupScreen
import com.example.wordmind.ui.WordMindSettingsViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WordMindSettingsApp()
        }
    }
}

@Composable
fun WordMindSettingsApp(viewModel: WordMindSettingsViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val darkTheme = when (uiState.prefs.themeMode) {
        KeyboardThemeMode.SYSTEM -> isSystemInDarkTheme()
        KeyboardThemeMode.DARK, KeyboardThemeMode.AMOLED -> true
        KeyboardThemeMode.LIGHT -> false
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatusAndLearning()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    FelikTheme(darkTheme = darkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                NavigationBar(modifier = Modifier.navigationBarsPadding()) {
                    NavigationBarItem(
                        selected = uiState.selectedTab == SettingsTab.SETUP,
                        onClick = { viewModel.selectTab(SettingsTab.SETUP) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.selectedTab == SettingsTab.SETUP) {
                                    Icons.Filled.Keyboard
                                } else {
                                    Icons.Outlined.Keyboard
                                },
                                contentDescription = stringResource(R.string.settings_tab_setup)
                            )
                        },
                        label = { Text(stringResource(R.string.settings_tab_setup)) },
                        modifier = Modifier.testTag("nav_setup")
                    )
                    NavigationBarItem(
                        selected = uiState.selectedTab == SettingsTab.PREFERENCES,
                        onClick = { viewModel.selectTab(SettingsTab.PREFERENCES) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.selectedTab == SettingsTab.PREFERENCES) {
                                    Icons.Filled.Tune
                                } else {
                                    Icons.Outlined.Tune
                                },
                                contentDescription = stringResource(R.string.settings_tab_preferences)
                            )
                        },
                        label = { Text(stringResource(R.string.settings_tab_preferences)) },
                        modifier = Modifier.testTag("nav_preferences")
                    )
                    NavigationBarItem(
                        selected = uiState.selectedTab == SettingsTab.DICTIONARY,
                        onClick = { viewModel.selectTab(SettingsTab.DICTIONARY) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.selectedTab == SettingsTab.DICTIONARY) {
                                    Icons.Filled.Book
                                } else {
                                    Icons.Outlined.Book
                                },
                                contentDescription = stringResource(R.string.settings_tab_dictionary)
                            )
                        },
                        label = { Text(stringResource(R.string.settings_tab_dictionary)) },
                        modifier = Modifier.testTag("nav_dictionary")
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.widthIn(max = 720.dp)) {
                    when (uiState.selectedTab) {
                        SettingsTab.SETUP -> SetupScreen(
                            uiState = uiState,
                            onOpenImeSettings = {
                                val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            },
                            onShowImePicker = {
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                imm?.showInputMethodPicker()
                            },
                            onTestTextChange = viewModel::updateTestText,
                            onTestEmailChange = viewModel::updateTestEmail,
                            onTestPasswordChange = viewModel::updateTestPassword,
                            onTestNumberChange = viewModel::updateTestNumber
                        )
                        SettingsTab.PREFERENCES -> PreferencesScreen(
                            uiState = uiState,
                            onThemeChange = viewModel::setThemeMode,
                            onHeightChange = viewModel::setHeightPreset,
                            onNumberRowChange = viewModel::setShowNumberRow,
                            onVibrateChange = viewModel::setVibrateOnKeypress,
                            onVibrationMsChange = viewModel::setVibrationDurationMs,
                            onSoundChange = viewModel::setSoundOnKeypress,
                            onAutoCapsChange = viewModel::setAutoCapitalize,
                            onDoubleSpaceChange = viewModel::setDoubleSpacePeriod,
                            onPhoneticChange = viewModel::setPhoneticCorrectionEnabled,
                            onThresholdChange = viewModel::setAutoCorrectThreshold,
                            onClipboardChange = viewModel::setClipboardHistoryEnabled,
                            onResetDefaults = viewModel::resetSettingsDefaults
                        )
                        SettingsTab.DICTIONARY -> DictionaryScreen(
                            uiState = uiState,
                            onCustomWordInputChange = viewModel::updateCustomWordInput,
                            onAddCustomWord = viewModel::addCustomWord,
                            onResetLearning = viewModel::resetLearning
                        )
                    }
                }
            }
        }
    }
}
