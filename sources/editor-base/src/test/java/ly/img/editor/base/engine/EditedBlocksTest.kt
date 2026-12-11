package ly.img.editor.base.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditedBlocksTest {
    private val page = 1
    private val isPage: (Int) -> Boolean = { it == page }

    @Test
    fun severalSelectedBlocksLeaveOutThePage() {
        assertEquals(listOf(2, 3), editedBlocks(listOf(page, 2, 3), isPage))
    }

    @Test
    fun aSelectedPageAloneIsEdited() {
        assertEquals(listOf(page), editedBlocks(listOf(page), isPage))
    }

    @Test
    fun sharedValueIsTheValueEveryBlockHolds() {
        assertEquals(0.5f, sharedValue(listOf(0.5f, 0.5f)))
    }

    @Test
    fun sharedValueIsNullWhenTheBlocksDifferOrThereAreNone() {
        assertNull(sharedValue(listOf(0.5f, 1f)))
        assertNull(sharedValue(emptyList<Float>()))
    }

    @Test
    fun aWriteChangesBlocksWhenAnyBlockHoldsAnotherValue() {
        // A Mixed selection whose first block already holds the picked value still needs the write.
        assertTrue(changesAny(listOf("Normal", "Multiply"), "Normal"))
        assertFalse(changesAny(listOf("Normal", "Normal"), "Normal"))
    }

    @Test
    fun severalTextBlocksAreEditedTogether() {
        assertEquals(listOf(2, 3), editedTextBlocks(2, listOf(2, 3)) { true })
    }

    @Test
    fun aSelectionWithAnotherTypeEditsTheFirstTextBlockAlone() {
        // A list call that meets a block without the text property changes no block.
        assertEquals(listOf(2), editedTextBlocks(2, listOf(2, 4)) { it != 4 })
    }
}
