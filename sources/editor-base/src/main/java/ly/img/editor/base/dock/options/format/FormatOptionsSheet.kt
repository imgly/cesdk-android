package ly.img.editor.base.dock.options.format

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ly.img.editor.base.components.NestedSheetHeader
import ly.img.editor.base.components.PropertyLink
import ly.img.editor.base.components.PropertyPicker
import ly.img.editor.base.components.PropertyStepper
import ly.img.editor.base.components.PropertyStepperRow
import ly.img.editor.base.components.PropertySwitch
import ly.img.editor.base.components.SectionHeader
import ly.img.editor.base.components.ToggleIconButton
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.base.ui.BlockEvent.OnChangeListStyle
import ly.img.editor.core.R
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.ui.SheetHeader
import ly.img.editor.core.ui.UiDefaults
import ly.img.editor.core.ui.iconpack.DefaultNone
import ly.img.editor.core.ui.iconpack.Formatbold
import ly.img.editor.core.ui.iconpack.Formatitalic
import ly.img.editor.core.ui.iconpack.Formatstrikethrough
import ly.img.editor.core.ui.iconpack.Formatunderlined
import ly.img.editor.core.ui.iconpack.IconPack
import ly.img.editor.core.ui.iconpack.Listbullet
import ly.img.editor.core.ui.iconpack.Listnumber
import ly.img.editor.core.ui.iconpack.TextSubscript
import ly.img.editor.core.ui.iconpack.TextSuperscript
import ly.img.editor.core.ui.iconpack.Writingmodehorizontal
import ly.img.editor.core.ui.iconpack.Writingmodeverticallr
import ly.img.editor.core.ui.iconpack.Writingmodeverticalrl
import ly.img.editor.core.ui.sheetScrollableContentModifier
import ly.img.engine.FontStyle
import ly.img.engine.FontUnit
import ly.img.engine.FontWeight
import ly.img.engine.HorizontalAlignment
import ly.img.engine.ListStyle
import ly.img.engine.ScriptStyle
import ly.img.engine.TextCase

@Composable
fun FormatOptionsSheet(
    uiState: FormatUiState,
    onEvent: (EditorEvent) -> Unit,
) {
    var screenState by remember { mutableStateOf(ScreenState.Main) }
    val supportsSpacingAndFrameSize = !uiState.isTextOnPath || uiState.hasAuthoredBaselines

    BackHandler(enabled = screenState != ScreenState.Main) {
        screenState = ScreenState.Main
    }

    when (screenState) {
        ScreenState.Main -> {
            Column {
                SheetHeader(
                    title = stringResource(id = R.string.ly_img_editor_sheet_format_text_title),
                    onClose = { onEvent(EditorEvent.Sheet.Close(animate = true)) },
                )

                Column(
                    modifier = Modifier.sheetScrollableContentModifier(),
                ) {
                    val multiSelection = uiState.multiSelection
                    Card(
                        colors = UiDefaults.cardColors,
                    ) {
                        PropertyLink(
                            title = stringResource(id = R.string.ly_img_editor_sheet_format_text_label_font),
                            value = if (multiSelection?.isFontFamilyMixed == true) {
                                stringResource(R.string.ly_img_editor_sheet_layer_label_mixed)
                            } else {
                                uiState.fontFamily
                            },
                        ) {
                            screenState = ScreenState.SelectFont
                        }
                        Divider(Modifier.padding(horizontal = 16.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row {
                                ToggleIconButton(
                                    checked = uiState.isBold,
                                    onCheckedChange = {
                                        onEvent(BlockEvent.OnBoldToggle)
                                    },
                                    enabled = uiState.canToggleBold,
                                ) {
                                    Icon(
                                        IconPack.Formatbold,
                                        contentDescription = stringResource(R.string.ly_img_editor_sheet_format_text_button_bold),
                                    )
                                }
                                ToggleIconButton(
                                    checked = uiState.isItalic,
                                    onCheckedChange = {
                                        onEvent(BlockEvent.OnItalicToggle)
                                    },
                                    enabled = uiState.canToggleItalic,
                                ) {
                                    Icon(
                                        IconPack.Formatitalic,
                                        contentDescription = stringResource(
                                            R.string.ly_img_editor_sheet_format_text_button_italic,
                                        ),
                                    )
                                }
                                ToggleIconButton(
                                    checked = uiState.isUnderline,
                                    onCheckedChange = {
                                        onEvent(BlockEvent.OnUnderlineToggle)
                                    },
                                ) {
                                    Icon(
                                        IconPack.Formatunderlined,
                                        contentDescription = stringResource(
                                            R.string.ly_img_editor_sheet_format_text_button_underline,
                                        ),
                                    )
                                }
                                ToggleIconButton(
                                    checked = uiState.isStrikethrough,
                                    onCheckedChange = {
                                        onEvent(BlockEvent.OnStrikethroughToggle)
                                    },
                                ) {
                                    Icon(
                                        IconPack.Formatstrikethrough,
                                        contentDescription = stringResource(
                                            R.string.ly_img_editor_sheet_format_text_button_strikethrough,
                                        ),
                                    )
                                }
                            }

                            if (multiSelection == null) {
                                PropertyLink(
                                    value = if (uiState.isSubFamilyMixed) {
                                        stringResource(R.string.ly_img_editor_sheet_format_text_font_subfamily_mixed)
                                    } else {
                                        getSubFamilyString(uiState.subFamily)
                                    },
                                ) {
                                    screenState = ScreenState.SelectFontWeight
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    val fontSizeRange = uiState.fontSizeRange
                    // A loaded scene keeps sizes outside the limits, so the stepper shows the clamped size.
                    val fontSizeTitle = stringResource(R.string.ly_img_editor_sheet_format_text_label_font_size)
                    val fontSizeUnit = when (uiState.fontSizeUnit) {
                        FontUnit.PIXEL -> "px"
                        FontUnit.POINT -> "pt"
                    }
                    // Auto resizes the frame, so it needs the resize scope, and captions keep a preset frame.
                    if (uiState.isCaption || !uiState.isArrangeResizeAllowed || uiState.isInTextChain || multiSelection != null) {
                        PropertyStepper(
                            title = fontSizeTitle,
                            value = uiState.fontSize.coerceIn(fontSizeRange),
                            valueRange = fontSizeRange,
                            step = 0.1F,
                            unit = fontSizeUnit,
                            onValueChange = { onEvent(BlockEvent.OnChangeFontSize(it)) },
                            onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                        )
                    } else {
                        Card(colors = UiDefaults.cardColors) {
                            if (uiState.isAutomaticFontSizeEnabled) {
                                PropertyValueRow(
                                    title = fontSizeTitle,
                                    value = stringResource(R.string.ly_img_editor_sheet_format_text_label_font_size_auto),
                                )
                            } else {
                                PropertyStepperRow(
                                    title = fontSizeTitle,
                                    value = uiState.fontSize.coerceIn(fontSizeRange),
                                    valueRange = fontSizeRange,
                                    step = 0.1F,
                                    unit = fontSizeUnit,
                                    onValueChange = { onEvent(BlockEvent.OnChangeFontSize(it)) },
                                    onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                                )
                            }
                            Divider(Modifier.padding(horizontal = 16.dp))
                            PropertySwitch(
                                title = stringResource(R.string.ly_img_editor_sheet_format_text_label_font_size_auto),
                                isChecked = uiState.isAutomaticFontSizeEnabled,
                                onPropertyChange = { onEvent(BlockEvent.OnChangeAutomaticFontSize(it)) },
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    SectionHeader(text = stringResource(R.string.ly_img_editor_sheet_format_text_label_alignment))
                    Card(
                        colors = UiDefaults.cardColors,
                    ) {
                        // Eight buttons are wider than a phone at their natural size, so each gets an
                        // equal share of the row, otherwise the last one is squeezed.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                        ) {
                            editorHorizontalAlignments.forEach {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    AlignmentButton(
                                        alignment = it,
                                        currentAlignment = uiState.horizontalAlignment,
                                        effectiveAlignment = uiState.effectiveHorizontalAlignment,
                                        enabled = isHorizontalAlignmentEnabled(it, isTextOnPath = uiState.isTextOnPath),
                                        isMixed = multiSelection?.isHorizontalAlignmentMixed == true,
                                        changeAlignment = {
                                            onEvent(
                                                BlockEvent.OnChangeHorizontalAlignment(it),
                                            )
                                        },
                                    )
                                }
                            }
                            if (multiSelection == null) {
                                Spacer(Modifier.width(12.dp))
                                VerticalAlignment.entries.forEach {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        AlignmentButton(
                                            alignment = it,
                                            currentAlignment = uiState.verticalAlignment,
                                            changeAlignment = {
                                                onEvent(
                                                    BlockEvent.OnChangeVerticalAlignment(it),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // A list call sets none of these, so several blocks hide them.
                    if (multiSelection == null) {
                        // Captions, text on a path and text chains have no vertical layout.
                        if (!uiState.isCaption && !uiState.isTextOnPath && !uiState.isInTextChain) {
                            Spacer(Modifier.height(16.dp))
                            SectionHeader(
                                text = stringResource(R.string.ly_img_editor_sheet_format_text_label_writing_mode),
                            )
                            Card(
                                colors = UiDefaults.cardColors,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                ) {
                                    WritingMode.entries.forEach {
                                        ToggleIconButton(
                                            checked = uiState.writingMode == it,
                                            onCheckedChange = { _ -> onEvent(BlockEvent.OnChangeWritingMode(it)) },
                                        ) {
                                            Icon(
                                                imageVector = when (it) {
                                                    WritingMode.Horizontal -> IconPack.Writingmodehorizontal
                                                    WritingMode.VerticalRightToLeft -> IconPack.Writingmodeverticalrl
                                                    WritingMode.VerticalLeftToRight -> IconPack.Writingmodeverticallr
                                                },
                                                contentDescription = stringResource(it.labelRes),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        SectionHeader(text = stringResource(R.string.ly_img_editor_sheet_format_text_label_letter_case))
                        Card(
                            colors = UiDefaults.cardColors,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                TextCase.entries.forEach {
                                    TextCaseButton(
                                        casing = it,
                                        currentCasing = uiState.casing,
                                        changeCasing = {
                                            onEvent(
                                                BlockEvent.OnChangeLetterCasing(it),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        PropertyStepper(
                            title = stringResource(R.string.ly_img_editor_sheet_format_text_label_letter_spacing),
                            value = uiState.letterSpacing,
                            onValueChange = { onEvent(BlockEvent.OnChangeLetterSpacing(it)) },
                            onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                            valueRange = -0.15f..1.4f,
                            step = 0.01F,
                        )

                        Spacer(Modifier.height(16.dp))
                        // The stepper shows percent and the engine stores a factor.
                        PropertyStepper(
                            title = stringResource(R.string.ly_img_editor_sheet_format_text_label_horizontal_scale),
                            value = uiState.horizontalScale * 100f,
                            onValueChange = { onEvent(BlockEvent.OnChangeHorizontalScale(it / 100f)) },
                            onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                            valueRange = 50f..200f,
                            step = 1F,
                            unit = "%",
                            decimals = 0,
                        )

                        if (!uiState.isCaption) {
                            Spacer(Modifier.height(16.dp))
                            Card(
                                colors = UiDefaults.cardColors,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.ly_img_editor_sheet_format_text_label_list_style),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Row {
                                        ToggleIconButton(
                                            checked = uiState.listStyle == ListStyle.NONE,
                                            onCheckedChange = {
                                                if (uiState.listStyle != ListStyle.NONE) {
                                                    onEvent(OnChangeListStyle(ListStyle.NONE))
                                                }
                                            },
                                            enabled = !uiState.isTextOnPath,
                                        ) {
                                            Icon(
                                                IconPack.DefaultNone,
                                                contentDescription = stringResource(
                                                    R.string.ly_img_editor_sheet_format_text_list_style_option_none,
                                                ),
                                            )
                                        }
                                        ToggleIconButton(
                                            checked = uiState.listStyle == ListStyle.UNORDERED,
                                            onCheckedChange = {
                                                if (uiState.listStyle != ListStyle.UNORDERED) {
                                                    onEvent(OnChangeListStyle(ListStyle.UNORDERED))
                                                }
                                            },
                                            enabled = !uiState.isTextOnPath,
                                        ) {
                                            Icon(
                                                IconPack.Listbullet,
                                                contentDescription = stringResource(
                                                    R.string.ly_img_editor_sheet_format_text_list_style_option_unordered,
                                                ),
                                            )
                                        }
                                        ToggleIconButton(
                                            checked = uiState.listStyle == ListStyle.ORDERED,
                                            onCheckedChange = {
                                                if (uiState.listStyle != ListStyle.ORDERED) {
                                                    onEvent(OnChangeListStyle(ListStyle.ORDERED))
                                                }
                                            },
                                            enabled = !uiState.isTextOnPath,
                                        ) {
                                            Icon(
                                                IconPack.Listnumber,
                                                contentDescription = stringResource(
                                                    R.string.ly_img_editor_sheet_format_text_list_style_option_ordered,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Card(
                            colors = UiDefaults.cardColors,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.ly_img_editor_sheet_format_text_label_script_style),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Row {
                                    scriptStyleOptions.forEach { (scriptStyle, icon, labelRes) ->
                                        ToggleIconButton(
                                            checked = uiState.scriptStyle == scriptStyle,
                                            onCheckedChange = {
                                                onEvent(BlockEvent.OnChangeScriptStyle(scriptStyle))
                                            },
                                        ) {
                                            Icon(icon, contentDescription = stringResource(labelRes))
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        PropertyStepper(
                            title = stringResource(R.string.ly_img_editor_sheet_format_text_label_line_height),
                            value = uiState.lineHeight,
                            onValueChange = { onEvent(BlockEvent.OnChangeLineHeight(it)) },
                            onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                            valueRange = 0.1f..2.5f,
                            step = 0.01F,
                            enabled = supportsSpacingAndFrameSize && !uiState.isLineHeightBound,
                        )
                        Spacer(Modifier.height(16.dp))
                        PropertyStepper(
                            title = stringResource(R.string.ly_img_editor_sheet_format_text_label_paragraph_spacing),
                            value = uiState.paragraphSpacing,
                            onValueChange = { onEvent(BlockEvent.OnChangeParagraphSpacing(it)) },
                            onValueChangeFinished = { onEvent(BlockEvent.OnChangeFinish) },
                            valueRange = 0f..2.5f,
                            step = 0.01F,
                            enabled = supportsSpacingAndFrameSize,
                        )

                        Spacer(Modifier.height(16.dp))
                        Card(
                            colors = UiDefaults.cardColors,
                        ) {
                            PropertyPicker(
                                title = stringResource(R.string.ly_img_editor_sheet_format_text_label_wrap_style),
                                propertyValue = uiState.wrapStyle,
                                enabled = !uiState.isTextOnPath,
                                properties = wrapStyleProperties,
                                onPropertyPicked = { onEvent(BlockEvent.OnChangeWrapStyle(it)) },
                            )
                            if (!uiState.isCaption) {
                                Divider(Modifier.padding(horizontal = 16.dp))
                                PropertySwitch(
                                    title = stringResource(R.string.ly_img_editor_sheet_format_text_label_hyphenation),
                                    isChecked = uiState.isHyphenationOn,
                                    onPropertyChange = { onEvent(BlockEvent.OnChangeHyphenation(it)) },
                                )
                                // The language also picks the smart quotes, so the picker shows while hyphenation is off.
                                if (uiState.hyphenationLanguages.isNotEmpty()) {
                                    Divider(Modifier.padding(horizontal = 16.dp))
                                    val languageOptions = remember(uiState.hyphenationLanguages, uiState.languageTag) {
                                        hyphenationLanguageProperties(uiState.hyphenationLanguages, uiState.languageTag)
                                    }
                                    PropertyPicker(
                                        title = stringResource(R.string.ly_img_editor_sheet_format_text_label_language),
                                        propertyValue = languageOptions
                                            .firstOrNull { it.value.equals(uiState.languageTag, ignoreCase = true) }
                                            ?.value ?: uiState.languageTag,
                                        properties = languageOptions,
                                        onPropertyPicked = { onEvent(BlockEvent.OnChangeLanguageTag(it)) },
                                    )
                                }
                            }
                        }

                        // UNKNOWN has no option to pick, so the picker is hidden rather than shown with nothing selected.
                        if (uiState.isArrangeResizeAllowed && !uiState.isCaption && uiState.sizeMode != SizeModeUi.UNKNOWN) {
                            Spacer(modifier = Modifier.height(16.dp))

                            Card(
                                colors = UiDefaults.cardColors,
                            ) {
                                PropertyPicker(
                                    title = stringResource(R.string.ly_img_editor_sheet_format_text_label_frame_behaviour),
                                    propertyValue = uiState.sizeMode,
                                    enabled = supportsSpacingAndFrameSize,
                                    properties = if (uiState.hasNextTextBlock) {
                                        sizeModeProperties.map { it.copy(selectable = it.value == SizeModeUi.ABSOLUTE) }
                                    } else {
                                        sizeModeProperties
                                    },
                                    onPropertyPicked = { onEvent(BlockEvent.OnChangeSizeMode(it)) },
                                )
                                if (uiState.hasOverflowOption) {
                                    Divider(Modifier.padding(horizontal = 16.dp))
                                    PropertyPicker(
                                        title = stringResource(R.string.ly_img_editor_sheet_format_text_label_frame_clipping),
                                        propertyValue = uiState.overflow,
                                        enabled = !uiState.isTextOnPath,
                                        properties = if (uiState.hasNextTextBlock) {
                                            textOverflowProperties.map { it.copy(selectable = it.value != TextOverflowUi.SHOW) }
                                        } else {
                                            textOverflowProperties
                                        },
                                        onPropertyPicked = { onEvent(BlockEvent.OnChangeTextOverflow(it)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ScreenState.SelectFont -> {
            Column {
                NestedSheetHeader(
                    title = stringResource(R.string.ly_img_editor_sheet_format_text_label_font),
                    onBack = { screenState = ScreenState.Main },
                    onClose = { onEvent(EditorEvent.Sheet.Close(animate = true)) },
                )
                FontListUi(
                    libraryCategory = uiState.libraryCategory,
                    fontFamily = uiState.fontFamily,
                    filter = emptyList(),
                    allowedTypefaces = uiState.allowedTypefaces,
                    onSelectFont = { fontData ->
                        onEvent(BlockEvent.OnChangeTypeface(fontData.typeface))
                    },
                )
            }
        }

        ScreenState.SelectFontWeight -> {
            Column {
                NestedSheetHeader(
                    title = stringResource(R.string.ly_img_editor_sheet_format_text_label_font),
                    onBack = { screenState = ScreenState.Main },
                    onClose = { onEvent(EditorEvent.Sheet.Close(animate = true)) },
                )
                FontListUi(
                    fontList = uiState.availableWeights,
                    selectedFontFamily = uiState.fontFamily,
                    selectedWeight = uiState.fontFamilyWeight,
                    selectedStyle = uiState.fontFamilyStyle,
                    selectionMixed = uiState.isSubFamilyMixed,
                    labelMap = { getSubFamilyString(it.subFamily) },
                    onSelectFont = { fontData ->
                        onEvent(BlockEvent.OnChangeFont(fontData.uri, fontData.typeface))
                    },
                )
            }
        }
    }
}

private val scriptStyleOptions = listOf(
    Triple(ScriptStyle.NORMAL, IconPack.DefaultNone, R.string.ly_img_editor_sheet_format_text_script_style_option_normal),
    Triple(ScriptStyle.SUPERSCRIPT, IconPack.TextSuperscript, R.string.ly_img_editor_sheet_format_text_script_style_option_superscript),
    Triple(ScriptStyle.SUBSCRIPT, IconPack.TextSubscript, R.string.ly_img_editor_sheet_format_text_script_style_option_subscript),
)

private enum class ScreenState {
    Main,
    SelectFont,
    SelectFontWeight,
}

/** A titled row that shows [value] in place of a stepper, as one TalkBack element. */
@Composable
private fun PropertyValueRow(
    title: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
@Preview(showBackground = true)
fun DefaultPreview() {
    FormatOptionsSheet(
        uiState = FormatUiState(
            fontFamily = "Roboto",
            fontSize = 16f,
            fontSizeUnit = FontUnit.POINT,
            fontSizeRange = 6f..Float.POSITIVE_INFINITY,
            allowedTypefaces = emptyList(),
            letterSpacing = 0f,
            lineHeight = 1f,
            isBold = true,
            isItalic = false,
            isUnderline = false,
            isStrikethrough = false,
            canToggleBold = true,
            canToggleItalic = true,
            horizontalAlignment = HorizontalAlignment.Left,
            effectiveHorizontalAlignment = HorizontalAlignment.Left,
            verticalAlignment = VerticalAlignment.Top,
            sizeMode = SizeModeUi.ABSOLUTE,
            isArrangeResizeAllowed = true,
            libraryCategory = LibraryCategory.Text,
            casing = TextCase.UPPER_CASE,
            listStyle = ListStyle.NONE,
            scriptStyle = ScriptStyle.NORMAL,
            paragraphSpacing = 0f,
            fontFamilyWeight = FontWeight.NORMAL,
            availableWeights = emptyList(),
            fontFamilyStyle = FontStyle.NORMAL,
            hasOverflowOption = true,
            overflow = TextOverflowUi.CLIP,
            isTextOnPath = false,
            subFamily = "Regular",
            isSubFamilyMixed = false,
            isCaption = false,
        ),
        onEvent = {},
    )
}

private val WritingMode.labelRes: Int
    get() = when (this) {
        WritingMode.Horizontal -> R.string.ly_img_editor_sheet_format_text_writing_mode_option_horizontal
        WritingMode.VerticalRightToLeft -> R.string.ly_img_editor_sheet_format_text_writing_mode_option_vertical_right_to_left
        WritingMode.VerticalLeftToRight -> R.string.ly_img_editor_sheet_format_text_writing_mode_option_vertical_left_to_right
    }
