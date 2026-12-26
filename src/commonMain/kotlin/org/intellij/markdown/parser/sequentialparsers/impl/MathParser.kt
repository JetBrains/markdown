package org.intellij.markdown.parser.sequentialparsers.impl

import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.flavours.gfm.lexer.LatexDelimiterLexer
import org.intellij.markdown.html.isPunctuation
import org.intellij.markdown.html.isWhitespace
import org.intellij.markdown.parser.sequentialparsers.RangesListBuilder
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.TokensCache

class MathParser : SequentialParser {
    override fun parse(tokens: TokensCache, rangesToGlue: List<IntRange>): SequentialParser.ParsingResult {
        val result = SequentialParser.ParsingResultBuilder()
        val delegateIndices = RangesListBuilder()
        var iterator = tokens.RangesListIterator(rangesToGlue)

        while (iterator.type != null && !iterator.isPotentialOpener()) {
            delegateIndices.put(iterator.index)
            iterator = iterator.advance()
        }
        if (iterator.type == null) return result.withFurtherProcessing(delegateIndices.get())

        var linkRangeIndex = 0
        var skipUntil = -1
        val ranges = collectLinkRanges(tokens, rangesToGlue)
        val nextClosers = collectNextClosingIndices(tokens, rangesToGlue, ranges)

        while (iterator.type != null) {
            if (iterator.index <= skipUntil) {
                iterator = iterator.advance()
                continue
            }

            val endIndex = if (iterator.type == GFMTokenTypes.DOLLAR && !canOpenMath(iterator)) {
                findProtectedMathEnd(tokens, iterator)
            } else {
                nextClosers[iterator.index]
            }
            if (endIndex != -1) {
                while (linkRangeIndex < ranges.size && iterator.index > ranges[linkRangeIndex].last) {
                    linkRangeIndex++
                }

                val isInsideLink = linkRangeIndex < ranges.size && iterator.index >= ranges[linkRangeIndex].first
                if (!isInsideLink) {
                    if (iterator.type == LatexDelimiterLexer.INLINE_OPEN || iterator.length == 1) {
                        result.withNode(SequentialParser.Node(iterator.index..endIndex + 1, GFMElementTypes.INLINE_MATH))
                    } else {
                        result.withNode(SequentialParser.Node(iterator.index..endIndex + 1, GFMElementTypes.BLOCK_MATH))
                    }
                    skipUntil = endIndex
                    iterator = iterator.advance()
                    continue
                }
            }
            delegateIndices.put(iterator.index)
            iterator = iterator.advance()
        }

        return result.withFurtherProcessing(delegateIndices.get())
    }

    private fun TokensCache.Iterator.isPotentialOpener(): Boolean {
        return when (type) {
            GFMTokenTypes.DOLLAR, LatexDelimiterLexer.INLINE_OPEN, LatexDelimiterLexer.BLOCK_OPEN -> true
            else -> false
        }
    }

    private fun findProtectedMathEnd(tokens: TokensCache, iterator: TokensCache.RangesListIterator): Int {
        if (iterator.length != 1 || !isPunctuation(iterator.charLookup(-1)) || iterator.charLookup(1) != '`') {
            return -1
        }

        val end = iterator.advance()
        if (end.type != GFMTokenTypes.DOLLAR || end.length != 1 || end.charLookup(-1) != '`' || !canCloseMath(end)) {
            return -1
        }

        // The gap left by the backtick parser can contain multiple code spans
        val gap = tokens.RangesListIterator(listOf(iterator.index + 1 until end.index))
        val closingBackticks = BacktickParser.findClosingBackticks(gap)
        return if (closingBackticks?.index == end.index - 1) end.index else -1
    }

    private fun collectNextClosingIndices(
        tokens: TokensCache,
        rangesToGlue: List<IntRange>,
        linkRanges: List<IntRange>,
    ): IntArray {
        val result = IntArray(tokens.filteredTokens.size) { -1 }
        val nextClosingByLength = HashMap<Int, Int>()
        var nextInlineClose = -1
        var nextBlockClose = -1
        var linkRangeIndex = linkRanges.lastIndex

        for (range in rangesToGlue.asReversed()) {
            for (index in range.last downTo range.first) {
                val iterator = tokens.Iterator(index)

                while (linkRangeIndex >= 0 && index < linkRanges[linkRangeIndex].first) {
                    linkRangeIndex--
                }
                val isInsideLink = linkRangeIndex >= 0 && index <= linkRanges[linkRangeIndex].last

                if (isInsideLink) continue
                when (iterator.type) {
                    LatexDelimiterLexer.INLINE_OPEN -> result[index] = nextInlineClose
                    LatexDelimiterLexer.BLOCK_OPEN -> result[index] = nextBlockClose
                    LatexDelimiterLexer.INLINE_CLOSE -> nextInlineClose = index
                    LatexDelimiterLexer.BLOCK_CLOSE -> nextBlockClose = index
                    GFMTokenTypes.DOLLAR -> {
                        result[index] = nextClosingByLength[iterator.length] ?: -1
                        if (canCloseMath(iterator)) nextClosingByLength[iterator.length] = index
                    }
                }
            }
        }
        return result
    }

    private fun canOpenMath(iterator: TokensCache.Iterator): Boolean {
        val previous = iterator.charLookup(-1)
        if (previous.isWordCharacter() || isPunctuation(previous)) {
            return false
        }
        return iterator.isBlockDelimiter() || !isWhitespace(iterator.charLookup(1))
    }

    private fun canCloseMath(iterator: TokensCache.Iterator): Boolean {
        if (iterator.charLookup(1).isWordCharacter()) {
            return false
        }
        return iterator.isBlockDelimiter() || !isWhitespace(iterator.charLookup(-1))
    }

    /**
     * A `$$` delimiter starts a block, not a flanking run.
     * GFM permits a space or a new line inside `$$ ... $$`, so a block delimiter
     * does not check the adjacent character for a white space.
     */
    private fun TokensCache.Iterator.isBlockDelimiter(): Boolean {
        return length > 1
    }

    private fun collectLinkRanges(tokens: TokensCache, rangesToGlue: List<IntRange>): List<IntRange> {
        val result = ArrayList<IntRange>()
        val scanIndex by lazy { LinkParserUtil.ScanIndex(tokens, rangesToGlue) }
        var iterator: TokensCache.Iterator = tokens.RangesListIterator(rangesToGlue)

        while (iterator.type != null) {
            if (iterator.type == MarkdownTokenTypes.LBRACKET) {
                val link = InlineLinkParser.parseInlineLink(iterator, scanIndex = scanIndex)
                        ?: ReferenceLinkParser.parseReferenceLink(iterator, scanIndex)
                if (link != null) {
                    result.add(iterator.index..link.iteratorPosition.index)
                    iterator = link.iteratorPosition.advance()
                    continue
                }
            }
            iterator = iterator.advance()
        }
        return result
    }

    private fun Char.isWordCharacter(): Boolean {
        return isLetterOrDigit() || this == '_'
    }
}
