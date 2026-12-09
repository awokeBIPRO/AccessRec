package com.accessrec.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.accessrec.app.ui.MainActivity
import org.junit.Rule
import org.junit.Test

class MainActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenRendersAppTitleAndCaptureModes() {
        composeRule.onNodeWithText("AccessRec").assertIsDisplayed()
        composeRule.onNodeWithText("On Change").assertIsDisplayed()
        composeRule.onNodeWithText("Every Second").assertIsDisplayed()
        composeRule.onNodeWithText("Hybrid").assertIsDisplayed()
    }
}
