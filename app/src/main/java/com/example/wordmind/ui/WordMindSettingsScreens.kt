package com.example.wordmind.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldValid
import com.example.ui.theme.RoseError
import com.example.wordmind.settings.KeyboardHeightPreset
import com.example.wordmind.settings.KeyboardThemeMode
import java.util.Locale

@Composable
fun SetupScreen(
    uiState: WordMindSettingsUiState,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onTestTextChange: (String) -> Unit,
    onTestEmailChange: (String) -> Unit,
    onTestPasswordChange: (String) -> Unit,
    onTestNumberChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "WordMind Keyboard",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = EmeraldValid,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "100% OFFLINE",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                Text(
                    text = "Complete Android system keyboard with offline phonetic intelligence, emoji search, clipboard history, and cursor control.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Activate System Keyboard",
                    style = MaterialTheme.typography.titleMedium
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusChip(
                        label = if (uiState.isImeEnabled) "Enabled in Settings" else "Not Enabled",
                        active = uiState.isImeEnabled,
                        modifier = Modifier.weight(1f)
                    )
                    StatusChip(
                        label = if (uiState.isImeSelected) "Active Keyboard" else "Not Selected",
                        active = uiState.isImeSelected,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = onOpenImeSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("enable_ime_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.enable_keyboard_button))
                }

                OutlinedButton(
                    onClick = onShowImePicker,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("switch_ime_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.switch_keyboard_button))
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.test_keyboard_label),
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = uiState.testText,
                    onValueChange = onTestTextChange,
                    label = { Text("Standard Text (Phonetic Active)") },
                    placeholder = { Text(stringResource(R.string.test_keyboard_placeholder)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ime_test_text_field")
                )
                OutlinedTextField(
                    value = uiState.testEmail,
                    onValueChange = onTestEmailChange,
                    label = { Text("Email Field (@ / .com layout)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ime_test_email_field")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = uiState.testPassword,
                        onValueChange = onTestPasswordChange,
                        label = { Text("Password (No Learning)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ime_test_password_field")
                    )
                    OutlinedTextField(
                        value = uiState.testNumber,
                        onValueChange = onTestNumberChange,
                        label = { Text("Number Pad") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ime_test_number_field")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferencesScreen(
    uiState: WordMindSettingsUiState,
    onThemeChange: (KeyboardThemeMode) -> Unit,
    onHeightChange: (KeyboardHeightPreset) -> Unit,
    onNumberRowChange: (Boolean) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onVibrationMsChange: (Int) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onAutoCapsChange: (Boolean) -> Unit,
    onDoubleSpaceChange: (Boolean) -> Unit,
    onPhoneticChange: (Boolean) -> Unit,
    onThresholdChange: (Double) -> Unit,
    onClipboardChange: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.prefs

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Theme & Layout", style = MaterialTheme.typography.titleMedium)
                    }

                    Text("Keyboard Theme", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { onThemeChange(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("theme_chip_${mode.name}")
                            )
                        }
                    }

                    Text("Keyboard Height", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardHeightPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = prefs.heightPreset == preset,
                                onClick = { onHeightChange(preset) },
                                label = { Text(preset.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("height_chip_${preset.name}")
                            )
                        }
                    }

                    SettingSwitchRow(
                        title = "Dedicated Number Row",
                        subtitle = "Show digits 1–0 permanently above QWERTY",
                        checked = prefs.showNumberRow,
                        onCheckedChange = onNumberRowChange,
                        tagName = "switch_number_row"
                    )
                }
            }

        Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Typing & Feedback", style = MaterialTheme.typography.titleMedium)
                    }

                    SettingSwitchRow(
                        title = "Keypress Vibration",
                        subtitle = "Haptic pulse on key tap (${prefs.vibrationDurationMs} ms)",
                        checked = prefs.vibrateOnKeypress,
                        onCheckedChange = onVibrateChange,
                        tagName = "switch_vibrate"
                    )
                    if (prefs.vibrateOnKeypress) {
                        Slider(
                            value = prefs.vibrationDurationMs.toFloat(),
                            onValueChange = { onVibrationMsChange(it.toInt()) },
                            valueRange = 6f..40f,
                            modifier = Modifier.testTag("slider_vibrate_ms")
                        )
                    }
                    HorizontalDivider()
                    SettingSwitchRow(
                        title = "Keypress Sound",
                        subtitle = "System audio click on key taps",
                        checked = prefs.soundOnKeypress,
                        onCheckedChange = onSoundChange,
                        tagName = "switch_sound"
                    )
                    HorizontalDivider()
                    SettingSwitchRow(
                        title = "Auto-Capitalization",
                        subtitle = "Capitalize first letter of sentences",
                        checked = prefs.autoCapitalize,
                        onCheckedChange = onAutoCapsChange,
                        tagName = "switch_auto_caps"
                    )
                    HorizontalDivider()
                    SettingSwitchRow(
                        title = "Double-Space Period",
                        subtitle = "Tapping Space twice inserts \". \"",
                        checked = prefs.doubleSpacePeriod,
                        onCheckedChange = onDoubleSpaceChange,
                        tagName = "switch_double_space"
                    )
                    HorizontalDivider()
                    SettingSwitchRow(
                        title = "Local Clipboard History",
                        subtitle = "Keep recent non-sensitive copied text on device",
                        checked = prefs.clipboardHistoryEnabled,
                        onCheckedChange = onClipboardChange,
                        tagName = "switch_clipboard"
                    )
                }
            }

        Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Phonetic Intelligence", style = MaterialTheme.typography.titleMedium)
                    }

                    SettingSwitchRow(
                        title = "Offline Phonetic Auto-Correction",
                        subtitle = "Convert pronunciation-based words on Space & punctuation",
                        checked = prefs.phoneticCorrectionEnabled,
                        onCheckedChange = onPhoneticChange,
                        tagName = "switch_phonetic"
                    )

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Auto-Correct Confidence", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = String.format(Locale.US, "%.2f", prefs.autoCorrectThreshold),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = prefs.autoCorrectThreshold.toFloat(),
                        onValueChange = { onThresholdChange(it.toDouble()) },
                        valueRange = 0.45f..0.95f,
                        modifier = Modifier.testTag("slider_phonetic_threshold")
                    )

                    Text(
                        text = "Runs 100% offline using rule-based phonetic matching, sentence context heuristics, and private local frequency/undo memory (no cloud APIs or trained neural models).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

        OutlinedButton(
            onClick = onResetDefaults,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("reset_settings_button")
        ) {
            Text("Reset Preferences to Defaults")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DictionaryScreen(
    uiState: WordMindSettingsUiState,
    onCustomWordInputChange: (String) -> Unit,
    onAddCustomWord: () -> Unit,
    onResetLearning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snap = uiState.learningSnapshot

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Personal Dictionary & Local Learning", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Saved strictly on-device. Undoing an auto-correction twice automatically protects your spelling.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatPill("Protected", "${snap.customWords.size}", Modifier.weight(1f))
                    StatPill("Accepted", "${snap.totalAcceptedCorrections}", Modifier.weight(1f))
                    StatPill("Bigrams", "${snap.personalBigramsCount}", Modifier.weight(1f))
                    StatPill("Undos", "${snap.rejectedMappings.size}", Modifier.weight(1f))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = uiState.customWordInput,
                        onValueChange = onCustomWordInputChange,
                        label = { Text(stringResource(R.string.add_custom_word_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_word_input")
                    )
                    Button(
                        onClick = onAddCustomWord,
                        enabled = uiState.customWordInput.trim().length >= 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_custom_word_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.add_custom_word_button),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.add_custom_word_button))
                    }
                }

                if (snap.customWords.isNotEmpty()) {
                    Text("Protected Custom Words", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        snap.customWords.forEach { word ->
                            AssistChip(onClick = {}, label = { Text(word) })
                        }
                    }
                }

                if (snap.preferredMappings.isNotEmpty()) {
                    Text("Learned Phonetic Preferences", style = MaterialTheme.typography.labelMedium)
                    snap.preferredMappings.entries.take(10).forEach { (raw, target) ->
                        Text("• $raw → $target", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (snap.rejectedMappings.isNotEmpty()) {
                    Text("Undone Corrections", style = MaterialTheme.typography.labelMedium)
                    snap.rejectedMappings.entries.take(10).forEach { (pair, count) ->
                        Text("• $pair ($count×)", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                OutlinedButton(
                    onClick = onResetLearning,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError),
                    border = BorderStroke(1.dp, RoseError.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("reset_personalization_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.reset_personalization_button))
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tagName: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tagName)
        )
    }
}

@Composable
private fun StatusChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val tint = if (active) EmeraldValid else AmberAccent
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun StatPill(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
