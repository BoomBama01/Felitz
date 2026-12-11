package com.example.wordmind.ime

import android.content.ClipboardManager as AndroidClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import com.example.MainActivity
import com.example.felik.engine.CorrectionResult
import com.example.wordmind.clipboard.ClipboardManager
import com.example.wordmind.keyboard.EditorActionType
import com.example.wordmind.keyboard.FieldType
import com.example.wordmind.keyboard.KeyFeedbackType
import com.example.wordmind.keyboard.KeyboardActionListener
import com.example.wordmind.keyboard.KeyboardLayoutManager
import com.example.wordmind.keyboard.KeyboardMode
import com.example.wordmind.keyboard.KeyboardViewStyler
import com.example.wordmind.keyboard.ShiftMode
import com.example.wordmind.phonetic.CorrectionEngine
import com.example.wordmind.phonetic.LocalLearningEngine
import com.example.wordmind.phonetic.WordMindEngineRegistry
import com.example.wordmind.settings.KeyboardSettings
import java.util.Locale

/**
 * WordMind Android System Keyboard ([InputMethodService]).
 *
 * Combines full everyday Android IME capabilities (QWERTY, optional number row, ?123 & =\< symbols,
 * dedicated numeric/phone pad, emoji search/categories/recents, local clipboard history, cursor
 * navigation & selection, Undo/Redo, double-space period, auto-caps, haptic/sound feedback, themes,
 * keyboard height) with WordMind's offline phonetic & contextual correction engine.
 */
open class WordMindInputMethodService : InputMethodService(), KeyboardActionListener {

    data class AutoCorrectUndo(
        val original: String,
        val corrected: String,
        val separator: String
    )

    lateinit var settings: KeyboardSettings
        protected set
    lateinit var correctionEngine: CorrectionEngine
        protected set
    lateinit var learningEngine: LocalLearningEngine
        protected set
    lateinit var clipboardManager: ClipboardManager
        protected set
    val layoutManager: KeyboardLayoutManager = KeyboardLayoutManager()

    private var keyboardView: WordMindKeyboardView? = null
    private val composingWord = StringBuilder()
    private var latestResult: CorrectionResult? = null
    private var lastAutoUndo: AutoCorrectUndo? = null
    private var lastSpaceTimestampMs: Long = 0L

    private var systemClipboard: AndroidClipboardManager? = null
    private val clipboardListener = AndroidClipboardManager.OnPrimaryClipChangedListener {
        if (::settings.isInitialized && settings.current().clipboardHistoryEnabled) {
            clipboardManager.syncFromSystemClipboard()
        }
    }

    protected open fun activeInputConnection(): InputConnection? = currentInputConnection

    override fun onCreate() {
        super.onCreate()
        settings = WordMindEngineRegistry.getSettings(this)
        correctionEngine = WordMindEngineRegistry.getCorrectionEngine(this)
        learningEngine = WordMindEngineRegistry.getLearningEngine(this)
        clipboardManager = ClipboardManager(this)

        systemClipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? AndroidClipboardManager
        try {
            systemClipboard?.addPrimaryClipChangedListener(clipboardListener)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        keyboardView?.releaseTransientUi()
        try {
            systemClipboard?.removePrimaryClipChangedListener(clipboardListener)
        } catch (_: Exception) {
        }
        keyboardView = null
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN && ::correctionEngine.isInitialized) {
            val keep = if (level >= TRIM_MEMORY_BACKGROUND) 32 else 64
            correctionEngine.normalizer.trimCache(keep)
            if (composingWord.isEmpty()) {
                latestResult = null
            }
            keyboardView?.releaseTransientUi()
        }
    }

    override fun onCreateInputView(): View {
        val view = WordMindKeyboardView(
            context = this,
            layoutManager = layoutManager,
            clipboardManager = clipboardManager,
            listener = this
        )
        keyboardView = view
        view.applyPreferences(settings.current())
        syncStrip()
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        composingWord.clear()
        latestResult = null
        lastAutoUndo = null
        lastSpaceTimestampMs = 0L

        layoutManager.configureForEditor(info)
        updateAutoShift(info)

        keyboardView?.apply {
            resetToolbarOverride()
            applyPreferences(settings.current())
            refreshShiftAndAction()
        }
        syncStrip()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (composingWord.isNotEmpty()) {
            activeInputConnection()?.finishComposingText()
            composingWord.clear()
        }
        latestResult = null
        lastAutoUndo = null
        keyboardView?.releaseTransientUi()
        super.onFinishInputView(finishingInput)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.applyPreferences(settings.current())
        syncStrip()
    }

    override fun onCommitChar(text: String) {
        if (text.isEmpty()) return
        val ic = activeInputConnection()
        keyboardView?.hideAltChars()
        lastSpaceTimestampMs = 0L

        if (text.length == 1) {
            val ch = text[0]
            val isWordChar = ch.isLetter() || (ch == '\'' && composingWord.isNotEmpty())
            if (isWordChar && layoutManager.activeMode == KeyboardMode.ALPHABET &&
                layoutManager.currentFieldType != FieldType.PASSWORD
            ) {
                lastAutoUndo = null
                val emitted = if (layoutManager.shiftMode != ShiftMode.OFF) {
                    ch.uppercaseChar()
                } else {
                    ch.lowercaseChar()
                }
                composingWord.append(emitted)
                ic?.setComposingText(composingWord.toString(), 1)
                layoutManager.consumeSingleShift()
                evaluateComposing()
                keyboardView?.refreshShiftAndAction()
                syncStrip()
                return
            }

            if (isWordChar && layoutManager.currentFieldType == FieldType.PASSWORD) {
                // Sensitive password field: commit directly without composing or learning
                lastAutoUndo = null
                val emitted = if (layoutManager.shiftMode != ShiftMode.OFF) {
                    ch.uppercaseChar()
                } else {
                    ch.lowercaseChar()
                }
                ic?.commitText(emitted.toString(), 1)
                layoutManager.consumeSingleShift()
                keyboardView?.refreshShiftAndAction()
                syncStrip()
                return
            }

            if (text in WORD_ENDING_PUNCTUATION) {
                if (composingWord.isNotEmpty()) {
                    commitComposingWithSeparator(text)
                } else {
                    lastAutoUndo = null
                    ic?.commitText(text, 1)
                    if (text in SENTENCE_ENDING_PUNCTUATION) {
                        updateAutoShift(currentInputEditorInfo)
                    }
                    keyboardView?.refreshShiftAndAction()
                    syncStrip()
                }
                return
            }
        }

        // Multi-char (.com), digits, @, /, or symbol characters flush composing raw cleanly
        lastAutoUndo = null
        if (composingWord.isNotEmpty()) {
            val raw = composingWord.toString()
            ic?.commitText(raw, 1)
            composingWord.clear()
            latestResult = null
        }
        ic?.commitText(text, 1)
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    override fun onSpace() {
        val ic = activeInputConnection()
        keyboardView?.hideAltChars()

        if (composingWord.isNotEmpty()) {
            lastSpaceTimestampMs = SystemClock.uptimeMillis()
            commitComposingWithSeparator(" ")
            return
        }

        lastAutoUndo = null
        val prefs = settings.current()
        val now = SystemClock.uptimeMillis()
        val isDoubleTap = prefs.doubleSpacePeriod &&
            lastSpaceTimestampMs > 0L &&
            (now - lastSpaceTimestampMs) in 0L..900L

        if (isDoubleTap && layoutManager.currentFieldType == FieldType.TEXT) {
            val before = ic?.getTextBeforeCursor(4, 0)?.toString().orEmpty()
            if (before.endsWith(" ") && before.length >= 2) {
                val charBeforeSpace = before[before.length - 2]
                if (charBeforeSpace.isLetterOrDigit() || charBeforeSpace in DOUBLE_SPACE_TRAIL_CHARS) {
                    ic?.deleteSurroundingText(1, 0)
                    ic?.commitText(". ", 1)
                    lastSpaceTimestampMs = 0L
                    updateAutoShift(currentInputEditorInfo)
                    keyboardView?.refreshShiftAndAction()
                    syncStrip()
                    return
                }
            }
        }

        ic?.commitText(" ", 1)
        lastSpaceTimestampMs = now
        updateAutoShift(currentInputEditorInfo)
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    override fun onBackspace() {
        val ic = activeInputConnection()
        keyboardView?.hideAltChars()
        lastSpaceTimestampMs = 0L

        if (composingWord.isNotEmpty()) {
            composingWord.deleteCharAt(composingWord.length - 1)
            if (composingWord.isEmpty()) {
                ic?.commitText("", 1)
                latestResult = null
                updateAutoShift(currentInputEditorInfo)
            } else {
                ic?.setComposingText(composingWord.toString(), 1)
                evaluateComposing()
            }
            keyboardView?.refreshShiftAndAction()
            syncStrip()
            return
        }

        val undo = lastAutoUndo
        if (undo != null) {
            performAutoCorrectUndo(undo, ic)
            return
        }

        val selected = ic?.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic?.deleteSurroundingText(1, 0)
        }
        updateAutoShift(currentInputEditorInfo)
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    override fun onEnter() {
        val ic = activeInputConnection()
        keyboardView?.hideAltChars()
        lastSpaceTimestampMs = 0L

        if (composingWord.isNotEmpty()) {
            commitComposingWithSeparator("")
        }
        lastAutoUndo = null

        val action = layoutManager.currentEditorAction
        if (action != EditorActionType.ENTER) {
            ic?.performEditorAction(action.imeAction)
        } else {
            ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            updateAutoShift(currentInputEditorInfo)
        }
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    override fun onShiftToggle() {
        layoutManager.cycleShift()
        keyboardView?.refreshShiftAndAction()
    }

    override fun onSwitchMode(mode: KeyboardMode) {
        if (mode == KeyboardMode.CLIPBOARD && settings.current().clipboardHistoryEnabled) {
            clipboardManager.syncFromSystemClipboard()
        }
        layoutManager.switchMode(mode)
        keyboardView?.renderActiveMode(force = false)
        syncStrip()
    }

    override fun onMoveCursor(deltaX: Int, deltaY: Int, extendSelection: Boolean) {
        val ic = activeInputConnection() ?: return
        if (dyZero(deltaY) && deltaX != 0) {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted != null && extracted.text != null) {
                val len = extracted.text.length
                val anchor = extracted.selectionStart.coerceIn(0, len)
                val end = (extracted.selectionEnd + deltaX).coerceIn(0, len)
                if (extendSelection) {
                    ic.setSelection(anchor, end)
                } else {
                    ic.setSelection(end, end)
                }
                return
            }
        }

        val keyCode = when {
            deltaX < 0 -> KeyEvent.KEYCODE_DPAD_LEFT
            deltaX > 0 -> KeyEvent.KEYCODE_DPAD_RIGHT
            deltaY < 0 -> KeyEvent.KEYCODE_DPAD_UP
            else -> KeyEvent.KEYCODE_DPAD_DOWN
        }
        sendDpadKey(ic, keyCode, extendSelection)
    }

    override fun onWordJump(forward: Boolean, extendSelection: Boolean) {
        val ic = activeInputConnection() ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null && extracted.text != null) {
            val txt = extracted.text.toString()
            val len = txt.length
            var pos = extracted.selectionEnd.coerceIn(0, len)
            if (forward) {
                while (pos < len && txt[pos].isWhitespace()) pos++
                while (pos < len && !txt[pos].isWhitespace()) pos++
            } else {
                while (pos > 0 && txt[pos - 1].isWhitespace()) pos--
                while (pos > 0 && !txt[pos - 1].isWhitespace()) pos--
            }
            if (extendSelection) {
                ic.setSelection(extracted.selectionStart.coerceIn(0, len), pos)
            } else {
                ic.setSelection(pos, pos)
            }
            return
        }
        val key = if (forward) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val meta = KeyEvent.META_CTRL_ON or (if (extendSelection) KeyEvent.META_SHIFT_ON else 0)
        ic.sendKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, key, 0, meta))
        ic.sendKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, key, 0, meta))
    }

    override fun onLineEdge(end: Boolean, extendSelection: Boolean) {
        val ic = activeInputConnection() ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null && extracted.text != null) {
            val txt = extracted.text.toString()
            val len = txt.length
            val cur = extracted.selectionEnd.coerceIn(0, len)
            val target = if (end) {
                val nl = txt.indexOf('\n', cur)
                if (nl >= 0) nl else len
            } else {
                val nl = txt.lastIndexOf('\n', (cur - 1).coerceAtLeast(0))
                if (cur == 0) 0 else if (nl >= 0) nl + 1 else 0
            }
            if (extendSelection) {
                ic.setSelection(extracted.selectionStart.coerceIn(0, len), target)
            } else {
                ic.setSelection(target, target)
            }
            return
        }
        val key = if (end) KeyEvent.KEYCODE_MOVE_END else KeyEvent.KEYCODE_MOVE_HOME
        sendDpadKey(ic, key, extendSelection)
    }

    override fun onSelectAll() {
        activeInputConnection()?.performContextMenuAction(android.R.id.selectAll)
    }

    override fun onCut() {
        activeInputConnection()?.performContextMenuAction(android.R.id.cut)
        if (settings.current().clipboardHistoryEnabled) {
            clipboardManager.syncFromSystemClipboard()
        }
    }

    override fun onCopy() {
        activeInputConnection()?.performContextMenuAction(android.R.id.copy)
        if (settings.current().clipboardHistoryEnabled) {
            clipboardManager.syncFromSystemClipboard()
        }
    }

    override fun onPasteText(text: String) {
        val ic = activeInputConnection() ?: return
        if (composingWord.isNotEmpty()) {
            ic.finishComposingText()
            composingWord.clear()
            latestResult = null
        }
        ic.commitText(text, 1)
        lastAutoUndo = null
        syncStrip()
    }

    override fun onUndoAction() {
        val undo = lastAutoUndo
        if (undo != null && composingWord.isEmpty()) {
            performAutoCorrectUndo(undo, activeInputConnection())
        } else {
            activeInputConnection()?.performContextMenuAction(android.R.id.undo)
        }
    }

    override fun onRedoAction() {
        activeInputConnection()?.performContextMenuAction(android.R.id.redo)
    }

    override fun onOpenSettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    override fun onTogglePhonetic() {
        val next = !settings.current().phoneticCorrectionEnabled
        settings.setPhoneticCorrectionEnabled(next)
        if (!next && composingWord.isNotEmpty()) {
            latestResult = null
        } else {
            evaluateComposing()
        }
        syncStrip()
    }

    override fun onSuggestionPicked(rawWord: String, chosenWord: String) {
        val ic = activeInputConnection()
        val ctx = extractLeftContext(ic, rawWord)
        val cased = applyCasing(rawWord, chosenWord)
        ic?.commitText("$cased ", 1)
        composingWord.clear()
        latestResult = null
        lastAutoUndo = null
        lastSpaceTimestampMs = SystemClock.uptimeMillis()

        if (layoutManager.allowPersonalizedLearning) {
            learningEngine.recordCorrectionAccepted(rawWord, cased, ctx.prev1)
        }
        updateAutoShift(currentInputEditorInfo)
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    override fun onKeepRawPicked(rawWord: String) {
        val ic = activeInputConnection()
        val ctx = extractLeftContext(ic, rawWord)
        ic?.commitText("$rawWord ", 1)
        composingWord.clear()
        latestResult = null
        lastAutoUndo = null
        lastSpaceTimestampMs = SystemClock.uptimeMillis()

        if (layoutManager.allowPersonalizedLearning) {
            learningEngine.addCustomWord(rawWord)
            learningEngine.recordCommittedWord(rawWord, ctx.prev1)
        }
        updateAutoShift(currentInputEditorInfo)
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    override fun onUndoAutoCorrect() {
        val undo = lastAutoUndo ?: return
        performAutoCorrectUndo(undo, activeInputConnection())
    }

    override fun onEmojiSelected(emoji: String) {
        val ic = activeInputConnection() ?: return
        if (composingWord.isNotEmpty()) {
            if (layoutManager.currentFieldType == FieldType.PASSWORD) {
                ic.finishComposingText()
                composingWord.clear()
            } else {
                commitComposingWithSeparator("")
            }
        }
        ic.commitText(emoji, 1)
        lastAutoUndo = null
        syncStrip()
    }

    override fun onShowAltChars(anchorTag: String, alts: List<String>) {
        keyboardView?.showAltChars(alts)
    }

    override fun onKeyFeedback(feedbackType: KeyFeedbackType) {
        val prefs = settings.current()
        KeyboardViewStyler.emitFeedback(
            context = this,
            vibrate = prefs.vibrateOnKeypress,
            vibrateMs = prefs.vibrationDurationMs,
            sound = prefs.soundOnKeypress,
            type = feedbackType
        )
    }

    fun currentComposingWord(): String = composingWord.toString()

    fun currentAutoUndo(): AutoCorrectUndo? = lastAutoUndo

    private fun performAutoCorrectUndo(undo: AutoCorrectUndo, ic: InputConnection?) {
        val targetSuffix = undo.corrected + undo.separator
        val before = ic?.getTextBeforeCursor(targetSuffix.length + 4, 0)?.toString()
        if (before == null || before.endsWith(targetSuffix)) {
            ic?.deleteSurroundingText(targetSuffix.length, 0)
            composingWord.clear()
            composingWord.append(undo.original)
            ic?.setComposingText(undo.original, 1)
            if (layoutManager.allowPersonalizedLearning) {
                learningEngine.recordCorrectionRejected(undo.original, undo.corrected)
            }
            lastAutoUndo = null
            evaluateComposing()
        } else {
            lastAutoUndo = null
            ic.deleteSurroundingText(1, 0)
        }
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    private fun commitComposingWithSeparator(separator: String) {
        val ic = activeInputConnection()
        val raw = composingWord.toString()
        val ctx = extractLeftContext(ic, raw)
        val prefs = settings.current()

        val shouldAutoCorrect = prefs.phoneticCorrectionEnabled &&
            layoutManager.currentFieldType == FieldType.TEXT

        val result = if (shouldAutoCorrect) {
            WordMindEngineRegistry.evaluateWord(
                engine = correctionEngine,
                rawToken = raw,
                previousWord = ctx.prev1,
                previousTwoWord = ctx.prev2,
                isSentenceStart = ctx.isSentenceStart,
                autoCorrectThreshold = prefs.autoCorrectThreshold
            )
        } else {
            null
        }

        val committed = result?.finalOutput ?: raw
        ic?.commitText("$committed$separator", 1)

        composingWord.clear()
        latestResult = null

        lastAutoUndo = if (result != null && result.wasAutoCorrected) {
            AutoCorrectUndo(original = raw, corrected = committed, separator = separator)
        } else {
            null
        }

        if (layoutManager.allowPersonalizedLearning) {
            learningEngine.recordCommittedWord(committed, ctx.prev1)
        }

        if (separator in SENTENCE_ENDING_PUNCTUATION) {
            updateAutoShift(currentInputEditorInfo)
        } else {
            layoutManager.consumeSingleShift()
        }
        keyboardView?.refreshShiftAndAction()
        syncStrip()
    }

    private fun evaluateComposing() {
        val prefs = settings.current()
        if (composingWord.isEmpty() ||
            !prefs.phoneticCorrectionEnabled ||
            layoutManager.currentFieldType == FieldType.PASSWORD
        ) {
            latestResult = null
            return
        }
        val raw = composingWord.toString()
        val ctx = extractLeftContext(activeInputConnection(), raw)
        latestResult = WordMindEngineRegistry.evaluateWord(
            engine = correctionEngine,
            rawToken = raw,
            previousWord = ctx.prev1,
            previousTwoWord = ctx.prev2,
            isSentenceStart = ctx.isSentenceStart,
            autoCorrectThreshold = prefs.autoCorrectThreshold
        )
    }

    private data class LeftContext(
        val prev1: String?,
        val prev2: String?,
        val isSentenceStart: Boolean
    )

    private fun extractLeftContext(ic: InputConnection?, activeComposing: String): LeftContext {
        val rawBefore = ic?.getTextBeforeCursor(96, 0)?.toString().orEmpty()
        val committedLen = if (activeComposing.isNotEmpty() && rawBefore.endsWith(activeComposing)) {
            rawBefore.length - activeComposing.length
        } else {
            rawBefore.length
        }

        var trimIdx = committedLen - 1
        while (trimIdx >= 0 && rawBefore[trimIdx].isWhitespace()) {
            trimIdx--
        }
        val sentenceStart = trimIdx < 0 || rawBefore[trimIdx].let {
            it == '.' || it == '!' || it == '?' || it == '\n'
        }

        // Backwards scan for the last two word tokens without Regex or List allocations
        var prev1: String? = null
        var prev2: String? = null
        var i = committedLen - 1
        while (i >= 0) {
            while (i >= 0 && !isContextWordChar(rawBefore[i])) {
                i--
            }
            if (i < 0) break
            val end = i + 1
            while (i >= 0 && isContextWordChar(rawBefore[i])) {
                i--
            }
            val token = rawBefore.substring(i + 1, end)
            if (prev1 == null) {
                prev1 = token
            } else {
                prev2 = token
                break
            }
        }
        return LeftContext(
            prev1 = prev1,
            prev2 = prev2,
            isSentenceStart = sentenceStart
        )
    }

    private fun isContextWordChar(c: Char): Boolean =
        (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') || c == '\''

    private fun updateAutoShift(info: EditorInfo?) {
        if (layoutManager.shiftMode == ShiftMode.CAPS_LOCK) return
        val prefs = settings.current()
        if (!prefs.autoCapitalize ||
            layoutManager.currentFieldType == FieldType.PASSWORD ||
            layoutManager.currentFieldType == FieldType.EMAIL ||
            layoutManager.currentFieldType == FieldType.URL
        ) {
            layoutManager.setShift(ShiftMode.OFF)
            return
        }

        val ic = activeInputConnection()
        val ctx = extractLeftContext(ic, composingWord.toString())
        val capsFlag = if (info != null && ic != null) {
            ic.getCursorCapsMode(info.inputType)
        } else {
            0
        }
        layoutManager.setShift(if (ctx.isSentenceStart || capsFlag != 0) ShiftMode.SINGLE else ShiftMode.OFF)
    }

    private fun syncStrip() {
        val prefs = settings.current()
        keyboardView?.updateTopStrip(
            rawComposing = composingWord.toString(),
            correctionResult = latestResult,
            lastUndoOriginal = lastAutoUndo?.original,
            lastUndoCorrected = lastAutoUndo?.corrected,
            isSensitiveField = layoutManager.currentFieldType == FieldType.PASSWORD,
            phoneticEnabled = prefs.phoneticCorrectionEnabled
        )
    }

    private fun sendDpadKey(ic: InputConnection, keyCode: Int, extendSelection: Boolean) {
        val meta = if (extendSelection) KeyEvent.META_SHIFT_ON else 0
        ic.sendKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun dyZero(dy: Int): Boolean = dy == 0

    private fun applyCasing(originalCore: String, replacementLower: String): String {
        if (replacementLower == "i") return "I"
        if (originalCore.isEmpty()) return replacementLower
        return when {
            originalCore.length > 1 && originalCore.all { it.isUpperCase() } ->
                replacementLower.uppercase(Locale.US)
            originalCore.first().isUpperCase() ->
                replacementLower.replaceFirstChar { it.uppercaseChar() }
            else -> replacementLower
        }
    }

    companion object {
        private val WORD_ENDING_PUNCTUATION = setOf(".", ",", "!", "?", ";", ":")
        private val SENTENCE_ENDING_PUNCTUATION = setOf(".", "!", "?")
        private val DOUBLE_SPACE_TRAIL_CHARS = setOf(')', '"', '\'', ']')
    }
}
