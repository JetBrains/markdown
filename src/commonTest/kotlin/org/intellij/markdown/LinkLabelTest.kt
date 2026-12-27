package org.intellij.markdown

import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals

class LinkLabelTest {
    @Test
    fun referenceAndDefinitionHaveMatchingLabelChildren() {
        val source = "[link][1]\n\n[1]: some.url"
        val flavour = CommonMarkFlavourDescriptor()
        val tree = MarkdownParser(flavour).buildMarkdownTreeFromString(source as CharSequence)
        val reference = tree.children.first().findChildOfType(MarkdownElementTypes.FULL_REFERENCE_LINK)!!
        val definition = tree.findChildOfType(MarkdownElementTypes.LINK_DEFINITION)!!

        for (parent in listOf(reference, definition)) {
            val label = parent.findChildOfType(MarkdownElementTypes.LINK_LABEL)!!
            assertEquals("[1]", label.getTextInNode(source).toString())
            assertEquals(
                listOf(MarkdownTokenTypes.LBRACKET, MarkdownTokenTypes.TEXT, MarkdownTokenTypes.RBRACKET),
                label.children.map { it.type }
            )
            assertEquals(listOf("[", "1", "]"), label.children.map { it.getTextInNode(source).toString() })
        }

        object : SpecTest(flavour) {}.doTest(source, "<p><a href=\"some.url\">link</a></p>")
    }
}
