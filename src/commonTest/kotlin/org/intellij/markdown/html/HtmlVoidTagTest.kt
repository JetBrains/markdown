package org.intellij.markdown.html

import org.intellij.markdown.flavours.MarkdownFlavourDescriptor
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HtmlVoidTagTest {
    private fun generator(markdown: String, flavour: MarkdownFlavourDescriptor = CommonMarkFlavourDescriptor()): HtmlGenerator {
        val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(markdown)
        return HtmlGenerator(markdown, tree, flavour)
    }

    @Test
    fun defaultUsesXhtml() {
        assertEquals("<body><hr /></body>", generator("---").generateHtml())
        assertEquals("<body><p>a<br />\nb</p></body>", generator("a  \nb").generateHtml())
        assertEquals("<body><p><img src=\"x\" alt=\"a\" /></p></body>", generator("![a](x)").generateHtml())
    }

    @Test
    fun canSwitchModesOnOneGenerator() {
        val generator = generator("---")
        assertEquals("<body><hr /></body>", generator.generateHtml())
        assertEquals("<body><hr></body>", generator.generateHtml(selfClosingTags = false))
        assertEquals("<body><hr /></body>", generator.generateHtml())
    }

    @Test
    fun htmlOmitsTrailingSlash() {
        assertEquals("<body><hr></body>", generator("---").generateHtml(selfClosingTags = false))
        assertEquals("<body><p>a<br>\nb</p></body>", generator("a  \nb").generateHtml(selfClosingTags = false))
        assertEquals("<body><p><img src=\"x\" alt=\"a\"></p></body>", generator("![a](x)").generateHtml(selfClosingTags = false))
    }

    @Test
    fun htmlOmitsTrailingSlashOnTaskCheckbox() {
        val html = generator("1. [ ] Check list", GFMFlavourDescriptor()).generateHtml(selfClosingTags = false)
        assertTrue("<input type=\"checkbox\" class=\"task-list-item-checkbox\" disabled>" in html)
    }

    @Test
    fun preservesRawHtmlCodeAndPairedTags() {
        assertEquals(
            "<body><p><em>a</em> <br /> <code>&lt;hr /&gt;</code></p></body>",
            generator("*a* <br /> `<hr />`").generateHtml(selfClosingTags = false)
        )
    }
}
