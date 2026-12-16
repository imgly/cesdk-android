package ly.img.editor.core.library.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageFormatsTest {
    @Test
    fun pickerListsTiffWhenTheTiffCodecIsRegistered() {
        assertTrue("image/tiff" in imagePickerMimeTypes(listOf("image/tiff")))
    }

    @Test
    fun pickerDoesNotListTiffWhenOnlyQoiIsRegistered() {
        val types = imagePickerMimeTypes(listOf("image/qoi"))
        assertFalse("image/tiff" in types)
        assertTrue("image/png" in types)
    }
}
