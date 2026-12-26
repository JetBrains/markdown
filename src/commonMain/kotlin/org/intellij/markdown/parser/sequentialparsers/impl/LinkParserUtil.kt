package org.intellij.markdown.parser.sequentialparsers.impl

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.parser.sequentialparsers.*

class LinkParserUtil {
    /**
     * Where the link parts starting at the tokens of [rangesToGlue] end, each kind of part found in one pass.
     *
     * Every `[` is a link candidate, and a failed one used to scan its text, destination, and title
     * up to their ends only to throw the result away, so text full of such candidates made inline
     * parsing quadratic (IJPL-96392). Given this index, the scans look the ends up instead.
     * It must be used only with iterators over the same [rangesToGlue].
     * With [skipImages], a `[` right after `!` is not counted as a link start by [containsLink],
     * for use before images are parsed, since a link may contain an image.
     */
    class ScanIndex(tokens: TokensCache, rangesToGlue: List<IntRange>, private val skipImages: Boolean = false) {
        private val iterators = ArrayList<TokensCache.Iterator>().apply {
            var iterator: TokensCache.Iterator = tokens.RangesListIterator(rangesToGlue)
            while (iterator.type != null) {
                add(iterator)
                iterator = iterator.advance()
            }
        }
        private var hasNestedBrackets = false
        private val matchingBracket = matchPairs(MarkdownTokenTypes.LBRACKET, MarkdownTokenTypes.RBRACKET)

        // Mirrors the loop of parseLinkDestination without braces: destinationEnd[i] is where
        // the loop entered at i with zero depth stops, or -1 if the parentheses are unbalanced there.
        private val destinationEnd by lazy {
            val matchingParen = matchPairs(MarkdownTokenTypes.LPAREN, MarkdownTokenTypes.RPAREN)
            val result = IntArray(iterators.size)
            var wordEnd = -1
            for (i in iterators.lastIndex downTo 0) {
                val token = iterators[i]
                val next = token.rawLookup(1)
                val isWordEnd = SequentialParserUtil.isWhitespace(token, 1) || next == null
                if (isWordEnd) {
                    wordEnd = i
                }
                val closingParen = matchingParen[i]
                result[i] = when {
                    token.type == MarkdownTokenTypes.LPAREN ->
                        if (closingParen != -1 && closingParen <= wordEnd) result[closingParen] else -1
                    isWordEnd || next == MarkdownTokenTypes.RPAREN -> i
                    else -> result[i + 1]
                }
            }
            result
        }

        // For a token type that closes a `<...>` destination or a title, or that may not appear in a title,
        // the first position of such a token from each position on, or -1.
        private val nextOfType = listOf(
            MarkdownTokenTypes.GT,
            MarkdownTokenTypes.LPAREN,
            MarkdownTokenTypes.RPAREN,
            MarkdownTokenTypes.SINGLE_QUOTE,
            MarkdownTokenTypes.DOUBLE_QUOTE,
        ).associateWith { lazy { nextPositions(it) } }

        // The token indices, in order, of the `[` that start an inline or a full reference link, whatever their text contains.
        private val linkStarts by lazy {
            val result = ArrayList<Int>()
            for (iterator in iterators) {
                if (iterator.type == MarkdownTokenTypes.LBRACKET
                        && !(skipImages && iterator.rawLookup(-1) == MarkdownTokenTypes.EXCLAMATION_MARK)
                        && (InlineLinkParser.parseInlineLinkTail(iterator, this) != null
                                || ReferenceLinkParser.parseFullReferenceLinkLabel(iterator, this) != null)) {
                    result.add(iterator.index)
                }
            }
            result
        }

        private fun matchPairs(open: IElementType, close: IElementType): IntArray {
            val result = IntArray(iterators.size) { -1 }
            val stack = ArrayDeque<Int>()
            for (i in iterators.indices) {
                when (iterators[i].type) {
                    open -> {
                        if (open == MarkdownTokenTypes.LBRACKET && stack.isNotEmpty()) {
                            hasNestedBrackets = true
                        }
                        stack.addLast(i)
                    }
                    close -> if (stack.isNotEmpty()) result[stack.removeLast()] = i
                }
            }
            return result
        }

        private fun nextPositions(type: IElementType): IntArray {
            val result = IntArray(iterators.size)
            var next = -1
            for (i in iterators.lastIndex downTo 0) {
                if (iterators[i].type == type) {
                    next = i
                }
                result[i] = next
            }
            return result
        }

        private fun find(iterator: TokensCache.Iterator, positions: IntArray, offset: Int = 0): TokensCache.Iterator? {
            val i = iterators.binarySearch { it.index.compareTo(iterator.index) }
            if (i < 0) {
                return null
            }
            return iterators.getOrNull(positions.getOrElse(i + offset) { -1 })
        }

        /** The `]` matching the `[` at [iterator], as found by [parseLinkText]. */
        internal fun matchingBracket(iterator: TokensCache.Iterator) = find(iterator, matchingBracket)

        /**
         * Whether the text of the link starting at [iterator] contains the start of another link.
         * Links may not contain other links, so of nested candidates only the innermost one is a link.
         */
        internal fun containsLink(iterator: TokensCache.Iterator): Boolean {
            if (!hasNestedBrackets) return false
            val textEnd = matchingBracket(iterator) ?: return false
            val found = linkStarts.binarySearch(iterator.index)
            val next = if (found >= 0) found + 1 else -found - 1
            return next < linkStarts.size && linkStarts[next] < textEnd.index
        }

        internal fun destinationEnd(iterator: TokensCache.Iterator) = find(iterator, destinationEnd)

        /** The first token of [type] after [iterator]; [type] closes a `<...>` destination or a title, or is `(`. */
        internal fun nextAfter(iterator: TokensCache.Iterator, type: IElementType) =
            find(iterator, nextOfType.getValue(type).value, offset = 1)
    }

    companion object {
        fun parseLinkDestination(iterator: TokensCache.Iterator, scanIndex: ScanIndex? = null): LocalParsingResult? {
            var it = iterator
            if (it.type == MarkdownTokenTypes.EOL || it.type == MarkdownTokenTypes.RPAREN) {
                return null
            }

            // `<foo` and `bar>` on two lines make one HTML tag token, but they cannot be a destination in angle brackets.
            if (it.type == MarkdownTokenTypes.HTML_TAG && it.containsLineEnding) {
                return null
            }

            val startIndex = it.index
            val withBraces = it.type == MarkdownTokenTypes.LT
            if (scanIndex != null) {
                it = (if (withBraces) scanIndex.nextAfter(it, MarkdownTokenTypes.GT) else scanIndex.destinationEnd(it))
                    ?: return null
                return LocalParsingResult(it,
                        listOf(SequentialParser.Node(startIndex..it.index + 1, MarkdownElementTypes.LINK_DESTINATION)))
            }
            if (withBraces) {
                it = it.advance()
            }

            var openParenthesesDepth = 0
            while (it.type != null) {
                if (withBraces && it.type == MarkdownTokenTypes.GT) {
                    break
                } else if (!withBraces) {
                    if (it.type == MarkdownTokenTypes.LPAREN) {
                        openParenthesesDepth++
                    }

                    val next = it.rawLookup(1)
                    if (SequentialParserUtil.isWhitespace(it, 1) || next == null) {
                        break
                    } else if (next == MarkdownTokenTypes.RPAREN) {
                        if (openParenthesesDepth == 0) {
                            break
                        }
                        openParenthesesDepth--
                    }
                }

                it = it.advance()
            }

            if (it.type != null && openParenthesesDepth == 0) {
                return LocalParsingResult(it, 
                        listOf(SequentialParser.Node(startIndex..it.index + 1, MarkdownElementTypes.LINK_DESTINATION)))
            }
            return null
        }

        fun parseLinkLabel(iterator: TokensCache.Iterator): LocalParsingResult? {
            var it = iterator

            if (it.type != MarkdownTokenTypes.LBRACKET) {
                return null
            }

            val startIndex = it.index

            val delegate = RangesListBuilder()

            it = it.advance()
            while (it.type != MarkdownTokenTypes.RBRACKET && it.type != null) {
                delegate.put(it.index)
                if (it.type == MarkdownTokenTypes.LBRACKET) {
                    break
                }
                it = it.advance()
            }

            if (it.type == MarkdownTokenTypes.RBRACKET) {
                val endIndex = it.index
                if (endIndex == startIndex + 1) {
                    return null
                }

                return LocalParsingResult(it,
                        listOf(SequentialParser.Node(startIndex..endIndex + 1, MarkdownElementTypes.LINK_LABEL)),
                        delegate.get())
            }
            return null
        }

        fun parseLinkText(iterator: TokensCache.Iterator): LocalParsingResult? {
            var it = iterator

            if (it.type != MarkdownTokenTypes.LBRACKET) {
                return null
            }

            val startIndex = it.index
            val delegate = RangesListBuilder()

            var bracketDepth = 1

            it = it.advance()
            while (it.type != null) {
                if (it.type == MarkdownTokenTypes.RBRACKET) {
                    if (--bracketDepth == 0) {
                        break
                    }
                }

                delegate.put(it.index)
                if (it.type == MarkdownTokenTypes.LBRACKET) {
                    bracketDepth++
                }
                it = it.advance()
            }

            if (it.type == MarkdownTokenTypes.RBRACKET) {
                return LocalParsingResult(it,
                        listOf(SequentialParser.Node(startIndex..it.index + 1, MarkdownElementTypes.LINK_TEXT)),
                        delegate.get())
            }
            return null
        }

        fun buildBracketStarts(
            tokens: TokensCache,
            rangesToGlue: List<IntRange>,
            closeFilter: (TokensCache.Iterator) -> Boolean = { true }
        ): Set<Int> {
            val result = HashSet<Int>()
            val stack = ArrayDeque<Int>()
            var it = tokens.RangesListIterator(rangesToGlue)
            while (it.type != null) {
                when (it.type) {
                    MarkdownTokenTypes.LBRACKET -> stack.addLast(it.index)
                    MarkdownTokenTypes.RBRACKET -> if (stack.isNotEmpty()) {
                        val openIdx = stack.removeLast()
                        if (closeFilter(it)) result.add(openIdx)
                    }
                }
                it = it.advance()
            }
            return result
        }

        fun parseLinkTitle(iterator: TokensCache.Iterator, scanIndex: ScanIndex? = null): LocalParsingResult? {
            var it = iterator
            if (it.type == MarkdownTokenTypes.EOL) {
                return null
            }

            val startIndex = it.index
            val closingType = when (it.type) {
                MarkdownTokenTypes.SINGLE_QUOTE -> MarkdownTokenTypes.SINGLE_QUOTE
                MarkdownTokenTypes.DOUBLE_QUOTE -> MarkdownTokenTypes.DOUBLE_QUOTE
                MarkdownTokenTypes.LPAREN -> MarkdownTokenTypes.RPAREN
                else -> return null
            }

            // A title in parentheses may contain `(` only if it is escaped, and an escaped one is lexed as text.
            if (scanIndex != null) {
                it = scanIndex.nextAfter(it, closingType) ?: return null
                if (closingType == MarkdownTokenTypes.RPAREN) {
                    val nestedOpening = scanIndex.nextAfter(iterator, MarkdownTokenTypes.LPAREN)
                    if (nestedOpening != null && nestedOpening.index < it.index) {
                        return null
                    }
                }
            } else {
                it = it.advance()
                while (it.type != null && it.type != closingType) {
                    if (closingType == MarkdownTokenTypes.RPAREN && it.type == MarkdownTokenTypes.LPAREN) {
                        return null
                    }
                    it = it.advance()
                }
            }

            if (it.type != null) {
                return LocalParsingResult(it, 
                        listOf(SequentialParser.Node(startIndex..it.index + 1, MarkdownElementTypes.LINK_TITLE)))
            }
            return null
        }
    }
}
