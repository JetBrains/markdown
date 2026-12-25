package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * The `alt` attribute of an image is the text of its label, without the markup.
 */
class ImageAltTextTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        doGfmTest(markdown, html)
    }

    private fun doGfmTest(markdown: String, html: String) {
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testPunctuationIsKept() = doTest(
        markdown = "![Hello, world! (v1.2)](/u)\n",
        html = "<p><img src=\"/u\" alt=\"Hello, world! (v1.2)\" /></p>\n"
    )

    @Test
    fun testUnmatchedDelimitersAreKept() = doTest(
        markdown = "![my_file_name * 2](/u)\n",
        html = "<p><img src=\"/u\" alt=\"my_file_name * 2\" /></p>\n"
    )

    @Test
    fun testBracketsAreKept() = doTest(
        markdown = "![Array[int] value](/u)\n",
        html = "<p><img src=\"/u\" alt=\"Array[int] value\" /></p>\n"
    )

    @Test
    fun testUnmatchedBacktickIsKept() = doTest(
        markdown = "![a ` b](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a ` b\" /></p>\n"
    )

    @Test
    fun testEscapedCharactersAreKept() = doTest(
        markdown = "![a \\* b \\` c](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a * b ` c\" /></p>\n"
    )

    @Test
    fun testEmphasisDelimitersAreDropped() = doTest(
        markdown = "![*a* __b__ ***c***](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a b c\" /></p>\n"
    )

    @Test
    fun testCodeSpanDelimitersAreDropped() = doTest(
        markdown = "![call `foo_bar(\\*)`](/u)\n",
        html = "<p><img src=\"/u\" alt=\"call foo_bar(\\*)\" /></p>\n"
    )

    @Test
    fun testOneSpaceIsStrippedFromCodeSpan() = doTest(
        markdown = "![a `` `b` `` ` c`](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a `b`  c\" /></p>\n"
    )

    @Test
    fun testNestedLinkTextIsUsed() = doTest(
        markdown = "![a [b (c)](/x \"t\") d](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a b (c) d\" /></p>\n"
    )

    @Test
    fun testNestedImageAltIsUsed() = doTest(
        markdown = "![a ![b!](/x) c](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a b! c\" /></p>\n"
    )

    @Test
    fun testAutolinkIsUsedWithoutBrackets() = doTest(
        markdown = "![see <https://a.b/c>](/u)\n",
        html = "<p><img src=\"/u\" alt=\"see https://a.b/c\" /></p>\n"
    )

    @Test
    fun testNestedReferenceLinkTextIsUsed() = doTest(
        markdown = "![a [b!][ref] [ref]](/u)\n\n[ref]: /x\n",
        html = "<p><img src=\"/u\" alt=\"a b! ref\" /></p>\n"
    )

    @Test
    fun testReferenceImageKeepsPunctuation() = doTest(
        markdown = "![Foo (bar)!]\n\n[foo (bar)!]: /u\n",
        html = "<p><img src=\"/u\" alt=\"Foo (bar)!\" /></p>\n"
    )

    @Test
    fun testGfmDelimitersAreDropped() = doGfmTest(
        markdown = "![~~a~~ ==b== c~d (e)](/u)\n",
        html = "<p><img src=\"/u\" alt=\"a b c~d (e)\" /></p>\n"
    )
}
