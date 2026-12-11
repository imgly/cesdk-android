package ly.img.editor.base.dock.options.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ly.img.editor.base.components.PropertyOption
import ly.img.editor.base.engine.PropertyText
import ly.img.editor.core.R
import ly.img.editor.core.ui.iconpack.AutoSize
import ly.img.editor.core.ui.iconpack.IconPack
import ly.img.editor.core.ui.iconpack.Textautoheight
import ly.img.editor.core.ui.iconpack.Textfixedsize
import java.text.Collator
import java.util.Locale

enum class SizeModeUi {
    ABSOLUTE,
    AUTO_HEIGHT,
    AUTO_SIZE,
    UNKNOWN,
}

val sizeModeProperties = listOf(
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_frame_behavior_option_auto_size),
        value = SizeModeUi.AUTO_SIZE,
        icon = IconPack.AutoSize,
    ),
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_frame_behavior_option_auto_height),
        value = SizeModeUi.AUTO_HEIGHT,
        icon = IconPack.Textautoheight,
    ),
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_frame_behavior_option_fixed_size),
        value = SizeModeUi.ABSOLUTE,
        icon = IconPack.Textfixedsize,
    ),
)

/** How a fixed-height text frame shows the lines that do not fit. */
enum class TextOverflowUi {
    SHOW,
    CLIP,
    ELLIPSIS,
}

val textOverflowProperties = listOf(
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_overflow_option_show),
        value = TextOverflowUi.SHOW,
    ),
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_overflow_option_clip),
        value = TextOverflowUi.CLIP,
    ),
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_overflow_option_ellipsis),
        value = TextOverflowUi.ELLIPSIS,
    ),
)

internal val wrapStyleProperties = listOf(
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_wrap_style_option_auto),
        value = WrapStyle.Auto,
    ),
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_wrap_style_option_balance),
        value = WrapStyle.Balance,
    ),
    PropertyOption(
        text = PropertyText.Resource(R.string.ly_img_editor_sheet_format_text_wrap_style_option_pretty),
        value = WrapStyle.Pretty,
    ),
)

fun getSubFamilyStringResource(subFamily: String): Int = when (subFamily) {
    "Thin" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_thin
    "ExtraLight" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_extralight
    "Light" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_light
    "Regular" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_regular
    "Medium" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_medium
    "SemiBold" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_semibold
    "Bold" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_bold
    "ExtraBold" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_extrabold
    "Black" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_black
    "Thin Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_thin_italic
    "ExtraLight Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_extralight_italic
    "Light Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_light_italic
    "Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_italic
    "Medium Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_medium_italic
    "SemiBold Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_semibold_italic
    "Bold Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_bold_italic
    "ExtraBold Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_extrabold_italic
    "Black Italic" -> R.string.ly_img_editor_sheet_format_text_font_subfamily_black_italic
    else -> throw IllegalArgumentException()
}

@Composable
fun getSubFamilyString(subFamily: String): String {
    val subFamilyStringResource = try {
        getSubFamilyStringResource(subFamily)
    } catch (_: IllegalArgumentException) {
        return subFamily
    }
    return stringResource(subFamilyStringResource)
}

/**
 * One option per tag in [languages], named in the device language. A [current] tag outside the list gets an option
 * too, so the picker does not show an empty value. A name that repeats carries its tag, such as "German (de-1901)".
 * The options are in the alphabetical order of their names in [locale]; the engine lists the tags in tag order.
 */
fun hyphenationLanguageProperties(
    languages: List<String>,
    current: String,
    locale: Locale = Locale.getDefault(),
): List<PropertyOption<String>> {
    val tags = if (current.isEmpty() || languages.any { it.equals(current, ignoreCase = true) }) languages else languages + current
    val names = tags.map { Locale.forLanguageTag(it).getDisplayName(locale).ifEmpty { it } }
    val collator = Collator.getInstance(locale)
    return tags
        .mapIndexed { index, tag ->
            val name = names[index]
            tag to if (names.count { it == name } > 1) "$name ($tag)" else name
        }.sortedWith(compareBy(collator) { it.second })
        .map { (tag, text) -> PropertyOption(text = PropertyText.Raw(text), value = tag) }
}
