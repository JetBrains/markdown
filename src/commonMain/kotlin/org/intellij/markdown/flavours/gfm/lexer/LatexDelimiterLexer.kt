package org.intellij.markdown.flavours.gfm.lexer

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementType
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.lexer.GeneratedLexer
import org.intellij.markdown.lexer.MarkdownLexer
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.sequentialparsers.LexerBasedTokensCache
import org.intellij.markdown.parser.sequentialparsers.SequentialParserManager
import org.intellij.markdown.parser.sequentialparsers.SequentialParserUtil

internal class LatexDelimiterLexer(
    private val lexer: _GFMLexer,
    private val parsers: SequentialParserManager? = null,
) : GeneratedLexer by lexer {
    private var source: CharSequence = ""
    private var rangeStart = 0
    private var initialLexerState = 0
    private var limit = 0
    private var acceptedClosers: Set<Int>? = null
    override var tokenStart = 0
        private set
    override var tokenEnd = 0
        private set

    override fun reset(buffer: CharSequence, start: Int, end: Int, initialState: Int) {
        source = buffer
        limit = end
        tokenEnd = start
        rangeStart = start
        initialLexerState = initialState
        acceptedClosers = null
        lexer.reset(buffer, start, end, initialState)
    }

    private fun findMathClosers(parsers: SequentialParserManager, start: Int, state: Int): Set<Int> {
        // Expose candidate closers to the same parsers that exclude code spans and links.
        val probe = MarkdownLexer(LatexDelimiterLexer(_GFMLexer()))
        probe.start(source, start, limit, state)
        val tokens = LexerBasedTokensCache(probe)
        val ranges = SequentialParserUtil.filterBlockquotes(tokens, 0..tokens.filteredTokens.size)
        val nodes = parsers.runParsingSequence(tokens, ranges, CancellationToken.NonCancellable)
        return nodes.mapNotNullTo(mutableSetOf()) { node ->
            when (node.type) {
                GFMElementTypes.INLINE_MATH, GFMElementTypes.BLOCK_MATH ->
                    tokens.filteredTokens[node.range.last - 1].tokenStart
                else -> null
            }
        }
    }

    override fun advance(): IElementType? {
        tokenStart = tokenEnd
        if (tokenStart < lexer.tokenEnd) {
            // Drain the remainder of this URL once, including adjacent equations.
            val delimiter = delimiterAt(tokenStart)
            if (delimiter == null) {
                tokenEnd = nextDelimiter(tokenStart, closingOnly = false)
                return MarkdownTokenTypes.TEXT
            }
            if (tokenStart + 1 < lexer.tokenEnd) {
                tokenEnd += 2
                // Resume normal GFM lexing for markup following a confirmed equation.
                if (parsers != null && delimiter in CLOSERS && tokenEnd < lexer.tokenEnd) {
                    lexer.yypushback(lexer.tokenEnd - tokenEnd)
                }
                return delimiter
            }
            // GFM trimmed the punctuation. Re-lex just the final backslash with it.
            lexer.yypushback(1)
        }

        val type = lexer.advance()
        tokenStart = lexer.tokenStart
        tokenEnd = lexer.tokenEnd
        if (type == MarkdownTokenTypes.TEXT && lexer.yylength() == 2) {
            return delimiterAt(tokenStart) ?: type
        }
        if (type == GFMTokenTypes.GFM_AUTOLINK) {
            tokenEnd = nextDelimiter(tokenStart, closingOnly = true)
        }
        return type
    }

    private fun nextDelimiter(start: Int, closingOnly: Boolean): Int {
        var i = start
        while (i < lexer.tokenEnd && i + 1 < limit) {
            if (source[i] != '\\') {
                i++
                continue
            }
            val delimiter = delimiterAt(i)
            if (!closingOnly && delimiter != null) return i
            if (delimiter in CLOSERS) {
                if (parsers != null && acceptedClosers == null) {
                    acceptedClosers = findMathClosers(parsers, rangeStart, initialLexerState)
                }
                if (acceptedClosers?.contains(i) != false) return i
            }
            i += 2
        }
        return lexer.tokenEnd
    }

    private fun delimiterAt(index: Int): IElementType? {
        if (source[index] != '\\' || index + 1 >= limit) return null
        return when (source[index + 1]) {
            '(' -> INLINE_OPEN
            ')' -> INLINE_CLOSE
            '[' -> BLOCK_OPEN
            ']' -> BLOCK_CLOSE
            else -> null
        }
    }

    companion object {
        val INLINE_OPEN = MarkdownElementType("\\(", true)
        val INLINE_CLOSE = MarkdownElementType("\\)", true)
        val BLOCK_OPEN = MarkdownElementType("\\[", true)
        val BLOCK_CLOSE = MarkdownElementType("\\]", true)
        private val CLOSERS = setOf<IElementType?>(INLINE_CLOSE, BLOCK_CLOSE)
    }
}
