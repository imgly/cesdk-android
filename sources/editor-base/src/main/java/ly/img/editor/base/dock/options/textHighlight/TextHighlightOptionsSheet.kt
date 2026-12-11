package ly.img.editor.base.dock.options.textHighlight

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Card
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import ly.img.editor.base.dock.BottomSheetContent
import ly.img.editor.base.dock.options.fillstroke.ColorOptions
import ly.img.editor.base.dock.options.fillstroke.ColorPickerSheet
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.core.R
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.sheet.SheetType
import ly.img.editor.core.ui.SheetHeader
import ly.img.editor.core.ui.UiDefaults
import ly.img.editor.core.ui.sheetScrollableContentModifier

@Composable
fun TextHighlightOptionsSheet(
    uiState: TextHighlightUiState,
    onColorPickerActiveChanged: (active: Boolean) -> Unit,
    onEvent: (EditorEvent) -> Unit,
) {
    var showColorPicker by remember { mutableStateOf(false) }
    Column {
        // The picker turns the highlight on before it opens, and starts at the color that the state shows once it is on.
        if (showColorPicker && uiState.enabled) {
            ColorPickerSheet(
                color = uiState.colors.firstOrNull() ?: Color.Black,
                title = stringResource(R.string.ly_img_editor_sheet_text_highlight_color_picker_title),
                onBack = {
                    onColorPickerActiveChanged(false)
                    showColorPicker = false
                },
                onColorChange = { onEvent(BlockEvent.OnChangeTextHighlightColor(it)) },
                onEvent = onEvent,
            )
        } else {
            SheetHeader(
                title = stringResource(R.string.ly_img_editor_sheet_text_highlight_title),
                onClose = { onEvent(EditorEvent.Sheet.Close(animate = true)) },
            )
            // Visible colors first, so the picker button shows a highlight of a partly highlighted range.
            val selectedColors = uiState.colors.sortedBy { it.alpha == 0F }
            Column(Modifier.sheetScrollableContentModifier()) {
                Card(colors = UiDefaults.cardColors) {
                    ColorOptions(
                        enabled = uiState.enabled,
                        partlyEnabled = uiState.partlyEnabled,
                        selectedColors = selectedColors,
                        onNoColorSelected = {
                            if (uiState.enabled || uiState.partlyEnabled) {
                                onEvent(BlockEvent.OnChangeTextHighlightEnabled(false))
                                onEvent(BlockEvent.OnChangeFinish)
                            }
                        },
                        onColorSelected = {
                            if (!uiState.enabled || uiState.colors.singleOrNull() != it) {
                                onEvent(BlockEvent.OnChangeTextHighlightColor(it))
                                onEvent(BlockEvent.OnChangeFinish)
                            }
                        },
                        openColorPicker = {
                            val buttonColor = selectedColors.firstOrNull()
                            // A partly highlighted range takes the color of the picker button, otherwise the part that turns on gets
                            // a color of its own.
                            if (uiState.partlyEnabled && buttonColor != null) {
                                onEvent(BlockEvent.OnChangeTextHighlightColor(buttonColor))
                                onEvent(BlockEvent.OnChangeFinish)
                            } else if (!uiState.enabled) {
                                onEvent(BlockEvent.OnChangeTextHighlightEnabled(true))
                                onEvent(BlockEvent.OnChangeFinish)
                            }
                            onColorPickerActiveChanged(true)
                            showColorPicker = true
                        },
                        colors = uiState.colorPalette,
                    )
                }
            }
        }
    }
}

class TextHighlightBottomSheetContent(
    override val type: SheetType,
    val uiState: TextHighlightUiState,
) : BottomSheetContent
