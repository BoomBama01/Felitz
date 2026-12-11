package com.example.wordmind.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import com.example.wordmind.ime.KeyboardThemePalette

enum class KeyboardMode {
    ALPHABET,
    SYMBOLS_1,
    SYMBOLS_2,
    NUMBER_PAD,
    EMOJI,
    CLIPBOARD,
    CURSOR_EDIT
}

enum class ShiftMode {
    OFF,
    SINGLE,
    CAPS_LOCK
}

enum class FieldType {
    TEXT,
    PASSWORD,
    EMAIL,
    URL,
    NUMBER,
    PHONE
}

enum class EditorActionType(val label: String, val imeAction: Int) {
    ENTER("↵", EditorInfo.IME_ACTION_NONE),
    DONE("Done", EditorInfo.IME_ACTION_DONE),
    SEARCH("Search", EditorInfo.IME_ACTION_SEARCH),
    SEND("Send", EditorInfo.IME_ACTION_SEND),
    GO("Go", EditorInfo.IME_ACTION_GO),
    NEXT("Next", EditorInfo.IME_ACTION_NEXT)
}

interface KeyboardActionListener {
    fun onCommitChar(text: String)
    fun onBackspace()
    fun onSpace()
    fun onEnter()
    fun onShiftToggle()
    fun onSwitchMode(mode: KeyboardMode)
    fun onMoveCursor(deltaX: Int, deltaY: Int, extendSelection: Boolean)
    fun onSelectAll()
    fun onCut()
    fun onCopy()
    fun onPasteText(text: String)
    fun onUndoAction()
    fun onRedoAction()
    fun onWordJump(forward: Boolean, extendSelection: Boolean)
    fun onLineEdge(end: Boolean, extendSelection: Boolean)
    fun onOpenSettings()
    fun onTogglePhonetic()
    fun onSuggestionPicked(rawWord: String, chosenWord: String)
    fun onKeepRawPicked(rawWord: String)
    fun onUndoAutoCorrect()
    fun onEmojiSelected(emoji: String)
    fun onShowAltChars(anchorTag: String, alts: List<String>)
    fun onKeyFeedback(feedbackType: KeyFeedbackType)
}

enum class KeyFeedbackType {
    STANDARD,
    DELETE,
    SPACE,
    ENTER
}

/**
 * Coordinates active keyboard layout state, input-type detection (password/email/URL/numeric),
 * editor action labels, shift state machine, long-press alternatives, and responsive sizing.
 */
class KeyboardLayoutManager {

    var activeMode: KeyboardMode = KeyboardMode.ALPHABET
        private set

    var shiftMode: ShiftMode = ShiftMode.OFF
        private set

    var currentFieldType: FieldType = FieldType.TEXT
        private set

    var currentEditorAction: EditorActionType = EditorActionType.ENTER
        private set

    var allowPersonalizedLearning: Boolean = true
        private set

    fun configureForEditor(info: EditorInfo?) {
        currentFieldType = detectFieldType(info)
        currentEditorAction = detectEditorAction(info)
        allowPersonalizedLearning = isLearningAllowed(info, currentFieldType)

        activeMode = when (currentFieldType) {
            FieldType.NUMBER, FieldType.PHONE -> KeyboardMode.NUMBER_PAD
            else -> KeyboardMode.ALPHABET
        }
        shiftMode = ShiftMode.OFF
    }

    fun switchMode(mode: KeyboardMode) {
        activeMode = mode
    }

    fun setShift(mode: ShiftMode) {
        shiftMode = mode
    }

    fun cycleShift(): ShiftMode {
        shiftMode = when (shiftMode) {
            ShiftMode.OFF -> ShiftMode.SINGLE
            ShiftMode.SINGLE -> ShiftMode.CAPS_LOCK
            ShiftMode.CAPS_LOCK -> ShiftMode.OFF
        }
        return shiftMode
    }

    fun consumeSingleShift() {
        if (shiftMode == ShiftMode.SINGLE) {
            shiftMode = ShiftMode.OFF
        }
    }

    fun detectFieldType(info: EditorInfo?): FieldType {
        if (info == null) return FieldType.TEXT
        val inputType = info.inputType
        val cls = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        return when (cls) {
            InputType.TYPE_CLASS_PHONE -> FieldType.PHONE
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME -> {
                if (variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
                    FieldType.PASSWORD
                } else {
                    FieldType.NUMBER
                }
            }
            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> FieldType.PASSWORD
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldType.EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> FieldType.URL
                else -> FieldType.TEXT
            }
            else -> FieldType.TEXT
        }
    }

    fun detectEditorAction(info: EditorInfo?): EditorActionType {
        if (info == null) return EditorActionType.ENTER
        val isMultiLine = (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (isMultiLine || noEnterAction) return EditorActionType.ENTER

        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> EditorActionType.SEARCH
            EditorInfo.IME_ACTION_SEND -> EditorActionType.SEND
            EditorInfo.IME_ACTION_GO -> EditorActionType.GO
            EditorInfo.IME_ACTION_NEXT -> EditorActionType.NEXT
            EditorInfo.IME_ACTION_DONE -> EditorActionType.DONE
            else -> EditorActionType.ENTER
        }
    }

    private fun isLearningAllowed(info: EditorInfo?, fieldType: FieldType): Boolean {
        if (fieldType == FieldType.PASSWORD) return false
        if (info == null) return true
        val noLearningFlag = (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        return !noLearningFlag
    }

    fun computeKeyHeightPx(context: Context, heightScale: Float, compactRow: Boolean = false): Int {
        val dm = context.resources.displayMetrics
        val isLandscape = dm.widthPixels > dm.heightPixels
        val baseDp = when {
            compactRow && isLandscape -> 34f
            compactRow -> 40f
            isLandscape -> 40f
            else -> 48f
        }
        val scaledDp = (baseDp * heightScale).coerceIn(32f, 66f)
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, scaledDp, dm).toInt()
    }

    fun alternativesFor(keyLower: String, showNumberRow: Boolean): List<String> {
        val baseAlts = ALT_CHAR_MAP[keyLower].orEmpty()
        val numberHint = if (!showNumberRow) TOP_ROW_DIGITS[keyLower] else null
        return buildList {
            if (numberHint != null) add(numberHint)
            addAll(baseAlts)
        }
    }

    companion object {
        val TOP_ROW_DIGITS: Map<String, String> = mapOf(
            "q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5",
            "y" to "6", "u" to "7", "i" to "8", "o" to "9", "p" to "0"
        )

        val ALT_CHAR_MAP: Map<String, List<String>> = mapOf(
            "a" to listOf("@", "à", "á", "â", "ä", "æ", "ã", "å"),
            "c" to listOf("ç", "ć", "č"),
            "e" to listOf("€", "è", "é", "ê", "ë", "ē"),
            "i" to listOf("ì", "í", "î", "ï", "ī"),
            "n" to listOf("ñ", "ń"),
            "o" to listOf("ò", "ó", "ô", "ö", "œ", "ø", "ō"),
            "s" to listOf("$", "ß", "ś", "š"),
            "u" to listOf("ù", "ú", "û", "ü", "ū"),
            "y" to listOf("ÿ"),
            "z" to listOf("ž", "ź", "ż"),
            "." to listOf(",", "?", "!", "'", ":", ";", "-", "/", "(", ")"),
            "," to listOf("'", "\"", ";", ":"),
            "$" to listOf("€", "£", "¥", "₹", "¢", "₿"),
            "-" to listOf("—", "–", "_"),
            "\"" to listOf("“", "”", "«", "»"),
            "'" to listOf("‘", "’", "`")
        )
    }
}

object KeyboardViewStyler {
    @Volatile
    private var cachedVibrator: Vibrator? = null
    private var vibratorResolved: Boolean = false

    @Volatile
    private var cachedAudioManager: AudioManager? = null
    private var audioResolved: Boolean = false

    @Volatile
    private var cachedEffectDuration: Long = -1L
    @Volatile
    private var cachedVibrationEffect: Any? = null

    fun dp(context: Context, value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()
    }

    fun keyBackground(
        context: Context,
        palette: KeyboardThemePalette,
        fill: Int,
        border: Int = palette.keyBorder,
        radiusDp: Float = 8f
    ): RippleDrawable {
        val shape = GradientDrawable().apply {
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(fill)
            setStroke(dp(context, 0.8f).coerceAtLeast(1), border)
        }
        return RippleDrawable(ColorStateList.valueOf(palette.rippleColor), shape, null)
    }

    fun emitFeedback(
        context: Context,
        vibrate: Boolean,
        vibrateMs: Int,
        sound: Boolean,
        type: KeyFeedbackType
    ) {
        if (vibrate) {
            try {
                val vibrator = resolveVibrator(context.applicationContext)
                if (vibrator != null) {
                    val duration = vibrateMs.toLong().coerceIn(6L, 40L)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val effect = if (cachedEffectDuration == duration && cachedVibrationEffect != null) {
                            cachedVibrationEffect as VibrationEffect
                        } else {
                            VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE).also {
                                cachedEffectDuration = duration
                                cachedVibrationEffect = it
                            }
                        }
                        vibrator.vibrate(effect)
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(duration)
                    }
                }
            } catch (_: Exception) {
                // Ignore if device lacks vibrator hardware
            }
        }
        if (sound) {
            try {
                val am = resolveAudioManager(context.applicationContext)
                val fx = when (type) {
                    KeyFeedbackType.DELETE -> AudioManager.FX_KEYPRESS_DELETE
                    KeyFeedbackType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                    KeyFeedbackType.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                    KeyFeedbackType.STANDARD -> AudioManager.FX_KEYPRESS_STANDARD
                }
                am?.playSoundEffect(fx, -1f)
            } catch (_: Exception) {
            }
        }
    }

    private fun resolveVibrator(appContext: Context): Vibrator? {
        if (vibratorResolved) return cachedVibrator
        vibratorResolved = true
        cachedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        return cachedVibrator
    }

    private fun resolveAudioManager(appContext: Context): AudioManager? {
        if (audioResolved) return cachedAudioManager
        audioResolved = true
        cachedAudioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        return cachedAudioManager
    }
}
