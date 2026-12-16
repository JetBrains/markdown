package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * A closing delimiter run may come right after a backslash-escaped delimiter character.
 */
class EscapedDelimiterTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        doGfmTest(markdown, html)
    }

    private fun doGfmTest(markdown: String, html: String) {
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testStrongEndsWithEscapedAsterisk() = doTest(
        markdown = "**Name\\*** is required\n",
        html = "<p><strong>Name*</strong> is required</p>\n"
    )

    @Test
    fun testEmphasisEndsWithEscapedAsterisk() = doTest(
        markdown = "*2 \\* 3\\**, *x*\n",
        html = "<p><em>2 * 3*</em>, <em>x</em></p>\n"
    )

    @Test
    fun testStrongEmphasisEndsWithEscapedAsterisk() = doTest(
        markdown = "***Name\\****\n",
        html = "<p><em><strong>Name*</strong></em></p>\n"
    )

    @Test
    fun testStrongEndsWithEscapedUnderscore() = doTest(
        markdown = "__init\\___\n",
        html = "<p><strong>init_</strong></p>\n"
    )

    @Test
    fun testRunAfterEscapedAsteriskBeforeLetterDoesNotClose() = doTest(
        markdown = "**Name\\***x\n",
        html = "<p>**Name***x</p>\n"
    )

    @Test
    fun testOpeningRunAfterEscapedAsterisk() = doTest(
        markdown = "\\***Name**\n",
        html = "<p>*<strong>Name</strong></p>\n"
    )

    @Test
    fun testStrikethroughEndsWithEscapedTilde() = doGfmTest(
        markdown = "~~a\\~~~ b\n",
        html = "<p><span class=\"user-del\">a~</span> b</p>\n"
    )

    @Test
    fun testHighlightEndsWithEscapedEqualsSign() = doGfmTest(
        markdown = "==a\\=== b\n",
        html = "<p><mark>a=</mark> b</p>\n"
    )
}
