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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import app.ocmobile.ui.components.tap
import app.ocmobile.ui.components.tvFocusIndicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The common app button responds to a TV remote's select key, not just a pointer tap. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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

    @Test fun directionalFocusHasVisibleOutlineAndSelectsCorrectButton() {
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
        val bitmap = target.captureToImage().asAndroidBitmap()
        var white = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            if (bitmap.getPixel(x, y) == android.graphics.Color.WHITE) white++
        }
        assertTrue("Focused control should have a visible white outline", white > 0)
        target.performKeyInput { keyDown(Key.DirectionCenter); keyUp(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(2, selected.intValue) }
    }

}
