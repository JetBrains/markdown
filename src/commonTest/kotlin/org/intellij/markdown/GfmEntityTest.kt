package org.intellij.markdown

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.flavours.space.SFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GfmEntityTest : SpecTest(GFMFlavourDescriptor()) {
    private val parser = MarkdownParser(GFMFlavourDescriptor())

    private fun containsEntity(node: ASTNode): Boolean =
        node.type == GFMTokenTypes.HTML_ENTITY || node.children.any(::containsEntity)

    @Test
    fun testCommonMarkKeepsTextLeaves() {
        val tree = MarkdownParser(CommonMarkFlavourDescriptor()).buildMarkdownTreeFromString("a&nbsp;b")
        assertEquals(MarkdownTokenTypes.TEXT, tree.children.single().children.single().type)
    }

    @Test
    fun testSpaceKeepsTextLeaves() {
        val tree = MarkdownParser(SFMFlavourDescriptor()).buildMarkdownTreeFromString("a&nbsp;b")
        assertEquals(MarkdownTokenTypes.TEXT, tree.children.single().children.single().type)
    }

    @Test
    fun testBackslashParity() {
        val source = """\&amp; \\&nbsp; \\\&copy; \\\\&#65;"""
        val paragraph = parser.buildMarkdownTreeFromString(source).children.single()
        val entities = paragraph.children.filter { it.type == GFMTokenTypes.HTML_ENTITY }
        assertEquals(listOf("&nbsp;", "&#65;"), entities.map { it.getTextInNode(source).toString() })
    }

    @Test
    fun testLinkDestinationAndLabel() {
        val source = "[a&amp;b](path&amp;more)"
        val link = parser.buildMarkdownTreeFromString(source).children.single().children.single()
        val destination = link.children.single { it.type == MarkdownElementTypes.LINK_DESTINATION }
        assertFalse(containsEntity(destination))
        assertEquals("path&amp;more", destination.getTextInNode(source).toString())
        assertTrue(containsEntity(link.children.single { it.type == MarkdownElementTypes.LINK_TEXT }))
    }

    @Test
    fun testAutolinkAndMath() {
        val source = "<https://example.org/a&amp;b> \$a&amp;b\$ \$\$x&nbsp;y\$\$"
        val paragraph = parser.buildMarkdownTreeFromString(source).children.single()
        for (type in listOf(MarkdownElementTypes.AUTOLINK, GFMElementTypes.INLINE_MATH, GFMElementTypes.BLOCK_MATH)) {
            assertFalse(containsEntity(paragraph.children.single { it.type == type }))
        }
    }

    @Test
    fun testEntityInsideText() {
        val source = "Hello World! Docs with period issue, e.g.&nbsp;this."
        val paragraph = parser.buildMarkdownTreeFromString(source).children.single()
        val entity = paragraph.children.single { it.type == GFMTokenTypes.HTML_ENTITY }
        assertEquals(source.indexOf('&'), entity.startOffset)
        assertEquals(source.indexOf("this."), entity.endOffset)
        assertEquals("&nbsp;", entity.getTextInNode(source).toString())
        doTest(source, "<p>Hello World! Docs with period issue, e.g.\u00A0this.</p>")
    }

    @Test
    fun testAdjacentReferencesWithSourceOffsets() {
        val source = "first\r\n\r\na&#160;&#xA0;&ngE;b"
        val paragraph = parser.buildMarkdownTreeFromString(source, baseOffset = 10).children.last()
        val entity = GFMTokenTypes.HTML_ENTITY
        assertEquals(
            listOf(MarkdownTokenTypes.TEXT, entity, entity, entity, MarkdownTokenTypes.TEXT),
            paragraph.children.map { it.type }
        )
        assertEquals(
            listOf("a", "&#160;", "&#xA0;", "&ngE;", "b"),
            paragraph.children.map { source.substring(it.startOffset - 10, it.endOffset - 10) }
        )
    }

    @Test
    fun testLiteralAndInvalidReferences() {
        val source = """\&nbsp; &unknownName; &nbsp &#12345678; &#x1234567; `&amp;`"""
        val paragraph = parser.buildMarkdownTreeFromString(source).children.single()
        assertFalse(containsEntity(paragraph))
        doTest(source, "<p>&amp;nbsp; &amp;unknownName; &amp;nbsp &amp;#12345678; &amp;#x1234567; <code>&amp;amp;</code></p>")
    }
}
