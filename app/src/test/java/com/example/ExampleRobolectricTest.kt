package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.core.design.components.ConnectivityPill
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.LightBackground
import com.example.ui.theme.SeoStudioTheme
import com.example.ui.theme.ThemeMode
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
    fun `read app_name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("SEO Studio", appName)
    }

    @Test
    fun `light dark and amoled themes render expected palette backgrounds`() {
        var lightBg = androidx.compose.ui.graphics.Color.Unspecified
        var darkBg = androidx.compose.ui.graphics.Color.Unspecified
        var amoledBg = androidx.compose.ui.graphics.Color.Unspecified

        composeRule.setContent {
            SeoStudioTheme(themeMode = ThemeMode.LIGHT) {
                lightBg = MaterialTheme.colorScheme.background
                Text("Light Theme Active")
            }
            SeoStudioTheme(themeMode = ThemeMode.DARK) {
                darkBg = MaterialTheme.colorScheme.background
            }
            SeoStudioTheme(themeMode = ThemeMode.AMOLED) {
                amoledBg = MaterialTheme.colorScheme.background
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Light Theme Active").assertIsDisplayed()
        assertEquals(LightBackground, lightBg)
        assertEquals(DarkBackground, darkBg)
        assertEquals(AmoledBackground, amoledBg)
    }

    @Test
    fun `offline connectivity pill renders offline mode state`() {
        composeRule.setContent {
            SeoStudioTheme(themeMode = ThemeMode.LIGHT) {
                ConnectivityPill(isOnline = false)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Offline Mode").assertIsDisplayed()
    }
}
