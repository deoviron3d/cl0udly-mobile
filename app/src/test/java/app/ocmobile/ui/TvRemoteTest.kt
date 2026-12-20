package app.ocmobile.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import app.ocmobile.ui.components.tap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The common app button responds to a TV remote's select key, not just a pointer tap. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TvRemoteTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun focusedButtonRespondsToDpadCenter() {
        val focus = FocusRequester()
        val presses = mutableIntStateOf(0)
        compose.setContent {
            Box(Modifier.size(80.dp).testTag("button").focusRequester(focus).tap { presses.intValue++ })
        }
        compose.runOnIdle { focus.requestFocus() }
        compose.onNodeWithTag("button").assertIsFocused().performKeyInput {
            keyDown(Key.DirectionCenter)
            keyUp(Key.DirectionCenter)
        }
        compose.runOnIdle { assertEquals(1, presses.intValue) }
    }
}
