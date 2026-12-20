package app.ocmobile.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class V2TvTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun missingTermuxIsExplainedWithoutCrashing() {
        compose.setContent { V2Tv(onExit = {}) }
        compose.onNodeWithText("Open Termux").assertIsDisplayed().performClick()
        compose.onNodeWithText("Termux is not installed or cannot be opened.").assertIsDisplayed()
    }
}
