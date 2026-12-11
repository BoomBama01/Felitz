package com.example.wordmind.ime

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.felik.engine.CorrectionDecision
import com.example.felik.engine.CorrectionResult
import com.example.wordmind.clipboard.ClipboardManager
import com.example.wordmind.keyboard.AlphabetKeyboard
import com.example.wordmind.keyboard.ClipboardPanel
import com.example.wordmind.keyboard.CursorEditPanel
import com.example.wordmind.keyboard.EmojiKeyboard
import com.example.wordmind.keyboard.FieldType
import com.example.wordmind.keyboard.KeyFeedbackType
import com.example.wordmind.keyboard.KeyboardActionListener
import com.example.wordmind.keyboard.KeyboardLayoutManager
import com.example.wordmind.keyboard.KeyboardMode
import com.example.wordmind.keyboard.KeyboardViewStyler
import com.example.wordmind.keyboard.NumberSymbolKeyboard
import com.example.wordmind.settings.KeyboardHeightPreset
import com.example.wordmind.settings.KeyboardPreferences
import com.example.wordmind.settings.KeyboardThemeMode
import java.util.Locale

/**
 * Root View container for [WordMindInputMethodService].
 * Houses:
 * - Top strip (switches dynamically between WordMind Utility Toolbar and Phonetic Suggestion Strip)
 * - Active keyboard deck ([AlphabetKeyboard], [NumberSymbolKeyboard], [EmojiKeyboard],
 *   [ClipboardPanel], or [CursorEditPanel])
 * - Floating alternative-character overlay for long-press accents & symbols
 */
class WordMindKeyboardView(
    context: Context,
    private val layoutManager: KeyboardLayoutManager,
    private val clipboardManager: ClipboardManager,
    private val listener: KeyboardActionListener
) : FrameLayout(context) {

    private val rootColumn: LinearLayout
    private val topStripScroll: HorizontalScrollView
    private val topStripContent: LinearLayout
    private val deckContainer: FrameLayout
    private val altPopupOverlay: LinearLayout

    val alphabetKeyboard = AlphabetKeyboard(context, layoutManager, listener)
    val numberSymbolKeyboard = NumberSymbolKeyboard(context, layoutManager, listener)
    val emojiKeyboard = EmojiKeyboard(context, layoutManager, listener)
    val clipboardPanel = ClipboardPanel(context, clipboardManager, layoutManager, listener)
    val cursorEditPanel = CursorEditPanel(context, layoutManager, listener)

    private data class DeckRenderKey(
        val mode: KeyboardMode,
        val themeMode: KeyboardThemeMode,
        val heightPreset: KeyboardHeightPreset,
        val showNumberRow: Boolean,
        val fieldType: FieldType,
        val clipboardHistoryEnabled: Boolean,
        val orientation: Int
    )

    private data class IdleToolbarKey(
        val activeMode: KeyboardMode,
        val themeMode: KeyboardThemeMode,
        val isSensitiveField: Boolean,
        val phoneticEnabled: Boolean,
        val undoOriginal: String?,
        val undoCorrected: String?
    )

    private var palette: KeyboardThemePalette = KeyboardThemePalette.dark()
    private var prefs: KeyboardPreferences = KeyboardPreferences()
    private var forceToolbarVisible: Boolean = false
    private var lastDeckKey: DeckRenderKey? = null
    private var lastIdleToolbarKey: IdleToolbarKey? = null

    init {
        val padH = KeyboardViewStyler.dp(context, 4f)
        val padTop = KeyboardViewStyler.dp(context, 4f)
        val padBottom = KeyboardViewStyler.dp(context, 8f)

        rootColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padTop, padH, padBottom)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        topStripScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = KeyboardViewStyler.dp(context, 6f)
            }
        }
        topStripContent = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KeyboardViewStyler.dp(context, 46f)
            setPadding(padH, KeyboardViewStyler.dp(context, 4f), padH, KeyboardViewStyler.dp(context, 4f))
        }
        topStripScroll.addView(topStripContent)
        rootColumn.addView(topStripScroll)

        deckContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        rootColumn.addView(deckContainer)
        addView(rootColumn)

        // Floating long-press alt characters overlay
        altPopupOverlay = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            tag = "wm_alt_popup"
            setPadding(padH * 2, padH, padH * 2, padH)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = KeyboardViewStyler.dp(context, 4f)
            }
        }
        addView(altPopupOverlay)
    }

    fun applyPreferences(newPrefs: KeyboardPreferences) {
        val nextPalette = KeyboardThemePalette.resolve(context, newPrefs.themeMode)
        val paletteChanged = nextPalette != palette || prefs.themeMode != newPrefs.themeMode
        prefs = newPrefs
        if (paletteChanged) {
            palette = nextPalette
            setBackgroundColor(palette.background)
            topStripScroll.setBackgroundColor(palette.toolbarBackground)
            lastIdleToolbarKey = null
        }
        renderActiveMode(force = false)
    }

    fun renderActiveMode(force: Boolean = true) {
        hideAltChars()
        alphabetKeyboard.stopBackspaceRepeat()
        numberSymbolKeyboard.stopBackspaceRepeat()

        val mode = layoutManager.activeMode
        val nextDeckKey = DeckRenderKey(
            mode = mode,
            themeMode = prefs.themeMode,
            heightPreset = prefs.heightPreset,
            showNumberRow = prefs.showNumberRow,
            fieldType = layoutManager.currentFieldType,
            clipboardHistoryEnabled = prefs.clipboardHistoryEnabled,
            orientation = resources.configuration.orientation
        )

        val alwaysRefreshMode = mode == KeyboardMode.CLIPBOARD || mode == KeyboardMode.EMOJI
        if (!force && !alwaysRefreshMode && nextDeckKey == lastDeckKey && deckContainer.childCount > 0) {
            refreshShiftAndAction()
            return
        }
        lastDeckKey = nextDeckKey
        deckContainer.removeAllViews()

        when (mode) {
            KeyboardMode.ALPHABET -> {
                alphabetKeyboard.render(
                    palette = palette,
                    showNumberRow = prefs.showNumberRow,
                    heightScale = prefs.heightPreset.scale
                )
                deckContainer.addView(alphabetKeyboard)
            }
            KeyboardMode.SYMBOLS_1, KeyboardMode.SYMBOLS_2, KeyboardMode.NUMBER_PAD -> {
                numberSymbolKeyboard.render(
                    mode = mode,
                    palette = palette,
                    heightScale = prefs.heightPreset.scale
                )
                deckContainer.addView(numberSymbolKeyboard)
            }
            KeyboardMode.EMOJI -> {
                emojiKeyboard.render(
                    palette = palette,
                    heightScale = prefs.heightPreset.scale
                )
                deckContainer.addView(emojiKeyboard)
            }
            KeyboardMode.CLIPBOARD -> {
                clipboardPanel.render(
                    palette = palette,
                    heightScale = prefs.heightPreset.scale,
                    historyEnabled = prefs.clipboardHistoryEnabled
                )
                deckContainer.addView(clipboardPanel)
            }
            KeyboardMode.CURSOR_EDIT -> {
                cursorEditPanel.render(
                    palette = palette,
                    heightScale = prefs.heightPreset.scale
                )
                deckContainer.addView(cursorEditPanel)
            }
        }
    }

    fun refreshShiftAndAction() {
        if (layoutManager.activeMode == KeyboardMode.ALPHABET) {
            alphabetKeyboard.refreshShiftUi(palette)
            alphabetKeyboard.refreshEditorAction()
        }
    }

    fun updateTopStrip(
        rawComposing: String,
        correctionResult: CorrectionResult?,
        lastUndoOriginal: String?,
        lastUndoCorrected: String?,
        isSensitiveField: Boolean,
        phoneticEnabled: Boolean
    ) {
        val showSuggestions = !forceToolbarVisible &&
            rawComposing.isNotBlank() &&
            !isSensitiveField &&
            phoneticEnabled

        if (!showSuggestions) {
            val nextIdleKey = IdleToolbarKey(
                activeMode = layoutManager.activeMode,
                themeMode = prefs.themeMode,
                isSensitiveField = isSensitiveField,
                phoneticEnabled = phoneticEnabled,
                undoOriginal = lastUndoOriginal,
                undoCorrected = lastUndoCorrected
            )
            if (nextIdleKey == lastIdleToolbarKey && topStripContent.childCount > 0) {
                forceToolbarVisible = false
                return
            }
            lastIdleToolbarKey = nextIdleKey
        } else {
            lastIdleToolbarKey = null
        }

        topStripContent.removeAllViews()

        if (showSuggestions) {
            // Quick button to collapse suggestions back to toolbar if user wants Emoji/Clipboard mid-word
            topStripContent.addView(
                toolbarIcon("⊞", "wm_strip_toolbar_toggle", "Show keyboard tools") {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    forceToolbarVisible = true
                    updateTopStrip(rawComposing, correctionResult, lastUndoOriginal, lastUndoCorrected, isSensitiveField, phoneticEnabled)
                }
            )

            topStripContent.addView(
                stripChip(
                    label = "Keep \"$rawComposing\"",
                    fill = palette.keyFill,
                    border = palette.keyBorder,
                    textColor = palette.keyText,
                    tagName = "wm_keep_raw_chip",
                    desc = "Keep $rawComposing as typed"
                ) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onKeepRawPicked(rawComposing)
                }
            )

            correctionResult?.rankedCandidates?.take(3)?.forEachIndexed { idx, candidate ->
                val isAuto = idx == 0 && correctionResult.decision == CorrectionDecision.AUTO_CORRECT
                val isSuggest = idx == 0 && correctionResult.decision == CorrectionDecision.SUGGEST_ONLY
                val fill = when {
                    isAuto -> palette.accentFill
                    isSuggest -> palette.suggestFill
                    else -> palette.keyFill
                }
                val border = when {
                    isAuto -> palette.accent
                    isSuggest -> palette.suggestBorder
                    else -> palette.keyBorder
                }
                val txt = when {
                    isAuto -> palette.accentText
                    isSuggest -> palette.suggestText
                    else -> palette.keyText
                }
                val display = applyCasing(rawComposing, candidate.word)
                val pct = (candidate.finalScore * 100).toInt().coerceIn(0, 99)
                val label = if (idx == 0) "$display ($pct%)" else display

                topStripContent.addView(
                    stripChip(
                        label = label,
                        fill = fill,
                        border = border,
                        textColor = txt,
                        tagName = "wm_suggestion_chip_$idx",
                        desc = "Select $display"
                    ) {
                        listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                        listener.onSuggestionPicked(rawComposing, candidate.word)
                    }
                )
            }
            return
        }

        forceToolbarVisible = false

        if (!lastUndoOriginal.isNullOrBlank() && !lastUndoCorrected.isNullOrBlank()) {
            topStripContent.addView(
                stripChip(
                    label = "Undo \"$lastUndoCorrected\" → \"$lastUndoOriginal\"",
                    fill = palette.suggestFill,
                    border = palette.suggestBorder,
                    textColor = palette.suggestText,
                    tagName = "wm_undo_autocorrect_chip",
                    desc = "Undo auto correction back to $lastUndoOriginal"
                ) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onUndoAutoCorrect()
                }
            )
        }

        // Standard Keyboard Utility Toolbar
        topStripContent.addView(
            toolbarIcon("😀", "wm_tool_emoji", "Emoji keyboard", active = layoutManager.activeMode == KeyboardMode.EMOJI) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                val next = if (layoutManager.activeMode == KeyboardMode.EMOJI) KeyboardMode.ALPHABET else KeyboardMode.EMOJI
                listener.onSwitchMode(next)
            }
        )
        topStripContent.addView(
            toolbarIcon("📋", "wm_tool_clipboard", "Clipboard history", active = layoutManager.activeMode == KeyboardMode.CLIPBOARD) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                val next = if (layoutManager.activeMode == KeyboardMode.CLIPBOARD) KeyboardMode.ALPHABET else KeyboardMode.CLIPBOARD
                listener.onSwitchMode(next)
            }
        )
        topStripContent.addView(
            toolbarIcon("✥", "wm_tool_cursor", "Cursor and text selection", active = layoutManager.activeMode == KeyboardMode.CURSOR_EDIT) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                val next = if (layoutManager.activeMode == KeyboardMode.CURSOR_EDIT) KeyboardMode.ALPHABET else KeyboardMode.CURSOR_EDIT
                listener.onSwitchMode(next)
            }
        )
        topStripContent.addView(
            toolbarIcon("↶", "wm_tool_undo", "Undo") {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onUndoAction()
            }
        )
        if (!isSensitiveField) {
            val phoneticLabel = if (phoneticEnabled) "Phonetic ON" else "Phonetic OFF"
            topStripContent.addView(
                stripChip(
                    label = phoneticLabel,
                    fill = if (phoneticEnabled) palette.accentFill else palette.keyAltFill,
                    border = if (phoneticEnabled) palette.accent else palette.keyBorder,
                    textColor = if (phoneticEnabled) palette.accentText else palette.keySecondaryText,
                    tagName = "wm_tool_phonetic",
                    desc = "Toggle phonetic auto-correction"
                ) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onTogglePhonetic()
                }
            )
        } else {
            topStripContent.addView(
                stripChip(
                    label = "Private Field",
                    fill = palette.keyAltFill,
                    border = palette.keyBorder,
                    textColor = palette.keySecondaryText,
                    tagName = "wm_private_badge",
                    desc = "Password or private field protection active"
                ) {}
            )
        }
        topStripContent.addView(
            toolbarIcon("⚙", "wm_tool_settings", "WordMind settings") {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onOpenSettings()
            }
        )
    }

    fun showAltChars(alts: List<String>) {
        if (alts.isEmpty()) return
        altPopupOverlay.removeAllViews()
        altPopupOverlay.background = KeyboardViewStyler.keyBackground(
            context,
            palette,
            palette.popupBackground,
            palette.accent,
            radiusDp = 12f
        )
        alts.take(9).forEachIndexed { idx, ch ->
            val item = TextView(context).apply {
                text = ch
                tag = "wm_alt_char_$idx"
                contentDescription = "Alternative character $ch"
                setTextColor(palette.keyText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                gravity = Gravity.CENTER
                minimumWidth = KeyboardViewStyler.dp(context, 40f)
                minimumHeight = KeyboardViewStyler.dp(context, 44f)
                background = KeyboardViewStyler.keyBackground(
                    context,
                    palette,
                    palette.keyFill,
                    palette.keyBorder,
                    radiusDp = 8f
                )
                val m = KeyboardViewStyler.dp(context, 2f)
                layoutParams = LinearLayout.LayoutParams(
                    KeyboardViewStyler.dp(context, 40f),
                    KeyboardViewStyler.dp(context, 44f)
                ).apply {
                    marginStart = m
                    marginEnd = m
                }
                setOnClickListener {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    hideAltChars()
                    listener.onCommitChar(ch)
                }
            }
            altPopupOverlay.addView(item)
        }
        val close = TextView(context).apply {
            text = "✕"
            tag = "wm_alt_close"
            contentDescription = "Close alternative characters"
            setTextColor(palette.keySecondaryText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            minimumWidth = KeyboardViewStyler.dp(context, 36f)
            minimumHeight = KeyboardViewStyler.dp(context, 44f)
            setOnClickListener { hideAltChars() }
        }
        altPopupOverlay.addView(close)
        altPopupOverlay.visibility = View.VISIBLE
    }

    fun hideAltChars() {
        altPopupOverlay.visibility = View.GONE
    }

    fun releaseTransientUi() {
        hideAltChars()
        altPopupOverlay.removeAllViews()
        alphabetKeyboard.stopBackspaceRepeat()
        numberSymbolKeyboard.stopBackspaceRepeat()
    }

    fun resetToolbarOverride() {
        forceToolbarVisible = false
    }

    private fun toolbarIcon(
        glyph: String,
        tagName: String,
        desc: String,
        active: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = glyph
            tag = tagName
            contentDescription = desc
            setTextColor(if (active) palette.accentText else palette.keyText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            minimumWidth = KeyboardViewStyler.dp(context, 44f)
            minimumHeight = KeyboardViewStyler.dp(context, 42f)
            background = KeyboardViewStyler.keyBackground(
                context,
                palette,
                if (active) palette.accentFill else palette.keyFill,
                if (active) palette.accent else palette.keyBorder,
                radiusDp = 10f
            )
            layoutParams = LinearLayout.LayoutParams(
                KeyboardViewStyler.dp(context, 44f),
                KeyboardViewStyler.dp(context, 42f)
            ).apply {
                marginEnd = KeyboardViewStyler.dp(context, 6f)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun stripChip(
        label: String,
        fill: Int,
        border: Int,
        textColor: Int,
        tagName: String,
        desc: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            tag = tagName
            contentDescription = desc
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            minimumHeight = KeyboardViewStyler.dp(context, 42f)
            val padH = KeyboardViewStyler.dp(context, 12f)
            setPadding(padH, 0, padH, 0)
            background = KeyboardViewStyler.keyBackground(context, palette, fill, border, radiusDp = 11f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                KeyboardViewStyler.dp(context, 42f)
            ).apply {
                marginEnd = KeyboardViewStyler.dp(context, 6f)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun applyCasing(raw: String, targetLower: String): String {
        if (targetLower == "i") return "I"
        if (raw.isEmpty()) return targetLower
        return when {
            raw.length > 1 && raw.all { it.isUpperCase() } -> targetLower.uppercase(Locale.US)
            raw.first().isUpperCase() -> targetLower.replaceFirstChar { it.uppercaseChar() }
            else -> targetLower
        }
    }
}
