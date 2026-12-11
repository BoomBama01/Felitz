package com.example.wordmind.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class KeyboardThemeMode(val label: String) {
    SYSTEM("System Default"),
    DARK("Slate Dark"),
    LIGHT("Daylight"),
    AMOLED("Obsidian AMOLED")
}

enum class KeyboardHeightPreset(val label: String, val scale: Float) {
    COMPACT("Compact", 0.88f),
    NORMAL("Normal", 1.00f),
    TALL("Tall", 1.14f),
    EXTRA_TALL("Extra Tall", 1.26f)
}

data class KeyboardPreferences(
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.SYSTEM,
    val heightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
    val showNumberRow: Boolean = true,
    val vibrateOnKeypress: Boolean = true,
    val vibrationDurationMs: Int = 16,
    val soundOnKeypress: Boolean = false,
    val autoCapitalize: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val phoneticCorrectionEnabled: Boolean = true,
    val autoCorrectThreshold: Double = 0.72,
    val clipboardHistoryEnabled: Boolean = true
)

/**
 * Synchronous + reactive offline settings store backed by private [SharedPreferences].
 * Shared between the WordMind Settings activity and [com.example.wordmind.ime.WordMindInputMethodService].
 */
class KeyboardSettings(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readFromPrefs())
    val state: StateFlow<KeyboardPreferences> = _state.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _state.value = readFromPrefs()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun current(): KeyboardPreferences = readFromPrefs()

    fun isDarkActive(context: Context): Boolean {
        return when (current().themeMode) {
            KeyboardThemeMode.DARK, KeyboardThemeMode.AMOLED -> true
            KeyboardThemeMode.LIGHT -> false
            KeyboardThemeMode.SYSTEM -> {
                val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightMode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun setThemeMode(mode: KeyboardThemeMode) = update { putString(KEY_THEME, mode.name) }
    fun setHeightPreset(preset: KeyboardHeightPreset) = update { putString(KEY_HEIGHT, preset.name) }
    fun setShowNumberRow(enabled: Boolean) = update { putBoolean(KEY_NUMBER_ROW, enabled) }
    fun setVibrateOnKeypress(enabled: Boolean) = update { putBoolean(KEY_VIBRATE, enabled) }
    fun setVibrationDurationMs(ms: Int) = update { putInt(KEY_VIBRATE_MS, ms.coerceIn(6, 40)) }
    fun setSoundOnKeypress(enabled: Boolean) = update { putBoolean(KEY_SOUND, enabled) }
    fun setAutoCapitalize(enabled: Boolean) = update { putBoolean(KEY_AUTO_CAPS, enabled) }
    fun setDoubleSpacePeriod(enabled: Boolean) = update { putBoolean(KEY_DOUBLE_SPACE, enabled) }
    fun setPhoneticCorrectionEnabled(enabled: Boolean) = update { putBoolean(KEY_PHONETIC, enabled) }
    fun setAutoCorrectThreshold(threshold: Double) =
        update { putFloat(KEY_THRESHOLD, threshold.toFloat().coerceIn(0.45f, 0.95f)) }
    fun setClipboardHistoryEnabled(enabled: Boolean) = update { putBoolean(KEY_CLIPBOARD, enabled) }

    fun resetDefaults() {
        prefs.edit().clear().apply()
        _state.value = KeyboardPreferences()
    }

    private inline fun update(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = readFromPrefs()
    }

    private fun readFromPrefs(): KeyboardPreferences {
        val themeName = prefs.getString(KEY_THEME, KeyboardThemeMode.SYSTEM.name)
        val heightName = prefs.getString(KEY_HEIGHT, KeyboardHeightPreset.NORMAL.name)
        return KeyboardPreferences(
            themeMode = KeyboardThemeMode.entries.firstOrNull { it.name == themeName }
                ?: KeyboardThemeMode.SYSTEM,
            heightPreset = KeyboardHeightPreset.entries.firstOrNull { it.name == heightName }
                ?: KeyboardHeightPreset.NORMAL,
            showNumberRow = prefs.getBoolean(KEY_NUMBER_ROW, true),
            vibrateOnKeypress = prefs.getBoolean(KEY_VIBRATE, true),
            vibrationDurationMs = prefs.getInt(KEY_VIBRATE_MS, 16).coerceIn(6, 40),
            soundOnKeypress = prefs.getBoolean(KEY_SOUND, false),
            autoCapitalize = prefs.getBoolean(KEY_AUTO_CAPS, true),
            doubleSpacePeriod = prefs.getBoolean(KEY_DOUBLE_SPACE, true),
            phoneticCorrectionEnabled = prefs.getBoolean(KEY_PHONETIC, true),
            autoCorrectThreshold = prefs.getFloat(KEY_THRESHOLD, 0.72f).toDouble().coerceIn(0.45, 0.95),
            clipboardHistoryEnabled = prefs.getBoolean(KEY_CLIPBOARD, true)
        )
    }

    companion object {
        private const val PREFS_NAME = "wordmind_settings"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_HEIGHT = "height_preset"
        private const val KEY_NUMBER_ROW = "show_number_row"
        private const val KEY_VIBRATE = "vibrate_on_keypress"
        private const val KEY_VIBRATE_MS = "vibration_duration_ms"
        private const val KEY_SOUND = "sound_on_keypress"
        private const val KEY_AUTO_CAPS = "auto_capitalize"
        private const val KEY_DOUBLE_SPACE = "double_space_period"
        private const val KEY_PHONETIC = "phonetic_correction_enabled"
        private const val KEY_THRESHOLD = "auto_correct_threshold"
        private const val KEY_CLIPBOARD = "clipboard_history_enabled"
    }
}
