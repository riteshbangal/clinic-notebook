package com.clinicnotebook

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test of the real app: launches it and visits each bottom-bar screen.
 * Read-only, so it is safe to run on an emulator that already has (fictional) data.
 */
@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigation_opensEachTopLevelScreen() {
        composeRule.onNodeWithTag("screen_dashboard").assertExists()

        composeRule.onNodeWithTag("nav_patients").performClick()
        composeRule.onNodeWithTag("screen_patients").assertExists()

        composeRule.onNodeWithTag("nav_assistant").performClick()
        composeRule.onNodeWithTag("screen_assistant").assertExists()

        composeRule.onNodeWithTag("nav_history").performClick()
        composeRule.onNodeWithTag("screen_history").assertExists()

        composeRule.onNodeWithTag("nav_search").performClick()
        composeRule.onNodeWithTag("screen_search").assertExists()

        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.onNodeWithTag("screen_dashboard").assertExists()
    }
}
