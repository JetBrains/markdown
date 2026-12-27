package org.intellij.markdown.flavours.gfm.alert

import org.intellij.markdown.IElementType
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.lexer.Compat.assert
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.constraints.applyToNextLineAndAddModifiers
import org.intellij.markdown.parser.constraints.extendsPrev
import org.intellij.markdown.parser.constraints.getCharsEaten
import org.intellij.markdown.parser.constraints.upstreamWith
import org.intellij.markdown.parser.markerblocks.MarkdownParserUtil
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockImpl

class GitHubAlertMarkerBlock internal constructor(
    pos: LookaheadText.Position,
    myConstraints: MarkdownConstraints,
    productionHolder: ProductionHolder,
    private val interruptsParagraph: (LookaheadText.Position, MarkdownConstraints) -> Boolean
) : MarkerBlockImpl(myConstraints, productionHolder.mark()) {
    constructor(pos: LookaheadText.Position, myConstraints: MarkdownConstraints, productionHolder: ProductionHolder)
            : this(pos, myConstraints, productionHolder, { _, _ -> true })

    private var firstLineSeen = false

    init {
        val lineStartOffset = pos.offset - pos.offsetInCurrentLine
        val charsEaten = constraints.getCharsEaten(pos.currentLine)
        val titleStart = lineStartOffset + charsEaten
        // The provider has already validated that the line content after the marker is `[!TYPE]`,
        // so the closing bracket is guaranteed to be present.
        val titleEnd = lineStartOffset + pos.currentLine.indexOf(']', charsEaten) + 1
        productionHolder.addNode(titleStart..titleEnd, GFMTokenTypes.ALERT_TITLE)
    }

    override fun allowsSubBlocks(): Boolean = firstLineSeen

    override fun isInterestingOffset(pos: LookaheadText.Position): Boolean = pos.offsetInCurrentLine == -1

    override fun calcNextInterestingOffset(pos: LookaheadText.Position): Int {
        return pos.nextLineOffset ?: -1
    }

    override fun getDefaultAction(): MarkerBlock.ClosingAction {
        return MarkerBlock.ClosingAction.DONE
    }

    override fun doProcessToken(pos: LookaheadText.Position, currentConstraints: MarkdownConstraints): MarkerBlock.ProcessingResult {
        assert(pos.offsetInCurrentLine == -1)

        // The title line has now ended; let the rest of the alert parse as ordinary block content.
        val isTitleLineEnd = !firstLineSeen
        firstLineSeen = true

        val nextLineConstraints = constraints.applyToNextLineAndAddModifiers(pos)
        // That means nextLineConstraints are "shorter" so our blockquote char is absent
        if (!nextLineConstraints.extendsPrev(constraints)) {
            return if (isTitleLineEnd && isLazyContinuation(pos, nextLineConstraints)) {
                MarkerBlock.ProcessingResult.CANCEL
            } else {
                MarkerBlock.ProcessingResult.DEFAULT
            }
        }

        return MarkerBlock.ProcessingResult.PASS
    }

    /**
     * Whether the line after the title stays in the alert without the `>` marker. For GitHub, the title is the first
     * line of a paragraph in a block quote, so the next line may continue that paragraph lazily.
     */
    private fun isLazyContinuation(pos: LookaheadText.Position, nextLineConstraints: MarkdownConstraints): Boolean {
        if (!nextLineConstraints.upstreamWith(constraints)
                || MarkdownParserUtil.calcNumberOfConsequentEols(pos, constraints) >= 2) {
            return false
        }
        val contentPos = pos.nextPosition(1 + nextLineConstraints.getCharsEaten(pos.currentLine))
        return contentPos != null && !interruptsParagraph(contentPos, nextLineConstraints)
    }

    override fun getDefaultNodeType(): IElementType {
        return GFMElementTypes.ALERT
    }
}
