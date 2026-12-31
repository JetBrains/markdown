package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * Tests for titles in inline links and link reference definitions.
 */
class LinkTitleTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testInlineLinkTitleWithoutSeparator() = doTest(
        markdown = "[link](<a/b>\"title\")\n",
        html = "<p>[link](&lt;a/b&gt;&quot;title&quot;)</p>\n"
    )

    @Test
    fun testImageTitleWithoutSeparator() = doTest(
        markdown = "![img](<a/b>(title))\n",
        html = "<p>![img](&lt;a/b&gt;(title))</p>\n"
    )

    @Test
    fun testInlineLinkTitleOnNextLine() = doTest(
        markdown = "[link](<a/b>\n\"title\")\n",
        html = "<p><a href=\"a/b\" title=\"title\">link</a></p>\n"
    )

    @Test
    fun testInlineLinkTitleWithOpeningParenthesis() = doTest(
        markdown = "[link](/url (a(b))\n",
        html = "<p>[link](/url (a(b))</p>\n"
    )

    @Test
    fun testInlineLinkTitleWithOpeningParenthesisOnNextLine() = doTest(
        markdown = "[link](/url (a\n(b))\n",
        html = "<p>[link](/url (a\n(b))</p>\n"
    )

    @Test
    fun testImageTitleWithOpeningParenthesis() = doTest(
        markdown = "![img](/url (a(b))\n",
        html = "<p>![img](/url (a(b))</p>\n"
    )

    @Test
    fun testInlineLinkTitleWithEscapedOpeningParenthesis() = doTest(
        markdown = "[link](/url (a\\(b))\n",
        html = "<p><a href=\"/url\" title=\"a(b\">link</a></p>\n"
    )

    @Test
    fun testQuotedInlineLinkTitleWithOpeningParenthesis() = doTest(
        markdown = "[link](/url \"a(b\")\n",
        html = "<p><a href=\"/url\" title=\"a(b\">link</a></p>\n"
    )

    @Test
    fun testLinkReferenceDefinitionTitleWithOpeningParenthesis() = doTest(
        markdown = "[x]: /url (a(b)\n\n[x]\n",
        html = "<p>[x]: /url (a(b)</p>\n<p>[x]</p>\n"
    )

    @Test
    fun testLinkReferenceDefinitionTitleWithOpeningParenthesisOnNextLine() = doTest(
        markdown = "[x]: /url\n(a(b)\n\n[x]\n",
        html = "<p>(a(b)</p>\n<p><a href=\"/url\">x</a></p>\n"
    )

    @Test
    fun testLinkReferenceDefinitionTitleWithEscapedOpeningParenthesis() = doTest(
        markdown = "[x]: /url (a\\(b)\n\n[x]\n",
        html = "<p><a href=\"/url\" title=\"a(b\">x</a></p>\n"
    )
}
