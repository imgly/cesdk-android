package ly.img.camera

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import ly.img.camera.record.CaptureSource
import ly.img.camera.record.CaptureSource.RecordingStatus
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Records in place of the device camera, which the JVM does not have. The test reports how long the clip has run with
 * [record], as CameraX does while it records. A stop ends the clip on the main looper with a copy of the test video,
 * because CameraX also finishes a clip after the stop returns.
 */
internal class StandInCaptureSource(
    private val filesDir: File,
) : CaptureSource {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var onStatus: ((RecordingStatus) -> Unit)? = null
    private var duration = Duration.ZERO

    /**
     * The number of clips that the camera started.
     */
    var startedClips = 0
        private set

    /**
     * The files of the finished clips, in the order the camera made them.
     */
    val files = mutableListOf<File>()

    val isRecording: Boolean
        get() = onStatus != null

    override suspend fun startRecording(
        context: Context,
        targetRotation: Int,
        onRecordStatusUpdate: (RecordingStatus) -> Unit,
    ) {
        check(onStatus == null) { "The camera started a clip while another one records." }
        onStatus = onRecordStatusUpdate
        duration = Duration.ZERO
        startedClips++
    }

    /**
     * Records the clip on until it has run for [duration], with a status every 100 ms, as CameraX sends statuses while
     * it records. The camera reads the total from the status before the latest one, so it trails by one status. Stops
     * early when the camera ends the clip, such as at its maximum duration.
     */
    fun record(duration: Duration) {
        checkNotNull(onStatus) { "No clip is recording." }
        while (this.duration < duration) {
            val onStatus = onStatus ?: return
            this.duration = minOf(this.duration + STATUS_INTERVAL, duration)
            onStatus(RecordingStatus.Recording(this.duration))
        }
    }

    override fun stopRecording() {
        val onStatus = onStatus ?: return
        this.onStatus = null
        val file = newFile("mp4")
        File(checkNotNull(System.getenv(TEST_VIDEO)) { "$TEST_VIDEO is not set: run the tests through Gradle." })
            .copyTo(file)
        files += file
        val duration = duration
        mainHandler.post { onStatus(RecordingStatus.Finished(Uri.fromFile(file), duration)) }
    }

    override fun close() {
        onStatus = null
    }

    override suspend fun capturePhoto(
        context: Context,
        targetRotation: Int,
        mirrored: Boolean,
    ): Uri = error("No camera test takes a photo yet.")

    private fun newFile(extension: String) = File(filesDir, "stand-in-${files.size}.$extension")

    companion object {
        /**
         * The video that each clip copies, which sources/camera/build.gradle sets.
         */
        const val TEST_VIDEO = "UBQ_CAMERA_TEST_VIDEO"

        private val STATUS_INTERVAL = 100.milliseconds
    }
}
