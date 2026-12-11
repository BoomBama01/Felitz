package com.example.wordmind.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import com.example.wordmind.ime.KeyboardThemePalette
import java.util.Locale

/**
 * Full QWERTY keyboard with optional dedicated number row, Shift / Caps Lock,
 * long-press Backspace repeat, field-aware Email/URL shortcuts, editor-action Enter key,
 * and long-press alternative character triggers.
 */
class AlphabetKeyboard(
    context: Context,
    private val layoutManager: KeyboardLayoutManager,
    private val listener: KeyboardActionListener
) : LinearLayout(context) {

    private val letterKeys = mutableListOf<TextView>()
    private var shiftKeyView: TextView? = null
    private var enterKeyView: TextView? = null
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var isRepeatingBackspace = false
    private var lastShiftUpper: Boolean? = null
    private var lastRenderedShiftMode: ShiftMode? = null
    private var lastRenderedPalette: KeyboardThemePalette? = null
    private var lastRenderedAction: EditorActionType? = null

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (!isRepeatingBackspace) return
            listener.onBackspace()
            listener.onKeyFeedback(KeyFeedbackType.DELETE)
            repeatHandler.postDelayed(this, 55L)
        }
    }

    init {
        orientation = VERTICAL
    }

    fun render(
        palette: KeyboardThemePalette,
        showNumberRow: Boolean,
        heightScale: Float
    ) {
        stopBackspaceRepeat()
        removeAllViews()
        letterKeys.clear()
        shiftKeyView = null
        enterKeyView = null
        lastShiftUpper = null
        lastRenderedShiftMode = null
        lastRenderedPalette = null
        lastRenderedAction = layoutManager.currentEditorAction

        val keyHeightPx = layoutManager.computeKeyHeightPx(context, heightScale, compactRow = false)
        val numHeightPx = layoutManager.computeKeyHeightPx(context, heightScale, compactRow = true)

        if (showNumberRow) {
            val numRow = createRow()
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").forEach { digit ->
                numRow.addView(
                    buildKey(
                        label = digit,
                        heightPx = numHeightPx,
                        weight = 1f,
                        fill = palette.keyAltFill,
                        textColor = palette.keyText,
                        palette = palette,
                        tagName = "wm_key_$digit",
                        contentDesc = digit,
                        textSizeSp = 15f
                    ) {
                        listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                        listener.onCommitChar(digit)
                    }
                )
            }
            addView(numRow)
        }

        // QWERTY Row 1
        val row1 = createRow()
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").forEach { letter ->
            val hint = if (!showNumberRow) KeyboardLayoutManager.TOP_ROW_DIGITS[letter] else null
            val key = buildLetterKey(letter, hint, keyHeightPx, palette, showNumberRow)
            letterKeys.add(key)
            row1.addView(key)
        }
        addView(row1)

        // QWERTY Row 2
        val row2 = createRow().apply {
            val inset = KeyboardViewStyler.dp(context, 14f)
            setPadding(inset, 0, inset, 0)
        }
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").forEach { letter ->
            val key = buildLetterKey(letter, null, keyHeightPx, palette, showNumberRow)
            letterKeys.add(key)
            row2.addView(key)
        }
        addView(row2)

        // QWERTY Row 3: Shift + z..m + Backspace
        val row3 = createRow()
        val shiftBtn = buildKey(
            label = shiftGlyph(),
            heightPx = keyHeightPx,
            weight = 1.48f,
            fill = palette.keyAltFill,
            textColor = palette.keyText,
            palette = palette,
            tagName = "wm_key_shift",
            contentDesc = "Shift",
            textSizeSp = 18f
        ) {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onShiftToggle()
        }
        shiftKeyView = shiftBtn
        row3.addView(shiftBtn)

        listOf("z", "x", "c", "v", "b", "n", "m").forEach { letter ->
            val key = buildLetterKey(letter, null, keyHeightPx, palette, showNumberRow)
            letterKeys.add(key)
            row3.addView(key)
        }

        val backspaceBtn = buildBackspaceKey(keyHeightPx, palette)
        row3.addView(backspaceBtn)
        addView(row3)

        // Bottom Row (field-aware Email/URL shortcuts vs standard , / .)
        val row4 = createRow()
        row4.addView(
            buildKey(
                label = "?123",
                heightPx = keyHeightPx,
                weight = 1.45f,
                fill = palette.keyAltFill,
                textColor = palette.keySecondaryText,
                palette = palette,
                tagName = "wm_key_symbols",
                contentDesc = "Numbers and symbols",
                textSizeSp = 14f
            ) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onSwitchMode(KeyboardMode.SYMBOLS_1)
            }
        )

        val leftExtra = when (layoutManager.currentFieldType) {
            FieldType.EMAIL -> "@"
            FieldType.URL -> "/"
            else -> ","
        }
        row4.addView(
            buildKey(
                label = leftExtra,
                heightPx = keyHeightPx,
                weight = 0.95f,
                fill = palette.keyAltFill,
                textColor = palette.keyText,
                palette = palette,
                tagName = "wm_key_left_punct",
                contentDesc = leftExtra,
                textSizeSp = 17f,
                altChars = layoutManager.alternativesFor(leftExtra, showNumberRow)
            ) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar(leftExtra)
            }
        )

        val spaceLabel = when (layoutManager.currentFieldType) {
            FieldType.PASSWORD -> "Space • Private"
            FieldType.EMAIL -> "Email"
            FieldType.URL -> "URL"
            else -> "WordMind"
        }
        row4.addView(
            buildKey(
                label = spaceLabel,
                heightPx = keyHeightPx,
                weight = 3.8f,
                fill = palette.keyFill,
                textColor = palette.keySecondaryText,
                palette = palette,
                tagName = "wm_key_space",
                contentDesc = "Space",
                textSizeSp = 13f
            ) {
                listener.onKeyFeedback(KeyFeedbackType.SPACE)
                listener.onSpace()
            }
        )

        val rightExtra = when (layoutManager.currentFieldType) {
            FieldType.EMAIL, FieldType.URL -> ".com"
            else -> "."
        }
        row4.addView(
            buildKey(
                label = rightExtra,
                heightPx = keyHeightPx,
                weight = if (rightExtra == ".com") 1.15f else 0.95f,
                fill = palette.keyAltFill,
                textColor = palette.keyText,
                palette = palette,
                tagName = "wm_key_period",
                contentDesc = if (rightExtra == ".") "Period" else rightExtra,
                textSizeSp = if (rightExtra == ".com") 13f else 17f,
                altChars = layoutManager.alternativesFor(".", showNumberRow)
            ) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar(rightExtra)
            }
        )

        val enterAction = layoutManager.currentEditorAction
        val enterBtn = buildKey(
            label = enterAction.label,
            heightPx = keyHeightPx,
            weight = 1.55f,
            fill = palette.accent,
            textColor = if (palette.accentFill == palette.background) palette.keyText else android.graphics.Color.WHITE,
            palette = palette,
            tagName = "wm_key_enter",
            contentDesc = enterAction.label,
            textSizeSp = if (enterAction.label.length > 2) 13f else 18f
        ) {
            listener.onKeyFeedback(KeyFeedbackType.ENTER)
            listener.onEnter()
        }
        enterKeyView = enterBtn
        row4.addView(enterBtn)
        addView(row4)

        refreshShiftUi(palette)
    }

    fun refreshShiftUi(palette: KeyboardThemePalette) {
        val currentShift = layoutManager.shiftMode
        val upper = currentShift != ShiftMode.OFF
        if (lastShiftUpper != upper) {
            lastShiftUpper = upper
            for (i in letterKeys.indices) {
                val btn = letterKeys[i]
                val base = (btn.getTag(TAG_BASE_LETTER) as? String) ?: btn.text.toString().lowercase(Locale.US)
                btn.text = if (upper) base.uppercase(Locale.US) else base
            }
        }
        if (lastRenderedShiftMode != currentShift || lastRenderedPalette != palette) {
            lastRenderedShiftMode = currentShift
            lastRenderedPalette = palette
            shiftKeyView?.let { btn ->
                btn.text = shiftGlyph()
                val (fill, txt, border) = when (currentShift) {
                    ShiftMode.OFF -> Triple(palette.keyAltFill, palette.keyText, palette.keyBorder)
                    ShiftMode.SINGLE -> Triple(palette.accentFill, palette.accentText, palette.accent)
                    ShiftMode.CAPS_LOCK -> Triple(palette.suggestFill, palette.suggestText, palette.suggestBorder)
                }
                btn.setTextColor(txt)
                btn.background = KeyboardViewStyler.keyBackground(context, palette, fill, border)
            }
        }
    }

    fun refreshEditorAction() {
        val action = layoutManager.currentEditorAction
        if (lastRenderedAction == action) return
        lastRenderedAction = action
        enterKeyView?.let { btn ->
            btn.text = action.label
            btn.contentDescription = action.label
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (action.label.length > 2) 13f else 18f)
        }
    }

    fun stopBackspaceRepeat() {
        isRepeatingBackspace = false
        repeatHandler.removeCallbacks(backspaceRepeatRunnable)
    }

    private fun buildLetterKey(
        baseLetter: String,
        topHint: String?,
        heightPx: Int,
        palette: KeyboardThemePalette,
        showNumberRow: Boolean
    ): TextView {
        val alts = layoutManager.alternativesFor(baseLetter, showNumberRow)
        val tagName = "wm_key_$baseLetter"
        return buildKey(
            label = baseLetter,
            heightPx = heightPx,
            weight = 1f,
            fill = palette.keyFill,
            textColor = palette.keyText,
            palette = palette,
            tagName = tagName,
            contentDesc = baseLetter,
            textSizeSp = 18f,
            altChars = alts
        ) {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            val upper = layoutManager.shiftMode != ShiftMode.OFF
            listener.onCommitChar(if (upper) baseLetter.uppercase(Locale.US) else baseLetter)
        }.apply {
            setTag(TAG_BASE_LETTER, baseLetter)
            if (topHint != null) setTag(TAG_TOP_HINT, topHint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBackspaceKey(heightPx: Int, palette: KeyboardThemePalette): TextView {
        return TextView(context).apply {
            text = "⌫"
            tag = "wm_key_backspace"
            contentDescription = "Backspace"
            setTextColor(palette.keyText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            isSingleLine = true
            minimumHeight = heightPx
            background = KeyboardViewStyler.keyBackground(context, palette, palette.keyAltFill)
            layoutParams = LayoutParams(0, heightPx, 1.48f).apply {
                val m = KeyboardViewStyler.dp(context, 2f)
                marginStart = m
                marginEnd = m
            }
            setOnClickListener {
                listener.onKeyFeedback(KeyFeedbackType.DELETE)
                listener.onBackspace()
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.isPressed = true
                        listener.onKeyFeedback(KeyFeedbackType.DELETE)
                        listener.onBackspace()
                        isRepeatingBackspace = true
                        repeatHandler.removeCallbacks(backspaceRepeatRunnable)
                        repeatHandler.postDelayed(backspaceRepeatRunnable, 380L)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        stopBackspaceRepeat()
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun buildKey(
        label: String,
        heightPx: Int,
        weight: Float,
        fill: Int,
        textColor: Int,
        palette: KeyboardThemePalette,
        tagName: String,
        contentDesc: String,
        textSizeSp: Float,
        altChars: List<String> = emptyList(),
        onTap: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            tag = tagName
            contentDescription = contentDesc
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            isSingleLine = true
            minimumHeight = heightPx
            background = KeyboardViewStyler.keyBackground(context, palette, fill)
            layoutParams = LayoutParams(0, heightPx, weight).apply {
                val m = KeyboardViewStyler.dp(context, 2f)
                marginStart = m
                marginEnd = m
            }
            setOnClickListener { onTap() }
            if (altChars.isNotEmpty()) {
                setOnLongClickListener {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onShowAltChars(tagName, altChars)
                    true
                }
            }
        }
    }

    private fun createRow(): LinearLayout = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = KeyboardViewStyler.dp(context, 5f)
        }
    }

    private fun shiftGlyph(): String = when (layoutManager.shiftMode) {
        ShiftMode.OFF -> "⇧"
        ShiftMode.SINGLE -> "⬆"
        ShiftMode.CAPS_LOCK -> "⇪"
    }

    companion object {
        private const val TAG_BASE_LETTER = 0x7f010001
        private const val TAG_TOP_HINT = 0x7f010002
    }
}
