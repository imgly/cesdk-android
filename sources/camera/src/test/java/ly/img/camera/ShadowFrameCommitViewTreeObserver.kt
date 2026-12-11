package ly.img.camera

import android.os.Handler
import android.os.Looper
import android.view.ViewTreeObserver
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject

/**
 * Robolectric never commits a frame, so Compose's `captureToImage` waits for a frame commit callback until it times
 * out. This shadow runs the callback after the next draw instead.
 */
@Implements(ViewTreeObserver::class)
class ShadowFrameCommitViewTreeObserver {
    @RealObject
    private lateinit var observer: ViewTreeObserver

    private val pending = mutableMapOf<Runnable, ViewTreeObserver.OnDrawListener>()

    @Implementation
    fun registerFrameCommitCallback(callback: Runnable) {
        val listener = object : ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                // A draw listener cannot remove itself while the draw is dispatched.
                Handler(Looper.getMainLooper()).postAtFrontOfQueue {
                    if (pending.remove(callback) == null) return@postAtFrontOfQueue
                    observer.removeOnDrawListener(this)
                    callback.run()
                }
            }
        }
        pending[callback] = listener
        observer.addOnDrawListener(listener)
    }

    @Implementation
    fun unregisterFrameCommitCallback(callback: Runnable): Boolean {
        val listener = pending.remove(callback) ?: return false
        observer.removeOnDrawListener(listener)
        return true
    }
}
