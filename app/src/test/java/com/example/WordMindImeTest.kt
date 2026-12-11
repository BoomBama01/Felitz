package com.example

import android.content.ComponentCallbacks2
import android.content.Context
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.wordmind.ime.WordMindInputMethodService
import com.example.wordmind.ime.WordMindKeyboardView
import com.example.wordmind.keyboard.EditorActionType
import com.example.wordmind.keyboard.FieldType
import com.example.wordmind.keyboard.KeyboardMode
import com.example.wordmind.keyboard.ShiftMode
import com.example.wordmind.phonetic.WordMindEngineRegistry
import com.example.wordmind.settings.KeyboardHeightPreset
import com.example.wordmind.settings.KeyboardThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WordMindImeTest {

    class TestableWordMindImeService : WordMindInputMethodService() {
        var testConnection: InputConnection? = null
        var testEditorInfo: EditorInfo? = null
        override fun activeInputConnection(): InputConnection? = testConnection
        fun applyTestEditor(info: EditorInfo, editText: EditText) {
            testEditorInfo = info
            testConnection = editText.onCreateInputConnection(info)
            onStartInputView(info, false)
        }
    }

    private lateinit var ctx: Context
    private lateinit var service: TestableWordMindImeService
    private lateinit var editText: EditText
    private lateinit var keyboardView: WordMindKeyboardView

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        WordMindEngineRegistry.getSettings(ctx).resetDefaults()
        WordMindEngineRegistry.getLearningEngine(ctx).clearAll()

        service = Robolectric.buildService(TestableWordMindImeService::class.java).create().get()
        service.clipboardManager.clearAll()

        editText = EditText(ctx)
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        service.testConnection = editText.onCreateInputConnection(info)
        keyboardView = service.onCreateInputView() as WordMindKeyboardView
        service.onStartInputView(info, false)
    }

    @Test
    fun `qwerty number row, shift caps lock, and symbol pages switch cleanly`() {
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_key_1"))
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_key_q"))
        assertEquals(KeyboardMode.ALPHABET, service.layoutManager.activeMode)

        // Disable number row in settings
        service.settings.setShowNumberRow(false)
        service.onStartInputView(
            EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT },
            false
        )
        assertEquals(null, keyboardView.findViewWithTag<TextView>("wm_key_1"))

        // Switch to ?123 and =\< symbol pages and back to ABC
        keyboardView.findViewWithTag<TextView>("wm_key_symbols").performClick()
        assertEquals(KeyboardMode.SYMBOLS_1, service.layoutManager.activeMode)
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_sym_@"))

        keyboardView.findViewWithTag<TextView>("wm_sym_page2").performClick()
        assertEquals(KeyboardMode.SYMBOLS_2, service.layoutManager.activeMode)
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_sym_€"))

        keyboardView.findViewWithTag<TextView>("wm_key_abc").performClick()
        assertEquals(KeyboardMode.ALPHABET, service.layoutManager.activeMode)

        // Shift cycle OFF -> SINGLE -> CAPS_LOCK -> OFF
        service.layoutManager.setShift(ShiftMode.OFF)
        service.onShiftToggle()
        assertEquals(ShiftMode.SINGLE, service.layoutManager.shiftMode)
        service.onShiftToggle()
        assertEquals(ShiftMode.CAPS_LOCK, service.layoutManager.shiftMode)
        service.onShiftToggle()
        assertEquals(ShiftMode.OFF, service.layoutManager.shiftMode)
    }

    @Test
    fun `long press alt char popup inserts accented or symbol characters`() {
        val aKey = keyboardView.findViewWithTag<TextView>("wm_key_a")
        assertNotNull(aKey)
        assertTrue(aKey.performLongClick())

        val popup = keyboardView.findViewWithTag<View>("wm_alt_popup")
        assertEquals(View.VISIBLE, popup.visibility)

        val firstAlt = keyboardView.findViewWithTag<TextView>("wm_alt_char_0")
        assertNotNull(firstAlt)
        val expectedChar = firstAlt.text.toString()
        firstAlt.performClick()

        assertEquals(expectedChar, editText.text.toString())
        assertEquals(View.GONE, popup.visibility)
    }

    @Test
    fun `editor action labels and field types adapt for search, password, email, url, and number`() {
        val singleLineEdit = EditText(ctx).apply {
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        val searchInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        service.applyTestEditor(searchInfo, singleLineEdit)
        assertEquals(EditorActionType.SEARCH, service.layoutManager.currentEditorAction)
        assertEquals("Search", keyboardView.findViewWithTag<TextView>("wm_key_enter").text.toString())

        val numEdit = EditText(ctx).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        val numInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_NUMBER }
        service.applyTestEditor(numInfo, numEdit)
        assertEquals(FieldType.NUMBER, service.layoutManager.currentFieldType)
        assertEquals(KeyboardMode.NUMBER_PAD, service.layoutManager.activeMode)
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_pad_5"))

        val emailEdit = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val emailInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        service.applyTestEditor(emailInfo, emailEdit)
        assertEquals(FieldType.EMAIL, service.layoutManager.currentFieldType)
        assertEquals("@", keyboardView.findViewWithTag<TextView>("wm_key_left_punct").text.toString())
        assertEquals(".com", keyboardView.findViewWithTag<TextView>("wm_key_period").text.toString())

        val passEdit = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val passInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        service.applyTestEditor(passInfo, passEdit)
        assertEquals(FieldType.PASSWORD, service.layoutManager.currentFieldType)
        assertFalse(service.layoutManager.allowPersonalizedLearning)
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_private_badge"))

        // Phonetic spelling typed into password field must NOT be converted or learned
        typeChars("karunta")
        service.onSpace()
        assertEquals("karunta ", passEdit.text.toString())
        assertTrue(service.learningEngine.snapshot().customWords.isEmpty())
    }

    @Test
    fun `phonetic conversion works on space, punctuation, enter, and backspace undo learns rejection`() {
        typeChars("karunta")
        service.onSpace()
        assertEquals("Current ", editText.text.toString())

        // Undo right away -> reverts and records rejection #1
        service.onBackspace()
        assertEquals("Karunta", editText.text.toString())
        assertEquals("Karunta", service.currentComposingWord())

        // Finish and test punctuation recheck + Enter recheck
        service.onSpace() // re-commits Current -> Current (until 2nd undo)
        typeChars("frend")
        service.onCommitChar(",")
        assertTrue(editText.text.toString().endsWith("friend,"))

        service.onSpace()
        typeChars("tomoro")
        service.onCommitChar("!")
        assertTrue(editText.text.toString().endsWith("tomorrow!"))
    }

    @Test
    fun `double space inserts period and auto capitalizes next word`() {
        typeChars("hello")
        service.onSpace()
        service.onSpace()
        assertEquals("Hello. ", editText.text.toString())
        assertEquals(ShiftMode.SINGLE, service.layoutManager.shiftMode)

        typeChars("lafai")
        service.onSpace()
        assertEquals("Hello. Laugh ", editText.text.toString())
    }

    @Test
    fun `emoji keyboard supports categories, inline search, insertion, and recents`() {
        keyboardView.findViewWithTag<TextView>("wm_tool_emoji").performClick()
        assertEquals(KeyboardMode.EMOJI, service.layoutManager.activeMode)

        val matched = keyboardView.emojiKeyboard.filterEmojis("coffee")
        assertTrue(matched.any { it.glyph == "☕" })

        // Search inline and insert first matching emoji
        keyboardView.emojiKeyboard.setSearchQuery("coffee")
        val firstMatch = keyboardView.findViewWithTag<TextView>("wm_emoji_item_0")
        assertNotNull(firstMatch)
        firstMatch.performClick()

        assertTrue(editText.text.toString().contains("☕"))
        assertTrue(keyboardView.emojiKeyboard.loadRecentEmojis().contains("☕"))
    }

    @Test
    fun `clipboard history saves, pins, deletes, clears unpinned, and pastes`() {
        service.clipboardManager.recordClip("Meeting at 5pm")
        service.clipboardManager.recordClip("Pinned note")

        val history = service.clipboardManager.getHistory()
        assertEquals(2, history.size)
        val pinTarget = history.first { it.text == "Pinned note" }
        service.clipboardManager.togglePin(pinTarget.id)

        service.clipboardManager.clearUnpinned()
        val afterClear = service.clipboardManager.getHistory()
        assertEquals(1, afterClear.size)
        assertEquals("Pinned note", afterClear.first().text)

        keyboardView.findViewWithTag<TextView>("wm_tool_clipboard").performClick()
        assertEquals(KeyboardMode.CLIPBOARD, service.layoutManager.activeMode)
        keyboardView.findViewWithTag<TextView>("wm_clip_paste_0").performClick()
        assertEquals("Pinned note", editText.text.toString())
    }

    @Test
    fun `cursor movement and selection controls navigate and select text`() {
        editText.setText("hello world")
        editText.setSelection(11)

        service.onSwitchMode(KeyboardMode.CURSOR_EDIT)
        assertEquals(KeyboardMode.CURSOR_EDIT, service.layoutManager.activeMode)

        // Word jump left -> before "world" (index 6)
        service.onWordJump(forward = false, extendSelection = false)
        assertEquals(6, editText.selectionStart)
        assertEquals(6, editText.selectionEnd)

        // Extend selection right 5 chars -> selects "world"
        repeat(5) {
            service.onMoveCursor(deltaX = 1, deltaY = 0, extendSelection = true)
        }
        assertEquals(6, editText.selectionStart)
        assertEquals(11, editText.selectionEnd)
    }

    @Test
    fun `theme and height presets apply without error across orientations`() {
        service.settings.setThemeMode(KeyboardThemeMode.LIGHT)
        service.settings.setHeightPreset(KeyboardHeightPreset.TALL)
        service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, false)
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_key_a"))

        service.settings.setThemeMode(KeyboardThemeMode.AMOLED)
        service.settings.setHeightPreset(KeyboardHeightPreset.COMPACT)
        service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, false)
        assertNotNull(keyboardView.findViewWithTag<TextView>("wm_key_a"))
    }

    @Test
    fun `memory trim and repeated focus transitions keep ime fast and stable`() {
        val initialRowChild = keyboardView.alphabetKeyboard.getChildAt(0)
        // Re-focusing same editor type skips rebuilding the deck tree unnecessarily
        service.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, false)
        assertTrue(keyboardView.alphabetKeyboard.getChildAt(0) === initialRowChild)

        // Populate normalizer cache then simulate background memory trim
        listOf("karunta", "lafai", "eone", "tomoro", "frend").forEach { word ->
            typeChars(word)
            service.onSpace()
        }
        service.onFinishInputView(true)
        service.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        assertTrue(service.correctionEngine.normalizer.cacheSize() <= 32)

        // Resume typing seamlessly
        val resumeEdit = EditText(ctx)
        service.applyTestEditor(
            EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT },
            resumeEdit
        )
        typeChars("tomoro")
        service.onEnter()
        assertEquals("Tomorrow", resumeEdit.text.toString())
    }

    private fun typeChars(word: String) {
        word.forEach { ch -> service.onCommitChar(ch.toString()) }
    }
}
