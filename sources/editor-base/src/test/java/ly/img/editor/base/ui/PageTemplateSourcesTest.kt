package ly.img.editor.base.ui

import ly.img.editor.core.library.LibraryContent
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The page overview offers "From template" only for the asset sources that declare the page-template mime type.
 */
class PageTemplateSourcesTest {
    @Test
    fun `only the sources that support the page-template mime type are page-template sources`() {
        val mimeTypes = mapOf(
            "ly.img.image" to listOf("image/png", "image/jpeg"),
            "ly.img.page.templates" to listOf("application/ubq-page-template"),
            "my.templates" to listOf("image/png", "application/ubq-page-template"),
            "ly.img.template" to listOf("application/ubq-blocks-string"),
        )

        assertEquals(
            listOf("ly.img.page.templates", "my.templates"),
            findPageTemplateSources(mimeTypes.keys.toList()) { mimeTypes.getValue(it) },
        )
    }

    @Test
    fun `no source supports the page-template mime type, so there is no page-template source`() {
        val mimeTypes = mapOf(
            "ly.img.image" to listOf("image/png"),
            "ly.img.any" to emptyList<String>(),
        )

        assertEquals(emptyList<String>(), findPageTemplateSources(mimeTypes.keys.toList()) { mimeTypes.getValue(it) })
    }

    @Test
    fun `the page-template sheet shows every page-template source`() {
        val content = pageTemplateLibraryContent(listOf("ly.img.page.templates", "my.templates"))

        val shown = when (content) {
            is LibraryContent.Grid -> listOf(content.sourceType.sourceId)
            is LibraryContent.Sections -> content.sections.flatMap { section -> section.sourceTypes.map { it.sourceId } }
        }
        assertEquals(listOf("ly.img.page.templates", "my.templates"), shown)
    }

    @Test
    fun `a picked page template is inserted and the sheet closes`() {
        val calls = mutableListOf<String>()

        onPageTemplatePicked("file:///page.blocks", insert = { calls += "insert $it" }, close = { calls += "close" })

        assertEquals(listOf("insert file:///page.blocks", "close"), calls)
    }
}
