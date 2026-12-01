package org.intellij.markdown.flavours.goldmark

import org.intellij.markdown.ExperimentalApi
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementType
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.MarkerProcessor
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockImpl
import org.intellij.markdown.parser.markerblocks.MarkerBlockProvider
import kotlin.jvm.JvmField

/**
 * Recognizes Goldmark block attributes that occupy a complete single line.
 * An attributes line can end a paragraph only when it follows a list at the same nesting level.
 * Register this provider before the indented code and Setext heading providers.
 *
 * @param paragraphConstraints returns the enclosing constraints of the open paragraph during interruption checks.
 */
@ExperimentalApi
class GoldmarkBlockAttributesMarkerProvider(
    private val paragraphConstraints: () -> MarkdownConstraints,
) : MarkerBlockProvider<MarkerProcessor.StateInfo> {
    override fun createMarkerBlocks(
        pos: LookaheadText.Position,
        productionHolder: ProductionHolder,
        stateInfo: MarkerProcessor.StateInfo,
    ): List<MarkerBlock> {
        if (!isAttributesLine(pos, stateInfo.currentConstraints)) return emptyList()
        return listOf(AttributesMarkerBlock(stateInfo.currentConstraints, productionHolder.mark()))
    }

    override fun interruptsParagraph(pos: LookaheadText.Position, constraints: MarkdownConstraints): Boolean {
        if (!isAttributesLine(pos, constraints)) return false
        val paragraph = paragraphConstraints()
        val exitedContainer = paragraph.types.getOrNull(constraints.types.size) ?: return false
        return exitedContainer in "*-+.)" && paragraph.startsWith(constraints)
    }

    private fun isAttributesLine(pos: LookaheadText.Position, constraints: MarkdownConstraints): Boolean {
        if (!MarkerBlockProvider.isStartOfLineWithConstraints(pos, constraints)) return false
        val line = pos.currentLine
        val prefixEnd = pos.offsetInCurrentLine
        val start = prefixEnd + (pos.charsToNonWhitespace() ?: return false)
        if (line[start] != '{') return false

        val prefixColumn = visualColumn(line, prefixEnd)
        val remainingTabColumns = if (line.getOrNull(prefixEnd - 1) == '\t') {
            (prefixColumn - constraints.indent).coerceIn(0, TAB_SIZE - 1)
        } else 0
        val indent = visualColumn(line, start) - prefixColumn + remainingTabColumns
        return indent < TAB_SIZE && GoldmarkAttributesLine(line, start).matches()
    }

    private fun visualColumn(line: CharSequence, end: Int): Int {
        var column = 0
        for (index in 0 until end) {
            column += if (line[index] == '\t') TAB_SIZE - column % TAB_SIZE else 1
        }
        return column
    }

    private class AttributesMarkerBlock(
        constraints: MarkdownConstraints,
        marker: ProductionHolder.Marker,
    ) : MarkerBlockImpl(constraints, marker) {
        override fun allowsSubBlocks(): Boolean = false

        override fun isInterestingOffset(pos: LookaheadText.Position): Boolean = pos.offsetInCurrentLine == -1

        override fun calcNextInterestingOffset(pos: LookaheadText.Position): Int = pos.nextLineOrEofOffset

        override fun doProcessToken(
            pos: LookaheadText.Position,
            currentConstraints: MarkdownConstraints,
        ): MarkerBlock.ProcessingResult = MarkerBlock.ProcessingResult.DEFAULT

        override fun getDefaultAction(): MarkerBlock.ClosingAction = MarkerBlock.ClosingAction.DONE

        override fun getDefaultNodeType(): IElementType = BLOCK_ATTRIBUTES
    }

    companion object {
        private const val TAB_SIZE = 4

        @JvmField
        val BLOCK_ATTRIBUTES: IElementType = MarkdownElementType("GOLDMARK_BLOCK_ATTRIBUTES", isToken = true)
    }
}

private class GoldmarkAttributesLine(private val text: CharSequence, private var offset: Int) {
    fun matches(): Boolean {
        if (!readGroup(MAX_VALUE_DEPTH)) return false
        skipSpaces()
        return offset == text.length
    }

    private fun readAttribute(depth: Int): Boolean {
        if (consume('#') || consume('.')) {
            readWhile { it.isIdentifierPart() || it.code > 127 }
            return true
        }
        val name = readIdentifier() ?: return false
        skipSpaces()
        return consume('=') && readValue(depth, stringRequired = name == "class")
    }

    private fun readValue(depth: Int, stringRequired: Boolean = false): Boolean {
        skipSpaces()
        return when (text.getOrNull(offset)) {
            '"' -> readQuotedString()
            '{', '[' -> !stringRequired && depth > 0 && readGroup(depth - 1)
            '+', '-', in '0'..'9' -> !stringRequired && readNumber()
            else -> {
                val value = readIdentifier() ?: return false
                !stringRequired || value !in NON_STRING_VALUES
            }
        }
    }

    private fun readGroup(depth: Int): Boolean {
        val isAttributeGroup = text[offset++] == '{'
        val closing = if (isAttributeGroup) '}' else ']'
        if (consume(closing)) return true
        skipSpaces()
        while (if (isAttributeGroup) readAttribute(depth) else readValue(depth)) {
            skipSpaces()
            if (consume(closing)) return true
            if (consume(',')) {
                skipSpaces()
                if (isAttributeGroup && consume(closing)) return true
            }
        }
        return false
    }

    private fun readQuotedString(): Boolean {
        offset++
        while (offset < text.length) {
            when (text[offset++]) {
                '"' -> return true
                '\\' -> offset++
            }
        }
        return false
    }

    private fun readNumber(): Boolean {
        val start = offset
        if (!consume('+')) consume('-')
        if (!readDigits()) return false
        if (consume('.')) readDigits()
        if (consume('e') || consume('E')) {
            if (!consume('+')) consume('-')
            if (!readDigits()) return false
        }
        return text.substring(start, offset).toDoubleOrNull()?.isFinite() == true
    }

    private fun readDigits(): Boolean = readWhile { it in '0'..'9' }

    private fun readIdentifier(): String? {
        val first = text.getOrNull(offset) ?: return null
        if (!first.isIdentifierStart()) return null
        val start = offset++
        readWhile { it.isIdentifierPart() }
        return text.substring(start, offset)
    }

    private fun Char.isIdentifierStart(): Boolean = this in 'A'..'Z' || this in 'a'..'z' || this == '_' || this == ':'

    private fun Char.isIdentifierPart(): Boolean = isIdentifierStart() || this in '0'..'9' || this == '.' || this == '-'

    private fun consume(char: Char): Boolean {
        if (text.getOrNull(offset) != char) return false
        offset++
        return true
    }

    private fun skipSpaces() {
        readWhile { it == ' ' || it == '\t' }
    }

    private inline fun readWhile(matches: (Char) -> Boolean): Boolean {
        val start = offset
        while (offset < text.length && matches(text[offset])) offset++
        return offset > start
    }

    companion object {
        private const val MAX_VALUE_DEPTH = 64
        private val NON_STRING_VALUES = setOf("true", "false", "null")
    }
}
