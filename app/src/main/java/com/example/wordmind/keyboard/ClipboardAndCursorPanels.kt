package com.example.wordmind.keyboard

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.wordmind.clipboard.ClipboardEntry
import com.example.wordmind.clipboard.ClipboardManager
import com.example.wordmind.ime.KeyboardThemePalette

/**
 * Local clipboard history panel rendered directly inside the WordMind keyboard window.
 */
class ClipboardPanel(
    context: Context,
    private val clipboardManager: ClipboardManager,
    private val layoutManager: KeyboardLayoutManager,
    private val listener: KeyboardActionListener
) : LinearLayout(context) {

    init {
        orientation = VERTICAL
    }

    fun render(
        palette: KeyboardThemePalette,
        heightScale: Float,
        historyEnabled: Boolean
    ) {
        removeAllViews()
        val dp4 = KeyboardViewStyler.dp(context, 4f)
        val dp8 = KeyboardViewStyler.dp(context, 8f)
        val totalHeightPx = (layoutManager.computeKeyHeightPx(context, heightScale) * 4.4f).toInt()

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp4, 0, dp4, dp4)
        }
        header.addView(
            actionPill("ABC", palette, palette.keyAltFill, palette.keyText, "wm_clip_abc", "Back to letters") {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                listener.onSwitchMode(KeyboardMode.ALPHABET)
            }
        )
        header.addView(
            TextView(context).apply {
                text = "Clipboard History"
                setTextColor(palette.keyText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        header.addView(
            actionPill("Clear", palette, palette.keyAltFill, palette.keySecondaryText, "wm_clip_clear", "Clear unpinned clipboard items") {
                listener.onKeyFeedback(KeyFeedbackType.DELETE)
                clipboardManager.clearUnpinned()
                render(palette, heightScale, historyEnabled)
            }
        )
        addView(header)

        if (!historyEnabled) {
            addView(
                TextView(context).apply {
                    text = "Clipboard history is turned off in WordMind Settings."
                    setTextColor(palette.keySecondaryText)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    setPadding(dp8, dp8 * 3, dp8, dp8 * 3)
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, totalHeightPx - dp8 * 4)
                }
            )
            return
        }

        val entries = clipboardManager.getHistory()
        if (entries.isEmpty()) {
            addView(
                TextView(context).apply {
                    text = "Copied text will appear here locally. Sensitive clips are never saved."
                    setTextColor(palette.keySecondaryText)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    setPadding(dp8 * 2, dp8 * 3, dp8 * 2, dp8 * 3)
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, totalHeightPx - dp8 * 4)
                }
            )
            return
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                (totalHeightPx - KeyboardViewStyler.dp(context, 48f)).coerceAtLeast(KeyboardViewStyler.dp(context, 140f))
            )
        }
        val list = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp4, dp4, dp4, dp4)
        }

        entries.forEachIndexed { idx, entry ->
            list.addView(buildClipRow(entry, idx, palette, heightScale, historyEnabled))
        }
        scroll.addView(list)
        addView(scroll)
    }

    private fun buildClipRow(
        entry: ClipboardEntry,
        index: Int,
        palette: KeyboardThemePalette,
        heightScale: Float,
        historyEnabled: Boolean
    ): LinearLayout {
        val dp4 = KeyboardViewStyler.dp(context, 4f)
        val dp8 = KeyboardViewStyler.dp(context, 8f)
        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp8, dp4, dp4, dp4)
            background = KeyboardViewStyler.keyBackground(
                context,
                palette,
                palette.keyFill,
                if (entry.isPinned) palette.accent else palette.keyBorder,
                radiusDp = 10f
            )
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp4
            }

            addView(
                TextView(context).apply {
                    text = entry.text
                    tag = "wm_clip_paste_$index"
                    contentDescription = "Paste ${entry.text}"
                    setTextColor(palette.keyText)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    minimumHeight = KeyboardViewStyler.dp(context, 46f)
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                        listener.onPasteText(entry.text)
                    }
                }
            )

            addView(
                actionPill(
                    label = if (entry.isPinned) "Pinned" else "Pin",
                    palette = palette,
                    fill = if (entry.isPinned) palette.accentFill else palette.keyAltFill,
                    txtColor = if (entry.isPinned) palette.accentText else palette.keySecondaryText,
                    tagName = "wm_clip_pin_$index",
                    desc = if (entry.isPinned) "Unpin" else "Pin"
                ) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    clipboardManager.togglePin(entry.id)
                    render(palette, heightScale, historyEnabled)
                }
            )

            addView(
                actionPill(
                    label = "✕",
                    palette = palette,
                    fill = palette.keyAltFill,
                    txtColor = palette.keySecondaryText,
                    tagName = "wm_clip_del_$index",
                    desc = "Delete clip"
                ) {
                    listener.onKeyFeedback(KeyFeedbackType.DELETE)
                    clipboardManager.deleteEntry(entry.id)
                    render(palette, heightScale, historyEnabled)
                }
            )
        }
    }

    private fun actionPill(
        label: String,
        palette: KeyboardThemePalette,
        fill: Int,
        txtColor: Int,
        tagName: String,
        desc: String,
        onClick: () -> Unit
    ): TextView {
        val dp8 = KeyboardViewStyler.dp(context, 8f)
        val dp4 = KeyboardViewStyler.dp(context, 4f)
        return TextView(context).apply {
            text = label
            tag = tagName
            contentDescription = desc
            setTextColor(txtColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            minimumHeight = KeyboardViewStyler.dp(context, 42f)
            setPadding(dp8, dp4, dp8, dp4)
            background = KeyboardViewStyler.keyBackground(context, palette, fill)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp4
            }
            setOnClickListener { onClick() }
        }
    }
}

/**
 * Dedicated Text Selection, Cursor D-Pad, Cut/Copy/Paste, and Undo/Redo panel.
 */
class CursorEditPanel(
    context: Context,
    private val layoutManager: KeyboardLayoutManager,
    private val listener: KeyboardActionListener
) : LinearLayout(context) {

    private var selectModeActive = false
    private var currentPalette = KeyboardThemePalette.dark()
    private var currentHeightScale = 1.0f

    init {
        orientation = VERTICAL
    }

    fun render(palette: KeyboardThemePalette, heightScale: Float) {
        currentPalette = palette
        currentHeightScale = heightScale
        rebuild()
    }

    private fun rebuild() {
        removeAllViews()
        val palette = currentPalette
        val keyH = layoutManager.computeKeyHeightPx(context, currentHeightScale)

        // Row 1: ABC | Select Toggle | Word Left | Up | Word Right | Select All
        val row1 = createRow()
        row1.addView(btn("ABC", keyH, 1.2f, palette.keyAltFill, palette.keyText, palette, "wm_cur_abc", "Back to letters") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onSwitchMode(KeyboardMode.ALPHABET)
        })
        row1.addView(btn(
            if (selectModeActive) "Select ON" else "Select",
            keyH,
            1.4f,
            if (selectModeActive) palette.accentFill else palette.keyAltFill,
            if (selectModeActive) palette.accentText else palette.keyText,
            palette,
            "wm_cur_select",
            "Toggle text selection mode"
        ) {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            selectModeActive = !selectModeActive
            rebuild()
        })
        row1.addView(btn("▲", keyH, 1.2f, palette.keyFill, palette.keyText, palette, "wm_cur_up", "Cursor up") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onMoveCursor(0, -1, selectModeActive)
        })
        row1.addView(btn("All", keyH, 1.2f, palette.keyAltFill, palette.keyText, palette, "wm_cur_all", "Select all") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onSelectAll()
        })
        addView(row1)

        // Row 2: Line Start | Left | Down | Right | Line End
        val row2 = createRow()
        row2.addView(btn("⏮", keyH, 1f, palette.keyAltFill, palette.keyText, palette, "wm_cur_home", "Line start") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onLineEdge(end = false, extendSelection = selectModeActive)
        })
        row2.addView(btn("◀", keyH, 1.3f, palette.keyFill, palette.keyText, palette, "wm_cur_left", "Cursor left") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onMoveCursor(-1, 0, selectModeActive)
        })
        row2.addView(btn("▼", keyH, 1.3f, palette.keyFill, palette.keyText, palette, "wm_cur_down", "Cursor down") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onMoveCursor(0, 1, selectModeActive)
        })
        row2.addView(btn("▶", keyH, 1.3f, palette.keyFill, palette.keyText, palette, "wm_cur_right", "Cursor right") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onMoveCursor(1, 0, selectModeActive)
        })
        row2.addView(btn("⏭", keyH, 1f, palette.keyAltFill, palette.keyText, palette, "wm_cur_end", "Line end") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onLineEdge(end = true, extendSelection = selectModeActive)
        })
        addView(row2)

        // Row 3: Word Left | Cut | Copy | Paste | Word Right
        val row3 = createRow()
        row3.addView(btn("⏪", keyH, 1f, palette.keyAltFill, palette.keyText, palette, "wm_cur_wleft", "Previous word") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onWordJump(forward = false, extendSelection = selectModeActive)
        })
        row3.addView(btn("Cut", keyH, 1.1f, palette.keyFill, palette.keyText, palette, "wm_cur_cut", "Cut") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onCut()
        })
        row3.addView(btn("Copy", keyH, 1.1f, palette.keyFill, palette.keyText, palette, "wm_cur_copy", "Copy") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onCopy()
        })
        row3.addView(btn("Paste", keyH, 1.1f, palette.keyFill, palette.keyText, palette, "wm_cur_paste", "Paste") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onSwitchMode(KeyboardMode.CLIPBOARD)
        })
        row3.addView(btn("⏩", keyH, 1f, palette.keyAltFill, palette.keyText, palette, "wm_cur_wright", "Next word") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onWordJump(forward = true, extendSelection = selectModeActive)
        })
        addView(row3)

        // Row 4: Undo | Redo | Backspace | Done
        val row4 = createRow()
        row4.addView(btn("↶ Undo", keyH, 1.4f, palette.keyAltFill, palette.keyText, palette, "wm_cur_undo", "Undo") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onUndoAction()
        })
        row4.addView(btn("↷ Redo", keyH, 1.4f, palette.keyAltFill, palette.keyText, palette, "wm_cur_redo", "Redo") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onRedoAction()
        })
        row4.addView(btn("⌫", keyH, 1.2f, palette.keyAltFill, palette.keyText, palette, "wm_cur_del", "Backspace") {
            listener.onKeyFeedback(KeyFeedbackType.DELETE)
            listener.onBackspace()
        })
        row4.addView(btn("Done", keyH, 1.2f, palette.accent, android.graphics.Color.WHITE, palette, "wm_cur_done", "Return to keyboard") {
            listener.onKeyFeedback(KeyFeedbackType.STANDARD)
            listener.onSwitchMode(KeyboardMode.ALPHABET)
        })
        addView(row4)
    }

    private fun btn(
        label: String,
        heightPx: Int,
        weight: Float,
        fill: Int,
        txtColor: Int,
        palette: KeyboardThemePalette,
        tagName: String,
        desc: String,
        onTap: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            tag = tagName
            contentDescription = desc
            setTextColor(txtColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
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
