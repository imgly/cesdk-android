package ly.img.editor.core

import ly.img.engine.Engine
import ly.img.engine.EngineErrorCode
import ly.img.engine.EngineException
import ly.img.engine.ImageEncoderDescriptor
import ly.img.engine.MimeType
import ly.img.engine.UnstableEngineApi
import ly.img.engine.VideoCodec
import java.util.Collections
import java.util.WeakHashMap

/**
 * A format that the export button of the navigation bar offers, such as PNG, TIFF from the `image_tiff_encode` trait or
 * MP4 with H.264. [ly.img.editor.core.component.rememberExport] lists the [availableExportFormats].
 *
 * @param mimeType the MIME type to export, such as `image/tiff`.
 * @param extension the file extension without the dot, such as `tif`.
 * @param videoCodec the codec of a video format, or `null` for an image or PDF format.
 */
data class ExportFormat(
    val mimeType: String,
    val extension: String,
    val videoCodec: VideoCodec? = null,
) {
    /** The name of the format in the export list, such as `JPEG XL` or `MP4 (H.264)`. */
    val label: String get() {
        val name = imageNames[extension] ?: extension.uppercase()
        return videoCodec?.let { "$name (${videoCodecNames[it]})" } ?: name
    }

    /**
     * The [MimeType] of a video format, for [ly.img.engine.BlockApi.exportVideo].
     *
     * @throws IllegalStateException for an image or PDF format.
     */
    val videoMimeType: MimeType get() = MimeType.entries.firstOrNull { it.key == mimeType && videoCodec != null }
        ?: error("$label is not a video format.")

    /** What an `onExport` exports, and so which formats the export list offers. */
    enum class Kind {
        /** PNG, JPEG, WebP, PDF and the formats of the registered image encoders. */
        IMAGE,

        /** The MP4 and WebM formats that this device encodes. */
        VIDEO,
    }

    companion object {
        val PNG = ExportFormat(mimeType = MimeType.PNG.key, extension = "png")
        val JPEG = ExportFormat(mimeType = MimeType.JPEG.key, extension = "jpg")
        val WEBP = ExportFormat(mimeType = MimeType.WEBP.key, extension = "webp")
        val PDF = ExportFormat(mimeType = MimeType.PDF.key, extension = "pdf")
        val MP4 = ExportFormat(mimeType = MimeType.MP4.key, extension = "mp4", videoCodec = VideoCodec.H264)
    }
}

// The names that the uppercased extension does not give.
private val imageNames = mapOf(
    "jpg" to "JPEG",
    "webp" to "WebP",
    "jxl" to "JPEG XL",
    "tif" to "TIFF",
    "exr" to "OpenEXR",
    "mp4" to "MP4",
    "webm" to "WebM",
)

private val videoCodecNames = mapOf(
    VideoCodec.H264 to "H.264",
    VideoCodec.HEVC to "HEVC",
    VideoCodec.VP8 to "VP8",
    VideoCodec.VP9 to "VP9",
    VideoCodec.AV1 to "AV1",
)

/** The image formats that the engine encodes itself. */
private val builtInImageFormats = listOf(ExportFormat.PNG, ExportFormat.JPEG, ExportFormat.WEBP, ExportFormat.PDF)

/** The video formats with the engine capability that tells whether this platform encodes them. */
private val videoFormats = listOf(
    ExportFormat.MP4 to "h264Encode",
    ExportFormat(mimeType = MimeType.MP4.key, extension = "mp4", videoCodec = VideoCodec.HEVC) to "hevcEncode",
    ExportFormat(mimeType = MimeType.WEBM.key, extension = "webm", videoCodec = VideoCodec.VP8) to "vp8Encode",
    ExportFormat(mimeType = MimeType.WEBM.key, extension = "webm", videoCodec = VideoCodec.VP9) to "vp9Encode",
    ExportFormat(mimeType = MimeType.WEBM.key, extension = "webm", videoCodec = VideoCodec.AV1) to "av1Encode",
)

/**
 * The formats of the [encoders] after the built-in image formats, one per MIME type. When several encoders list a MIME
 * type, the latest registration wins, as in the export. An encoder of a built-in format never runs, so it is left out.
 */
internal fun imageExportFormats(encoders: List<ImageEncoderDescriptor>): List<ExportFormat> {
    val builtIn = builtInImageFormats.map { it.mimeType }.toSet()
    val encoded = encoders
        .mapNotNull { encoder -> encoder.mimeTypes.firstOrNull()?.let { ExportFormat(mimeType = it, extension = encoder.extension) } }
        .filter { it.mimeType !in builtIn }
        .associateBy { it.mimeType }
        .values
    return builtInImageFormats + encoded
}

/**
 * The formats of [kind] that the engine can export now: for [ExportFormat.Kind.VIDEO], the video formats whose codec the
 * engine reports as supported; for [ExportFormat.Kind.IMAGE], PNG, JPEG, WebP, PDF and the formats of the registered image
 * encoders. Without a [kind], the scene decides: a video scene lists the video formats. Read it when the list opens:
 * encoders can be registered at any time.
 */
@OptIn(UnstableEngineApi::class)
fun Engine.availableExportFormats(kind: ExportFormat.Kind? = null): List<ExportFormat> =
    if ((kind ?: sceneExportKind()) == ExportFormat.Kind.VIDEO) {
        videoFormats.filter { (_, capability) -> editor.getCapabilityState(capability) == "supported" }.map { it.first }
    } else {
        imageExportFormats(editor.getRegisteredImageEncoders())
    }

// A scene from `scene.create()` on the web or Node has no mode until an editor saves it, so it exports as a design.
private fun Engine.sceneExportKind(): ExportFormat.Kind {
    val current = scene.get() ?: return ExportFormat.Kind.IMAGE
    val mode = try {
        block.getEnum(current, "scene/mode")
    } catch (exception: EngineException) {
        if (exception.code != EngineErrorCode.SCENE_NO_MODE) throw exception
        null
    }
    return if (mode == "Video") ExportFormat.Kind.VIDEO else ExportFormat.Kind.IMAGE
}

private val chosenFormatExports = Collections.synchronizedMap(WeakHashMap<Any, ExportFormat.Kind>())

/**
 * Marks [onExport] as one that exports the format chosen in the export list, such as with
 * [ly.img.editor.core.state.EditorState.exportFormat]. While it is the editor's `onExport`,
 * [ly.img.editor.core.component.rememberExport] lists the formats of [kind]. The starter kits mark their `onExport`, so
 * an `onExport` that replaces it is not marked, and the button starts it with one tap.
 *
 * @param kind the formats that [onExport] exports.
 * @param onExport the export.
 * @return [onExport].
 */
fun exportsChosenFormat(
    kind: ExportFormat.Kind,
    onExport: suspend EditorScope.() -> Unit,
): suspend EditorScope.() -> Unit = onExport.also { chosenFormatExports[it] = kind }

/** The kind that [exportsChosenFormat] gave [onExport], or `null` when it is not marked. */
internal fun chosenFormatKind(onExport: Any?): ExportFormat.Kind? = onExport?.let { chosenFormatExports[it] }
