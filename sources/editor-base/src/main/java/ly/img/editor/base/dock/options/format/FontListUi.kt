package ly.img.editor.base.dock.options.format

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ly.img.editor.base.components.CheckedTextRow
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.ui.UiDefaults
import ly.img.editor.core.ui.library.SelectableAssetListProvider
import ly.img.editor.core.ui.library.TypefaceUploadHeader
import ly.img.editor.core.ui.library.data.font.FontData
import ly.img.editor.core.ui.library.data.font.FontDataMapper
import ly.img.editor.core.ui.sheetCardContentModifier
import ly.img.engine.FontStyle
import ly.img.engine.FontWeight

@Composable
fun FontListUi(
    libraryCategory: LibraryCategory,
    fontFamily: String,
    filter: List<String>,
    onSelectFont: (FontData) -> Unit,
    allowedTypefaces: List<String> = emptyList(),
) {
    var fonts by remember { mutableStateOf<List<FontData>>(emptyList()) }
    var uploadedFonts by remember { mutableStateOf<List<FontData>>(emptyList()) }
    val fontDataMapper = remember { FontDataMapper() }
    SelectableAssetListProvider(libraryCategory) { assets ->
        val (uploaded, bundled) = assets.partition { it.assetSourceType.sourceId == AssetSourceType.TypefaceUploads.sourceId }
        // The block's allowed typefaces apply to uploads too, because the engine rejects any other typeface.
        uploadedFonts = filterAllowedTypefaces(uploaded.map(fontDataMapper::map), allowedTypefaces) { it.typeface.name }
        // The filter names bundled asset ids, so it must not hide what the user uploaded.
        val filtered = bundled.filter { filter.isEmpty() || it.asset.id in filter }.map(fontDataMapper::map)
        fonts = filterAllowedTypefaces(filtered, allowedTypefaces) { it.typeface.name }
    }
    FontListUi(
        fontList = fonts,
        uploadedFonts = uploadedFonts,
        uploadHeader = { TypefaceUploadHeader() },
        selectedFontFamily = fontFamily,
        onSelectFont = onSelectFont,
    )
}

@Composable
fun FontListUi(
    fontList: List<FontData>,
    selectedFontFamily: String,
    uploadedFonts: List<FontData> = emptyList(),
    uploadHeader: (@Composable () -> Unit)? = null,
    selectedWeight: FontWeight? = null,
    selectedStyle: FontStyle? = null,
    selectionMixed: Boolean = false,
    labelMap: @Composable (FontData) -> String = { it.typeface.name },
    onSelectFont: (FontData) -> Unit,
) {
    if (fontList.isNotEmpty()) {
        Card(
            colors = UiDefaults.cardColors,
            modifier = Modifier.sheetCardContentModifier(),
        ) {
            val rows = uploadedFonts + fontList
            val headerCount = if (uploadHeader != null) 1 else 0
            val selectedIndex = remember(selectedFontFamily) { rows.indexOfFirst { selectedFontFamily == it.typeface.name } }
            val initialFirstVisibleItemIndex = if (selectedIndex == -1) 0 else selectedIndex + headerCount
            val lazyListState = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstVisibleItemIndex)
            LazyColumn(state = lazyListState) {
                if (uploadHeader != null) item { uploadHeader() }
                items(rows) {
                    CheckedTextRow(
                        // A mixed selection (multiple weights/styles in range) highlights nothing.
                        isChecked = !selectionMixed &&
                            selectedFontFamily == it.typeface.name &&
                            (selectedWeight == null || it.weight.weight == selectedWeight.value) &&
                            (selectedStyle == null || it.style == selectedStyle),
                        text = labelMap(it),
                        fontData = it,
                        onClick = {
                            if (selectionMixed ||
                                it.typeface.name != selectedFontFamily ||
                                (selectedWeight != null && it.weight.weight != selectedWeight.value) ||
                                (selectedStyle != null && it.style != selectedStyle)
                            ) {
                                onSelectFont(it)
                            }
                        },
                    )
                }
            }
        }
    } else {
        // while fonts are loading a dummy placeholder. This is to avoid unpleasant blink
        LazyColumn {
            items(12) {
                CheckedTextRow(
                    isChecked = false,
                    text = "",
                )
            }
        }
    }
}
