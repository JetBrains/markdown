package org.intellij.markdown.parser

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParserManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StreamingMarkdownFileTest {
    @Test
    fun emptyFileIsMarkdownRoot() {
        val file = EmptyStreamingMarkdownFile()

        assertEquals(MarkdownElementTypes.MARKDOWN_FILE, file.type)
        assertEquals(0, file.startOffset)
        assertEquals(0, file.endOffset)
        assertNull(file.parent)
        assertTrue(file.stableChildren.isEmpty())
        assertTrue(file.unstableTail.isEmpty())
        assertTrue(file.children.isEmpty())
    }

    @Test
    fun appendEmptyChunkDoesNothing() {
        val file = EmptyStreamingMarkdownFile()

        file.append("")

        assertEquals(0, file.endOffset)
        assertTrue(file.stableChildren.isEmpty())
        assertTrue(file.unstableTail.isEmpty())
        assertTrue(file.children.isEmpty())
    }

    @Test
    fun appendUpdatesEndOffset() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello")

        assertEquals(5, file.endOffset)
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun childrenAreStablePrefixPlusUnstableTail() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello\n\n")
        file.append("world")

        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun stableChildrenAreNotReplacedByLaterAppend() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello\n\n")
        val stablePrefix = file.stableChildren.toList()

        file.append("world")

        assertTrue(stablePrefix.isNotEmpty())
        assertTrue(file.stableChildren.size >= stablePrefix.size)
        stablePrefix.forEachIndexed { index, stableNode ->
            assertSame(stableNode, file.stableChildren[index])
        }
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun unstableTailCanBeReinterpretedByLaterChunk() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello")

        assertTopLevelTypes(file.unstableTail, MarkdownElementTypes.PARAGRAPH)

        file.append("\n---")

        assertTopLevelTypes(file.stableChildren)
        assertTopLevelTypes(file.unstableTail, MarkdownElementTypes.SETEXT_2)
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun paragraphOfSeveralLinesBecomesSetextHeading() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello\nworld\n")

        assertTopLevelTypes(file.stableChildren)

        file.append("---")

        assertTopLevelTypes(file.stableChildren)
        assertTopLevelTypes(file.unstableTail, MarkdownElementTypes.SETEXT_2)
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun longFormattedParagraphStaysAsSingleUnstableParagraph() {
        val file = EmptyStreamingMarkdownFile()

        file.append("This is a long paragraph with **strong text**, ")
        file.append("_emphasis_, `inline code`, and [a link](https://example.com)")

        assertTopLevelTypes(file.stableChildren)
        assertTopLevelTypes(file.unstableTail, MarkdownElementTypes.PARAGRAPH)
        assertTrue(file.unstableTail.single().containsNodeOfType(MarkdownElementTypes.STRONG))
        assertTrue(file.unstableTail.single().containsNodeOfType(MarkdownElementTypes.EMPH))
        assertTrue(file.unstableTail.single().containsNodeOfType(MarkdownElementTypes.CODE_SPAN))
        assertTrue(file.unstableTail.single().containsNodeOfType(MarkdownElementTypes.INLINE_LINK))
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun longFormattedParagraphIsPromotedAfterBlankLine() {
        val file = EmptyStreamingMarkdownFile()

        file.append("This is a long paragraph with **strong text**, ")
        file.append("_emphasis_, `inline code`, and [a link](https://example.com)")
        file.append("\n\n")

        val paragraph = file.stableChildren.single { it.type == MarkdownElementTypes.PARAGRAPH }
        assertTrue(paragraph.containsNodeOfType(MarkdownElementTypes.STRONG))
        assertTrue(paragraph.containsNodeOfType(MarkdownElementTypes.EMPH))
        assertTrue(paragraph.containsNodeOfType(MarkdownElementTypes.CODE_SPAN))
        assertTrue(paragraph.containsNodeOfType(MarkdownElementTypes.INLINE_LINK))
        assertTrue(file.unstableTail.isEmpty())
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun stablePrefixIsPromotedAfterAppend() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello\n\n")

        assertEquals(MarkdownElementTypes.PARAGRAPH, file.stableChildren.firstOrNull()?.type)
        assertTrue(file.unstableTail.isEmpty())
        assertChildrenAreStablePrefixPlusUnstableTail(file)
    }

    @Test
    fun unstableTailOffsetsAreRelativeToFullText() {
        val file = EmptyStreamingMarkdownFile()

        file.append("hello\n\n")
        file.append("world")

        assertEquals(7, file.unstableTail.single().startOffset)
        assertEquals(12, file.unstableTail.single().endOffset)
    }

    @Test
    fun appendChecksCancellationWhileUnstableTailGrows() {
        var checkCount = 0
        val file = EmptyStreamingMarkdownFile(
            GFMFlavourDescriptor(),
            CancellationToken { checkCount++ },
        )

        // An unterminated fence keeps the whole document unstable, so each append reparses all of it.
        file.append("```\n")
        val checksAfterFirstAppend = checkCount
        file.append("still inside the fence\n")

        assertTrue(file.stableChildren.isEmpty())
        assertTrue(file.unstableTail.isNotEmpty())
        assertTrue(checkCount > checksAfterFirstAppend)
    }

    @Test
    fun cancellationCheckSeesTheLastCompletedDocument() {
        lateinit var file: StreamingMarkdownFile
        var cancel = false
        file = EmptyStreamingMarkdownFile(GFMFlavourDescriptor(), CancellationToken {
            if (cancel) {
                assertEquals(file.children.last().endOffset, file.endOffset)
                throw TestCancellationException()
            }
        })
        file.append("# heading\n\nhello")
        cancel = true
        assertFailsWith<TestCancellationException> { file.append(" world") }
    }

    @Test
    fun nestedAppendCannotCommitACancelledChunk() {
        lateinit var file: StreamingMarkdownFile
        var cancel = false
        file = EmptyStreamingMarkdownFile(GFMFlavourDescriptor(), CancellationToken {
            if (cancel) {
                cancel = false
                assertFailsWith<IllegalStateException> { file.append(" nested") }
                throw TestCancellationException()
            }
        })
        file.append("hello")
        val original = file.children.single()
        cancel = true
        assertFailsWith<TestCancellationException> { file.append(" world") }
        assertSame(original, file.children.single())
        file.append(" world")
        assertEquals("hello world".length, file.children.single().endOffset)
    }

    @Test
    fun cancelledAppendLeavesFileUnchanged() {
        var cancel = false
        val file = EmptyStreamingMarkdownFile(
            GFMFlavourDescriptor(),
            CancellationToken { if (cancel) throw TestCancellationException() },
        )
        val initial = "# heading\n\nhello"
        val chunk = "\n---"

        file.append(initial)
        val heading = file.stableChildren.first()
        val paragraph = file.unstableTail.single()

        cancel = true
        assertFailsWith<TestCancellationException> { file.append(chunk) }

        assertEquals(initial.length, file.endOffset)
        assertSame(heading, file.stableChildren.first())
        assertSame(paragraph, file.unstableTail.single())

        cancel = false
        file.append(chunk)

        val text: CharSequence = initial + chunk
        val expected = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
            .buildMarkdownTreeFromString(text)
        assertEquals(expected.endOffset, file.endOffset)
        assertEquals(
            expected.children.map { Triple(it.type, it.startOffset, it.endOffset) },
            file.children.map { Triple(it.type, it.startOffset, it.endOffset) }
        )
    }

    @Test
    fun customFlavourCanChangeInlineRulesBetweenAppends() {
        val plain = object : SequentialParserManager() {
            override fun getParserSequence() = emptyList<SequentialParser>()
        }
        val flavour = object : GFMFlavourDescriptor() {
            var usePlainText = false
            override val sequentialParserManager: SequentialParserManager
                get() = if (usePlainText) plain else super.sequentialParserManager
        }
        val file = EmptyStreamingMarkdownFile(flavour)
        file.append("| a | b |\n| --- | --- |\n| **one** | two |\n")
        assertTrue(file.children.first().containsNodeOfType(MarkdownElementTypes.STRONG))

        flavour.usePlainText = true
        file.append("| three | four |\n")
        assertFalse(file.children.first().containsNodeOfType(MarkdownElementTypes.STRONG))
    }

    @Test
    fun cancelledTableRowCanBeReplacedWithDifferentMarkup() {
        val initial = "| a | b |\n| --- | --- |\n| one | two |\n"
        val chunk = "| **x** | end |\n"
        // Cancel at the last check, after the new row's inline content has been parsed.
        var checks = 0
        val probe = EmptyStreamingMarkdownFile(GFMFlavourDescriptor(), CancellationToken { checks++ })
        probe.append(initial)
        checks = 0
        probe.append(chunk)

        var remaining = 0
        val file = EmptyStreamingMarkdownFile(GFMFlavourDescriptor(), CancellationToken {
            if (--remaining == 0) throw TestCancellationException()
        })
        file.append(initial)
        val table = file.children.first()
        remaining = checks
        assertFailsWith<TestCancellationException> { file.append(chunk) }
        assertSame(table, file.children.first())

        file.append("| *xyz* | end |\n")
        assertTrue(file.children.first().containsNodeOfType(MarkdownElementTypes.EMPH))
        assertFalse(file.children.first().containsNodeOfType(MarkdownElementTypes.STRONG))
    }

    @Test
    fun codeFenceSpanningTheLastBlankLineIsNotSplit() {
        // Appending one character at a time makes the blank line inside the fence the last blank line at some point.
        val text: CharSequence = "```\ncode\n\nmore code\n```\n\nfollowing text\n"
        val file = EmptyStreamingMarkdownFile()
        text.forEach { file.append(it.toString()) }

        val expected = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
            .buildMarkdownTreeFromString(text)
            .children

        assertEquals(
            expected.map { Triple(it.type, it.startOffset, it.endOffset) },
            file.children.map { Triple(it.type, it.startOffset, it.endOffset) }
        )
    }

    @Test
    fun childrenAlwaysCoverTheWholeText() {
        val file = EmptyStreamingMarkdownFile()

        "# heading\n\nparagraph\n\n```\ncode\n\nmore\n```\n\n> quote\n\ntext\n".forEach {
            file.append(it.toString())
            assertEquals(
                listOf(0) + file.children.map { it.endOffset },
                file.children.map { it.startOffset } + file.endOffset
            )
        }
    }

    @Test
    fun looseListStaysOneList() {
        for (text in listOf("- a\n\n- b\n\n- c\n", "1. first\n\n2. second\n\n3. third\n")) {
            val file = EmptyStreamingMarkdownFile()
            text.forEach { file.append(it.toString()) }

            val lists = file.children.filter {
                it.type == MarkdownElementTypes.ORDERED_LIST || it.type == MarkdownElementTypes.UNORDERED_LIST
            }
            assertEquals(1, lists.size, text)
            assertEquals(3, lists.single().children.count { it.type == MarkdownElementTypes.LIST_ITEM }, text)
        }
    }

    @Test
    fun listIsPromotedOnceAnotherBlockFollows() {
        val file = EmptyStreamingMarkdownFile()

        "- a\n\n".forEach { file.append(it.toString()) }
        assertTrue(file.stableChildren.none { it.type == MarkdownElementTypes.UNORDERED_LIST })

        "paragraph\n\n".forEach { file.append(it.toString()) }
        assertTrue(file.stableChildren.any { it.type == MarkdownElementTypes.UNORDERED_LIST })
        assertTrue(file.unstableTail.isEmpty())
    }

    @Test
    fun lineOfOtherWhitespaceIsNotABlankLine() {
        for (text in listOf("line one\r\nline two\r\n\r\nnext\r\n", "line one\n\u00A0\nline two\n")) {
            val file = EmptyStreamingMarkdownFile()
            text.forEach { file.append(it.toString()) }

            val expected = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
                .buildMarkdownTreeFromString(text)
                .children

            assertEquals(
                expected.map { Triple(it.type, it.startOffset, it.endOffset) },
                file.children.map { Triple(it.type, it.startOffset, it.endOffset) },
                text
            )
        }
    }

    private class TestCancellationException : RuntimeException()

    private fun assertTopLevelTypes(nodes: List<ASTNode>, vararg types: IElementType) {
        assertEquals(types.toList(), nodes.map { it.type })
    }

    private fun assertChildrenAreStablePrefixPlusUnstableTail(file: StreamingMarkdownFile) {
        assertEquals(file.stableChildren + file.unstableTail, file.children)
    }

    private fun ASTNode.containsNodeOfType(type: IElementType): Boolean {
        return this.type == type || children.any { it.containsNodeOfType(type) }
    }
}
