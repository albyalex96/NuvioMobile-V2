package com.nuvio.app.tv

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.livetv.LiveTvChannel
import com.nuvio.app.features.livetv.LiveTvEpgGuideSheet
import com.nuvio.app.features.livetv.LiveTvEpgProgram
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TvRowActionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val pressed = mutableListOf<String>()

    @Test
    fun rightEntersTheButtonsOfARowAndLeftGoesBack() {
        compose.setContent { Tv { Rows() } }
        compose.onNodeWithTag("row0").requestFocus()
        press(Key.DirectionRight)
        compose.onNodeWithTag("row0-a").assertIsFocused()
        press(Key.DirectionRight)
        compose.onNodeWithTag("row0-b").assertIsFocused()
        press(Key.DirectionLeft)
        compose.onNodeWithTag("row0").assertIsFocused()
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        compose.onNodeWithTag("row1").assertIsFocused()
    }

    @Test
    fun okRunsTheFocusedButtonAndNotTheRow() {
        compose.setContent { Tv { Rows() } }
        compose.onNodeWithTag("row0").requestFocus()
        press(Key.DirectionCenter)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("row0", "row0-a"), pressed.toList()) }
    }

    @Test
    fun aProgrammeOfTheChannelGuideCanBeRecordedWithTheRemote() {
        val program = LiveTvEpgProgram("News", 1_000L, 3_600_000L, description = "Daily news")
        compose.setContent {
            Tv {
                LiveTvEpgGuideSheet(
                    channel = LiveTvChannel(id = "1", name = "One", streamUrl = "http://localhost/1"),
                    programs = listOf(program),
                    nowMillis = 2_000L,
                    onPlayClick = null,
                    onDismiss = {},
                    onRecordProgram = { pressed += "record ${it.title}" },
                )
            }
        }
        // The sheet places the focus on its first element by itself.
        compose.waitUntil(5_000L) { compose.onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty() }
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("record News"), pressed.toList()) }
    }

    private fun press(key: Key) {
        compose.onNode(isFocused()).performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    @Composable
    private fun Rows() {
        Row {
            Box(Modifier.size(80.dp, 200.dp).clickable { pressed += "sidebar" })
            Column {
                repeat(2) { index ->
                    val focus = rememberTvRowFocus()
                    val name = "row$index"
                    val onClick: () -> Unit = { pressed += name }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag(name)
                            .tvLongPressKeys(onClick = onClick, onLongClick = { pressed += "$name-long" })
                            .tvRowWithActions(focus)
                            .clickable(onClick = onClick),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.testTag("$name-a").size(40.dp).tvRowAction(focus).clickable { pressed += "$name-a" })
                        Box(
                            Modifier.testTag("$name-b").size(40.dp).tvRowAction(focus, isFirst = false)
                                .clickable { pressed += "$name-b" },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Tv(content: @Composable () -> Unit) {
        val shell = TvShell(
            themeOverlay = { it() },
            tabsChrome = { _, tabs -> tabs() },
            home = {},
            details = {},
        )
        CompositionLocalProvider(LocalTvShell provides shell, LocalInputModeManager provides KeyboardMode) {
            NuvioTheme { content() }
        }
    }

    private object KeyboardMode : InputModeManager {
        override val inputMode = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode) = inputMode == InputMode.Keyboard
    }
}
