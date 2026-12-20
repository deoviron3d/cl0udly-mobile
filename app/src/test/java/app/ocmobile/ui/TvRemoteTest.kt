package app.ocmobile.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import app.ocmobile.ui.components.tap
import app.ocmobile.ui.components.tvFocusIndicator
import app.ocmobile.ui.components.TvFocusVisibleKey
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

    @Test fun directionalFocusActivatesIndicatorAndSelectsCorrectButton() {
        val first = FocusRequester()
        val selected = mutableIntStateOf(0)
        compose.setContent {
            Column {
                Box(Modifier.size(80.dp).testTag("first").focusRequester(first)
                    .background(Color.DarkGray).tvFocusIndicator(enabled = true).clickable { selected.intValue = 1 })
                Box(Modifier.size(80.dp).testTag("second")
                    .background(Color.DarkGray).tvFocusIndicator(enabled = true).clickable { selected.intValue = 2 })
            }
        }
        compose.runOnIdle { first.requestFocus() }
        compose.onNodeWithTag("first").assertIsFocused().performKeyInput {
            keyDown(Key.DirectionDown); keyUp(Key.DirectionDown)
        }
        val target = compose.onNodeWithTag("second").assertIsFocused()
        target.assert(SemanticsMatcher.expectValue(TvFocusVisibleKey, true))
        compose.onNodeWithTag("first").assert(SemanticsMatcher.expectValue(TvFocusVisibleKey, false))
        target.performKeyInput { keyDown(Key.DirectionCenter); keyUp(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(2, selected.intValue) }
    }

}
