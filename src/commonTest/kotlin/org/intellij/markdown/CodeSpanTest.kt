package org.intellij.markdown

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.space.SFMFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.html.SimpleTagProvider
import org.intellij.markdown.parser.LinkMap
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * Backslash escapes do not work in code spans, so a backslash before the closing backticks is code span content.
 */
class CodeSpanTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(SFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testBackslashOnlyCodeSpan() = doTest(
        markdown = "Note the backslash (`\\`) in front of the `*`\n",
        html = "<p>Note the backslash (<code>\\</code>) in front of the <code>*</code></p>\n"
    )

    @Test
    fun testCodeSpanEndingWithBackslash() = doTest(
        markdown = "Open `C:\\Users\\` first\n",
        html = "<p>Open <code>C:\\Users\\</code> first</p>\n"
    )

    @Test
    fun testDoubleBacktickCodeSpanEndingWithBackslash() = doTest(
        markdown = "``a`b\\``\n",
        html = "<p><code>a`b\\</code></p>\n"
    )

    @Test
    fun testEscapedBacktickBeforeCodeSpan() = doTest(
        markdown = "\\``foo`\n",
        html = "<p>`<code>foo</code></p>\n"
    )

    @Test
    fun testSourcePositionOfCodeSpanAfterEscapedBacktick() {
        val markdown = "\\``foo`\n\n\\`bar\n"
        for (flavour in listOf(CommonMarkFlavourDescriptor(), GFMFlavourDescriptor(), SFMFlavourDescriptor())) {
            val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(markdown)
            val html = HtmlGenerator(markdown, tree, flavour, includeSrcPositions = true).generateHtml()
            // The escaped backtick is rendered before <code>, so the code span's source starts after it.
            // In a paragraph it is rendered inside <p>, so the paragraph's source includes it
            assertEquals(
                "<body md-src-pos=\"0..15\"><p md-src-pos=\"0..7\">`<code md-src-pos=\"2..7\">foo</code></p>" +
                        "<p md-src-pos=\"9..14\">`bar</p></body>",
                html,
                flavour::class.simpleName
            )
        }
    }

    @Test
    fun testSourcePositionInCustomProviderThatRendersWholeCodeSpan() {
        val markdown = "\\``foo`\n"
        // Not in GFM, where the escaped backtick is not part of the code span node
        for (flavour in listOf(CommonMarkFlavourDescriptor(), SFMFlavourDescriptor())) {
            val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(markdown)
            val providers = flavour.createHtmlGeneratingProviders(LinkMap.buildLinkMap(tree, markdown), null) +
                    (MarkdownElementTypes.CODE_SPAN to SimpleTagProvider("span"))
            val html = HtmlGenerator(markdown, tree, providers, includeSrcPositions = true).generateHtml()
            // Here the escaped backtick is inside the tag, so the tag has the source range of the whole node
            assertEquals("<span md-src-pos=\"0..7\">", Regex("<span[^>]*>").find(html)?.value, flavour::class.simpleName)
        }
    }

    @Test
    fun testCustomizerGetsTreeNodeOfCodeSpanAfterEscapedBacktick() {
        val markdown = "\\``foo`\n"
        for (flavour in listOf(CommonMarkFlavourDescriptor(), GFMFlavourDescriptor(), SFMFlavourDescriptor())) {
            val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(markdown)
            val codeSpan = tree.children.first().children.first { it.type == MarkdownElementTypes.CODE_SPAN }
            var customizedNode: ASTNode? = null
            val renderer = HtmlGenerator.DefaultTagRenderer({ node, tagName, attributes ->
                if (tagName == "code") customizedNode = node
                attributes
            }, includeSrcPositions = true)
            HtmlGenerator(markdown, tree, flavour).generateHtml(renderer)
            assertSame(codeSpan, customizedNode, flavour::class.simpleName)
        }
    }

    @Test
    fun testSourcePositionInAttributeOfCustomizer() {
        val markdown = "\\``foo`\n"
        // Not in GFM, where the escaped backtick is not part of the code span node
        for (flavour in listOf(CommonMarkFlavourDescriptor(), SFMFlavourDescriptor())) {
            val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(markdown)
            val renderer = HtmlGenerator.DefaultTagRenderer({ node, _, attributes ->
                attributes + "data-${HtmlGenerator.getSrcPosAttribute(node)}"
            }, includeSrcPositions = true)
            val html = HtmlGenerator(markdown, tree, flavour).generateHtml(renderer)
            assertEquals(
                "<code data-md-src-pos=\"0..7\" md-src-pos=\"2..7\">",
                Regex("<code[^>]*>").find(html)?.value,
                flavour::class.simpleName
            )
        }
    }

    @Test
    fun testCodeSpanDropsIndentationOfNextLine() = doTest(
        markdown = "``\n  foo\n\tbar\n  ``\n",
        html = "<p><code>foo bar</code></p>\n"
    )

    @Test
    fun testCodeSpanInListItemDropsIndentationOfNextLine() = doTest(
        markdown = "- ``\n  foo\n  ``\n",
        html = "<ul>\n<li><code>foo</code></li>\n</ul>\n"
    )

    @Test
    fun testCodeSpanInBlockQuoteDropsIndentationOfNextLine() = doTest(
        markdown = "> `foo\n>   bar`\n",
        html = "<blockquote>\n<p><code>foo bar</code></p>\n</blockquote>\n"
    )

    @Test
    fun testCodeSpanKeepsOneSidedSpace() = doTest(
        markdown = "pass the option` --system` to it\n",
        html = "<p>pass the option<code> --system</code> to it</p>\n"
    )

    @Test
    fun testCodeSpanWithTabBetweenSpaces() = doTest(
        markdown = "` \t `\n",
        html = "<p><code>\t</code></p>\n"
    )

    @Test
    fun testCodeSpanWithNoBreakSpaceBetweenSpaces() = doTest(
        markdown = "` \u00a0 `\n",
        html = "<p><code>\u00a0</code></p>\n"
    )

    @Test
    fun testCodeSpanWithOnlySpaces() = doTest(
        markdown = "`   `\n",
        html = "<p><code>   </code></p>\n"
    )
}
