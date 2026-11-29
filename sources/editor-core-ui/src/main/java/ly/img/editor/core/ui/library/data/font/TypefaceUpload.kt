package ly.img.editor.core.ui.library.data.font

import android.net.Uri
import ly.img.engine.AssetDefinition
import ly.img.engine.AssetPayload
import ly.img.engine.Font
import ly.img.engine.FontInfo
import ly.img.engine.Typeface

internal object TypefaceUpload {
    val mimeTypes = listOf("font/ttf", "font/otf", "font/woff", "font/woff2")

    fun assetId(family: String) = "typeface-upload/$family"

    /**
     * Turns an uploaded font file into the typeface asset of its family. The faces of [existing] stay, except one with
     * the same subfamily, which the new face replaces.
     */
    fun merge(
        uploaded: AssetDefinition,
        uri: Uri,
        info: FontInfo,
        existing: Typeface?,
    ): AssetDefinition {
        val font = Font(uri = uri, subFamily = info.subFamily, weight = info.fontWeight, style = info.style)
        val fonts = existing?.fonts.orEmpty().filter { it.subFamily != font.subFamily }
        return AssetDefinition(
            id = assetId(info.family),
            label = mapOf("en" to info.family),
            groups = uploaded.groups,
            meta = uploaded.meta.orEmpty() - "thumbUri" - "previewUri" + ("uri" to uri.toString()),
            payload = AssetPayload(typeface = Typeface(name = info.family, fonts = fonts + font)),
        )
    }
}
