package ly.img.camera.record

import android.content.Context
import android.net.Uri
import kotlin.time.Duration

/**
 * Records the camera's video clips and takes its photos. [CameraXCaptureSource] uses the device camera. A test gives
 * [ly.img.camera.CameraViewModel] a stand-in, because the JVM has no camera.
 */
internal interface CaptureSource {
    /**
     * Starts a clip. [onRecordStatusUpdate] runs on the main thread for each [RecordingStatus], and a clip ends with
     * [RecordingStatus.Finished] or [RecordingStatus.Error].
     */
    suspend fun startRecording(
        context: Context,
        targetRotation: Int,
        onRecordStatusUpdate: (RecordingStatus) -> Unit,
    )

    /**
     * Ends the clip, which then reports [RecordingStatus.Finished], or [RecordingStatus.Error] when its file fails.
     */
    fun stopRecording()

    /**
     * Ends the clip and reports nothing more.
     */
    fun close()

    /**
     * Takes a photo and returns the [Uri] of its JPEG file. Must be called from the main thread.
     *
     * @throws IllegalStateException when the session cannot take photos.
     */
    suspend fun capturePhoto(
        context: Context,
        targetRotation: Int,
        mirrored: Boolean,
    ): Uri

    sealed class RecordingStatus(
        val duration: Duration,
    ) {
        class Recording(
            duration: Duration,
        ) : RecordingStatus(duration)

        class Finished(
            val outputUri: Uri,
            duration: Duration,
        ) : RecordingStatus(duration)

        class Error(
            val outputUri: Uri,
            duration: Duration,
        ) : RecordingStatus(duration)
    }
}
