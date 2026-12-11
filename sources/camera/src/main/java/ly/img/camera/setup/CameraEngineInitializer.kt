package ly.img.camera.setup

import android.util.Log
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSavedStateRegistryOwner
import androidx.concurrent.futures.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import ly.img.camera.core.EngineConfiguration
import ly.img.engine.Engine

@Composable
internal fun CameraEngineInitializer(
    engine: Engine,
    engineConfiguration: EngineConfiguration,
    loadScene: () -> Unit,
    onResult: (Result<ProcessCameraProvider>) -> Unit,
) {
    val context = LocalContext.current
    val savedStateRegistryOwner = LocalSavedStateRegistryOwner.current
    LaunchedEffect(Unit) {
        val deferredCameraProvider = async {
            ProcessCameraProvider.getInstance(context).await()
        }
        runCatching {
            engine.start(
                license = engineConfiguration.license,
                userId = engineConfiguration.userId,
                savedStateRegistryOwner = savedStateRegistryOwner,
                buildHost = engineConfiguration.host,
            )
            loadScene()
        }.onFailure {
            // The error screen shows the resolved copy or the camera wording, not always this text, so log it.
            if (it !is CancellationException) Log.e("CESDK", "Camera engine initialization failed.", it)
            onResult(Result.failure(it))
        }.onSuccess {
            val cameraProvider = deferredCameraProvider.await()
            onResult(Result.success(cameraProvider))
        }
    }
}
