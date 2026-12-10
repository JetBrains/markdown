package org.intellij.markdown.parser.markerblocks.providers

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.MarkerProcessor
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockProvider
import org.intellij.markdown.parser.markerblocks.impl.LinkReferenceDefinitionMarkerBlock
import org.intellij.markdown.parser.sequentialparsers.SequentialParser

class LinkReferenceDefinitionProvider : MarkerBlockProvider<MarkerProcessor.StateInfo> {
    override fun createMarkerBlocks(pos: LookaheadText.Position,
                                    productionHolder: ProductionHolder,
                                    stateInfo: MarkerProcessor.StateInfo): List<MarkerBlock> {

        if (!MarkerBlockProvider.isStartOfLineWithConstraints(pos, stateInfo.currentConstraints)) {
            return emptyList()
        }

        val matchResult = matchLinkDefinition(pos.originalText, pos.offset) ?: return emptyList()
        val matchLength = matchResult.last().last - pos.offset + 1
        val endPosition = pos.nextPosition(matchLength)

        if (endPosition != null && !isEndOfLine(endPosition)) {
            return emptyList()
        }

        for ((i, range) in matchResult.withIndex()) {
            productionHolder.addProduction(listOf(SequentialParser.Node(
                    addToRangeAndWiden(range, 0), when (i) {
                0 -> MarkdownElementTypes.LINK_LABEL
                1 -> MarkdownElementTypes.LINK_DESTINATION
                2 -> MarkdownElementTypes.LINK_TITLE
                else -> throw AssertionError("There are no more than three groups in this regex")
            })))
        }

        return listOf(LinkReferenceDefinitionMarkerBlock(stateInfo.currentConstraints, productionHolder.mark(),
                pos.offset + matchLength))
    }

    override fun interruptsParagraph(pos: LookaheadText.Position, constraints: MarkdownConstraints): Boolean {
        return false
    }

    companion object {

        // Caps label/destination/title scanning so a single unterminated construct can't force
        // an unbounded scan of the rest of the line (or, for titles, the rest of the document).
        private const val MAX_LINK_PART_LENGTH = 999

        // The spec asks for at least three levels, cmark and commonmark.js allow 32
        private const val MAX_PAREN_DEPTH = 32

        fun addToRangeAndWiden(range: IntRange, t: Int): IntRange {
            return IntRange(range.first + t, range.last + t + 1)
        }

        fun isEndOfLine(pos: LookaheadText.Position): Boolean {
            return pos.offsetInCurrentLine == -1 || pos.charsToNonWhitespace() == null
        }

        fun matchLinkDefinition(text: CharSequence, startOffset: Int): List<IntRange>? {
            var offset = MarkerBlockProvider.passSmallIndent(text, startOffset)
            val linkLabel = matchLinkLabel(text, offset) ?: return null
            offset = linkLabel.last + 1
            if (offset >= text.length || text[offset] != ':')
                return null
            offset++

            offset = passOneNewline(text, offset)

            val destination = matchLinkDestination(text, offset) ?: return null
            offset = destination.last + 1
            offset = passOneNewline(text, offset)

            // A title must be separated from the destination, so `<bar>(baz)` has none.
            val title = if (offset > destination.last + 1) matchLinkTitle(text, offset) else null

            val result = ArrayList<IntRange>()
            result.add(linkLabel)
            result.add(destination)
            if (title != null) {
                offset = title.last + 1
                while (offset < text.length && isSpace(text[offset]))
                    offset++
                if (offset >= text.length || text[offset] == '\n') {
                    result.add(title)
                }
            }

            return result
        }

        fun matchLinkDestination(text: CharSequence, start: Int): IntRange? {
            if (start >= text.length)
                return null

            var offset = start
            if (text[offset] == '<') {
                offset++
                while (offset < text.length) {
                    if (offset - start > MAX_LINK_PART_LENGTH)
                        return null
                    val c = text[offset]
                    if (c == '>')
                        return IntRange(start, offset)
                    if (c == '<' || c == '>' || c == '\n')
                        return null
                    if (c == '\\' && offset + 1 < text.length && !isSpaceOrNewline(text[offset + 1]))
                        offset++

                    offset++
                }
                return null
            }
            else {
                var parenDepth = 0
                while (offset < text.length) {
                    if (offset - start > MAX_LINK_PART_LENGTH)
                        return null
                    val c = text[offset]
                    if (isSpaceOrNewline(c) || c.code <= 27)
                        break
                    if (c == '(') {
                        parenDepth++
                        if (parenDepth > MAX_PAREN_DEPTH)
                            return null
                    }
                    else if (c == ')') {
                        if (parenDepth == 0)
                            break
                        parenDepth--
                    }
                    else if (c == '\\' && offset + 1 < text.length && !isSpaceOrNewline(text[offset + 1]))
                        offset++

                    offset++
                }
                if (start == offset || parenDepth != 0)
                    return null
                else
                    return IntRange(start, offset - 1)
            }

        }

        fun matchLinkTitle(text: CharSequence, start: Int): IntRange? {
            if (start >= text.length)
                return null

            val endDelim = when (text[start]) {
                '\'' -> '\''
                '"' -> '"'
                '(' -> ')'
                else -> return null
            }

            var offset = start + 1
            var isBlank = false
            while (offset < text.length) {
                if (offset - start > MAX_LINK_PART_LENGTH)
                    return null
                val c = text[offset]
                if (c == endDelim)
                    return IntRange(start, offset)
                // A title in parentheses may contain `(` only if it is escaped
                if (c == '(' && endDelim == ')')
                    return null
                if (c == '\n') {
                    if (isBlank)
                        return null
                    else
                        isBlank = true
                }
                else if (!isSpace(c)) {
                    isBlank = false
                }

                if (c == '\\' && offset + 1 < text.length && !isSpaceOrNewline(text[offset + 1]))
                    offset++

                offset++
            }
            return null
        }

        fun matchLinkLabel(text: CharSequence, start: Int): IntRange? {
            var offset = start
            if (offset >= text.length || text[offset] != '[') {
                return null
            }
            offset++

            var seenNonWhitespace = false

            for (i in 1..MAX_LINK_PART_LENGTH) {
                if (offset >= text.length)
                    return null
                var c = text[offset]
                if (c == '[' || c == ']')
                    break
                if (c == '\\') {
                    offset++
                    if (offset >= text.length)
                        return null
                    c = text[offset]
                }
                // A link label stays in one paragraph, so a blank line ends it.
                if (isEndOfLine(text, offset, c) && isBlankLine(text, offset + 1, MAX_LINK_PART_LENGTH - i))
                    return null
                if (!c.isWhitespace()) {
                    seenNonWhitespace = true
                }
                offset++
            }
            if (!seenNonWhitespace || offset >= text.length || text[offset] != ']') {
                return null
            }
            return start..offset
        }

        private fun passOneNewline(text: CharSequence, start: Int): Int {
            var offset = start
            while (offset < text.length && isSpace(text[offset]))
                offset++
            if (offset < text.length && text[offset] == '\n') {
                offset++
                while (offset < text.length && isSpace(text[offset]))
                    offset++
            }
            return offset
        }

        private fun isEndOfLine(text: CharSequence, offset: Int, c: Char): Boolean {
            if (c == '\n')
                return true
            return c == '\r' && (offset + 1 >= text.length || text[offset + 1] != '\n')
        }

        private fun isBlankLine(text: CharSequence, start: Int, maxLength: Int): Boolean {
            val end = minOf(text.length, start + maxLength)
            var offset = start
            while (offset < end) {
                val c = text[offset]
                if (c == '\n' || c == '\r')
                    return true
                if (!isSpace(c))
                    return false
                offset++
            }
            return end == text.length
        }

        private inline fun isSpace(c: Char) = c == ' ' || c == '\t'

        private inline fun isSpaceOrNewline(c: Char) = isSpace(c) || c == '\n'
    }
}
