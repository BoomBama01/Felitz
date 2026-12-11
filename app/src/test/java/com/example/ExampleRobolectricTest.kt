package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches WordMind`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("WordMind", context.getString(R.string.app_name))
        assertEquals("WordMind", context.getString(R.string.ime_name))
    }

    @Test
    fun `setup, preferences, and dictionary screens operate offline`() {
        composeRule.setContent {
            WordMindSettingsApp()
        }
        composeRule.waitForIdle()

        // Setup tab
        composeRule.onNodeWithTag("enable_ime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_ime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ime_test_text_field").performScrollTo().assertIsDisplayed()

        // Preferences tab
        composeRule.onNodeWithTag("nav_preferences").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_DARK").performClick()
        composeRule.onNodeWithTag("height_chip_TALL").performClick()
        composeRule.waitForIdle()

        // Dictionary tab
        composeRule.onNodeWithTag("nav_dictionary").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_word_input").performTextReplacement("wordmindx")
        composeRule.onNodeWithTag("save_custom_word_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_personalization_button").performScrollTo().performClick()
        composeRule.waitForIdle()
    }
}
