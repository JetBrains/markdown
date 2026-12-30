package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * A line that starts an HTML block can't be the content of a setext heading.
 */
class HtmlBlockBeforeSetextUnderlineTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testCommentBeforeThematicBreak() = doTest(
        markdown = "<!-- c -->\n---\nfoo\n",
        html = "<!-- c -->\n<hr />\n<p>foo</p>\n"
    )

    @Test
    fun testCommentAfterParagraph() = doTest(
        markdown = "foo\n<!-- c -->\n---\n",
        html = "<p>foo</p>\n<!-- c -->\n<hr />\n"
    )

    @Test
    fun testCommentBeforeEqualsSigns() = doTest(
        markdown = "<!-- c -->\n===\n",
        html = "<!-- c -->\n<p>===</p>\n"
    )

    @Test
    fun testUnderlineInsideComment() = doTest(
        markdown = "<!--\n---\n-->\n*foo*\n",
        html = "<!--\n---\n-->\n<p><em>foo</em></p>\n"
    )

    @Test
    fun testUnderlineInsideHtmlBlock() = doTest(
        markdown = "<details>\n---\n</details>\n\n*foo*\n",
        html = "<details>\n---\n</details>\n<p><em>foo</em></p>\n"
    )

    @Test
    fun testSingleTagLine() = doTest(
        markdown = "<br>\n---\n",
        html = "<br>\n---\n"
    )

    @Test
    fun testInBlockQuote() = doTest(
        markdown = "> <!-- c -->\n> ---\n",
        html = "<blockquote>\n<!-- c -->\n<hr />\n</blockquote>\n"
    )

    @Test
    fun testInlineHtmlInHeading() = doTest(
        markdown = "<b>foo</b> bar\n---\n\nfoo <!-- c -->\n===\n",
        html = "<h2><b>foo</b> bar</h2>\n<h1>foo <!-- c --></h1>\n"
    )

    @Test
    fun testSingleTagLineInsideHeading() = doTest(
        markdown = "foo\n<br>\n---\n",
        html = "<h2>foo\n<br></h2>\n"
    )

    @Test
    fun testAutolinkInHeading() = doTest(
        markdown = "<https://example.com>\n---\n",
        html = "<h2><a href=\"https://example.com\">https://example.com</a></h2>\n"
    )
}
