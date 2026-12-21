package org.intellij.markdown.ast

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.impl.ListCompositeNode
import org.intellij.markdown.ast.impl.ListItemCompositeNode
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.LfText

open class ASTNodeBuilder internal constructor(
    private val source: LfText,
    protected val cancellationToken: CancellationToken,
    private val baseOffset: Int
) {
    protected val text: CharSequence = source.text

    constructor(text: CharSequence, cancellationToken: CancellationToken, baseOffset: Int):
            this(LfText(text), cancellationToken, baseOffset)

    /**
     * For compatibility only.
     */
    @Deprecated("Use constructor with CancellationToken")
    constructor(text: CharSequence): this(text, CancellationToken.NonCancellable)

    /**
     * For ABI compatibility.
     */
    constructor(text: CharSequence, cancellationToken: CancellationToken): this(text, cancellationToken, 0)

    open fun createLeafNodes(type: IElementType, startOffset: Int, endOffset: Int): List<ASTNode> {
        if (type == MarkdownTokenTypes.WHITE_SPACE) {
            val result = ArrayList<ASTNode>()
            var lastEol = startOffset
            while (lastEol < endOffset) {
                cancellationToken.checkCancelled()

                val nextEol = indexOfSubSeq(text, lastEol, endOffset, '\n')
                if (nextEol == -1) {
                    break
                }

                if (nextEol > lastEol) {
                    result.add(createLeafNode(MarkdownTokenTypes.WHITE_SPACE, lastEol, nextEol))
                }
                result.add(createLeafNode(MarkdownTokenTypes.EOL, nextEol, nextEol + 1))
                lastEol = nextEol + 1
            }
            if (endOffset > lastEol) {
                result.add(createLeafNode(MarkdownTokenTypes.WHITE_SPACE, lastEol, endOffset))
            }

            return result
        }
        return listOf(createLeafNode(type, startOffset, endOffset))
    }

    private fun createLeafNode(type: IElementType, startOffset: Int, endOffset: Int): ASTNode =
        LeafASTNode(type, source.sourceOffset(startOffset) + baseOffset, source.sourceOffset(endOffset) + baseOffset)

    open fun createCompositeNode(type: IElementType, children: List<ASTNode>): CompositeASTNode {
        cancellationToken.checkCancelled()
        when (type) {
            MarkdownElementTypes.UNORDERED_LIST,
            MarkdownElementTypes.ORDERED_LIST -> {
                return ListCompositeNode(type, children)
            }
            MarkdownElementTypes.LIST_ITEM -> {
                return ListItemCompositeNode(children)
            }
            else -> {
                return CompositeASTNode(type, children)
            }
        }
    }

    companion object {
        fun indexOfSubSeq(s: CharSequence, from: Int, to: Int, c: Char): Int {
            for (i in from..to - 1) {
                if (s[i] == c) {
                    return i
                }
            }
            return -1
        }
    }
}
