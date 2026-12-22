package org.intellij.markdown.parser

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes.MARKDOWN_FILE
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.MarkdownFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.sequentialparsers.SequentialParser

/**
 * Mutable AST node that accept appending chunks.
 *
 * THIS INSTANCE IS NOT CONCURRENT SAFE. NEVER ACCESS IT CONCURRENTLY.
 *
 * When [append] is called, only the [unstableTail] part will be reparsed.
 * The only way to update its state is to invoke [append].
 * Then [endOffset], [stableChildren], [unstableTail] and [children] will be updated.
 *
 * To avoid memory leak, it doesn't hold the whole original Markdown string.
 * The caller may accumulate the original string outside the [StreamingMarkdownFile].
 *
 * After each append, [StreamingMarkdownFile] represents a complete Markdown document ending at the current offset.
 */
interface StreamingMarkdownFile: ASTNode {
    override val type : IElementType
        get() = MARKDOWN_FILE
    override val startOffset : Int
        get() = 0
    override val endOffset : Int
    override val parent: Nothing?
        get() = null
    override val children : List<ASTNode>
        get() = stableChildren + unstableTail

    /**
     * The accumulated stable part of the Markdown file.
     *
     * It's append-only, and the appended [ASTNode] will not be reparsed or replaced.
     */
    val stableChildren : List<ASTNode>

    /**
     * The unstable part of the Markdown file.
     * It may be updated by [append]. Every [append] will reparse this part.
     * If some part of [unstableTail] gets stable, it will be removed and appended to [stableChildren].
     */
    val unstableTail: List<ASTNode>

    /**
     * Appends a chunk of text to the current Markdown document.
     *
     * This method updates the internal state of the document by parsing the chunk
     * and merging it into the unstable portion of the Markdown file. Once the append
     * operation is completed, the document represents a fully parsed and updated
     * Markdown structure ending at the current offset.
     * If parsing is cancelled, the document is unchanged and the chunk can be retried.
     *
     * This method is not thread-safe. Calls on the same file must not overlap.
     * @throws IllegalStateException if called recursively while parsing an append.
     */
    fun append(chunk: CharSequence)
}

@Suppress("FunctionName")
fun EmptyStreamingMarkdownFile(
    flavour: MarkdownFlavourDescriptor = GFMFlavourDescriptor(),
): StreamingMarkdownFile = EmptyStreamingMarkdownFile(flavour, CancellationToken.NonCancellable)

/**
 * Creates a [StreamingMarkdownFile] whose [StreamingMarkdownFile.append] checks [cancellationToken]
 * while parsing, so an append can be aborted. This matters most when the
 * [StreamingMarkdownFile.unstableTail] is large, since the whole of it is reparsed on every append.
 */
@Suppress("FunctionName")
fun EmptyStreamingMarkdownFile(
    flavour: MarkdownFlavourDescriptor,
    cancellationToken: CancellationToken,
): StreamingMarkdownFile = StreamingMarkdownFileImpl(
    MarkdownParser(flavour, cancellationToken = cancellationToken),
    // A custom flavour can change its inline rules between calls.
    if (flavour::class == GFMFlavourDescriptor::class) StreamingTableCells() else null
)

// As long as the buffer only grows, a CELL at the same start and end has the same
// text and lexer state. Keep only token ranges and types, never parented AST nodes.
internal class StreamingTableCells {
    private var cells: MutableMap<IntRange, List<SequentialParser.Node>>? = null

    fun reset() {
        cells = null
    }

    inline fun getOrParse(start: Int, end: Int, parse: () -> List<SequentialParser.Node>): List<SequentialParser.Node> {
        val cache = cells ?: HashMap<IntRange, List<SequentialParser.Node>>().also { cells = it }
        return cache.getOrPut(start until end, parse)
    }
}

private class StreamingMarkdownFileImpl(
    private val parser: MarkdownParser,
    private val tableCells: StreamingTableCells?,
) : StreamingMarkdownFile {
    // FIXME: use backing fields feature with Kotlin 2.3.0
    private val stableChildrenBacking = mutableListOf<ASTNode>()
    private var stableTextLength = 0
    private val unstableText = StringBuilder()
    // FIXME: use backing fields feature with Kotlin 2.3.0
    private var unstableTailBacking: List<ASTNode> = emptyList()

    private var appending = false

    // A cancellation callback can read the file while the buffer already contains the new chunk.
    override var endOffset: Int = 0
        private set

    override val stableChildren: List<ASTNode>
        get() = stableChildrenBacking

    override val unstableTail: List<ASTNode>
        get() = unstableTailBacking

    override fun append(chunk: CharSequence) {
        check(!appending) { "Cannot append recursively to the same Markdown file" }
        if (chunk.isEmpty()) {
            return
        }

        val previousLength = unstableText.length
        appending = true
        val (unstableTree, unstableStartOffset) = try {
            unstableText.append(chunk)
            parser.parseStreaming(
                MARKDOWN_FILE,
                unstableText,
                parseInlines = true,
                baseOffset = stableTextLength,
                tableCells = tableCells
            )
        } catch (e: Throwable) {
            tableCells?.reset()
            unstableText.setLength(previousLength)
            throw e
        } finally {
            appending = false
        }

        val stableBoundary = unstableStartOffset - stableTextLength
        if (stableBoundary > 0) {
            tableCells?.reset()
            val newStableChildren = unstableTree.children
                .filter { it.endOffset <= stableTextLength + stableBoundary }
            stableChildrenBacking.addAll(newStableChildren)
            stableTextLength += stableBoundary
            unstableText.deleteRange(0, stableBoundary)
            unstableTailBacking = unstableTree.children
                .filter { it.startOffset >= stableTextLength }
        } else {
            unstableTailBacking = unstableTree.children
        }
        endOffset = stableTextLength + unstableText.length
    }
}
