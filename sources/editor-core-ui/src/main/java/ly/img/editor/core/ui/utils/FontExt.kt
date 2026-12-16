package ly.img.editor.core.ui.utils

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ly.img.editor.core.ui.Environment
import ly.img.editor.core.ui.library.data.font.FontData
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

val FontData.fontFamily: FontFamily
    @Composable
    get() {
        val assets = LocalContext.current.assets
        return FontFamily(uri.loadableUris().map { it.toFont(assets, weight) })
    }

/**
 * Android cannot load WOFF and WOFF2 fonts, so such a font tries the TrueType font at the same path first. The Android
 * asset bundle, also on the CDN, keeps the v7 TrueType font beside each WOFF2 font. A font that does not load falls back
 * to the next one.
 */
private fun Uri.loadableUris(): List<Uri> {
    val path = path ?: return listOf(this)
    val extension = path.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    if (extension != "woff" && extension != "woff2") return listOf(this)
    return listOf(buildUpon().path(path.dropLast(extension.length) + "ttf").build(), this)
}

private fun Uri.toFont(
    assets: AssetManager,
    weight: FontWeight,
): Font = toAssetPathOrNull()?.let { path ->
    LocalFont(key = toString(), weight = weight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Typeface.Builder(assets, path).build()
        } else {
            Typeface.createFromAsset(assets, path)
        }
    }
} ?: toFileOrNull()?.let { file ->
    LocalFont(key = toString(), weight = weight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Typeface.Builder(file).build()
        } else {
            Typeface.createFromFile(file)
        }
    }
} ?: RemoteFont(uri = this, weight = weight)

/**
 * A font in the assets or in a file. It loads as optional, so a file that Android cannot read falls back to the next
 * font of the family, and to the default font after the last one. A blocking font throws instead.
 */
private class LocalFont(
    private val key: String,
    override val weight: FontWeight,
    val load: () -> Typeface?,
) : AndroidFont(
        loadingStrategy = FontLoadingStrategy.OptionalLocal,
        typefaceLoader = LocalTypefaceLoader,
        variationSettings = FontVariation.Settings(),
    ) {
    override val style: FontStyle = FontStyle.Normal

    // Compose caches a loaded typeface by its font, so two fonts for one file must be equal.
    override fun equals(other: Any?): Boolean = other is LocalFont && other.key == key && other.weight == weight

    override fun hashCode(): Int = 31 * key.hashCode() + weight.hashCode()
}

private object LocalTypefaceLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(
        context: Context,
        font: AndroidFont,
    ): Typeface? = (font as? LocalFont)?.let { runCatching { it.load() }.getOrNull() }

    override suspend fun awaitLoad(
        context: Context,
        font: AndroidFont,
    ): Typeface? = loadBlocking(context, font)
}

class RemoteFont(
    val uri: Uri,
    override val weight: FontWeight,
) : AndroidFont(
        loadingStrategy = FontLoadingStrategy.Async,
        typefaceLoader = RemoteTypefaceLoader(),
        variationSettings = FontVariation.Settings(),
    ) {
    override val style: FontStyle = FontStyle.Normal
}

class RemoteTypefaceLoader : AndroidFont.TypefaceLoader {
    override suspend fun awaitLoad(
        context: Context,
        font: AndroidFont,
    ): Typeface? {
        if (font !is RemoteFont) return null

        // Check cache first
        val cacheKey = font.uri.toString()
        typefaceCache[cacheKey]?.let { return it }
        if (cacheKey in missingUris) return null

        return withContext(Dispatchers.IO) {
            // Double-check cache after switching to IO thread
            typefaceCache[cacheKey]?.let { return@withContext it }

            val fontFile = font.fontFile ?: return@withContext null
            val typeface = if (fontFile.exists()) {
                Typeface.createFromFile(fontFile)
            } else {
                fontFile.parentFile?.mkdirs()
                val url = URL(font.uri.toString())
                val connection = url.openConnection() as HttpURLConnection
                val responseCode = connection.responseCode
                // A WOFF2 font asks for a TrueType file first, which a server may not have.
                if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) missingUris += cacheKey
                require(responseCode == HttpURLConnection.HTTP_OK)
                connection.inputStream.use { cis ->
                    val tempFile = File(fontFile.absolutePath + ".temp")
                    tempFile.outputStream().use { fos ->
                        cis.copyTo(fos)
                    }
                    tempFile.renameTo(fontFile)
                }
                Typeface.createFromFile(fontFile)
            }

            typeface?.also { typefaceCache[cacheKey] = it }
        }
    }

    override fun loadBlocking(
        context: Context,
        font: AndroidFont,
    ): Typeface? {
        if (font !is RemoteFont) return null

        // Check cache first
        val cacheKey = font.uri.toString()
        typefaceCache[cacheKey]?.let { return it }

        return font.fontFile?.let { fontFile ->
            if (fontFile.exists()) {
                Typeface.createFromFile(fontFile)?.also { typefaceCache[cacheKey] = it }
            } else {
                null
            }
        }
    }

    private val AndroidFont.fontFile: File?
        get() {
            if (this !is RemoteFont) return null
            if (uri.scheme != "http" && uri.scheme != "https") {
                return null
            }
            return File(Environment.getEditorCacheDir(), requireNotNull(uri.path))
        }

    companion object {
        private val typefaceCache = ConcurrentHashMap<String, Typeface>()

        // Compose asks again on each recomposition, so a font that is not on the server is not requested again.
        private val missingUris = ConcurrentHashMap.newKeySet<String>()
    }
}
