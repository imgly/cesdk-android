package ly.img.editor.base.dock.options.fillstroke

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.editor.core.component.data.LinearGradientFill
import ly.img.engine.GradientColorStop
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ly.img.engine.Color as EngineColor

/** The gradient options: the angle ruler, and the stop and handle controls while the canvas handles edit the gradient. */
@RunWith(AndroidJUnit4::class)
class GradientOptionsTest {
    @get:Rule
    val compose = createComposeRule()

    // The ruler reads −180° to 180°, the same as iOS and the Web editor.
    @Test
    fun aBottomToTopGradientReadsMinus90() {
        compose.setContent {
            GradientOptions(
                gradient = LinearGradientFill(
                    startPointX = 0.5f,
                    startPointY = 1f,
                    endPointX = 0.5f,
                    endPointY = 0f,
                    colorStops = listOf(
                        GradientColorStop(stop = 0f, color = EngineColor.fromRGBA(r = 1f, g = 0f, b = 0f, a = 1f)),
                        GradientColorStop(stop = 1f, color = EngineColor.fromRGBA(r = 0f, g = 0f, b = 1f, a = 1f)),
                    ),
                ),
                colorPalette = listOf(Color.Red, Color.Blue),
                onColorSelected = { _, _ -> },
                onRotationChange = {},
                onChangeFinish = {},
                openColorPicker = {},
            )
        }

        compose.onNodeWithContentDescription("Gradient Angle")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "-90°"))
    }

    @Test
    fun aStopSwatchSelectsItsStopWhileTheHandlesEdit() {
        var selected: Int? = null
        setGradientOptions(stopCount = 3, handles = GradientHandlesUiState(selectedStop = -1), onSelectStop = { selected = it })

        compose.onNodeWithContentDescription("Stop 3").performClick()

        assertEquals(2, selected)
    }

    @Test
    fun removeStopNeedsASelectedStopAndMoreThanTwoStops() {
        setGradientOptions(stopCount = 3, handles = GradientHandlesUiState(selectedStop = -1))
        compose.onNodeWithText("Remove Stop").assertIsNotEnabled()

        setGradientOptions(stopCount = 2, handles = GradientHandlesUiState(selectedStop = 1))
        compose.onNodeWithText("Remove Stop").assertIsNotEnabled()

        var removed = false
        setGradientOptions(stopCount = 3, handles = GradientHandlesUiState(selectedStop = 1), onRemove = { removed = true })
        compose.onNodeWithText("Remove Stop").assertIsEnabled().performClick()
        assertEquals(true, removed)
    }

    @Test
    fun openingTheSectionShowsTheHandles() {
        var entered = 0
        setGradientOptions(stopCount = 2, handles = null, onEnter = { entered++ })
        compose.waitForIdle()

        assertEquals(1, entered)
        compose.onNodeWithText("Remove Stop").assertDoesNotExist()
    }

    @Test
    fun openingTheSectionWhileTheHandlesEditKeepsThem() {
        var entered = 0
        setGradientOptions(stopCount = 2, handles = GradientHandlesUiState(selectedStop = -1), onEnter = { entered++ })
        compose.waitForIdle()

        assertEquals(0, entered)
        compose.onNodeWithText("Remove Stop").assertExists()
    }

    private val gradientState = mutableStateOf<(@Composable () -> Unit)?>(null)
    private var contentSet = false

    // Compose allows one setContent per test, so later calls swap the content.
    private fun setGradientOptions(
        stopCount: Int,
        handles: GradientHandlesUiState?,
        onEnter: () -> Unit = {},
        onSelectStop: (Int) -> Unit = {},
        onRemove: () -> Unit = {},
    ) {
        val stops = List(stopCount) {
            GradientColorStop(
                stop = it / (stopCount - 1f),
                color = EngineColor.fromRGBA(r = it / (stopCount - 1f), g = 0f, b = 0f, a = 1f),
            )
        }
        gradientState.value = {
            GradientOptions(
                gradient = LinearGradientFill(
                    startPointX = 0f,
                    startPointY = 0.5f,
                    endPointX = 1f,
                    endPointY = 0.5f,
                    colorStops = stops,
                ),
                colorPalette = listOf(Color.Red, Color.Blue),
                onColorSelected = { _, _ -> },
                onRotationChange = {},
                onChangeFinish = {},
                openColorPicker = {},
                handles = handles,
                handleActions = GradientHandleActions(
                    onEnter = onEnter,
                    onSelectStop = onSelectStop,
                    onRemoveSelectedStop = onRemove,
                ),
            )
        }
        if (!contentSet) {
            contentSet = true
            // The sheet places the options in a Card, a column, otherwise the angle ruler covers the stop row.
            compose.setContent { Column { gradientState.value?.invoke() } }
        }
        compose.waitForIdle()
    }
}
