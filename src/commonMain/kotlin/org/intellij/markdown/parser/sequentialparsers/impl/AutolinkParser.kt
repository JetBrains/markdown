package org.intellij.markdown.parser.sequentialparsers.impl

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.parser.sequentialparsers.RangesListBuilder
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParserUtil
import org.intellij.markdown.parser.sequentialparsers.TokensCache

class AutolinkParser(private val typesAfterLT: List<IElementType>) : SequentialParser {
    override fun parse(tokens: TokensCache, rangesToGlue: List<IntRange>): SequentialParser.ParsingResult {
        val result = SequentialParser.ParsingResultBuilder()
        val delegateIndices = RangesListBuilder()
        var iterator = tokens.RangesListIterator(rangesToGlue)
        val linkTails by lazy {
            // Brackets inside code spans are not link brackets.
            LinkTails(tokens, BacktickParser().parse(tokens, rangesToGlue).rangesToProcessFurther.flatten())
        }

        while (iterator.type != null) {
            if (iterator.type == MarkdownTokenTypes.LT && iterator.rawLookup(1).let { it != null && it in typesAfterLT }
                    && !linkTails.contains(iterator.index)) {
                val start = iterator.index
                while (iterator.type != MarkdownTokenTypes.GT && iterator.type != null) {
                    iterator = iterator.advance()
                }
                if (iterator.type == MarkdownTokenTypes.GT) {
                    result.withNode(SequentialParser.Node(start..iterator.index + 1, MarkdownElementTypes.AUTOLINK))
                }
            } else {
                delegateIndices.put(iterator.index)
            }
            iterator = iterator.advance()
        }

        return result.withFurtherProcessing(delegateIndices.get())
    }

    /**
     * The parts after the text of the inline links and images, from `](` to `)`.
     *
     * The `<...>` in `[a](<https://example.com>)` is the link destination, not an autolink.
     * Autolinks bind more tightly than the brackets of the link text, but not inside the destination
     * or the title, so a `<` there is a part of the link.
     */
    private class LinkTails(tokens: TokensCache, rangesToGlue: List<IntRange>) {
        // Sorted by start; an end is the largest end of the tails up to the same start.
        private val starts: IntArray
        private val ends: IntArray

        init {
            val scanIndex = LinkParserUtil.ScanIndex(tokens, rangesToGlue, skipImages = true)
            val tails = ArrayList<IntRange>()
            var iterator: TokensCache.Iterator = tokens.RangesListIterator(rangesToGlue)
            // The `[` of the label of a full reference image: `![a][b]`. It is not the start of a link.
            val imageLabelStarts = HashSet<Int>()
            while (iterator.type != null) {
                val isImage = iterator.rawLookup(-1) == MarkdownTokenTypes.EXCLAMATION_MARK
                if (iterator.type == MarkdownTokenTypes.LBRACKET && iterator.index !in imageLabelStarts
                        && (isImage || !scanIndex.containsLink(iterator))) {
                    val textEnd = scanIndex.matchingBracket(iterator)
                    val tail = InlineLinkParser.parseInlineLinkTail(iterator, scanIndex)
                    if (textEnd != null && tail != null) {
                        tails.add(textEnd.index..tail.iteratorPosition.index)
                    } else if (isImage && textEnd != null) {
                        val isCollapsed = textEnd.rawLookup(1) == MarkdownTokenTypes.LBRACKET
                                && textEnd.rawLookup(2) == MarkdownTokenTypes.RBRACKET
                                && LinkParserUtil.parseLinkLabel(iterator) != null
                        if (isCollapsed || ReferenceLinkParser.parseFullReferenceLinkLabel(iterator, scanIndex) != null) {
                            imageLabelStarts.add(textEnd.index + 1)
                        }
                    }
                }
                iterator = iterator.advance()
            }
            tails.sortBy { it.first }
            starts = IntArray(tails.size) { tails[it].first }
            ends = IntArray(tails.size)
            var end = -1
            for (i in tails.indices) {
                end = maxOf(end, tails[i].last)
                ends[i] = end
            }
        }

        fun contains(index: Int): Boolean {
            var low = 0
            var high = starts.size - 1
            var last = -1
            while (low <= high) {
                val mid = (low + high) / 2
                if (starts[mid] <= index) {
                    last = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return last != -1 && index <= ends[last]
        }
    }
}
