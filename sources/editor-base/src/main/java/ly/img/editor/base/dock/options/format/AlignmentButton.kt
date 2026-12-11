package ly.img.editor.base.dock.options.format

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ly.img.editor.base.components.ToggleIconButton
import ly.img.editor.core.R
import ly.img.editor.core.ui.iconpack.FormatAlignLeftAuto
import ly.img.editor.core.ui.iconpack.FormatAlignRightAuto
import ly.img.editor.core.ui.iconpack.Formataligncenter
import ly.img.editor.core.ui.iconpack.Formatalignjustify
import ly.img.editor.core.ui.iconpack.Formatalignleft
import ly.img.editor.core.ui.iconpack.Formatalignright
import ly.img.editor.core.ui.iconpack.IconPack
import ly.img.editor.core.ui.iconpack.Verticalalignbottom
import ly.img.editor.core.ui.iconpack.Verticalaligncenter
import ly.img.editor.core.ui.iconpack.Verticalaligntop
import ly.img.engine.HorizontalAlignment

/**
 * The horizontal alignments the editor offers a button for, in display order. The web editor uses the same order.
 *
 * This is an explicit list, not [HorizontalAlignment.entries], so a new engine value gets no button
 * until it has an icon and a label.
 */
val editorHorizontalAlignments: List<HorizontalAlignment> = listOf(
    HorizontalAlignment.Left,
    HorizontalAlignment.Center,
    HorizontalAlignment.Right,
    HorizontalAlignment.Justify,
    HorizontalAlignment.Auto,
)

/**
 * Whether the button for [alignment] accepts a tap.
 *
 * Text on a path is one line, so the engine draws Justify like Auto there. The button stays visible.
 */
internal fun isHorizontalAlignmentEnabled(
    alignment: HorizontalAlignment,
    isTextOnPath: Boolean,
): Boolean = !(isTextOnPath && alignment == HorizontalAlignment.Justify)

@Composable
fun AlignmentButton(
    alignment: HorizontalAlignment,
    currentAlignment: HorizontalAlignment,
    effectiveAlignment: HorizontalAlignment? = null,
    enabled: Boolean = true,
    changeAlignment: (HorizontalAlignment) -> Unit,
) = AlignmentButton(alignment, currentAlignment, effectiveAlignment, isMixed = false, enabled, changeAlignment)

/** An [AlignmentButton] that is never checked when [isMixed], for text blocks that hold different alignments. */
@Composable
internal fun AlignmentButton(
    alignment: HorizontalAlignment,
    currentAlignment: HorizontalAlignment,
    effectiveAlignment: HorizontalAlignment?,
    isMixed: Boolean,
    enabled: Boolean,
    changeAlignment: (HorizontalAlignment) -> Unit,
) {
    ToggleIconButton(
        checked = !isMixed && currentAlignment == alignment,
        onCheckedChange = {
            changeAlignment(alignment)
        },
        enabled = enabled,
    ) {
        Icon(
            imageVector = when (alignment) {
                HorizontalAlignment.Left -> IconPack.Formatalignleft
                HorizontalAlignment.Center -> IconPack.Formataligncenter
                HorizontalAlignment.Right -> IconPack.Formatalignright
                HorizontalAlignment.Auto -> when {
                    // Only use effectiveAlignment when stored alignment is Auto, because that's
                    // when getTextEffectiveHorizontalAlignment resolves based on actual text direction.
                    currentAlignment == HorizontalAlignment.Auto &&
                        effectiveAlignment == HorizontalAlignment.Right -> IconPack.FormatAlignRightAuto
                    else -> IconPack.FormatAlignLeftAuto
                }
                HorizontalAlignment.Justify -> IconPack.Formatalignjustify
            },
            contentDescription = when (alignment) {
                HorizontalAlignment.Left -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_horizontal_option_left)
                HorizontalAlignment.Center -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_horizontal_option_center)
                HorizontalAlignment.Right -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_horizontal_option_right)
                HorizontalAlignment.Auto -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_horizontal_option_auto)
                HorizontalAlignment.Justify -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_horizontal_option_justify)
            },
        )
    }
}

@Composable
fun AlignmentButton(
    alignment: VerticalAlignment,
    currentAlignment: VerticalAlignment,
    changeAlignment: (VerticalAlignment) -> Unit,
) {
    ToggleIconButton(
        checked = currentAlignment == alignment,
        onCheckedChange = {
            changeAlignment(alignment)
        },
    ) {
        Icon(
            imageVector = when (alignment) {
                VerticalAlignment.Bottom -> IconPack.Verticalalignbottom
                VerticalAlignment.Center -> IconPack.Verticalaligncenter
                VerticalAlignment.Top -> IconPack.Verticalaligntop
            },
            contentDescription = when (alignment) {
                VerticalAlignment.Bottom -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_vertical_option_bottom)
                VerticalAlignment.Center -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_vertical_option_center)
                VerticalAlignment.Top -> stringResource(R.string.ly_img_editor_sheet_format_text_alignment_vertical_option_top)
            },
        )
    }
}
