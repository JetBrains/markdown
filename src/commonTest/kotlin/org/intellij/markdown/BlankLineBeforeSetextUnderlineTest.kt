package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * A line with only spaces and tabs is blank, so it can't be the content of a setext heading.
 */
class BlankLineBeforeSetextUnderlineTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testEqualsSignsAreText() = doTest(
        markdown = "\t\n===\n",
        html = "<p>===</p>\n"
    )

    @Test
    fun testHyphensAreThematicBreak() = doTest(
        markdown = "# a\n  \n---\nb\n",
        html = "<h1>a</h1>\n<hr />\n<p>b</p>\n"
    )

    @Test
    fun testSingleHyphenIsEmptyListItem() = doTest(
        markdown = "\t\n-\n",
        html = "<ul>\n<li></li>\n</ul>\n"
    )

    @Test
    fun testSeveralBlankLines() = doTest(
        markdown = "a\n\n \n\t\n===\n",
        html = "<p>a</p>\n<p>===</p>\n"
    )

    @Test
    fun testInBlockQuote() = doTest(
        markdown = "> a\n>  \n> ===\n",
        html = "<blockquote>\n<p>a</p>\n<p>===</p>\n</blockquote>\n"
    )

    @Test
    fun testInListItem() = doTest(
        markdown = "-  \n  ===\n",
        html = "<ul>\n<li>===</li>\n</ul>\n"
    )

    @Test
    fun testUnderlineAfterText() = doTest(
        markdown = " \n===\nb\n===\n",
        html = "<h1>===\nb</h1>\n"
    )
}
