package ly.img.editor.base.timeline.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The timeline caps a transition on each clip as the engine does, so the drawn overlap matches the playback. */
class TransitionDurationCapTest {
    @Test
    fun `the default limit keeps half of the clip whatever the other transition asks`() {
        for (other in listOf(0.0, 1.0, 3.0, 10.0)) {
            assertEquals(2.0, transitionDurationCap(4.0, 0.5, other), 0.0)
        }
    }

    @Test
    fun `a higher limit takes more of the clip but leaves room for the other transition`() {
        assertEquals(3.0, transitionDurationCap(4.0, 0.75, 0.0), 0.0)
        assertEquals(4.0, transitionDurationCap(4.0, 1.0, 0.0), 0.0)
        assertEquals(3.0, transitionDurationCap(4.0, 1.0, 1.0), 0.0)
        assertEquals(2.0, transitionDurationCap(4.0, 1.0, 10.0), 0.0)
    }

    @Test
    fun `two transitions on one clip never take more than the clip`() {
        val requests = listOf(0.5, 1.0, 2.0, 3.0, 4.0, 8.0)
        for (a in requests) {
            for (b in requests) {
                val first = minOf(a, transitionDurationCap(4.0, 1.0, b))
                val second = minOf(b, transitionDurationCap(4.0, 1.0, a))
                assertTrue("$a $b", first + second <= 4.0)
            }
        }
    }
}
