package ly.img.editor.core.ui.library.data.font

import android.net.Uri
import ly.img.engine.AssetDefinition
import ly.img.engine.Font
import ly.img.engine.FontInfo
import ly.img.engine.FontStyle
import ly.img.engine.FontWeight
import ly.img.engine.Typeface
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TypefaceUploadTest {
    private val regularUri = Uri.parse("content://fonts/Inter-Regular.ttf")
    private val boldUri = Uri.parse("content://fonts/Inter-Bold.ttf")

    private fun info(
        subFamily: String,
        weight: FontWeight,
    ) = FontInfo(
        family = "Inter",
        legacyFamily = "Inter",
        subFamily = subFamily,
        postScriptName = "Inter-$subFamily",
        weight = weight.value,
        fontWeight = weight,
        style = FontStyle.NORMAL,
        isVariable = false,
        variationAxes = emptyList(),
        openTypeFeatures = emptyList(),
    )

    private val uploaded = AssetDefinition(
        id = "picked",
        groups = listOf("mine"),
        meta = mapOf("uri" to "content://picked", "mimeType" to "font/ttf", "thumbUri" to "content://thumb"),
    )

    @Test
    fun aNewFamilyGetsOneAssetNamedAfterTheFamily() {
        val asset = TypefaceUpload.merge(uploaded, regularUri, info("Regular", FontWeight.NORMAL), existing = null)

        assertEquals("typeface-upload/Inter", asset.id)
        assertEquals(mapOf("en" to "Inter"), asset.label)
        assertEquals(listOf("mine"), asset.groups)
        assertEquals(mapOf("uri" to regularUri.toString(), "mimeType" to "font/ttf"), asset.meta)
        assertEquals(
            Typeface("Inter", listOf(Font(regularUri, "Regular", FontWeight.NORMAL, FontStyle.NORMAL))),
            asset.payload.typeface,
        )
    }

    @Test
    fun aSecondFaceJoinsTheFamily() {
        val existing = Typeface("Inter", listOf(Font(regularUri, "Regular", FontWeight.NORMAL, FontStyle.NORMAL)))

        val asset = TypefaceUpload.merge(uploaded, boldUri, info("Bold", FontWeight.BOLD), existing)

        assertEquals(
            listOf(
                Font(regularUri, "Regular", FontWeight.NORMAL, FontStyle.NORMAL),
                Font(boldUri, "Bold", FontWeight.BOLD, FontStyle.NORMAL),
            ),
            asset.payload.typeface?.fonts,
        )
    }

    @Test
    fun aFaceWithTheSameSubfamilyReplacesTheOldOne() {
        val existing = Typeface(
            "Inter",
            listOf(
                Font(regularUri, "Regular", FontWeight.NORMAL, FontStyle.NORMAL),
                Font(boldUri, "Bold", FontWeight.BOLD, FontStyle.NORMAL),
            ),
        )
        val newRegularUri = Uri.parse("content://fonts/Inter-Regular-v2.ttf")

        val asset = TypefaceUpload.merge(uploaded, newRegularUri, info("Regular", FontWeight.NORMAL), existing)

        assertEquals(
            listOf(
                Font(boldUri, "Bold", FontWeight.BOLD, FontStyle.NORMAL),
                Font(newRegularUri, "Regular", FontWeight.NORMAL, FontStyle.NORMAL),
            ),
            asset.payload.typeface?.fonts,
        )
    }
}
