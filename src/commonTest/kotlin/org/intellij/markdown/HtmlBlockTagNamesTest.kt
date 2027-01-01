package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * `<h2>` to `<h6>` and `<iframe>` start an HTML block also when there is more text on the line, like `<h1>` does.
 */
class HtmlBlockTagNamesTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testHeadings() {
        for (level in 1..6) {
            doTest(
                markdown = "<h$level align=\"center\">a *b*</h$level>\n\n*c*\n",
                html = "<h$level align=\"center\">a *b*</h$level>\n<p><em>c</em></p>\n"
            )
        }
    }

    @Test
    fun testHeadingInterruptsParagraph() = doTest(
        markdown = "a\n<h2>b</h2>\n",
        html = "<p>a</p>\n<h2>b</h2>\n"
    )

    @Test
    fun testClosingTag() = doTest(
        markdown = "</h3> *a*\n",
        html = "</h3> *a*\n"
    )

    @Test
    fun testIframe() = doTest(
        markdown = "<iframe src=\"/a_b_c\"></iframe>\n",
        html = "<iframe src=\"/a_b_c\"></iframe>\n"
    )

    @Test
    fun testUnknownHeadingLevelIsInlineHtml() = doTest(
        markdown = "<h7>a *b*</h7>\n",
        html = "<p><h7>a <em>b</em></h7></p>\n"
    )
}
