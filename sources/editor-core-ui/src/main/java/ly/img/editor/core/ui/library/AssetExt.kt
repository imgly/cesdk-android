package ly.img.editor.core.ui.library

import ly.img.editor.core.library.data.AssetSourceType
import ly.img.engine.Asset
import ly.img.engine.DesignBlockType
import org.json.JSONException
import org.json.JSONObject

fun Asset.getThumbnailUri(): String = getMeta("thumbUri", getUri())

fun Asset.getUri(): String = getMeta("uri", "")

internal fun Asset.getDuration(): Double? = getMeta("duration")?.toDoubleOrNull()

/** Match the engine's Text Design marker even when a library mixes designs and ordinary style presets. */
internal fun Asset.isTextDesign(source: AssetSourceType): Boolean {
    val json = payload.stylePreset ?: return false
    val preset = try {
        JSONObject(json)
    } catch (_: JSONException) {
        return false
    }
    val target = preset.optString("blockType")
    if (target.isNotEmpty() && target != DesignBlockType.Text.key) return false
    if (id.isEmpty() || preset.optJSONObject("properties")?.opt("text/designPreset") != id) return false
    // The engine validates the rules. Even invalid rules need the asynchronous error path.
    if (preset.has("textDesignRules")) return true
    // Older shipped catalogs reference the built-in rules by id.
    return id.startsWith("imgly_text_design_") &&
        (source.sourceId == AssetSourceType.TextDesigns.sourceId || source.sourceId == AssetSourceType.TextStyles.sourceId)
}

internal fun Asset.getFormattedDuration(): String {
    val duration = getDuration()?.toInt() ?: return ""
    val minutes = duration / 60
    val seconds = duration % 60
    return String.format("%d:%02d", minutes, seconds)
}

fun Asset.getMeta(key: String): String? = meta?.get(key)

fun Asset.getMeta(
    key: String,
    default: String,
) = this.getMeta(key) ?: default
