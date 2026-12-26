package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * A link destination in angle brackets that looks like an autolink is still the destination (#104).
 */
class AutolinkInLinkDestinationTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testInlineLink() = doTest(
        markdown = "[Test](<http://localhost:8000/>)\n",
        html = "<p><a href=\"http://localhost:8000/\">Test</a></p>\n"
    )

    @Test
    fun testInlineLinkWithTitle() = doTest(
        markdown = "[a](<http://x.y/> \"t\")\n",
        html = "<p><a href=\"http://x.y/\" title=\"t\">a</a></p>\n"
    )

    @Test
    fun testEmailAddress() = doTest(
        markdown = "[a](<x@y.z>)\n",
        html = "<p><a href=\"x@y.z\">a</a></p>\n"
    )

    @Test
    fun testImage() = doTest(
        markdown = "![a](<http://x.y/i.png>)\n",
        html = "<p><img src=\"http://x.y/i.png\" alt=\"a\" /></p>\n"
    )

    @Test
    fun testAutolinkInTitle() = doTest(
        markdown = "[a](/u \"<http://x.y/>\")\n",
        html = "<p><a href=\"/u\" title=\"&lt;http://x.y/&gt;\">a</a></p>\n"
    )

    @Test
    fun testNoLinkTextIsAutolink() = doTest(
        markdown = "](<http://x.y/>)\n",
        html = "<p>](<a href=\"http://x.y/\">http://x.y/</a>)</p>\n"
    )

    @Test
    fun testUnclosedLinkIsAutolink() = doTest(
        markdown = "[a](<http://x.y/>\n",
        html = "<p>[a](<a href=\"http://x.y/\">http://x.y/</a></p>\n"
    )

    @Test
    fun testSpaceBeforeParenthesisIsAutolink() = doTest(
        markdown = "[a] (<http://x.y/>)\n",
        html = "<p>[a] (<a href=\"http://x.y/\">http://x.y/</a>)</p>\n"
    )

    @Test
    fun testTextContainingLinkIsAutolink() = doTest(
        markdown = "[[a](/b)](<http://x.y/>)\n",
        html = "<p>[<a href=\"/b\">a</a>](<a href=\"http://x.y/\">http://x.y/</a>)</p>\n"
    )

    @Test
    fun testLinkedImage() = doTest(
        markdown = "[![a](/i.png)](<http://x.y/>)\n",
        html = "<p><a href=\"http://x.y/\"><img src=\"/i.png\" alt=\"a\" /></a></p>\n"
    )

    @Test
    fun testLinkedImageBothInAngleBrackets() = doTest(
        markdown = "[![a](<http://x.y/i.png>)](<http://x.y/>)\n",
        html = "<p><a href=\"http://x.y/\"><img src=\"http://x.y/i.png\" alt=\"a\" /></a></p>\n"
    )

    @Test
    fun testBracketInCodeSpanBeforeIsNotLinkText() = doTest(
        markdown = "`x[`](<http://x.y/>)\n",
        html = "<p><code>x[</code>](<a href=\"http://x.y/\">http://x.y/</a>)</p>\n"
    )

    @Test
    fun testBracketInCodeSpanInLinkText() = doTest(
        markdown = "[`]`](<http://x.y/>)\n",
        html = "<p><a href=\"http://x.y/\"><code>]</code></a></p>\n"
    )

    @Test
    fun testAutolinkAfterFullReferenceImage() = doTest(
        markdown = "![a][b](<http://x.y/>)\n\n[b]: /i.png\n",
        html = "<p><img src=\"/i.png\" alt=\"a\" />(<a href=\"http://x.y/\">http://x.y/</a>)</p>\n"
    )

    @Test
    fun testAutolinkAfterCollapsedReferenceImage() = doTest(
        markdown = "![a][](<http://x.y/>)\n\n[a]: /i.png\n",
        html = "<p><img src=\"/i.png\" alt=\"a\" />(<a href=\"http://x.y/\">http://x.y/</a>)</p>\n"
    )
}
