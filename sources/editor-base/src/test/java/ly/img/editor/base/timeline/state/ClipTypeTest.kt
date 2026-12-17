package ly.img.editor.base.timeline.state

import ly.img.editor.base.timeline.clip.ClipType
import ly.img.engine.DesignBlockType
import ly.img.engine.FillType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipTypeTest {
    @Test
    fun `a frame gets the clip of its fill, and a shape clip for a color`() {
        assertEquals(ClipType.Image, clipTypeOf(blockType = DesignBlockType.Page.key, fillType = FillType.Image, kind = null))
        assertEquals(ClipType.Video, clipTypeOf(blockType = DesignBlockType.Page.key, fillType = FillType.Video, kind = null))
        assertEquals(ClipType.Shape, clipTypeOf(blockType = DesignBlockType.Page.key, fillType = FillType.Color, kind = null))
    }

    @Test
    fun `a block the timeline does not show gets no clip`() {
        assertNull(clipTypeOf(blockType = DesignBlockType.Track.key, fillType = null, kind = null))
    }

    @Test
    fun `a graphic gets the clip of its fill`() {
        assertEquals(ClipType.Image, clipTypeOf(blockType = DesignBlockType.Graphic.key, fillType = FillType.Image, kind = null))
        assertEquals(ClipType.Video, clipTypeOf(blockType = DesignBlockType.Graphic.key, fillType = FillType.Video, kind = null))
        assertEquals(ClipType.Shape, clipTypeOf(blockType = DesignBlockType.Graphic.key, fillType = FillType.Color, kind = null))
    }
}
