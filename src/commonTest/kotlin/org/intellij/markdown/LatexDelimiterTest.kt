package org.intellij.markdown

import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LatexDelimiterTest : SpecTest(GFMFlavourDescriptor(useLatexDelimiters = true)) {
    @Test
    fun formattingAfterUrlMath() = doTest(
        "\\[https://example.com/x\\]**bold**tail",
        "<p><span class=\"math\" inline = \"false\">https://example.com/x</span><strong>bold</strong>tail</p>"
    )

    @Test
    fun disabledByDefault() {
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(
            "\\(x\\) \\[y\\]",
            "<p>(x) [y]</p>"
        )
    }

    @Test
    fun inlineAndBlockMath() = doTest(
        "See \\(a^*=x-b^*\\).\n\n\\[x<y\\]\n\n\\[ x+y \\]",
        "<p>See <span class=\"math\" inline = \"true\">a^*=x-b^*</span>.</p>" +
                "<p><span class=\"math\" inline = \"false\">x&lt;y</span></p>" +
                "<p><span class=\"math\" inline = \"false\">x+y</span></p>"
    )

    @Test
    fun multilineMath() {
        val flavour = GFMFlavourDescriptor(useLatexDelimiters = true)
        for (eol in listOf("\n", "\r\n", "\r")) {
            val source = "\\[\na^*=\nx-b^*\n\\]\n\n\\(a+\nb\\)".replace("\n", eol)
            val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(source)
            val html = HtmlGenerator(source, tree, flavour, false).generateHtml()
            assertTrue("<span class=\"math\" inline = \"false\">a^*=${eol}x-b^*</span>" in html, html)
            assertTrue("<span class=\"math\" inline = \"true\">a+${eol}b</span>" in html, html)
        }
    }

    @Test
    fun autolinkBeforeCloser() = doTest(
        "\\(https://example.com/path\\) \\[https://example.com/path\\]tail",
        "<p><span class=\"math\" inline = \"true\">https://example.com/path</span> " +
                "<span class=\"math\" inline = \"false\">https://example.com/path</span>tail</p>"
    )

    @Test
    fun adjacentUrlEquations() {
        for ((open, close, inline) in listOf(Triple("\\(", "\\)", true), Triple("\\[", "\\]", false))) {
            doTest(
                "${open}https://a.com/x${close}${open}https://b.com/y${close}tail",
                "<p><span class=\"math\" inline = \"$inline\">https://a.com/x</span>" +
                        "<span class=\"math\" inline = \"$inline\">https://b.com/y</span>tail</p>"
            )
        }
    }

    @Test
    fun excludedOpenersLeaveAutolinksIntact() {
        for (prefix in listOf("`\\(`", "[\\(](/path)")) {
            assertDefaultRendering("$prefix https://example.com/a\\)b")
        }
        for (prefix in listOf("`\\[`", "[\\[](/path)")) {
            assertDefaultRendering("$prefix https://example.com/a\\]b")
        }
    }

    @Test
    fun unmatchedAutolinkDelimiters() {
        val source = "https://example.com/a\\[b https://example.com/c\\)d https://example.com/e\\(f"
        assertDefaultRendering(source)
    }

    private fun assertDefaultRendering(source: String) {
        val default = GFMFlavourDescriptor()
        val tree = MarkdownParser(default).buildMarkdownTreeFromString(source)
        doTest(source, HtmlGenerator(source, tree, default, false).generateHtml().removeSurrounding("<body>", "</body>"))
    }

    @Test
    fun repeatedUrlOpenersStayInOneAutolink() {
        val source = "\\(" + "https://example.com/x\\(".repeat(512) + "end"
        val lexer = GFMFlavourDescriptor(useLatexDelimiters = true).createInlinesLexer()
        lexer.start(source)
        assertTrue(lexer.advance())
        assertEquals(GFMTokenTypes.GFM_AUTOLINK, lexer.type)
        assertEquals(source.length, lexer.tokenEnd)
    }

    @Test
    fun delimitersInLinkText() = doTest(
        "[\\(x\\) and \\[y\\]](/path)",
        "<p><a href=\"/path\">(x) and [y]</a></p>"
    )

    @Test
    fun mismatchedAndEscapedDelimiters() = doTest(
        "\\(x\\] \\* \\\\[y\\\\]",
        "<p>(x] * \\[y\\]</p>"
    )

    @Test
    fun codeAndDollarMath() = doTest(
        "`\\[a\\]` \\(x\\) \$y\$ \$\$ z \$\$",
        "<p><code>\\[a\\]</code> <span class=\"math\" inline = \"true\">x</span> " +
                "<span class=\"math\" inline = \"true\">y</span> " +
                "<span class=\"math\" inline = \"false\">z</span></p>"
    )
}
