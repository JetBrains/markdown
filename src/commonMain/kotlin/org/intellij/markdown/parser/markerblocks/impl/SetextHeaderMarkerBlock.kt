package org.intellij.markdown.parser.markerblocks.impl

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.constraints.getCharsEaten
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockImpl

class SetextHeaderMarkerBlock(myConstraints: MarkdownConstraints,
                              private val productionHolder: ProductionHolder)
        : MarkerBlockImpl(myConstraints, productionHolder.mark()) {
    override fun allowsSubBlocks(): Boolean = false

    private val contentMarker = productionHolder.mark()

    override fun isInterestingOffset(pos: LookaheadText.Position): Boolean = pos.offsetInCurrentLine == -1

    override fun calcNextInterestingOffset(pos: LookaheadText.Position): Int {
        return pos.nextLineOrEofOffset
    }

    private var nodeType: IElementType = MarkdownElementTypes.SETEXT_1

    override fun getDefaultNodeType(): IElementType {
        return nodeType
    }

    override fun getDefaultAction(): MarkerBlock.ClosingAction {
        return MarkerBlock.ClosingAction.DONE
    }

    override fun doProcessToken(pos: LookaheadText.Position,
                                currentConstraints: MarkdownConstraints): MarkerBlock.ProcessingResult {
        if (pos.offsetInCurrentLine != -1) {
            return MarkerBlock.ProcessingResult.CANCEL
        }

        nodeType = productionHolder.addSetextContentAndUnderline(contentMarker, pos, constraints)
                ?: return MarkerBlock.ProcessingResult(MarkerBlock.ClosingAction.DROP, MarkerBlock.ClosingAction.DROP, MarkerBlock.EventAction.PROPAGATE)
        scheduleProcessingResult(pos.nextLineOrEofOffset, MarkerBlock.ProcessingResult.DEFAULT)
        return MarkerBlock.ProcessingResult.CANCEL
    }
}

/**
 * Ends the heading content at [pos], the end of its last line, and adds the token of the underline on the next line.
 *
 * @return the type of the heading, or null if the next line is blank
 */
internal fun ProductionHolder.addSetextContentAndUnderline(contentMarker: ProductionHolder.Marker,
                                                           pos: LookaheadText.Position,
                                                           constraints: MarkdownConstraints): IElementType? {
    // The underline starts after the markers of the enclosing blocks, e.g. `>`
    val line = pos.currentLine
    var underlineStart = constraints.applyToNextLine(pos).getCharsEaten(line)
    while (underlineStart < line.length && (line[underlineStart] == ' ' || line[underlineStart] == '\t')) {
        underlineStart++
    }
    if (underlineStart == line.length) {
        return null
    }

    val isSecondLevel = line[underlineStart] == '-'
    contentMarker.done(MarkdownTokenTypes.SETEXT_CONTENT)
    addNode(pos.offset + 1 + underlineStart..pos.nextLineOrEofOffset,
            if (isSecondLevel) MarkdownTokenTypes.SETEXT_2 else MarkdownTokenTypes.SETEXT_1)
    return if (isSecondLevel) MarkdownElementTypes.SETEXT_2 else MarkdownElementTypes.SETEXT_1
}
