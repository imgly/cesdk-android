package ly.img.editor.base.engine

import ly.img.editor.base.components.PropertyOption
import ly.img.engine.CustomShaderParameterDefinition
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import java.util.Locale

/**
 * The controls of the parameters that the program of a custom_shader [effect] declares, titled as
 * [customShaderParameterProperties] with a program id describes, with the resource prefix
 * `ly_img_editor_sheet_effect_label_custom_shader_`.
 */
fun Engine.customShaderParameterProperties(
    effect: DesignBlock,
    locale: Locale = Locale.getDefault(),
): List<Property> {
    val id = block.getCustomShaderProgramId(effect)
    if (id.isEmpty()) return emptyList()
    return customShaderParameterProperties(
        programId = id,
        keyPrefix = "effect/custom_shader/parameter",
        labelPrefix = "ly_img_editor_sheet_effect_label_custom_shader_",
        locale = locale,
    )
}

/**
 * The controls of the parameters that the registered program [programId] declares, with the keys
 * `<keyPrefix>/<float|enum|color>/<name>`. A title is the string resource `<labelPrefix><name>`, or
 * `<labelPrefix><name>_option_<value>` for an option, when the app declares one. Otherwise it is the label of the
 * definition in the language of [locale], then in English, then the parameter name.
 */
fun Engine.customShaderParameterProperties(
    programId: String,
    keyPrefix: String,
    labelPrefix: String,
    locale: Locale,
): List<Property> {
    // A block can name a program that is not registered, and the sheet shows no controls for it.
    val parameters = runCatching { block.getCustomShaderProgram(programId).parameters }.getOrDefault(emptyList())
    return parameters.map { parameter ->
        val title = PropertyText.Named(labelKey(labelPrefix, parameter.name), parameter.label.pick(locale, parameter.name))
        when (parameter) {
            is CustomShaderParameterDefinition.FloatParameter -> Property(
                title = title,
                key = "$keyPrefix/float/${parameter.name}",
                valueType = PropertyValueType.Float(
                    range = parameter.minimum..parameter.maximum,
                    step = (parameter.maximum - parameter.minimum) / 100,
                ),
            )
            is CustomShaderParameterDefinition.EnumParameter -> Property(
                title = title,
                key = "$keyPrefix/enum/${parameter.name}",
                valueType = PropertyValueType.StringEnum(
                    options = parameter.options.map {
                        val text = PropertyText.Named(labelKey(labelPrefix, parameter.name, it.value), it.label.pick(locale, it.value))
                        PropertyOption(text, it.value)
                    },
                ),
            )
            is CustomShaderParameterDefinition.ColorParameter -> Property(
                title = title,
                key = "$keyPrefix/color/${parameter.name}",
                valueType = PropertyValueType.Color(),
            )
        }
    }
}

private fun Map<String, String>.pick(
    locale: Locale,
    fallback: String,
) = get(locale.toLanguageTag()) ?: get(locale.language) ?: get("en") ?: fallback

/** A resource name allows only letters, digits and "_", so every other character of a name or value becomes "_". */
private fun labelKey(
    prefix: String,
    vararg parts: String,
) = prefix + parts.joinToString("_option_") { it.replace(Regex("[^A-Za-z0-9_]"), "_") }
