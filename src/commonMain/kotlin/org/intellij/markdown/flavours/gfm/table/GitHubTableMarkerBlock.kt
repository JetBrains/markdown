package org.intellij.markdown.flavours.gfm.table

import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.constraints.applyToNextLineAndAddModifiers
import org.intellij.markdown.parser.constraints.eatItselfFromString
import org.intellij.markdown.parser.constraints.extendsPrev
import org.intellij.markdown.parser.constraints.getCharsEaten
import org.intellij.markdown.parser.markerblocks.MarkdownParserUtil
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockImpl
import org.intellij.markdown.parser.sequentialparsers.SequentialParser

class GitHubTableMarkerBlock internal constructor(
    pos: LookaheadText.Position,
    constraints: MarkdownConstraints,
    private val productionHolder: ProductionHolder,
    private val tableColumnsNumber: Int,
    private val startsNewBlock: (LookaheadText.Position, MarkdownConstraints) -> Boolean
) : MarkerBlockImpl(constraints, productionHolder.mark()) {
    constructor(pos: LookaheadText.Position, constraints: MarkdownConstraints,
                productionHolder: ProductionHolder, tableColumnsNumber: Int)
            : this(pos, constraints, productionHolder, tableColumnsNumber, { _, _ -> true })

    var currentLine = 0

    init {
        productionHolder.addNode(pos.offset..pos.nextLineOrEofOffset, GFMElementTypes.HEADER)
        productionHolder.addProduction(fillCells(pos))
    }

    override fun doProcessToken(pos: LookaheadText.Position, currentConstraints: MarkdownConstraints): MarkerBlock.ProcessingResult {
        currentLine++
        val lineConstraints = constraints.applyToNextLine(pos)
        if (!lineConstraints.extendsPrev(constraints)) {
            return MarkerBlock.ProcessingResult.DEFAULT
        }
        // That means it's table header separator line
        if (currentLine == 1) {
            val line = lineConstraints.eatItselfFromString(pos.currentLine)
            val separatorStart = pos.offset + 1 + lineConstraints.getCharsEaten(pos.currentLine) +
                                 GitHubTableMarkerProvider.passWhiteSpaces(line, 0)
            productionHolder.addNode(separatorStart..pos.nextLineOrEofOffset, GFMTokenTypes.TABLE_SEPARATOR)
            return MarkerBlock.ProcessingResult.CANCEL
        }

        if (!pos.currentLine.contains('|')) {
            if (!isSingleCellRow(pos, lineConstraints)) return MarkerBlock.ProcessingResult.DEFAULT

            // TreeBuilder nests the first node inside the second when their ranges coincide.
            val start = pos.offset + 1 + lineConstraints.getCharsEaten(pos.currentLine)
            val range = start..pos.nextLineOrEofOffset
            productionHolder.addNode(range, GFMTokenTypes.CELL)
            productionHolder.addNode(range, GFMElementTypes.ROW)
            return MarkerBlock.ProcessingResult.CANCEL
        }
        val cellsAndSeps = fillCells(pos, lineConstraints)
        if (cellsAndSeps.isEmpty()) {
            return MarkerBlock.ProcessingResult.DEFAULT
        }
        val rowRange = cellsAndSeps.first().range.first..cellsAndSeps.last().range.last
        productionHolder.addNode(rowRange, GFMElementTypes.ROW)
        productionHolder.addProduction(cellsAndSeps)
        return MarkerBlock.ProcessingResult.CANCEL
    }

    override fun getDefaultAction() = MarkerBlock.ClosingAction.DONE

    override fun calcNextInterestingOffset(pos: LookaheadText.Position) = pos.nextLineOrEofOffset

    override fun getDefaultNodeType() = GFMElementTypes.TABLE

    override fun isInterestingOffset(pos: LookaheadText.Position) = pos.offsetInCurrentLine == -1

    override fun allowsSubBlocks() = false

    private fun fillCells(pos: LookaheadText.Position,
                          lineConstraints: MarkdownConstraints = constraints): List<SequentialParser.Node> {
        val result = ArrayList<SequentialParser.Node>()

        var offset = pos.offset
        if (pos.offsetInCurrentLine == -1) {
            offset += 1 + lineConstraints.getCharsEaten(pos.currentLine)
        }

        val line = lineConstraints.eatItselfFromString(pos.currentLine)

        var cellNodesAdded = 0
        line.forEachPipeSegment { start, end ->
            if (line.isTableCell(start, end)) {
                result.add(SequentialParser.Node(offset + start..offset + end, GFMTokenTypes.CELL))
                cellNodesAdded++
            }
            if (end < line.length) {
                val pipe = offset + end
                result.add(SequentialParser.Node(pipe..pipe + 1, GFMTokenTypes.TABLE_SEPARATOR))
            }
            if (cellNodesAdded >= tableColumnsNumber) {
                val rest = offset + end + 1
                if (rest < pos.nextLineOrEofOffset) {
                    result.add(SequentialParser.Node(rest..pos.nextLineOrEofOffset, GFMTokenTypes.TABLE_SEPARATOR))
                }
                return result
            }
        }
        return result
    }

    private fun isSingleCellRow(pos: LookaheadText.Position, lineConstraints: MarkdownConstraints): Boolean {
        val line = pos.currentLine
        val prefixLength = lineConstraints.getCharsEaten(line)
        val offset = GitHubTableMarkerProvider.passWhiteSpaces(line, prefixLength)
        if (offset == line.length) return false
        if (constraints.applyToNextLineAndAddModifiers(pos).types.size > lineConstraints.types.size) return false

        val content = pos.nextPosition(1 + offset) ?: return false
        val lineStart = pos.nextPosition(1 + prefixLength) ?: return false
        return !MarkdownParserUtil.hasCodeBlockIndent(content, lineConstraints)
                && !startsNewBlock(lineStart, lineConstraints)
    }

    companion object {
        fun splitByPipes(text: CharSequence): List<String> {
            val result = arrayListOf<String>()
            text.forEachPipeSegment { start, end -> result.add(text.substring(start, end)) }
            return result
        }
    }
}

internal inline fun CharSequence.forEachPipeSegment(action: (Int, Int) -> Unit) {
    var start = 0
    for (index in indices) {
        if (this[index] == '|' && (index == 0 || this[index - 1] != '\\')) {
            action(start, index)
            start = index + 1
        }
    }
    action(start, length)
}

internal fun CharSequence.isTableCell(start: Int, end: Int): Boolean {
    if (start > 0 && end < length) return true
    for (index in start until end) {
        if (!this[index].isWhitespace()) return true
    }
    return false
}
