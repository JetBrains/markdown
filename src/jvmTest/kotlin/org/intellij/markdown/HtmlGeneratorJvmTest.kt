package org.intellij.markdown

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.MarkdownFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.html.URI
import org.intellij.markdown.parser.LinkMap
import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlGeneratorJvmTest : HtmlGeneratorTestBase() {
    override fun getTestDataPath(): String {
        return getIntellijMarkdownHome() + "/src/jvmTest/resources/data/html"
    }

    @Test
    fun testLegacyProviderAndConstructorSignatures() {
        val flavour = MarkdownFlavourDescriptor::class.java
        // Previously compiled flavours only implement the two-argument provider method.
        val provider = flavour.methods.single { it.name == "createHtmlGeneratingProviders" }
        assertEquals(listOf(LinkMap::class.java, URI::class.java), provider.parameterTypes.toList())
        assertEquals(Map::class.java, provider.returnType)

        for (type in listOf(flavour, Map::class.java)) {
            HtmlGenerator::class.java.getConstructor(String::class.java, ASTNode::class.java, type, Boolean::class.java)
        }
    }

    @Test
    fun testBaseUriFile() {
        defaultTest(baseURI = URI("file:///c:/foo/bar.html"))
    }
}
