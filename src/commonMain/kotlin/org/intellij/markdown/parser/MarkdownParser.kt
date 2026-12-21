@file:Suppress("DeprecatedCallableAddReplaceWith")

package org.intellij.markdown.parser

import org.intellij.markdown.*
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.ASTNodeBuilder
import org.intellij.markdown.ast.CompositeASTNode
import org.intellij.markdown.ast.LeafASTNode
import org.intellij.markdown.flavours.MarkdownFlavourDescriptor
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.lexer.Compat.assert
import org.intellij.markdown.lexer._MarkdownLexer
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.sequentialparsers.LexerBasedTokensCache
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParserUtil

class MarkdownParser(
    private val flavour: MarkdownFlavourDescriptor,
    private val assertionsEnabled: Boolean = true,
    private val cancellationToken: CancellationToken = CancellationToken.NonCancellable
) {
    @Deprecated("Use constructor with CancellationToken")
    constructor(flavour: MarkdownFlavourDescriptor): this(flavour, true)

    @Deprecated("Use constructor with CancellationToken")
    constructor(
        flavour: MarkdownFlavourDescriptor,
        assertionsEnabled: Boolean
    ): this(flavour, assertionsEnabled, CancellationToken.NonCancellable)

    fun buildMarkdownTreeFromString(text: CharSequence, baseOffset: Int): ASTNode {
        return parse(MarkdownElementTypes.MARKDOWN_FILE, text, true, baseOffset)
    }

    @Deprecated("Use the CharSequence overload")
    fun buildMarkdownTreeFromString(text: String, baseOffset: Int): ASTNode {
        return buildMarkdownTreeFromString(text as CharSequence, baseOffset)
    }

    // To keep the ABI compatibility.
    fun buildMarkdownTreeFromString(text: CharSequence): ASTNode {
        return buildMarkdownTreeFromString(text, 0)
    }

    // To keep the ABI compatibility.
    @Deprecated("Use the CharSequence overload")
    fun buildMarkdownTreeFromString(text: String): ASTNode {
        return buildMarkdownTreeFromString(text as CharSequence)
    }

    fun parse(root: IElementType, text: CharSequence, parseInlines: Boolean, baseOffset: Int): ASTNode {
        return try {
            doParse(root, text, parseInlines, baseOffset).tree
        }
        catch (e: MarkdownParsingException) {
            if (assertionsEnabled)
                throw e
            else
                topLevelFallback(root, text, baseOffset)
        }
    }

    @Deprecated("Use the CharSequence overload")
    fun parse(root: IElementType, text: String, parseInlines: Boolean, baseOffset: Int): ASTNode {
        return parse(root, text as CharSequence, parseInlines, baseOffset)
    }

    fun parse(root: IElementType, text: CharSequence, parseInlines: Boolean = true): ASTNode {
        return parse(root, text, parseInlines, 0)
    }

    // To keep the ABI compatibility.
    @Deprecated("Use the CharSequence overload")
    fun parse(root: IElementType, text: String, parseInlines: Boolean = true): ASTNode {
        return parse(root, text as CharSequence, parseInlines)
    }

    fun parseInline(root: IElementType, text: CharSequence, textStart: Int, textEnd: Int, baseOffset: Int): ASTNode {
        return try {
            doParseInline(root, text, textStart, textEnd, baseOffset)
        }
        catch (e: MarkdownParsingException) {
            if (assertionsEnabled)
                throw e
            else
                inlineFallback(root, textStart, textEnd, baseOffset)
        }
    }

    // To keep the ABI compatibility.
    fun parseInline(root: IElementType, text: CharSequence, textStart: Int, textEnd: Int): ASTNode {
        return parseInline(root, text, textStart, textEnd, 0)
    }

    /**
     * Parses one top-level block of [text] from [startOffset] with `parseInlines = false`.
     * The parse stops at the next line start where no block is open. [startOffset] must be such a line start too.
     * An assertion is raised if [startOffset] is not a line start.
     * The children of the result are the same as the children of a full parse in that range.
     * The [ASTNode.endOffset] can be used as `startOffset` of the next call.
     */
    fun parseBlock(text: CharSequence, startOffset: Int): ASTNode {
        require(startOffset < text.length) { "Nothing to parse at $startOffset in a text of ${text.length} chars" }
        assert(startOffset == 0 || (startOffset > 0 && text[startOffset - 1] == '\n')) {
            "startOffset must be at the start of a line"
        }
        val root = MarkdownElementTypes.MARKDOWN_FILE
        return try {
            doParse(root, text, parseInlines = false, startOffset = startOffset, stopAtNextBlock = true).tree
        }
        catch (e: MarkdownParsingException) {
            if (assertionsEnabled)
                throw e
            else
                topLevelFallback(root, text.subSequence(startOffset, text.length), startOffset)
        }
    }

    internal fun tryExtendCodeFence(
        previous: ASTNode?,
        text: CharSequence,
        baseOffset: Int
    ): StreamingMarkdownParseResult? {
        if (previous?.type != MarkdownElementTypes.CODE_FENCE || previous.startOffset != baseOffset) return null
        // Subclasses can override the fence syntax, including the closing delimiter.
        if (flavour::class != CommonMarkFlavourDescriptor::class && flavour::class != GFMFlavourDescriptor::class) {
            return null
        }
        val marker = text[0]
        if (marker != '`' && marker != '~') return null
        val last = previous.children.lastOrNull() ?: return null
        // The opening line must be complete and the fence must still be open.
        if (last.type != MarkdownTokenTypes.EOL && last.type != MarkdownTokenTypes.CODE_FENCE_CONTENT) return null

        cancellationToken.checkCancelled()
        val from = previous.endOffset - baseOffset
        if (mayCloseFence(text, from, marker)) return null

        val partial = last.type == MarkdownTokenTypes.CODE_FENCE_CONTENT
        val start = if (partial) last.startOffset else previous.endOffset
        if (previous is StreamingCodeFence && !previous.published) {
            val suffix = ArrayList<LeafASTNode>()
            appendFenceLines(suffix, text, from, baseOffset, start)
            cancellationToken.checkCancelled()
            // A cancellation callback may have read the file while we prepared the suffix.
            val result = StreamingMarkdownParseResult(previous.root, baseOffset)
            if (previous.appendIfPrivate(suffix, partial)) return result
        }

        val children = copyFencePrefix(previous.children, partial)
        appendFenceLines(children, text, from, baseOffset, start)
        cancellationToken.checkCancelled()
        val fence = StreamingCodeFence(children)
        cancellationToken.checkCancelled()
        return StreamingMarkdownParseResult(fence.root, baseOffset)
    }

    private fun mayCloseFence(text: CharSequence, from: Int, marker: Char): Boolean {
        // A closing run needs at least three markers. It may straddle the chunk boundary.
        var run = 0
        for (i in maxOf(0, from - 2) until text.length) {
            checkCancellationPeriodically(i)
            run = if (text[i] == marker) run + 1 else 0
            if (run == 3) return true
        }
        return false
    }

    private fun copyFencePrefix(old: List<ASTNode>, partial: Boolean): ArrayList<LeafASTNode> {
        val children = ArrayList<LeafASTNode>(old.size + 2)
        val count = if (partial) old.lastIndex else old.size
        // Attaching old leaves to the new fence would change their parents in earlier snapshots.
        for (i in 0 until count) {
            checkCancellationPeriodically(i)
            val leaf = old[i]
            children.add(LeafASTNode(leaf.type, leaf.startOffset, leaf.endOffset))
        }

        return children
    }

    private fun appendFenceLines(
        children: ArrayList<LeafASTNode>,
        text: CharSequence,
        from: Int,
        baseOffset: Int,
        lineStart: Int
    ) {
        var start = lineStart
        for (i in from until text.length) {
            checkCancellationPeriodically(i)
            if (text[i] != '\n') continue
            val end = baseOffset + i
            if (start < end) children.add(LeafASTNode(MarkdownTokenTypes.CODE_FENCE_CONTENT, start, end))
            children.add(LeafASTNode(MarkdownTokenTypes.EOL, end, end + 1))
            start = end + 1
        }
        val end = baseOffset + text.length
        if (start < end) children.add(LeafASTNode(MarkdownTokenTypes.CODE_FENCE_CONTENT, start, end))
    }

    private fun checkCancellationPeriodically(index: Int) {
        if ((index and 1023) == 0) cancellationToken.checkCancelled()
    }

    internal fun parseStreaming(root: IElementType, text: CharSequence, parseInlines: Boolean, baseOffset: Int): StreamingMarkdownParseResult {
        return try {
            val (tree, openMarkers) = doParse(root, text, parseInlines, baseOffset)
            StreamingMarkdownParseResult(
                tree = tree,
                unstableStartOffset = keepTrailingCodeBlockOpen(
                    tree,
                    keepTrailingListOpen(tree, keepNodesWhole(tree, findUnstableStartOffset(openMarkers, text, baseOffset)))
                )
            )
        }
        catch (e: MarkdownParsingException) {
            if (assertionsEnabled) {
                throw e
            } else {
                StreamingMarkdownParseResult(
                    tree = topLevelFallback(root, text, baseOffset),
                    unstableStartOffset = baseOffset
                )
            }
        }
    }

    private fun doParse(
        root: IElementType,
        text: CharSequence,
        parseInlines: Boolean = true,
        baseOffset: Int = 0,
        startOffset: Int = 0,
        stopAtNextBlock: Boolean = false
    ): MarkdownParseResult {
        val productionHolder = ProductionHolder()
        val openMarkers = collectBlockProduction(
            flavour = flavour,
            root = root,
            text = text,
            startOffset = startOffset,
            stopAtNextBlock = stopAtNextBlock,
            productionHolder = productionHolder,
            cancellationToken = cancellationToken
        )

        val nodeBuilder = if (parseInlines) {
            InlineExpandingASTNodeBuilder(text, baseOffset)
        } else {
            ASTNodeBuilder(text, cancellationToken, baseOffset)
        }

        val builder = TopLevelBuilder(nodeBuilder, cancellationToken)

        return MarkdownParseResult(
            tree = builder.buildTree(productionHolder.production),
            openMarkers = openMarkers
        )
    }

    /**
     * This handles 2 cases:
     *
     * For code blocks/HTML blocks, the internal [MarkerBlock]s are snapshoted before [MarkerProcessor.flushMarkers] to find the unenclosed block and decide the unstable boundary.
     * For other cases, the last blank line is used to decide the unstable boundary.
     */
    private fun findUnstableStartOffset(
        openMarkers: List<MarkerBlock>,
        text: CharSequence,
        baseOffset: Int
    ): Int {
        var unstableStartOffset = text.length
        @OptIn(ExperimentalApi::class)
        val firstOpenMarkerOffset = openMarkers.minOfOrNull { it.startOffset }
        firstOpenMarkerOffset?.let { unstableStartOffset = minOf(it, unstableStartOffset) }
        val lastBlankLineEnd = text.lastBlankLineEndOrNull() ?: 0
        unstableStartOffset = minOf(lastBlankLineEnd, unstableStartOffset)
        return unstableStartOffset + baseOffset
    }

    /**
     * [StreamingMarkdownFile] splits the children of [tree] at [offset], so a child spanning it would end up on
     * neither side. A closed block that contains a blank line, such as a fenced code block, can span the offset
     * found by [findUnstableStartOffset]; move the offset back to where that block starts.
     */
    private fun keepNodesWhole(tree: ASTNode, offset: Int): Int =
        tree.children.firstOrNull { it.startOffset < offset && offset < it.endOffset }?.startOffset ?: offset

    /**
     * A list at the end of the text is closed only because the text ends, and the block after it can still change
     * (`2` is a paragraph until `2. ` arrives). Keep the boundary before the last list until that block has settled.
     */
    private fun keepTrailingListOpen(tree: ASTNode, offset: Int): Int {
        val blocks = tree.children.filter {
            it.type != MarkdownTokenTypes.EOL && it.type != MarkdownTokenTypes.WHITE_SPACE
        }
        val lastList = blocks.lastOrNull {
            it.type == MarkdownElementTypes.ORDERED_LIST || it.type == MarkdownElementTypes.UNORDERED_LIST
        } ?: return offset
        val following = blocks.firstOrNull { it.startOffset >= lastList.endOffset }
        return if (following != null && offset > following.endOffset) offset else minOf(offset, lastList.startOffset)
    }

    /** An indented code block can continue after trailing blank lines when more text is appended. */
    private fun keepTrailingCodeBlockOpen(tree: ASTNode, offset: Int): Int {
        val lastBlock = tree.children.lastOrNull {
            it.type != MarkdownTokenTypes.EOL && it.type != MarkdownTokenTypes.WHITE_SPACE
        } ?: return offset
        return if (lastBlock.type == MarkdownElementTypes.CODE_BLOCK) {
            minOf(offset, lastBlock.startOffset)
        } else {
            offset
        }
    }

    /**
     * Return the exclusive end of the last blank line in the string. As in the block parser, only spaces and tabs make
     * a line blank; a line holding other whitespace, such as `\r`, does not end a block.
     * This guarantees O(1) memory usage and O(n) worst-case time complexity.
     */
    private tailrec fun CharSequence.lastBlankLineEndOrNull(lineEnd: Int = lastIndexOf('\n')): Int? {
        val lastLineEnd = lastIndexOf('\n', lineEnd - 1)
        if (lastLineEnd == -1) return null
        if ((lastLineEnd + 1 until lineEnd).all { this[it] == ' ' || this[it] == '\t' }) return lineEnd + 1
        return lastBlankLineEndOrNull(lastLineEnd)
    }

    private fun doParseInline(root: IElementType, text: CharSequence, textStart: Int, textEnd: Int, baseOffset: Int = 0): ASTNode {
        val lexer = flavour.createInlinesLexer()
        // A `>` can only be a block quote marker at the start of a line. Inline content that starts in the
        // middle of a line (e.g. ATX heading content after `#`) must not have its first `>` lexed as one.
        // The GFM and SFM lexers declare the same states in the same order, so the constants match.
        val startsMidLine = textStart > 0 && text[textStart - 1] != '\n'
        lexer.start(text, textStart, textEnd, if (startsMidLine) _MarkdownLexer.AFTER_LINE_START else _MarkdownLexer.YYINITIAL)
        val tokensCache = LexerBasedTokensCache(lexer)

        val wholeRange = 0..tokensCache.filteredTokens.size
        val nodes = flavour.sequentialParserManager.runParsingSequence(
            tokensCache = tokensCache,
            rangesToParse = SequentialParserUtil.filterBlockquotes(tokensCache, wholeRange),
            cancellationToken = cancellationToken
        )

        val builder = InlineBuilder(ASTNodeBuilder(text, cancellationToken, baseOffset), tokensCache, cancellationToken)
        return builder.buildTree(nodes + listOf(SequentialParser.Node(wholeRange, root)))
    }

    private fun topLevelFallback(root: IElementType, text: CharSequence, baseOffset: Int): ASTNode {
        return CompositeASTNode(
            root, listOf(inlineFallback(MarkdownElementTypes.PARAGRAPH, 0, text.length, baseOffset))
        )
    }

    private fun inlineFallback(root: IElementType, textStart: Int, textEnd: Int, baseOffset: Int): ASTNode {
        return CompositeASTNode(
            root,
            listOf(LeafASTNode(MarkdownTokenTypes.TEXT, textStart + baseOffset, textEnd + baseOffset))
        )
    }

    private inner class InlineExpandingASTNodeBuilder(
        text: CharSequence,
        private val baseOffset: Int
    ) : ASTNodeBuilder(text, cancellationToken, baseOffset) {
        override fun createLeafNodes(type: IElementType, startOffset: Int, endOffset: Int): List<ASTNode> {
            return when (type) {
                in INLINE_CONTENT_TYPES ->
                    listOf(parseInline(type, text, startOffset, endOffset, baseOffset))
                else ->
                    super.createLeafNodes(type, startOffset, endOffset)
            }
        }
    }

    companion object {
        /**
         * The types that hold inline content only. [parse] with `parseInlines` expands each of them at once.
         */
        val INLINE_CONTENT_TYPES: Set<IElementType> = setOf(
            MarkdownElementTypes.PARAGRAPH,
            MarkdownTokenTypes.ATX_CONTENT,
            MarkdownTokenTypes.SETEXT_CONTENT,
            GFMTokenTypes.CELL
        )
    }
}

internal data class MarkdownParseResult(
    val tree: ASTNode,
    val openMarkers: List<MarkerBlock>
)

internal data class StreamingMarkdownParseResult(
    val tree: ASTNode,
    val unstableStartOffset: Int
)
