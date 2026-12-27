package org.intellij.markdown.parser.markerblocks.impl

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.lexer.Compat.assert
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.constraints.applyToNextLineAndAddModifiers
import org.intellij.markdown.parser.constraints.getCharsEaten
import org.intellij.markdown.parser.constraints.upstreamWith
import org.intellij.markdown.parser.markerblocks.MarkdownParserUtil
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockImpl

class ParagraphMarkerBlock private constructor(
        constraints: MarkdownConstraints,
        marker: ProductionHolder.Marker,
        val interruptsParagraph: (LookaheadText.Position, MarkdownConstraints) -> Boolean,
        private val productionHolder: ProductionHolder?,
        private val isSetextUnderlineNext: (LookaheadText.Position, MarkdownConstraints) -> Boolean
) : MarkerBlockImpl(constraints, marker) {
    constructor(constraints: MarkdownConstraints,
                marker: ProductionHolder.Marker,
                interruptsParagraph: (LookaheadText.Position, MarkdownConstraints) -> Boolean)
            : this(constraints, marker, interruptsParagraph, null, { _, _ -> false })

    /** A paragraph that turns into a setext heading if one of its lines is followed by an underline. */
    internal constructor(constraints: MarkdownConstraints,
                         productionHolder: ProductionHolder,
                         interruptsParagraph: (LookaheadText.Position, MarkdownConstraints) -> Boolean,
                         isSetextUnderlineNext: (LookaheadText.Position, MarkdownConstraints) -> Boolean)
            : this(constraints, productionHolder.mark(), interruptsParagraph, productionHolder, isSetextUnderlineNext)

    private var nodeType: IElementType = MarkdownElementTypes.PARAGRAPH

    internal val isSetextHeader: Boolean
        get() = nodeType != MarkdownElementTypes.PARAGRAPH

    override fun allowsSubBlocks(): Boolean = false

    override fun isInterestingOffset(pos: LookaheadText.Position): Boolean = true

    override fun getDefaultAction(): MarkerBlock.ClosingAction {
        return MarkerBlock.ClosingAction.DONE
    }

    override fun calcNextInterestingOffset(pos: LookaheadText.Position): Int {
        return pos.nextLineOrEofOffset
    }

    override fun doProcessToken(pos: LookaheadText.Position,
                                currentConstraints: MarkdownConstraints): MarkerBlock.ProcessingResult {

        if (pos.offsetInCurrentLine != -1) {
            return MarkerBlock.ProcessingResult.CANCEL
        }

        assert(pos.offsetInCurrentLine == -1)

        if (MarkdownParserUtil.calcNumberOfConsequentEols(pos, constraints) >= 2) {
            return MarkerBlock.ProcessingResult.DEFAULT
        }

        if (productionHolder != null && isSetextUnderlineNext(pos, constraints)) {
            val headerType = productionHolder.addSetextContentAndUnderline(marker, pos, constraints)
            if (headerType != null) {
                nodeType = headerType
                scheduleProcessingResult(pos.nextLineOrEofOffset, MarkerBlock.ProcessingResult.DEFAULT)
                return MarkerBlock.ProcessingResult.CANCEL
            }
        }

        val nextLineConstraints = constraints.applyToNextLineAndAddModifiers(pos, interruptsParagraph = true)
        if (!nextLineConstraints.upstreamWith(constraints)) {
            return MarkerBlock.ProcessingResult.DEFAULT
        }

        val posToCheck = pos.nextPosition(1 + nextLineConstraints.getCharsEaten(pos.currentLine))
        if (posToCheck == null || interruptsParagraph(posToCheck, nextLineConstraints)) {
            return MarkerBlock.ProcessingResult.DEFAULT
        }

        return MarkerBlock.ProcessingResult.CANCEL
    }

    override fun getDefaultNodeType(): IElementType {
        return nodeType
    }

}
