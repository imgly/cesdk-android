package ly.img.camera.record

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.video.ExperimentalPersistentRecording
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import ly.img.camera.record.CaptureSource.RecordingStatus
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.nanoseconds

/**
 * Records with the CameraX [VideoCapture] use case and takes photos with the [ImageCapture] use case. Each clip and
 * each photo is a file in the app's files directory.
 */
internal class CameraXCaptureSource(
    private val videoCaptureProvider: () -> VideoCapture<Recorder>,
    private val imageCaptureProvider: () -> ImageCapture?,
    private val filesDirProvider: suspend () -> File,
) : CaptureSource {
    private var recording: Recording? = null

    @OptIn(ExperimentalPersistentRecording::class)
    @SuppressLint("MissingPermission")
    override suspend fun startRecording(
        context: Context,
        targetRotation: Int,
        onRecordStatusUpdate: (RecordingStatus) -> Unit,
    ) {
        val videoFile = createVideoFile()
        val fileOutputOptions = FileOutputOptions.Builder(videoFile).build()

        val videoCapture = videoCaptureProvider()
        // Keep this target for the whole recording, including camera switches.
        videoCapture.targetRotation = targetRotation
        recording = videoCapture.output
            .prepareRecording(context, fileOutputOptions)
            .asPersistentRecording()
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(context)) { recordEvent ->
                val duration = recordEvent.recordingStats.recordedDurationNanos.nanoseconds
                when (recordEvent) {
                    is VideoRecordEvent.Status -> {
                        onRecordStatusUpdate(RecordingStatus.Recording(duration))
                    }

                    is VideoRecordEvent.Finalize -> {
                        val outputUri = recordEvent.outputResults.outputUri
                        if (!recordEvent.hasError()) {
                            onRecordStatusUpdate(RecordingStatus.Finished(outputUri, duration))
                        } else {
                            onRecordStatusUpdate(RecordingStatus.Error(outputUri, duration))
                        }
                    }
                }
            }
    }

    override fun stopRecording() {
        recording?.stop()
        recording = null
    }

    override fun close() {
        recording?.close()
        recording = null
    }

    // The CameraX callback runs on the main executor.
    override suspend fun capturePhoto(
        context: Context,
        targetRotation: Int,
        mirrored: Boolean,
    ): Uri {
        val imageCapture = imageCaptureProvider()
            ?: throw IllegalStateException("ImageCapture is not bound — check captureType / device capability.")
        val photoFile = createPhotoFile()
        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = mirrored
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile)
            .setMetadata(metadata)
            .build()
        imageCapture.targetRotation = targetRotation
        return suspendCancellableCoroutine { continuation ->
            imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        val uri = output.savedUri ?: Uri.fromFile(photoFile)
                        continuation.resume(uri)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        continuation.resumeWithException(exception)
                    }
                },
            )
            // CameraX has no cancel API for takePicture, so on cancellation (e.g. activity destroy
            // mid-shutter) the JPEG still lands on disk. Sweep it so the temp dir doesn't grow.
            continuation.invokeOnCancellation { photoFile.takeIf { it.exists() }?.delete() }
        }
    }

    private suspend fun createVideoFile(): File {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(System.currentTimeMillis())
        val filesDir = filesDirProvider()
        return File(filesDir, "VIDEO_$timeStamp.mp4")
    }

    private suspend fun createPhotoFile(): File {
        // Include milliseconds so rapid-fire multi-take photo sessions (preview disabled) don't collide.
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(System.currentTimeMillis())
        val filesDir = filesDirProvider()
        return File(filesDir, "PHOTO_$timeStamp.jpg")
    }
}
