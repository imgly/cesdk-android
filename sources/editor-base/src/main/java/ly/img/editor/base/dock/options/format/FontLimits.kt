package ly.img.editor.base.dock.options.format

import ly.img.engine.Engine
import ly.img.engine.FontUnit

// The engine has no default maximum font size, so the ranges are open and a typed size is not cut.
private val defaultPixelRange = 8f..Float.POSITIVE_INFINITY
private val defaultPointRange = 6f..Float.POSITIVE_INFINITY

/**
 * The range of the font size control, in [unit].
 * [minFontSize] and [maxFontSize] are the `text/minFontSize` and `text/maxFontSize` settings in points; 0 means no
 * limit, so that side keeps the default range. When the maximum is smaller than the minimum, the maximum wins, as in
 * the engine. [dpi] converts points to pixels for [FontUnit.PIXEL].
 */
internal fun fontSizeRange(
    unit: FontUnit,
    minFontSize: Float,
    maxFontSize: Float,
    dpi: Float,
): ClosedFloatingPointRange<Float> {
    val default = when (unit) {
        FontUnit.PIXEL -> defaultPixelRange
        FontUnit.POINT -> defaultPointRange
    }
    val toUnit = if (unit == FontUnit.PIXEL) dpi / 72f else 1f
    val upper = if (maxFontSize > 0f) maxFontSize * toUnit else default.endInclusive
    val lower = if (minFontSize > 0f) minFontSize * toUnit else default.start
    return minOf(lower, upper)..upper
}

/** [fontSizeRange] for the scene of [engine], in the scene's font size unit. */
internal fun fontSizeRange(engine: Engine): ClosedFloatingPointRange<Float> = fontSizeRange(
    unit = engine.scene.getFontSizeUnit(),
    minFontSize = engine.editor.getSettingFloat("text/minFontSize"),
    maxFontSize = engine.editor.getSettingFloat("text/maxFontSize"),
    dpi = engine.scene.get()?.let { engine.block.getFloat(it, "scene/dpi") } ?: 72f,
)

/** Keeps the presets whose [size] lies in [range], the range of [fontSizeRange] in the unit the control shows. */
internal fun <T> filterFontSizePresets(
    presets: List<T>,
    range: ClosedFloatingPointRange<Float>,
    size: (T) -> Float,
): List<T> = presets.filter { size(it) in range }

/** Keeps the fonts whose typeface name is in [allowedTypefaces]. An empty list allows every typeface. */
internal fun <T> filterAllowedTypefaces(
    fonts: List<T>,
    allowedTypefaces: List<String>,
    typefaceName: (T) -> String,
): List<T> = if (allowedTypefaces.isEmpty()) fonts else fonts.filter { typefaceName(it) in allowedTypefaces }
