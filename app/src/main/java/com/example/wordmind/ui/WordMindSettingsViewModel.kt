package com.example.wordmind.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.felik.engine.PersonalizationSnapshot
import com.example.wordmind.ime.WordMindInputMethodService
import com.example.wordmind.phonetic.WordMindEngineRegistry
import com.example.wordmind.settings.KeyboardHeightPreset
import com.example.wordmind.settings.KeyboardPreferences
import com.example.wordmind.settings.KeyboardThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SettingsTab {
    SETUP,
    PREFERENCES,
    DICTIONARY
}

data class WordMindSettingsUiState(
    val selectedTab: SettingsTab = SettingsTab.SETUP,
    val prefs: KeyboardPreferences = KeyboardPreferences(),
    val isImeEnabled: Boolean = false,
    val isImeSelected: Boolean = false,
    val testText: String = "",
    val testEmail: String = "",
    val testPassword: String = "",
    val testNumber: String = "",
    val customWordInput: String = "",
    val learningSnapshot: PersonalizationSnapshot = PersonalizationSnapshot(
        customWords = emptySet(),
        rejectedMappings = emptyMap(),
        preferredMappings = emptyMap(),
        personalBigramsCount = 0,
        totalAcceptedCorrections = 0
    )
)

class WordMindSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = WordMindEngineRegistry.getSettings(application)
    private val learningEngine = WordMindEngineRegistry.getLearningEngine(application)

    private val _uiState = MutableStateFlow(
        WordMindSettingsUiState(
            prefs = settings.current(),
            learningSnapshot = learningEngine.snapshot()
        )
    )
    val uiState: StateFlow<WordMindSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.state.collect { updatedPrefs ->
                _uiState.update { it.copy(prefs = updatedPrefs) }
            }
        }
        refreshStatusAndLearning()
    }

    fun selectTab(tab: SettingsTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        refreshStatusAndLearning()
    }

    fun refreshStatusAndLearning() {
        val app = getApplication<Application>()
        val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val expectedComponent = ComponentName(app, WordMindInputMethodService::class.java)
        val expectedShort = expectedComponent.flattenToShortString()
        val expectedFull = expectedComponent.flattenToString()

        val enabled = try {
            imm?.enabledInputMethodList?.any { info ->
                info.component == expectedComponent ||
                    (info.packageName == app.packageName &&
                        info.serviceName == WordMindInputMethodService::class.java.name)
            } == true
        } catch (_: Exception) {
            false
        }

        val currentDefault = try {
            Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        } catch (_: Exception) {
            null
        }
        val selected = currentDefault == expectedShort || currentDefault == expectedFull

        _uiState.update {
            it.copy(
                isImeEnabled = enabled,
                isImeSelected = selected,
                prefs = settings.current(),
                learningSnapshot = learningEngine.snapshot()
            )
        }
    }

    fun updateTestText(v: String) = _uiState.update { it.copy(testText = v) }
    fun updateTestEmail(v: String) = _uiState.update { it.copy(testEmail = v) }
    fun updateTestPassword(v: String) = _uiState.update { it.copy(testPassword = v) }
    fun updateTestNumber(v: String) = _uiState.update { it.copy(testNumber = v) }
    fun updateCustomWordInput(v: String) = _uiState.update { it.copy(customWordInput = v) }

    fun setThemeMode(mode: KeyboardThemeMode) = settings.setThemeMode(mode)
    fun setHeightPreset(preset: KeyboardHeightPreset) = settings.setHeightPreset(preset)
    fun setShowNumberRow(enabled: Boolean) = settings.setShowNumberRow(enabled)
    fun setVibrateOnKeypress(enabled: Boolean) = settings.setVibrateOnKeypress(enabled)
    fun setVibrationDurationMs(ms: Int) = settings.setVibrationDurationMs(ms)
    fun setSoundOnKeypress(enabled: Boolean) = settings.setSoundOnKeypress(enabled)
    fun setAutoCapitalize(enabled: Boolean) = settings.setAutoCapitalize(enabled)
    fun setDoubleSpacePeriod(enabled: Boolean) = settings.setDoubleSpacePeriod(enabled)
    fun setPhoneticCorrectionEnabled(enabled: Boolean) = settings.setPhoneticCorrectionEnabled(enabled)
    fun setAutoCorrectThreshold(value: Double) = settings.setAutoCorrectThreshold(value)
    fun setClipboardHistoryEnabled(enabled: Boolean) = settings.setClipboardHistoryEnabled(enabled)
    fun resetSettingsDefaults() = settings.resetDefaults()

    fun addCustomWord() {
        val word = _uiState.value.customWordInput.trim()
        if (word.length < 2) return
        learningEngine.addCustomWord(word)
        _uiState.update {
            it.copy(
                customWordInput = "",
                learningSnapshot = learningEngine.snapshot()
            )
        }
    }

    fun resetLearning() {
        learningEngine.clearAll()
        _uiState.update { it.copy(learningSnapshot = learningEngine.snapshot()) }
    }
}
