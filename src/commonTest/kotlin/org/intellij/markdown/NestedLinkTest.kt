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
    fun testNestedLinkWithTitleAndBalancedParentheses() = doTest(
        markdown = "[a [b](/u(v) \"t\")](/outer)\n",
        html = "<p>[a <a href=\"/u(v)\" title=\"t\">b</a>](/outer)</p>\n"
    )

    @Test
    fun testIncompleteInnerTitleDoesNotHideOuterLink() = doTest(
        markdown = "[a [b](/u \"t)](/outer)\n",
        html = "<p><a href=\"/outer\">a [b](/u &quot;t)</a></p>\n"
    )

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

    @Test
    fun testFullReferenceLinkContainingCodeSpanBeforeInlineLink() = doTest(
        markdown = "[foo `x`[bar](/uri)][ref]\n\n[ref]: /url\n",
        html = "<p>[foo <code>x</code><a href=\"/uri\">bar</a>]<a href=\"/url\">ref</a></p>\n"
    )

    @Test
    fun testFullReferenceLinkContainingImageBeforeInlineLink() = doTest(
        markdown = "[foo ![i](x)[bar](/uri)][ref]\n\n[ref]: /url\n",
        html = "<p>[foo <img src=\"x\" alt=\"i\" /><a href=\"/uri\">bar</a>]<a href=\"/url\">ref</a></p>\n"
    )

    @Test
    fun testInlineLinkContainingCodeSpanBeforeInlineLink() = doTest(
        markdown = "[foo `x`[bar](/uri)](/u2)\n",
        html = "<p>[foo <code>x</code><a href=\"/uri\">bar</a>](/u2)</p>\n"
    )

    @Test
    fun testInlineLinkContainingImageBeforeInlineLink() = doTest(
        markdown = "[foo ![i](x)[bar](/uri)](/u2)\n",
        html = "<p>[foo <img src=\"x\" alt=\"i\" /><a href=\"/uri\">bar</a>](/u2)</p>\n"
    )
}
