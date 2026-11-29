package ly.img.editor.base.dock.options.speed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ly.img.editor.base.components.NumberStepperField
import ly.img.editor.base.dock.BottomSheetContent
import ly.img.editor.base.timeline.state.TimelineConfiguration
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.base.ui.Event
import ly.img.editor.core.R
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.sheet.SheetType
import ly.img.editor.core.theme.EditorTheme
import ly.img.editor.core.ui.SheetHeader
import ly.img.editor.core.ui.UiDefaults
import ly.img.editor.core.ui.sheetScrollableContentModifier
import ly.img.editor.core.ui.utils.ThemePreview

private const val SPEED_STEP = 0.25f
private const val MIN_SPEED = 0.25f
private const val INPUT_DECIMALS = 2

// The duration field has no buttons, so this step only sizes a TalkBack adjustment.
private const val DURATION_STEP = 0.1f

@Composable
fun SpeedSheet(
    uiState: SpeedUiState,
    onEvent: (EditorEvent) -> Unit,
) {
    val maxSpeed = uiState.maxSpeed
    // Each change during a hold or a typed edit is live, and the end of the gesture adds one undo step.
    val onEditingChanged = { isEditing: Boolean -> if (!isEditing) onEvent(BlockEvent.OnChangeFinish) }

    Column {
        SheetHeader(
            title = stringResource(id = R.string.ly_img_editor_sheet_clip_speed_title),
            onClose = { onEvent(EditorEvent.Sheet.Close(animate = true)) },
        )
        Card(
            Modifier.sheetScrollableContentModifier(),
            colors = UiDefaults.cardColors,
        ) {
            Column(Modifier.fillMaxWidth()) {
                val speedTitle = stringResource(id = R.string.ly_img_editor_sheet_clip_speed_speed_label)
                SpeedRow(title = speedTitle) {
                    NumberStepperField(
                        value = uiState.speed,
                        onValueChange = { onEvent(BlockEvent.OnPlaybackSpeedChange(it)) },
                        title = speedTitle,
                        valueRange = MIN_SPEED..maxSpeed,
                        step = SPEED_STEP,
                        unit = stringResource(id = R.string.ly_img_editor_sheet_clip_speed_speed_suffix),
                        decimals = INPUT_DECIMALS,
                        onEditingChanged = onEditingChanged,
                    )
                }

                val durationSeconds = uiState.durationSeconds
                val normalizedDuration = uiState.fullSpeedDurationSeconds
                if (durationSeconds != null && normalizedDuration != null) {
                    // A scene can save a duration that no speed reaches, so the range keeps it, and a step from it
                    // moves only toward the durations a speed reaches.
                    val minDuration = minOf(
                        maxOf(
                            normalizedDuration / maxSpeed,
                            TimelineConfiguration.minClipDuration.inWholeMilliseconds / 1000.0,
                        ),
                        durationSeconds,
                    )
                    val maxDuration = maxOf(normalizedDuration / MIN_SPEED, durationSeconds)
                    Divider(Modifier.padding(horizontal = 16.dp))
                    val durationTitle = stringResource(id = R.string.ly_img_editor_sheet_clip_speed_duration_label)
                    SpeedRow(title = durationTitle) {
                        NumberStepperField(
                            value = durationSeconds.toFloat(),
                            onValueChange = { duration ->
                                // A typed value outside the range clamps to the current duration, which no speed
                                // may reach, so writing it changes nothing.
                                if (duration == durationSeconds.toFloat()) return@NumberStepperField
                                val speed = (normalizedDuration / duration).toFloat().coerceIn(MIN_SPEED, maxSpeed)
                                onEvent(BlockEvent.OnPlaybackSpeedChange(speed))
                            },
                            title = durationTitle,
                            valueRange = minDuration.toFloat()..maxDuration.toFloat(),
                            step = DURATION_STEP,
                            unit = stringResource(id = R.string.ly_img_editor_sheet_clip_speed_duration_suffix),
                            decimals = INPUT_DECIMALS,
                            showsButtons = false,
                            onEditingChanged = onEditingChanged,
                            onTypedValueClamped = {
                                onEvent(Event.OnToast(R.string.ly_img_editor_notification_speed_clamped_duration))
                            },
                        )
                    }
                }

                uiState.isReversed?.let { isReversed ->
                    Divider(Modifier.padding(horizontal = 16.dp))

                    ReverseRow(
                        title = stringResource(id = R.string.ly_img_editor_sheet_clip_speed_reverse_label),
                        isChecked = isReversed,
                        onCheckedChange = {
                            onEvent(BlockEvent.OnPlaybackReversedChange(it))
                            onEvent(BlockEvent.OnChangeFinish)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedRow(
    title: String,
    field: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        field()
    }
}

@Composable
private fun ReverseRow(
    title: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = isChecked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
        )
        // The row is the toggle, so the switch takes no click of its own and TalkBack stops once, not twice.
        Switch(
            checked = isChecked,
            onCheckedChange = null,
        )
    }
}

class SpeedBottomSheetContent(
    override val type: SheetType,
    val uiState: SpeedUiState,
) : BottomSheetContent

@ThemePreview
@Composable
private fun SpeedSheetPreview() {
    EditorTheme {
        SpeedSheet(
            uiState =
                SpeedUiState(
                    speed = 1f,
                    durationSeconds = 15.58,
                    maxSpeed = 10f,
                    fullSpeedDurationSeconds = 15.58,
                ),
            onEvent = {},
        )
    }
}
