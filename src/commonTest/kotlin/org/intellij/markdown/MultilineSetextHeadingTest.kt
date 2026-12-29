package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * The content of a setext heading may span several lines.
 */
class MultilineSetextHeadingTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testThreeLinesAndFollowingText() = doTest(
        markdown = "a\nb\nc\n===\nd\ne\n",
        html = "<h1>a\nb\nc</h1>\n<p>d\ne</p>\n"
    )

    @Test
    fun testConsecutiveHeadings() = doTest(
        markdown = "a\nb\n---\nc\nd\n===\n",
        html = "<h2>a\nb</h2>\n<h1>c\nd</h1>\n"
    )

    @Test
    fun testTrailingTabsOnUnderlines() = doTest(
        markdown = "a\nb\n---\t\nc\nd\n=== \t \n",
        html = "<h2>a\nb</h2>\n<h1>c\nd</h1>\n"
    )

    @Test
    fun testInlineContentAcrossLines() = doTest(
        markdown = "a *b\nc* [d\ne](/uri)\n---\n",
        html = "<h2>a <em>b\nc</em> <a href=\"/uri\">d\ne</a></h2>\n"
    )

    @Test
    fun testInBlockQuote() = doTest(
        markdown = ">a\n>b\n>---\n>c\n",
        html = "<blockquote>\n<h2>a\nb</h2>\n<p>c</p>\n</blockquote>\n"
    )

    @Test
    fun testLazyContinuationLineInContent() = doTest(
        markdown = "> a\nb\n> ===\n",
        html = "<blockquote>\n<h1>a\nb</h1>\n</blockquote>\n"
    )

    @Test
    fun testUnderlineIsNotLazyContinuation() = doTest(
        markdown = ">a\n>b\n---\n",
        html = "<blockquote>\n<p>a\nb</p>\n</blockquote>\n<hr />\n"
    )

    @Test
    fun testInListItem() = doTest(
        markdown = "- a\nb\n  ---\n",
        html = "<ul>\n<li>\n<h2>a\nb</h2>\n</li>\n</ul>\n"
    )

    @Test
    fun testUnderlineOutsideListItem() = doTest(
        markdown = "- a\nb\n---\n",
        html = "<ul>\n<li>a\nb</li>\n</ul>\n<hr />\n"
    )

    @Test
    fun testUnderlineAtEndOfInput() = doTest(
        markdown = "a\nb\n=",
        html = "<h1>a\nb</h1>\n"
    )

    @Test
    fun testNotAnUnderline() = doTest(
        markdown = "a\nb\n= =\nc\n\nd\ne\n- - -\n",
        html = "<p>a\nb\n= =\nc</p>\n<p>d\ne</p>\n<hr />\n"
    )
}
