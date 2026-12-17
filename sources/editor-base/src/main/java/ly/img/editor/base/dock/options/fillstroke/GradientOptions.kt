package ly.img.editor.base.dock.options.fillstroke

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ly.img.editor.base.dock.options.crop.RangeInclusionType
import ly.img.editor.base.dock.options.crop.ScalePicker
import ly.img.editor.core.R
import ly.img.editor.core.component.data.ConicalGradientFill
import ly.img.editor.core.component.data.GradientFill
import ly.img.editor.core.component.data.LinearGradientFill
import ly.img.editor.core.iconpack.Delete
import ly.img.editor.core.iconpack.IconPack
import ly.img.editor.core.ui.ColorButton
import ly.img.editor.core.ui.IconTextRowButton
import ly.img.editor.core.ui.engine.toComposeColor
import ly.img.engine.RGBAColor

/**
 * The color rows of the first two stops of [gradient], and its angle for a linear or conical gradient. The fill
 * section edits the fill of a block with it, and the stroke section the fill that paints the stroke.
 *
 * @param onColorSelected called with the index of the stop and its new color.
 * @param onRotationChange called with the new angle of a linear or conical gradient, in degrees.
 * @param onChangeFinish called when a change is done and needs an undo step.
 * @param openColorPicker called with the index of the stop whose color picker opens.
 * @param handles the state of the canvas handles while they edit [gradient], or null.
 * @param handleActions the actions of the canvas handles, or null to offer no canvas editing.
 */
@Composable
internal fun GradientOptions(
    gradient: GradientFill,
    colorPalette: List<Color>,
    onColorSelected: (index: Int, color: Color) -> Unit,
    onRotationChange: (rotationInDegrees: Float) -> Unit,
    onChangeFinish: () -> Unit,
    openColorPicker: (index: Int) -> Unit,
    punchHole: Boolean = false,
    handles: GradientHandlesUiState? = null,
    handleActions: GradientHandleActions? = null,
) {
    @Composable
    fun StopColorOptions(index: Int) {
        val stopColor = (gradient.colorStops[index].color as RGBAColor).toComposeColor()
        ColorOptions(
            enabled = true,
            selectedColors = listOf(stopColor),
            onNoColorSelected = {},
            allowDisableColor = false,
            onColorSelected = {
                onColorSelected(index, it)
                if (it != stopColor) {
                    onChangeFinish()
                }
            },
            openColorPicker = { openColorPicker(index) },
            colors = colorPalette,
            punchHole = punchHole,
        )
    }

    // The canvas can add stops, so while the handles edit the gradient, a row selects any stop and the color options
    // edit the selected one. With no stop selected, they edit the start and the end stop.
    val selectedStop = handles?.selectedStop?.takeIf { it in gradient.colorStops.indices }
    if (handles != null) {
        GradientStopSelector(
            gradient = gradient,
            selectedStop = selectedStop,
            onSelectStop = { handleActions?.onSelectStop?.invoke(it) },
            punchHole = punchHole,
        )
        Divider(Modifier.padding(horizontal = 16.dp))
        StopColorOptions(selectedStop ?: 0)
    } else {
        StopColorOptions(0)
    }
    // A radial gradient has no direction.
    val rotation = when (gradient) {
        is LinearGradientFill -> gradient.gradientRotation
        is ConicalGradientFill -> gradient.gradientRotation
        else -> null
    }
    if (rotation != null) {
        // `gradientRotation` of a linear gradient is public and reads 0..360, so only the ruler shows −180..180, as iOS
        // and the Web editor do. A conical angle from the API can lie outside one turn.
        val turn = ((rotation % 360f) + 360f) % 360f
        val angle = if (turn > 180f) turn - 360f else turn
        Divider(Modifier.padding(horizontal = 16.dp))
        ScalePicker(
            contentDescription = stringResource(R.string.ly_img_editor_sheet_fill_stroke_accessibility_label_gradient_angle),
            value = angle,
            valueRange = GRADIENT_ROTATION_LOWER_BOUND..GRADIENT_ROTATION_UPPER_BOUND,
            // −180 and 180 are the same angle, and the angle reads 180.
            rangeInclusionType = RangeInclusionType.RangeExclusiveInclusive,
            onValueChange = onRotationChange,
            onValueChangeFinished = {
                if (angle != it) {
                    onChangeFinish()
                }
            },
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        )
    }
    // A gradient from a scene or the API can have a single stop.
    if ((handles == null || selectedStop == null) && gradient.colorStops.size > 1) {
        Divider(Modifier.padding(horizontal = 16.dp))
        StopColorOptions(if (handles == null) 1 else gradient.colorStops.lastIndex)
    }
    if (handleActions != null) {
        // Opening the gradient section shows its handles on the canvas. Closing the sheet hides them.
        LaunchedEffect(Unit) {
            if (handles == null) handleActions.onEnter()
        }
    }
    if (handleActions != null && handles != null) {
        Divider(Modifier.padding(horizontal = 16.dp))
        GradientHandleButtons(
            // The engine keeps at least two stops.
            canRemoveStop = selectedStop != null && gradient.colorStops.size > 2,
            actions = handleActions,
        )
    }
}

/**
 * The actions of the canvas handles of a gradient.
 *
 * @param onEnter called to show the handles on the canvas.
 * @param onSelectStop called with the index of the stop to select.
 * @param onRemoveSelectedStop called to remove the selected stop.
 */
internal class GradientHandleActions(
    val onEnter: () -> Unit,
    val onSelectStop: (index: Int) -> Unit,
    val onRemoveSelectedStop: () -> Unit,
)

@Composable
private fun GradientStopSelector(
    gradient: GradientFill,
    selectedStop: Int?,
    onSelectStop: (index: Int) -> Unit,
    punchHole: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        gradient.colorStops.forEachIndexed { index, stop ->
            val description = stringResource(
                R.string.ly_img_editor_sheet_fill_stroke_accessibility_label_gradient_stop,
                (index + 1).toString(),
            )
            ColorButton(
                modifier = Modifier.semantics { contentDescription = description },
                // A CMYK or spot stop has no RGBA value here, so its swatch shows no color.
                color = (stop.color as? RGBAColor)?.toComposeColor(),
                selected = index == selectedStop,
                punchHole = punchHole,
                onClick = { onSelectStop(index) },
            )
        }
    }
}

@Composable
private fun GradientHandleButtons(
    canRemoveStop: Boolean,
    actions: GradientHandleActions,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconTextRowButton(
            icon = { Icon(IconPack.Delete, contentDescription = null, modifier = Modifier.size(18.dp)) },
            text = { Text(stringResource(R.string.ly_img_editor_sheet_fill_stroke_button_remove_stop)) },
            enabled = canRemoveStop,
            onClick = actions.onRemoveSelectedStop,
        )
    }
}

private const val GRADIENT_ROTATION_LOWER_BOUND = -180f
private const val GRADIENT_ROTATION_UPPER_BOUND = 180f
