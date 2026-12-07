package ly.img.editor.base.ui

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import ly.img.editor.base.engine.isDeleteAllowed
import ly.img.editor.base.engine.isDuplicateAllowed
import ly.img.editor.core.R
import ly.img.editor.core.component.data.EditorIcon
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.iconpack.Delete
import ly.img.editor.core.iconpack.Duplicate
import ly.img.editor.core.iconpack.Resize
import ly.img.editor.core.library.AssetType
import ly.img.editor.core.library.LibraryContent
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.sheet.SheetType
import ly.img.editor.core.state.EditorViewMode
import ly.img.editor.core.ui.iconpack.Addpage
import ly.img.editor.core.ui.iconpack.Edit
import ly.img.editor.core.ui.iconpack.IconPack
import ly.img.editor.core.ui.iconpack.Movedown
import ly.img.editor.core.ui.iconpack.Moveup
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.editor.core.iconpack.IconPack as CoreIconPack

data class EditorPagesState(
    val sessionId: Int,
    val selectedPage: Page,
    val pages: List<Page>,
    val dockOptions: List<DockOption>,
    val pageAspectRatio: Float,
    val pageTemplateSourceIds: List<String>,
) {
    val selectedPageIndex: Int by lazy {
        pages.indexOfFirst { it.block == selectedPage.block }
    }

    data class Page(
        val block: DesignBlock,
        val mark: Boolean,
    ) {
        var thumbnail: Bitmap? = null
    }

    data class DockOption(
        @StringRes val titleRes: Int,
        val icon: EditorIcon.Vector,
        val enabled: Boolean,
        val actions: List<EditorEvent>,
    )
}

fun createEditorPagesState(
    sessionId: Int,
    engine: Engine,
    selectedPageIndex: Int,
): EditorPagesState {
    val pages = engine.scene.getPages().map { pageBlock ->
        EditorPagesState.Page(
            block = pageBlock,
            mark = true,
        )
    }
    return createEditorPagesState(sessionId, engine, pages, selectedPageIndex)
}

fun EditorPagesState.copy(
    engine: Engine,
    markThumbnails: Boolean,
    selectedPage: EditorPagesState.Page? = null,
): EditorPagesState {
    val newPages = engine.scene.getPages().map { pageBlock ->
        val existingPage = this.pages.firstOrNull { oldPage -> oldPage.block == pageBlock }
        EditorPagesState.Page(
            block = pageBlock,
            mark = markThumbnails,
        ).also {
            it.thumbnail = existingPage?.thumbnail
        }
    }
    // 1. Pick any new page first
    // 2. If no new page, pick same page as before
    // 3. If that page is gone, try to pick the next page
    // 4. If next page is not available, pick the previous page (guaranteed to exist)
    val newSelectedPage = selectedPage ?: run {
        newPages.firstOrNull { newPage ->
            this.pages.none { it.block == newPage.block }
        }
    } ?: run {
        newPages.firstOrNull { it.block == this.selectedPage.block }
    } ?: run {
        this.pages
            .getOrNull(this.selectedPageIndex + 1)
            ?.let { nextPage ->
                newPages.firstOrNull { it.block == nextPage.block }
            }
    } ?: run {
        this.pages[this.selectedPageIndex - 1]
            .let { previousPage ->
                newPages.first { it.block == previousPage.block }
            }
    }
    val newSelectedPageIndex = newPages.indexOfFirst { it.block == newSelectedPage.block }
    return createEditorPagesState(sessionId, engine, newPages, newSelectedPageIndex)
}

fun EditorPagesState.copy(updatedPage: EditorPagesState.Page): EditorPagesState {
    var newSelectedPage = updatedPage
    val newPages = pages.map {
        val newPage = if (it.block == updatedPage.block) updatedPage else it
        if (it == selectedPage) {
            newSelectedPage = newPage
        }
        newPage
    }
    return copy(selectedPage = newSelectedPage, pages = newPages)
}

const val PAGE_TEMPLATE_MIME_TYPE = "application/ubq-page-template"

/**
 * Returns the ids of the asset sources in [sourceIds] whose [supportedMimeTypes] include [PAGE_TEMPLATE_MIME_TYPE].
 */
internal fun findPageTemplateSources(
    sourceIds: List<String>,
    supportedMimeTypes: (String) -> List<String>,
): List<String> = sourceIds.filter { PAGE_TEMPLATE_MIME_TYPE in supportedMimeTypes(it) }

/**
 * The library content of the page-template sheet: a grid for one source, otherwise one section per source.
 */
internal fun pageTemplateLibraryContent(sourceIds: List<String>): LibraryContent {
    val titleRes = R.string.ly_img_editor_asset_library_title_page_templates
    val single = sourceIds.singleOrNull()
    if (single != null) {
        return LibraryContent.Grid(titleRes = titleRes, sourceType = AssetSourceType(single), assetType = AssetType.Image)
    }
    return LibraryContent.Sections(
        titleRes = titleRes,
        sections = sourceIds.map {
            LibraryContent.Section(titleRes = titleRes, sourceTypes = listOf(AssetSourceType(it)), assetType = AssetType.Image)
        },
    )
}

/**
 * Inserts the picked page template with [insert] and closes the sheet with [close], so a second tap adds no page.
 */
internal fun onPageTemplatePicked(
    uri: String?,
    insert: (String) -> Unit,
    close: () -> Unit,
) {
    uri?.let(insert)
    close()
}

private fun createEditorPagesState(
    sessionId: Int,
    engine: Engine,
    pages: List<EditorPagesState.Page>,
    selectedPageIndex: Int,
): EditorPagesState {
    val selectedPage = pages[selectedPageIndex]
    val selectedPageBlock = selectedPage.block
    val dockOptions = buildList {
        EditorPagesState.DockOption(
            titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_edit,
            icon = EditorIcon.Vector(IconPack.Edit),
            enabled = true,
            actions = listOf(
                Event.OnPage(page = selectedPageIndex),
                EditorEvent.SetViewMode(EditorViewMode.Edit()),
            ),
        ).let(::add)
        if (pages.size > 1) {
            EditorPagesState.DockOption(
                titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_move_up,
                icon = EditorIcon.Vector(IconPack.Moveup),
                enabled = engine.canSwapPages(pages, selectedPageIndex, selectedPageIndex - 1),
                actions = listOf(BlockEvent.OnBackwardNonSelected(selectedPageBlock)),
            ).let(::add)
            EditorPagesState.DockOption(
                titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_move_down,
                icon = EditorIcon.Vector(IconPack.Movedown),
                enabled = engine.canSwapPages(pages, selectedPageIndex, selectedPageIndex + 1),
                actions = listOf(BlockEvent.OnForwardNonSelected(selectedPageBlock)),
            ).let(::add)
        }
        EditorPagesState.DockOption(
            titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_add_page,
            icon = EditorIcon.Vector(IconPack.Addpage),
            enabled = true,
            actions = listOf(Event.OnAddPage(index = selectedPageIndex + 1)),
        ).let(::add)
        if (engine.isDuplicateAllowed(selectedPageBlock)) {
            EditorPagesState.DockOption(
                titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_duplicate,
                icon = EditorIcon.Vector(CoreIconPack.Duplicate),
                enabled = true,
                actions = listOf(BlockEvent.OnDuplicateNonSelected(selectedPageBlock)),
            ).let(::add)
        }
        // Resize applies one size to all pages, and the engine refuses it when any page is transform-locked.
        if (pages.none { engine.block.isTransformLocked(it.block) }) {
            EditorPagesState.DockOption(
                titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_resize,
                icon = EditorIcon.Vector(CoreIconPack.Resize),
                enabled = true,
                actions = listOf(EditorEvent.Sheet.Open(SheetType.ResizeAll())),
            ).let(::add)
        }
        if (pages.size > 1 && engine.isDeleteAllowed(selectedPageBlock)) {
            EditorPagesState.DockOption(
                titleRes = R.string.ly_img_editor_pages_view_mode_dock_button_delete,
                icon = EditorIcon.Vector(
                    imageVector = CoreIconPack.Delete,
                    tint = { MaterialTheme.colorScheme.error },
                ),
                enabled = true,
                actions = listOf(BlockEvent.OnDeleteNonSelected(selectedPageBlock)),
            ).let(::add)
        }
    }
    val pageAspectRatio = pages.firstOrNull()?.let {
        engine.block.getWidth(it.block) / engine.block.getHeight(it.block)
    } ?: 1F
    return EditorPagesState(
        sessionId = sessionId,
        selectedPage = selectedPage,
        pages = pages,
        dockOptions = dockOptions,
        pageAspectRatio = pageAspectRatio,
        pageTemplateSourceIds = findPageTemplateSources(engine.asset.findAllSources()) {
            engine.asset.getSourceSupportedMimeTypes(it)
        },
    )
}

/** A page with a locked transform neither moves nor is passed by one. */
private fun Engine.canSwapPages(
    pages: List<EditorPagesState.Page>,
    index: Int,
    neighbourIndex: Int,
): Boolean {
    val neighbour = pages.getOrNull(neighbourIndex) ?: return false
    return !block.isTransformLocked(pages[index].block) && !block.isTransformLocked(neighbour.block)
}
