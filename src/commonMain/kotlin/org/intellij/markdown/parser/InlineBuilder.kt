package org.intellij.markdown.parser

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.ASTNodeBuilder
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.html.entities.EntityConverter
import org.intellij.markdown.lexer.Compat.assert
import org.intellij.markdown.parser.sequentialparsers.TokensCache

class InlineBuilder(
    nodeBuilder: ASTNodeBuilder,
    private val tokensCache: TokensCache,
    cancellationToken: CancellationToken
): TreeBuilder(nodeBuilder, cancellationToken) {
    @Deprecated("Use constructor with CancellationToken")
    constructor(nodeBuilder: ASTNodeBuilder, tokensCache: TokensCache): this(nodeBuilder, tokensCache, CancellationToken.NonCancellable)

    internal var splitHtmlEntities = false

    private var currentTokenPosition = -1
    private var linkDestinationDepth = 0

    override fun flushEverythingBeforeEvent(event: MyEvent, currentNodeChildren: MutableList<MyASTNodeWrapper>?) {
        if (currentTokenPosition == -1) {
            currentTokenPosition = event.position
        }

        while (currentTokenPosition < event.position) {
            flushOneTokenToTree(tokensCache, currentNodeChildren, currentTokenPosition)
            currentTokenPosition++
        }

        if (event.info.type == MarkdownElementTypes.LINK_DESTINATION) {
            if (event.isStart()) {
                linkDestinationDepth++
            } else if (!event.isEmpty()) {
                linkDestinationDepth--
            }
        }
    }

    private fun flushOneTokenToTree(tokensCache: TokensCache, currentNodeChildren: MutableList<MyASTNodeWrapper>?, currentTokenPosition: Int) {
        val iterator = tokensCache.Iterator(currentTokenPosition)
        assert(iterator.type != null)
        val tokenType = iterator.type!!
        val type = if (isLinkDestinationToken() && tokenType in DESTINATION_TEXT_TOKENS) {
            MarkdownTokenTypes.TEXT
        } else {
            tokenType
        }
        if (isLinkDestinationToken() && type == MarkdownTokenTypes.TEXT && currentNodeChildren != null) {
            val last = currentNodeChildren.lastOrNull()
            // A destination is plain text, so remapped tokens should not break it into
            // several TEXT leaves: merge them with the adjacent TEXT tokens (see IJPL-172056)
            if (last != null &&
                last.astNode.type == MarkdownTokenTypes.TEXT &&
                last.endTokenIndex == iterator.index &&
                tokensCache.Iterator(last.endTokenIndex - 1).end == iterator.start) {
                val mergedStart = tokensCache.Iterator(last.startTokenIndex).start
                val merged = nodeBuilder.createLeafNodes(MarkdownTokenTypes.TEXT, mergedStart, iterator.end).single()
                currentNodeChildren[currentNodeChildren.size - 1] =
                    MyASTNodeWrapper(merged, last.startTokenIndex, iterator.index + 1)
                return
            }
        }
        val nodes = nodeBuilder.createLeafNodes(type, iterator.start, iterator.end)
        for (node in nodes) {
            currentNodeChildren?.add(MyASTNodeWrapper(node, iterator.index, iterator.index + 1))
        }
    }

    override fun createASTNodeOnClosingEvent(event: MyEvent, currentNodeChildren: List<MyASTNodeWrapper>, isTopmostNode: Boolean): MyASTNodeWrapper {
        val newNode: ASTNode

        val type = event.info.type
        val startTokenId = event.info.range.first
        val endTokenId = event.info.range.last

        val splitEntities = splitHtmlEntities && type !in LITERAL_TYPES
        val childrenWithWhitespaces = ArrayList<ASTNode>(currentNodeChildren.size)

        if (isTopmostNode) {
            // Set exitOffset to an unreachable offset pointing to the left.
            // This way we ensure that all raw tokens before are included into the current node.
            addRawTokens(tokensCache, childrenWithWhitespaces, startTokenId, -1, -1)
        }
        for (index in 1 until currentNodeChildren.size) {
            val prev = currentNodeChildren[index - 1]
            val next = currentNodeChildren[index]

            addChild(childrenWithWhitespaces, prev, splitEntities)

            addRawTokens(tokensCache, childrenWithWhitespaces, prev.endTokenIndex - 1, +1, tokensCache.Iterator(next.startTokenIndex).start)
        }
        if (currentNodeChildren.isNotEmpty()) {
            addChild(childrenWithWhitespaces, currentNodeChildren.last(), splitEntities)
        }
        if (isTopmostNode) {
            addRawTokens(tokensCache, childrenWithWhitespaces, endTokenId - 1, +1, tokensCache.Iterator(endTokenId).start)
        }

        newNode = nodeBuilder.createCompositeNode(type, childrenWithWhitespaces)
        return MyASTNodeWrapper(newNode, startTokenId, endTokenId)
    }

    // Split only after inline parsing so entity boundaries cannot change delimiter or link parsing.
    private fun addChild(children: MutableList<ASTNode>, child: MyASTNodeWrapper, splitEntities: Boolean) {
        if (!splitEntities || child.astNode.type != MarkdownTokenTypes.TEXT) {
            children.add(child.astNode)
            return
        }

        val token = tokensCache.filteredTokens[child.startTokenIndex]
        val text = tokensCache.originalText
        val start = token.tokenStart
        val end = token.tokenEnd
        var cursor = start
        var ampersand = -1
        var escaped = false
        for (index in start until end) {
            if ((index - start + 1) % 1024 == 0) cancellationToken.checkCancelled()
            val char = text[index]
            if (char == '&') {
                ampersand = if (escaped) -1 else index
            } else if (char == ';' && ampersand >= 0) {
                val entityStart = ampersand
                ampersand = -1
                if (EntityConverter.isEntityReference(text, entityStart, index + 1)) {
                    if (cursor < entityStart) {
                        children.addAll(nodeBuilder.createLeafNodes(MarkdownTokenTypes.TEXT, cursor, entityStart))
                    }
                    cursor = index + 1
                    children.addAll(nodeBuilder.createLeafNodes(GFMTokenTypes.HTML_ENTITY, entityStart, cursor))
                }
            }
            escaped = char == '\\' && !escaped
        }
        if (cursor == start) {
            children.add(child.astNode)
        } else if (cursor < end) {
            children.addAll(nodeBuilder.createLeafNodes(MarkdownTokenTypes.TEXT, cursor, end))
        }
    }

    private fun isLinkDestinationToken(): Boolean {
        return linkDestinationDepth > 0
    }

    private fun addRawTokens(tokensCache: TokensCache, childrenWithWhitespaces: MutableList<ASTNode>, from: Int, dx: Int, exitOffset: Int) {
        val iterator = tokensCache.Iterator(from)
        var rawIdx = 0
        while (iterator.rawLookup(rawIdx + dx) != null && iterator.rawStart(rawIdx + dx) != exitOffset) {
            rawIdx += dx
        }
        while (rawIdx != 0) {
            val rawType = iterator.rawLookup(rawIdx)!!
            childrenWithWhitespaces.addAll(nodeBuilder.createLeafNodes(rawType, iterator.rawStart(rawIdx), iterator.rawStart(rawIdx + 1)))
            rawIdx -= dx
        }
    }

    companion object {
        private val LITERAL_TYPES = setOf(
            MarkdownElementTypes.CODE_SPAN, MarkdownElementTypes.AUTOLINK, MarkdownElementTypes.LINK_DESTINATION,
            GFMElementTypes.INLINE_MATH, GFMElementTypes.BLOCK_MATH
        )

        // These tokens carry no markup inside a link destination, since it is plain text there.
        // They are remapped to TEXT and glued to the surrounding text
        private val DESTINATION_TEXT_TOKENS = setOf(
            MarkdownTokenTypes.EMPH,
            MarkdownTokenTypes.BACKTICK,
            GFMTokenTypes.TILDE,
            GFMTokenTypes.DOLLAR
        )
    }
}
