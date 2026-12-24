package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * The info string of a tilde code fence may contain backticks, unlike the one of a backtick code fence.
 */
class TildeCodeFenceInfoTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testTextAfterFenceIsNotCode() = doTest(
        markdown = "~~~ kotlin `a`\nfoo\n~~~\n\n*b*\n",
        html = "<pre><code class=\"language-kotlin\">foo\n</code></pre>\n<p><em>b</em></p>\n"
    )

    @Test
    fun testInterruptsParagraph() = doTest(
        markdown = "a\n~~~~ b`\nfoo\n~~~\n~~~~\n",
        html = "<p>a</p>\n<pre><code class=\"language-b`\">foo\n~~~\n</code></pre>\n"
    )

    @Test
    fun testInBlockQuote() = doTest(
        markdown = "> ~~~ a `b`\n> foo\n> ~~~\n",
        html = "<blockquote>\n<pre><code class=\"language-a\">foo\n</code></pre>\n</blockquote>\n"
    )

    @Test
    fun testBacktickFenceWithBackticksInInfoIsText() = doTest(
        markdown = "``` a`b\nfoo\n",
        html = "<p>``` a`b\nfoo</p>\n"
    )
}
