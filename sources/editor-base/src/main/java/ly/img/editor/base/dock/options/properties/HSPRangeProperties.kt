package ly.img.editor.base.dock.options.properties

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ly.img.editor.base.components.PropertySlider
import ly.img.editor.base.components.SectionHeader
import ly.img.editor.base.engine.DesignBlockWithProperties
import ly.img.editor.base.engine.HSPRange
import ly.img.editor.base.engine.PropertyValue
import ly.img.editor.base.engine.PropertyValueType
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.core.R
import ly.img.editor.core.event.EditorEvent

/**
 * A row of chips that selects one [HSPRange], and the sliders of that range only.
 * Each property key ends with the range name, such as `effect/hsp_selective_adjustments/hueRed`.
 */
@Composable
fun HSPRangeProperties(
    designBlockWithProperties: DesignBlockWithProperties,
    onEvent: (EditorEvent) -> Unit,
) {
    var range by rememberSaveable { mutableStateOf(HSPRange.Red) }
    val designBlock = designBlockWithProperties.designBlock
    val rangeProperties = designBlockWithProperties.properties.filter { it.property.keys.single().endsWith(range.name) }
    Column {
        SectionHeader(text = stringResource(range.label))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HSPRange.entries.forEach { candidate ->
                val label = stringResource(candidate.label)
                val selected = range == candidate
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .padding(3.dp)
                        .background(Color.hsv(candidate.hue, 0.85F, 0.9F), CircleShape)
                        .selectable(selected = selected, role = Role.RadioButton) { range = candidate }
                        .semantics { contentDescription = label },
                )
            }
        }
        rangeProperties.forEach { (property, value) ->
            Spacer(modifier = Modifier.height(16.dp))
            val valueType = property.valueType as PropertyValueType.Float
            PropertySlider(
                title = property.title.value,
                value = (value as PropertyValue.Float).value,
                valueRange = valueType.range,
                onValueChange = {
                    BlockEvent.OnChangeProperty(
                        designBlock = designBlock,
                        property = property,
                        newValue = PropertyValue.Float(it),
                    ).let(onEvent)
                },
                onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                step = valueType.step,
                detents = listOf(0F),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(4.dp)
                    .background(trackBrush(property.keys.single().substringAfterLast('/'), range.hue), RoundedCornerShape(2.dp)),
            )
        }
        TextButton(
            onClick = {
                rangeProperties.forEach { (property) ->
                    BlockEvent.OnChangeProperty(
                        designBlock = designBlock,
                        property = property,
                        newValue = PropertyValue.Float(0F),
                    ).let(onEvent)
                }
                onEvent(BlockEvent.OnChangeFinish)
            },
        ) {
            Text(stringResource(R.string.ly_img_editor_sheet_effect_label_hsp_range_reset))
        }
    }
}

/** What the slider does to the range's colour, as on web: a hue sweep, grey to colour, or dark to light. */
private fun trackBrush(
    key: String,
    hue: Float,
): Brush = when {
    key.startsWith("hue") -> Brush.horizontalGradient(
        listOf(-30F, 0F, 30F).map { Color.hsl((hue + it + 360F) % 360F, 0.9F, 0.5F) },
    )
    key.startsWith("saturation") -> Brush.horizontalGradient(listOf(Color.hsl(hue, 0F, 0.5F), Color.hsl(hue, 1F, 0.5F)))
    else -> Brush.horizontalGradient(listOf(0.15F, 0.5F, 0.85F).map { Color.hsl(hue, 0.8F, it) })
}
