package org.intellij.markdown.html

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.flavours.ContextAwareMarkdownFlavourDescriptor
import org.intellij.markdown.flavours.MarkdownFlavourDescriptor
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.parser.LinkMap
import org.intellij.markdown.parser.MarkdownParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class HtmlGeneratingContextTest {
    private class DocumentContext(linkMap: LinkMap, val tag: String) : HtmlGeneratingContext(linkMap)

    @Test
    fun customContextAppliesOnlyToOneRender() {
        val flavour = object : CommonMarkFlavourDescriptor(), ContextAwareMarkdownFlavourDescriptor {
            override fun createHtmlGeneratingProviders(context: HtmlGeneratingContext): Map<IElementType, GeneratingProvider> {
                val providers = createHtmlGeneratingProviders(context.linkMap, context.baseURI)
                val tag = (context as? DocumentContext)?.tag ?: "main"
                return providers + (MarkdownElementTypes.MARKDOWN_FILE to SimpleTagProvider(tag))
            }
        }
        val text = "Hello"
        val root = MarkdownParser(flavour).buildMarkdownTreeFromString(text)
        val context = DocumentContext(LinkMap.buildLinkMap(root, text), "article")

        assertEquals("<article><p>Hello</p></article>", HtmlGenerator(text, root, flavour, context).generateHtml())
        assertEquals("<main><p>Hello</p></main>", HtmlGenerator(text, root, flavour).generateHtml())
    }

    @Test
    fun delegatedFlavourKeepsItsProviderOverride() {
        val delegate = CommonMarkFlavourDescriptor()
        val flavour = object : MarkdownFlavourDescriptor by delegate {
            override fun createHtmlGeneratingProviders(linkMap: LinkMap, baseURI: URI?) =
                delegate.createHtmlGeneratingProviders(linkMap, baseURI) +
                        (MarkdownElementTypes.MARKDOWN_FILE to SimpleTagProvider("aside"))
        }
        val text = "Hello"
        val root = MarkdownParser(flavour).buildMarkdownTreeFromString(text)
        val context = DocumentContext(LinkMap.buildLinkMap(root, text), "article")
        val expected = "<aside><p>Hello</p></aside>"

        assertEquals(expected, HtmlGenerator(text, root, flavour).generateHtml())
        assertEquals(expected, HtmlGenerator(text, root, flavour, context).generateHtml())
    }

    @Test
    fun existingProviderOverrideReceivesContextLinksAndBaseUri() {
        val context = HtmlGeneratingContext(LinkMap(emptyMap()), URI("https://example.org/"))
        val flavour = object : CommonMarkFlavourDescriptor() {
            override fun createHtmlGeneratingProviders(linkMap: LinkMap, baseURI: URI?): Map<IElementType, GeneratingProvider> {
                assertSame(context.linkMap, linkMap)
                assertSame(context.baseURI, baseURI)
                return super.createHtmlGeneratingProviders(linkMap, baseURI) +
                        (MarkdownElementTypes.MARKDOWN_FILE to SimpleTagProvider("section"))
            }
        }
        val text = "Hello"
        val root = MarkdownParser(flavour).buildMarkdownTreeFromString(text)
        assertEquals("<section><p>Hello</p></section>", HtmlGenerator(text, root, flavour, context).generateHtml())
    }
}
