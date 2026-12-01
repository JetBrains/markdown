package org.intellij.markdown

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.commonmark.CommonMarkMarkerProcessor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.goldmark.GoldmarkBlockAttributesMarkerProvider
import org.intellij.markdown.flavours.goldmark.GoldmarkBlockAttributesMarkerProvider.Companion.BLOCK_ATTRIBUTES
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkerProcessor
import org.intellij.markdown.parser.MarkerProcessorFactory
import org.intellij.markdown.parser.MarkdownParser
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.CommonMarkdownConstraints
import org.intellij.markdown.parser.markerblocks.MarkerBlockProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalApi::class)
class GoldmarkBlockAttributesTest {
    private val parser = MarkdownParser(GoldmarkTestFlavour(), cancellationToken = CancellationToken.NonCancellable)

    @Test
    fun attributesEndAnOrderedList() {
        val attributes = """{# .outer .text-blue-400 type="A" data-a="" reversed=""}"""
        val text: CharSequence = "1. one\n2. two.\n$attributes\nNext paragraph."
        val blocks = parseBlocks(parser, text)
        assertEquals(listOf(MarkdownElementTypes.ORDERED_LIST, BLOCK_ATTRIBUTES, MarkdownElementTypes.PARAGRAPH),
            blocks.map { it.type })
        assertEquals(attributes, blocks[1].getTextInNode(text).toString())

        val incrementallyParsed = buildList {
            var offset = 0
            while (offset < text.length) {
                val tree = parser.parseBlock(text, offset)
                assertTrue(tree.endOffset > offset, "Parsing a block must advance from offset $offset")
                addAll(tree.blocks())
                offset = tree.endOffset
            }
        }
        assertEquals(blocks.map { it.type to it.getTextInNode(text).toString() },
            incrementallyParsed.map { it.type to it.getTextInNode(text).toString() })
    }

    @Test
    fun tabIndentCanEndANestedList() {
        val text = "- 1. First\n  \t{.compact}"
        val list = parseBlocks(parser, text).single()
        assertEquals(MarkdownElementTypes.UNORDERED_LIST, list.type)
        val item = list.blocks().single()
        assertEquals(MarkdownElementTypes.LIST_ITEM, item.type)
        assertAttributesFollowOrderedList(item.blocks().filterNot { it.type == MarkdownTokenTypes.LIST_BULLET }, text)
    }

    @Test
    fun attributesCanEndAQuotedList() {
        val text = "> 1. First\n> {.compact}"
        val quote = parseBlocks(parser, text).single()
        assertEquals(MarkdownElementTypes.BLOCK_QUOTE, quote.type)
        assertAttributesFollowOrderedList(quote.blocks().filterNot { it.type == MarkdownTokenTypes.BLOCK_QUOTE }, text)
    }

    @Test
    fun supportsQuotedValuesAndCollections() {
        val attributes = """{.café, title="a \"quoted\" value", data-items=[-2.5e+3, {key="value"}, true],}"""
        val text = "- item\n$attributes"
        assertEquals(BLOCK_ATTRIBUTES, parseBlocks(parser, text).last().type)
    }

    @Test
    fun malformedAttributesAndIndentedAttributesStayInTheListItem() {
        val lines = listOf(
            "{# Example in prose}",
            "{.outer} with more text",
            "{.outer\n type=\"A\"}",
            "{class=true}",
            "{data-items=[1,]}",
            "{data-x=1e309}",
            "  {.inside}",
        )
        for (line in lines) {
            assertListItemParagraph(parser, line)
        }
    }

    @Test
    fun attributeLikeTextAtCodeIndentStaysLiteral() {
        val cases = listOf(
            "    {.literal}" to MarkdownElementTypes.CODE_BLOCK,
            "```\n{.literal}\n```" to MarkdownElementTypes.CODE_FENCE,
            ">\t  {.literal}" to MarkdownElementTypes.BLOCK_QUOTE,
        )
        for ((text, blockType) in cases) {
            val block = parseBlocks(parser, text).single()
            assertEquals(blockType, block.type, text)
            assertFalse(block.containsAttributes(), text)
        }
    }

    @Test
    fun commonMarkAndGfmKeepTheirDefaultParsing() {
        for (flavour in listOf(CommonMarkFlavourDescriptor(), GFMFlavourDescriptor())) {
            val parser = MarkdownParser(flavour, cancellationToken = CancellationToken.NonCancellable)
            assertListItemParagraph(parser, "{.outer}")
        }
    }

    private fun assertAttributesFollowOrderedList(siblings: List<ASTNode>, text: String) {
        assertEquals(listOf(MarkdownElementTypes.ORDERED_LIST, BLOCK_ATTRIBUTES), siblings.map { it.type })
        assertEquals("{.compact}", siblings.last().getTextInNode(text).trimStart().toString())
    }

    private fun assertListItemParagraph(parser: MarkdownParser, line: String) {
        val text = "- item\n$line"
        val blocks = parseBlocks(parser, text)
        assertEquals(listOf(MarkdownElementTypes.UNORDERED_LIST), blocks.map { it.type }, line)
        val list = blocks.single()
        val item = list.blocks().single()
        assertEquals(MarkdownElementTypes.LIST_ITEM, item.type, line)
        val contents = item.blocks()
        assertEquals(listOf(MarkdownTokenTypes.LIST_BULLET, MarkdownElementTypes.PARAGRAPH), contents.map { it.type }, line)
        assertEquals("item\n$line", contents.last().getTextInNode(text).toString(), line)
    }

    private fun ASTNode.containsAttributes(): Boolean = type == BLOCK_ATTRIBUTES || children.any { it.containsAttributes() }

    private fun parseBlocks(parser: MarkdownParser, text: CharSequence): List<ASTNode> =
        parser.parse(MarkdownElementTypes.MARKDOWN_FILE, text, parseInlines = false).blocks()

    private fun ASTNode.blocks(): List<ASTNode> = children.filterNot {
        it.type == MarkdownTokenTypes.EOL || it.type == MarkdownTokenTypes.WHITE_SPACE
    }
}

private class GoldmarkTestFlavour : CommonMarkFlavourDescriptor() {
    override val markerProcessorFactory: MarkerProcessorFactory = object : MarkerProcessorFactory {
        override fun createMarkerProcessor(productionHolder: ProductionHolder): MarkerProcessor<*> {
            return GoldmarkTestMarkerProcessor(productionHolder)
        }
    }
}

@OptIn(ExperimentalApi::class)
private class GoldmarkTestMarkerProcessor(productionHolder: ProductionHolder) :
    CommonMarkMarkerProcessor(productionHolder, CommonMarkdownConstraints.BASE) {
    private val providers = listOf(GoldmarkBlockAttributesMarkerProvider { topBlockConstraints }) + super.getMarkerBlockProviders()

    override fun getMarkerBlockProviders(): List<MarkerBlockProvider<StateInfo>> = providers
}
