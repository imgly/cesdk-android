package ly.img.editor.core.library.data

import android.content.Context

/**
 * A class that wraps the asset source id and is used in [ly.img.editor.core.library.LibraryContent]. Note that you should
 * register an asset source or local asset source with the same id as [sourceId] before using the asset source:
 * [ly.img.engine.AssetApi.addSource] / [ly.img.engine.AssetApi.addLocalSource].
 */
open class AssetSourceType(
    val sourceId: String,
) {
    companion object {
        /**
         * The default source type for shapes.
         */
        val Shapes by lazy {
            AssetSourceType(sourceId = "ly.img.vector.shape")
        }

        /**
         * The default source type for stickers.
         */
        val Stickers by lazy {
            AssetSourceType(sourceId = "ly.img.sticker")
        }

        /**
         * The default source type for images.
         */
        val Images by lazy {
            AssetSourceType(sourceId = "ly.img.image")
        }

        /**
         * The default source type for videos.
         */
        val Videos by lazy {
            AssetSourceType(sourceId = "ly.img.video")
        }

        /**
         * The default source type for audios.
         */
        val Audio by lazy {
            AssetSourceType(sourceId = "ly.img.audio")
        }

        /**
         * The legacy source type for plain text, served by [TextAssetSource]. The default text library
         * now uses the split text preset sources ([TextPlain], [TextStyles], [TextCurves]) and no
         * longer references this source type.
         */
        @Deprecated(
            message = "The default text library now uses the split text preset sources: " +
                "TextPlain (ly.img.text), TextStyles (ly.img.text.styles), " +
                "TextCurves (ly.img.text.curves), TextComponents (ly.img.text.components).",
        )
        val Text by lazy {
            AssetSourceType(sourceId = "ly.img.asset.source.text")
        }

        /**
         * The default source type for text components.
         */
        val TextComponents by lazy {
            AssetSourceType(sourceId = "ly.img.text.components")
        }

        /**
         * Plain text presets. Assets carry an opaque `payload.stylePreset` that the engine applies;
         * the section drills into the source's groups (default / elegant / modernTech).
         */
        val TextPlain by lazy {
            AssetSourceType(sourceId = "ly.img.text")
        }

        /**
         * Decorative text style presets.
         */
        val TextStyles by lazy {
            AssetSourceType(sourceId = "ly.img.text.styles")
        }

        /**
         * Text Design presets.
         */
        val TextDesigns by lazy {
            AssetSourceType(sourceId = "ly.img.text.designs")
        }

        /**
         * Curved text presets, used by the text-on-path picker.
         */
        val TextCurves by lazy {
            AssetSourceType(sourceId = "ly.img.text.curves")
        }

        /**
         * Caption style presets. Assets carry an opaque `payload.stylePreset` that the engine applies to one
         * caption and syncs across its track.
         */
        val CaptionPresets by lazy {
            AssetSourceType(sourceId = "ly.img.caption.presets")
        }

        /**
         * The default source type for typeface.
         */
        val Typeface by lazy {
            AssetSourceType(sourceId = "ly.img.typeface")
        }

        /**
         * The default source type for image uploads.
         */
        val ImageUploads by lazy {
            UploadAssetSourceType(sourceId = "ly.img.image.upload", mimeTypeFilter = "image/*")
        }

        /**
         * The default source type for video uploads.
         */
        val VideoUploads by lazy {
            UploadAssetSourceType(sourceId = "ly.img.video.upload", mimeTypeFilter = "video/*")
        }

        /**
         * Asset source type for accessing the device gallery.
         */
        val GalleryAllVisuals by lazy {
            SystemGalleryAssetSourceType(sourceId = "ly.img.gallery.all")
        }

        /**
         * Asset source type for accessing the device gallery.
         */
        val GalleryVideo by lazy {
            SystemGalleryAssetSourceType(sourceId = "ly.img.gallery.video", mimeTypeFilter = listOf("video/*"))
        }

        /**
         * Asset source type for accessing the device gallery.
         */
        val GalleryImage by lazy {
            SystemGalleryAssetSourceType(sourceId = "ly.img.gallery.image", mimeTypeFilter = listOf("image/*"))
        }

        /**
         * The default source type for audio uploads.
         */
        val AudioUploads by lazy {
            UploadAssetSourceType(sourceId = "ly.img.audio.upload", mimeTypeFilter = "audio/*")
        }

        /**
         * The default source type for font uploads. The fonts of one family share one typeface asset
         * with the id `typeface-upload/<family>`.
         * Note that the font list registers a local source with this id when the host has not registered one.
         */
        val TypefaceUploads by lazy {
            UploadAssetSourceType(sourceId = "ly.img.typeface.upload", mimeTypeFilter = "font/*")
        }
    }
}

/**
 * Same as [AssetSourceType] but for assets that should be uploaded from your device and that have mime type of [mimeTypeFilter].
 *
 * @param mimeTypeFilter the mime type filter that is used to filter out the device assets when system picker is displayed.
 */
class UploadAssetSourceType(
    sourceId: String,
    val mimeTypeFilter: String,
) : AssetSourceType(sourceId)

/**
 * Same as [AssetSourceType] but for assets from your devices gallery and that have mime types of [mimeTypeFilter].
 *
 * @param mimeTypeFilter the mime types that are used to filter out the device assets when system picker is displayed.
 */
class SystemGalleryAssetSourceType(
    sourceId: String,
    val mimeTypeFilter: List<String> = listOf("image/*", "video/*"),
) : AssetSourceType(sourceId) {
    constructor(
        sourceId: String,
        mimeTypeFilter: String,
    ) : this(sourceId, listOf(mimeTypeFilter))

    fun hasPermission(context: Context): Boolean = SystemGalleryPermission.hasPermissionForMimeTypes(context, mimeTypeFilter)
}
