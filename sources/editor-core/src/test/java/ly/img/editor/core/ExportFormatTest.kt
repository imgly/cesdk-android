package ly.img.editor.core

import ly.img.engine.ImageEncoderDescriptor
import ly.img.engine.MimeType
import ly.img.engine.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExportFormatTest {
    private val builtIn = listOf(ExportFormat.PNG, ExportFormat.JPEG, ExportFormat.WEBP, ExportFormat.PDF)

    private fun encoder(
        id: String,
        mimeTypes: List<String>,
        extension: String,
    ) = ImageEncoderDescriptor(id = id, mimeTypes = mimeTypes, extension = extension)

    @Test
    fun listsTheBuiltInFormatsThenOneFormatPerEncoder() {
        val formats = imageExportFormats(
            listOf(
                encoder("imgly.tiff", listOf("image/tiff"), "tif"),
                encoder("imgly.netpbm", listOf("image/x-portable-arbitrarymap"), "pam"),
            ),
        )

        assertEquals(
            builtIn + listOf(
                ExportFormat(mimeType = "image/tiff", extension = "tif"),
                ExportFormat(mimeType = "image/x-portable-arbitrarymap", extension = "pam"),
            ),
            formats,
        )
        assertEquals(listOf("PNG", "JPEG", "WebP", "PDF", "TIFF", "PAM"), formats.map { it.label })
    }

    @Test
    fun listsTheBuiltInFormatsWithoutEncoders() {
        assertEquals(builtIn, imageExportFormats(emptyList()))
    }

    @Test
    fun skipsAnEncoderWithoutMimeType() {
        assertEquals(builtIn, imageExportFormats(listOf(encoder("x", emptyList(), "x"))))
    }

    /** The engine encodes its own formats, so an encoder of one never runs and the list shows it once. */
    @Test
    fun skipsAnEncoderOfABuiltInFormat() {
        assertEquals(builtIn, imageExportFormats(listOf(encoder("custom.png", listOf("image/png"), "png"))))
    }

    /** The export picks the latest registration of a MIME type, so the list shows its extension. */
    @Test
    fun theLatestEncoderOfAMimeTypeWins() {
        val formats = imageExportFormats(
            listOf(
                encoder("imgly.tiff", listOf("image/tiff"), "tif"),
                encoder("imgly.avif", listOf("image/avif"), "avif"),
                encoder("custom.tiff", listOf("image/tiff"), "tiff"),
            ),
        )

        assertEquals(listOf("tiff", "avif"), formats.drop(builtIn.size).map { it.extension })
    }

    @Test
    fun labelsNameTheFormatAndTheVideoCodec() {
        assertEquals("JPEG XL", ExportFormat(mimeType = "image/jxl", extension = "jxl").label)
        assertEquals("OpenEXR", ExportFormat(mimeType = "image/x-exr", extension = "exr").label)
        assertEquals("QOI", ExportFormat(mimeType = "image/qoi", extension = "qoi").label)
        assertEquals("MP4 (H.264)", ExportFormat.MP4.label)
        assertEquals("MP4 (HEVC)", ExportFormat(mimeType = "video/mp4", extension = "mp4", videoCodec = VideoCodec.HEVC).label)
        assertEquals("WebM (VP9)", ExportFormat(mimeType = "video/webm", extension = "webm", videoCodec = VideoCodec.VP9).label)
    }

    @Test
    fun anImageFormatHasNoVideoMimeType() {
        val error = assertThrows(IllegalStateException::class.java) { ExportFormat.PNG.videoMimeType }
        assertEquals("PNG is not a video format.", error.message)
    }

    @Test
    fun aVideoFormatHasItsEngineMimeType() {
        assertEquals(MimeType.WEBM, ExportFormat(mimeType = "video/webm", extension = "webm", videoCodec = VideoCodec.AV1).videoMimeType)
    }
}
