package org.intellij.markdown

import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.MarkdownFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The title of a GitHub alert is the first line of a paragraph in a block quote for GitHub, so the line after the title
 * may continue it without the `>` marker.
 */
class GitHubAlertLazyContinuationTest {
    private fun blocks(markdown: String, flavour: MarkdownFlavourDescriptor): List<String> {
        return MarkdownParser(flavour).buildMarkdownTreeFromString(markdown).children
            .filter { it.type != MarkdownTokenTypes.EOL }
            .map { "${it.type.name}: ${it.getTextInNode(markdown)}" }
    }

    private fun doTest(markdown: String, vararg blocks: String, flavour: MarkdownFlavourDescriptor = GFMFlavourDescriptor()) {
        assertEquals(blocks.toList(), blocks(markdown, flavour))
    }

    private fun assertHtml(markdown: String, html: String) {
        val flavour = GFMFlavourDescriptor()
        val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(markdown)
        assertEquals("<body>$html</body>", HtmlGenerator(markdown, tree, flavour).generateHtml())
    }

    @Test
    fun testLineAfterTitle() {
        val markdown = "> [!NOTE]\nBack up your notes before the update."
        val alert = MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(markdown).children.single()
        assertEquals("ALERT", alert.type.name)
        assertEquals(
            listOf(
                "BLOCK_QUOTE" to "> ",
                "ALERT_TITLE" to "[!NOTE]",
                "EOL" to "\n",
                "PARAGRAPH" to "Back up your notes before the update."
            ),
            alert.children.map { it.type.name to it.getTextInNode(markdown).toString() }
        )
    }

    @Test
    fun testMarkedLineContinuesSameParagraph() = assertHtml(
        markdown = "> [!NOTE]\nlazy\n> more",
        html = "<p>lazy\nmore</p>"
    )

    @Test
    fun testSeveralLines() = doTest("> [!NOTE]\na\nb\n\nc", "ALERT: > [!NOTE]\na\nb", "PARAGRAPH: c")

    @Test
    fun testIndentedLineIsNotCodeBlock() {
        doTest("> [!NOTE]\n    code", "ALERT: > [!NOTE]\n    code")
        assertHtml("> [!NOTE]\n    code", "<p>code</p>")
    }

    @Test
    fun testSetextUnderlineIsText() {
        doTest("> [!NOTE]\nlazy\n===", "ALERT: > [!NOTE]\nlazy\n===")
        doTest("> [!NOTE]\n===", "ALERT: > [!NOTE]\n===")
    }

    @Test
    fun testLinkReferenceDefinitionIsText() = doTest("> [!NOTE]\n[a]: /url", "ALERT: > [!NOTE]\n[a]: /url")

    @Test
    fun testInListItem() {
        doTest("- > [!NOTE]\n  lazy", "UNORDERED_LIST: - > [!NOTE]\n  lazy")
        doTest("- > [!NOTE]\nlazy", "UNORDERED_LIST: - > [!NOTE]\nlazy")
    }

    @Test
    fun testInBlockQuote() {
        doTest("> > [!NOTE]\n> lazy", "BLOCK_QUOTE: > > [!NOTE]\n> lazy")
        doTest("> > [!NOTE]\nlazy", "BLOCK_QUOTE: > > [!NOTE]\nlazy")
    }

    @Test
    fun testBlankLineEndsAlert() {
        doTest("> [!NOTE]\n\nafter", "ALERT: > [!NOTE]", "PARAGRAPH: after")
        doTest("> [!NOTE]\n>\nafter", "ALERT: > [!NOTE]\n>", "PARAGRAPH: after")
    }

    @Test
    fun testLineThatCannotContinueParagraphEndsAlert() {
        doTest("> [!NOTE]\n- step", "ALERT: > [!NOTE]", "UNORDERED_LIST: - step")
        doTest("> [!NOTE]\n2. step", "ALERT: > [!NOTE]", "ORDERED_LIST: 2. step")
        doTest("> [!NOTE]\n# Heading", "ALERT: > [!NOTE]", "ATX_1: # Heading")
        doTest("> [!NOTE]\n---", "ALERT: > [!NOTE]", "HORIZONTAL_RULE: ---")
        doTest("> [!NOTE]\n```\ncode\n```", "ALERT: > [!NOTE]", "CODE_FENCE: ```\ncode\n```")
        doTest("> [!NOTE]\n<div>\n</div>", "ALERT: > [!NOTE]", "HTML_BLOCK: <div>\n</div>")
    }

    @Test
    fun testNoLazyContinuation() = doTest(
        "> [!NOTE]\nNot a note.",
        "ALERT: > [!NOTE]", "PARAGRAPH: Not a note.",
        flavour = GFMFlavourDescriptor(lazyContinuation = false)
    )
}
