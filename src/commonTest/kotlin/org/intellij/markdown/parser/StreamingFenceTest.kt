package org.intellij.markdown.parser

import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.commonmark.CommonMarkMarkerProcessor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.constraints.CommonMarkdownConstraints
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.markerblocks.providers.CodeFenceProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class StreamingFenceTest {
    @Test
    fun splitFenceAndContentMatchEveryPrefix() {
        for (marker in listOf("~~~", "```")) {
            for (prefix in listOf("", "intro\n\n", "intro\n", "  ", "> ", "- ")) {
                val text = "$prefix${marker}lang\r\nx\n\n   \n\ty\r\n$marker x\n   $marker  \n\nafter"
                checkChunks(text.chunked(1))
            }
        }
    }

    @Test
    fun carriageReturnsAndSplitCrLfMatchEveryPrefix() {
        checkChunks(listOf("~~~\r", "a\rb\r", "\nc\r", "\n~~~"))
        checkChunks(listOf("```\npartial", "\r", "\nline\rend", "\n```"))
    }

    @Test
    fun isolatedMarkersAndSplitClosingRunsStayInSync() {
        checkChunks(listOf("~~~~\n", "a ~ b\n~~", "~\n   ~~", "~", "~", "x\n", "~~~~", "\n\nnext"))
    }

    private fun checkChunks(chunks: List<String>) {
        for (flavour in listOf(CommonMarkFlavourDescriptor(), GFMFlavourDescriptor())) {
            val parser = MarkdownParser(flavour, cancellationToken = CancellationToken.NonCancellable)
            val file = EmptyStreamingMarkdownFile(flavour)
            val text = StringBuilder()
            for (chunk in chunks) {
                file.append(chunk)
                text.append(chunk)
                assertTree(parser.buildMarkdownTreeFromString(text), file)
            }
        }
    }

    @Test
    fun customClosingDelimiterIsHandledByTheProvider() {
        val provider = object : CodeFenceProvider() {
            override fun obtainFenceOpeningInfo(pos: LookaheadText.Position, constraints: MarkdownConstraints): OpeningInfo? {
                return super.obtainFenceOpeningInfo(pos, constraints)?.copy(delimiter = ":::")
            }
        }
        val flavour = object : CommonMarkFlavourDescriptor() {
            override val markerProcessorFactory = object : MarkerProcessorFactory {
                override fun createMarkerProcessor(productionHolder: ProductionHolder) =
                    object : CommonMarkMarkerProcessor(productionHolder, CommonMarkdownConstraints.BASE) {
                        override fun getMarkerBlockProviders() = listOf(provider)
                    }
            }
        }
        val file = EmptyStreamingMarkdownFile(flavour)
        file.append("~~~\ntext\n")
        file.append(":::")
        assertEquals(MarkdownTokenTypes.CODE_FENCE_END, file.children.single().children.last().type)
    }

    @Test
    fun cancellationWhileCopyingLinesPreservesEarlierSnapshots() {
        checkCancellation("line\n".repeat(2048), "end")
    }

    @Test
    fun cancellationWhileExtendingALongLinePreservesEarlierSnapshots() {
        checkCancellation("partial", "x".repeat(8192))
    }

    private fun checkCancellation(content: String, chunk: String) {
        var checksUntilCancellation = -1
        val file = EmptyStreamingMarkdownFile(GFMFlavourDescriptor(), CancellationToken {
            if (--checksUntilCancellation == 0) throw Interrupted()
        })
        val before = "intro\n\n~~~kt\n$content"
        file.append(before)
        val original = file.unstableTail.single()
        val first = file.stableChildren.first()
        // Require checks during the long loop, not just at entry and when constructing the two composites.
        checksUntilCancellation = 5
        assertFailsWith<Interrupted> { file.append(chunk) }
        assertSame(original, file.unstableTail.single())
        assertEquals(before.length, file.endOffset)
        file.append(chunk)
        val next = file.unstableTail.single()
        file.append("\nmore")
        assertSame(first, file.stableChildren.first())
        original.children.forEach { assertSame(original, it.parent) }
        next.children.forEach { assertSame(next, it.parent) }
        assertEquals(before.length, original.endOffset)
        val parser = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
        val text: CharSequence = before + chunk + "\nmore"
        assertTree(parser.buildMarkdownTreeFromString(text), file)
    }

    private fun assertTree(expected: ASTNode, actual: ASTNode) {
        assertEquals(expected.type, actual.type)
        assertEquals(expected.startOffset, actual.startOffset)
        assertEquals(expected.endOffset, actual.endOffset)
        assertEquals(expected.children.size, actual.children.size)
        expected.children.forEachIndexed { i, child ->
            val node = actual.children[i]
            if (actual !is StreamingMarkdownFile) assertSame(actual, node.parent)
            assertTree(child, node)
        }
    }

    private class Interrupted : RuntimeException()
}
