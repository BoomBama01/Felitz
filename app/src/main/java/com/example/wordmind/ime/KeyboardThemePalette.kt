package com.example.wordmind.ime

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import com.example.wordmind.settings.KeyboardThemeMode

data class KeyboardThemePalette(
    val background: Int,
    val toolbarBackground: Int,
    val keyFill: Int,
    val keyAltFill: Int,
    val keyBorder: Int,
    val keyText: Int,
    val keySecondaryText: Int,
    val keyHintText: Int,
    val accent: Int,
    val accentFill: Int,
    val accentText: Int,
    val suggestBorder: Int,
    val suggestFill: Int,
    val suggestText: Int,
    val popupBackground: Int,
    val rippleColor: Int
) {
    companion object {
        fun resolve(context: Context, mode: KeyboardThemeMode): KeyboardThemePalette {
            val useDark = when (mode) {
                KeyboardThemeMode.DARK, KeyboardThemeMode.AMOLED -> true
                KeyboardThemeMode.LIGHT -> false
                KeyboardThemeMode.SYSTEM -> {
                    val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    mask == Configuration.UI_MODE_NIGHT_YES
                }
            }
            return when {
                mode == KeyboardThemeMode.AMOLED -> amoled()
                useDark -> dark()
                else -> light()
            }
        }

        fun light(): KeyboardThemePalette = KeyboardThemePalette(
            background = Color.parseColor("#ECEFF4"),
            toolbarBackground = Color.parseColor("#E2E8F0"),
            keyFill = Color.parseColor("#FFFFFF"),
            keyAltFill = Color.parseColor("#D8E0EB"),
            keyBorder = Color.parseColor("#CBD5E1"),
            keyText = Color.parseColor("#0F172A"),
            keySecondaryText = Color.parseColor("#475569"),
            keyHintText = Color.parseColor("#64748B"),
            accent = Color.parseColor("#0891B2"),
            accentFill = Color.parseColor("#CFFAFE"),
            accentText = Color.parseColor("#083344"),
            suggestBorder = Color.parseColor("#D97706"),
            suggestFill = Color.parseColor("#FEF3C7"),
            suggestText = Color.parseColor("#92400E"),
            popupBackground = Color.parseColor("#FFFFFF"),
            rippleColor = Color.parseColor("#330891B2")
        )

        fun dark(): KeyboardThemePalette = KeyboardThemePalette(
            background = Color.parseColor("#111827"),
            toolbarBackground = Color.parseColor("#1A2334"),
            keyFill = Color.parseColor("#243044"),
            keyAltFill = Color.parseColor("#1D2738"),
            keyBorder = Color.parseColor("#334155"),
            keyText = Color.parseColor("#F8FAFC"),
            keySecondaryText = Color.parseColor("#94A3B8"),
            keyHintText = Color.parseColor("#94A3B8"),
            accent = Color.parseColor("#22D3EE"),
            accentFill = Color.parseColor("#0E3A4A"),
            accentText = Color.parseColor("#22D3EE"),
            suggestBorder = Color.parseColor("#F59E0B"),
            suggestFill = Color.parseColor("#3F2808"),
            suggestText = Color.parseColor("#FBBF24"),
            popupBackground = Color.parseColor("#1E293B"),
            rippleColor = Color.parseColor("#4022D3EE")
        )

        fun amoled(): KeyboardThemePalette = KeyboardThemePalette(
            background = Color.parseColor("#000000"),
            toolbarBackground = Color.parseColor("#0A0D12"),
            keyFill = Color.parseColor("#151922"),
            keyAltFill = Color.parseColor("#10141C"),
            keyBorder = Color.parseColor("#272E3D"),
            keyText = Color.parseColor("#FFFFFF"),
            keySecondaryText = Color.parseColor("#94A3B8"),
            keyHintText = Color.parseColor("#94A3B8"),
            accent = Color.parseColor("#22D3EE"),
            accentFill = Color.parseColor("#0B2B36"),
            accentText = Color.parseColor("#67E8F9"),
            suggestBorder = Color.parseColor("#F59E0B"),
            suggestFill = Color.parseColor("#2B1C06"),
            suggestText = Color.parseColor("#FCD34D"),
            popupBackground = Color.parseColor("#111827"),
            rippleColor = Color.parseColor("#4422D3EE")
        )
    }
}
