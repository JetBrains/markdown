package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * Links may not contain other links: of nested link candidates only the innermost one is a link.
 */
class NestedLinkTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testInlineLinkContainingFullReferenceLink() = doTest(
        markdown = "[foo [bar][ref]](/uri)\n\n[ref]: /url\n",
        html = "<p>[foo <a href=\"/url\">bar</a>](/uri)</p>\n"
    )

    @Test
    fun testInlineLinkContainingCodeSpanWithLinkSyntax() = doTest(
        markdown = "[foo `[bar](/url)`](/uri)\n",
        html = "<p><a href=\"/uri\">foo <code>[bar](/url)</code></a></p>\n"
    )

    @Test
    fun testFullReferenceLinkContainingCodeSpanWithLinkSyntax() = doTest(
        markdown = "[foo `[bar](/url)`][ref]\n\n[ref]: /uri\n",
        html = "<p><a href=\"/uri\">foo <code>[bar](/url)</code></a></p>\n"
    )

    @Test
    fun testFullReferenceLinkContainingImage() = doTest(
        markdown = "[foo ![bar](/img)][ref]\n\n[ref]: /uri\n",
        html = "<p><a href=\"/uri\">foo <img src=\"/img\" alt=\"bar\" /></a></p>\n"
    )
}
