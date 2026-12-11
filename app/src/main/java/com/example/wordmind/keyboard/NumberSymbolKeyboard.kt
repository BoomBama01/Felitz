package com.example.wordmind.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import com.example.wordmind.ime.KeyboardThemePalette

/**
 * Number, symbol page 1 (?123), symbol page 2 (=\<), and dedicated Phone / Numeric keypad.
 */
class NumberSymbolKeyboard(
    context: Context,
    private val layoutManager: KeyboardLayoutManager,
    private val listener: KeyboardActionListener
) : LinearLayout(context) {

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var isRepeatingBackspace = false

    private val repeatRunnable = object : Runnable {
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
        mode: KeyboardMode,
        palette: KeyboardThemePalette,
        heightScale: Float
    ) {
        stopBackspaceRepeat()
        removeAllViews()
        val keyHeightPx = layoutManager.computeKeyHeightPx(context, heightScale, compactRow = false)

        when (mode) {
            KeyboardMode.NUMBER_PAD -> renderNumberPad(palette, keyHeightPx)
            KeyboardMode.SYMBOLS_2 -> renderSymbolsPage2(palette, keyHeightPx)
            else -> renderSymbolsPage1(palette, keyHeightPx)
        }
    }

    fun stopBackspaceRepeat() {
        isRepeatingBackspace = false
        repeatHandler.removeCallbacks(repeatRunnable)
    }

    private fun renderSymbolsPage1(palette: KeyboardThemePalette, keyHeightPx: Int) {
        addSymbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), palette, keyHeightPx)
        addSymbolRow(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), palette, keyHeightPx)

        val row3 = createRow()
        row3.addView(
            buildKey("=\\<", keyHeightPx, 1.48f, palette.keyAltFill, palette.accent, palette, "wm_sym_page2", "More symbols", 13f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onSwitchMode(KeyboardMode.SYMBOLS_2)
            }
        )
        listOf("*", "\"", "'", ":", ";", "!", "?").forEach { sym ->
            row3.addView(
                buildKey(sym, keyHeightPx, 1f, palette.keyFill, palette.keyText, palette, "wm_sym_$sym", sym, 17f) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onCommitChar(sym)
                }
            )
        }
        row3.addView(buildBackspaceKey(keyHeightPx, 1.48f, palette))
        addView(row3)

        addBottomRow("ABC", ",", ".", palette, keyHeightPx)
    }

    private fun renderSymbolsPage2(palette: KeyboardThemePalette, keyHeightPx: Int) {
        addSymbolRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ"), palette, keyHeightPx)
        addSymbolRow(listOf("£", "€", "¥", "^", "°", "=", "{", "}", "\\"), palette, keyHeightPx, insetDp = 12f)

        val row3 = createRow()
        row3.addView(
            buildKey("?123", keyHeightPx, 1.48f, palette.keyAltFill, palette.accent, palette, "wm_sym_page1", "Numbers and basic symbols", 13f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onSwitchMode(KeyboardMode.SYMBOLS_1)
            }
        )
        listOf("%", "©", "®", "™", "✓", "[", "]").forEach { sym ->
            row3.addView(
                buildKey(sym, keyHeightPx, 1f, palette.keyFill, palette.keyText, palette, "wm_sym2_$sym", sym, 16f) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onCommitChar(sym)
                }
            )
        }
        row3.addView(buildBackspaceKey(keyHeightPx, 1.48f, palette))
        addView(row3)

        addBottomRow("ABC", "<", ">", palette, keyHeightPx)
    }

    private fun renderNumberPad(palette: KeyboardThemePalette, keyHeightPx: Int) {
        val isPhone = layoutManager.currentFieldType == FieldType.PHONE
        val padRows = listOf(
            listOf("1", "2", "3", "-"),
            listOf("4", "5", "6", "+"),
            listOf("7", "8", "9", "⌫")
        )
        padRows.forEach { items ->
            val row = createRow()
            items.forEach { item ->
                if (item == "⌫") {
                    row.addView(buildBackspaceKey(keyHeightPx, 1f, palette))
                } else {
                    val isOp = item == "-" || item == "+"
                    row.addView(
                        buildKey(
                            label = item,
                            heightPx = keyHeightPx,
                            weight = 1f,
                            fill = if (isOp) palette.keyAltFill else palette.keyFill,
                            textColor = palette.keyText,
                            palette = palette,
                            tagName = "wm_pad_$item",
                            contentDesc = item,
                            textSizeSp = 19f
                        ) {
                            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                            listener.onCommitChar(item)
                        }
                    )
                }
            }
            addView(row)
        }

        val row4 = createRow()
        val leftKey = if (isPhone) "*" else "."
        val rightKey = if (isPhone) "#" else ","
        row4.addView(
            buildKey(leftKey, keyHeightPx, 1f, palette.keyAltFill, palette.keyText, palette, "wm_pad_left", leftKey, 19f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar(leftKey)
            }
        )
        row4.addView(
            buildKey("0", keyHeightPx, 1f, palette.keyFill, palette.keyText, palette, "wm_pad_0", "0", 19f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar("0")
            }
        )
        row4.addView(
            buildKey(rightKey, keyHeightPx, 1f, palette.keyAltFill, palette.keyText, palette, "wm_pad_right", rightKey, 19f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar(rightKey)
            }
        )
        val action = layoutManager.currentEditorAction
        row4.addView(
            buildKey(
                label = action.label,
                heightPx = keyHeightPx,
                weight = 1f,
                fill = palette.accent,
                textColor = Color.WHITE,
                palette = palette,
                tagName = "wm_key_enter",
                contentDesc = action.label,
                textSizeSp = if (action.label.length > 2) 13f else 18f
            ) {
                listener.onKeyFeedback(KeyFeedbackType.ENTER)
                listener.onEnter()
            }
        )
        addView(row4)
    }

    private fun addSymbolRow(
        symbols: List<String>,
        palette: KeyboardThemePalette,
        keyHeightPx: Int,
        insetDp: Float = 0f
    ) {
        val row = createRow()
        if (insetDp > 0f) {
            val inset = KeyboardViewStyler.dp(context, insetDp)
            row.setPadding(inset, 0, inset, 0)
        }
        symbols.forEach { sym ->
            val alts = layoutManager.alternativesFor(sym, showNumberRow = true)
            row.addView(
                buildKey(
                    label = sym,
                    heightPx = keyHeightPx,
                    weight = 1f,
                    fill = palette.keyFill,
                    textColor = palette.keyText,
                    palette = palette,
                    tagName = "wm_sym_$sym",
                    contentDesc = sym,
                    textSizeSp = 17f,
                    altChars = alts
                ) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onCommitChar(sym)
                }
            )
        }
        addView(row)
    }

    private fun addBottomRow(
        abcLabel: String,
        leftPunct: String,
        rightPunct: String,
        palette: KeyboardThemePalette,
        keyHeightPx: Int
    ) {
        val row = createRow()
        row.addView(
            buildKey(abcLabel, keyHeightPx, 1.45f, palette.keyAltFill, palette.keyText, palette, "wm_key_abc", "Letters", 14f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onSwitchMode(KeyboardMode.ALPHABET)
            }
        )
        row.addView(
            buildKey(leftPunct, keyHeightPx, 0.95f, palette.keyAltFill, palette.keyText, palette, "wm_sym_left", leftPunct, 17f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar(leftPunct)
            }
        )
        row.addView(
            buildKey("Space", keyHeightPx, 3.8f, palette.keyFill, palette.keySecondaryText, palette, "wm_key_space", "Space", 13f) {
                listener.onKeyFeedback(KeyFeedbackType.SPACE)
                listener.onSpace()
            }
        )
        row.addView(
            buildKey(rightPunct, keyHeightPx, 0.95f, palette.keyAltFill, palette.keyText, palette, "wm_sym_right", rightPunct, 17f) {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onCommitChar(rightPunct)
            }
        )
        val action = layoutManager.currentEditorAction
        row.addView(
            buildKey(action.label, keyHeightPx, 1.55f, palette.accent, Color.WHITE, palette, "wm_key_enter", action.label, if (action.label.length > 2) 13f else 18f) {
                listener.onKeyFeedback(KeyFeedbackType.ENTER)
                listener.onEnter()
            }
        )
        addView(row)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBackspaceKey(heightPx: Int, weight: Float, palette: KeyboardThemePalette): TextView {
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
            layoutParams = LayoutParams(0, heightPx, weight).apply {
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
                        repeatHandler.removeCallbacks(repeatRunnable)
                        repeatHandler.postDelayed(repeatRunnable, 380L)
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
}
