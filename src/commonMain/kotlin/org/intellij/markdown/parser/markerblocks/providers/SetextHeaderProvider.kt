package org.intellij.markdown.parser.markerblocks.providers

import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.MarkerProcessor
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.constraints.eatItselfFromString
import org.intellij.markdown.parser.constraints.extendsPrev
import org.intellij.markdown.parser.constraints.isInListItem
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockProvider
import org.intellij.markdown.parser.markerblocks.impl.SetextHeaderMarkerBlock

class SetextHeaderProvider : MarkerBlockProvider<MarkerProcessor.StateInfo> {
    override fun createMarkerBlocks(pos: LookaheadText.Position,
                                   productionHolder: ProductionHolder,
                                   stateInfo: MarkerProcessor.StateInfo): List<MarkerBlock> {
        if (stateInfo.paragraphBlock != null) {
            return emptyList()
        }
        val currentConstaints = stateInfo.currentConstraints
        if (stateInfo.nextConstraints != currentConstaints) {
            return emptyList()
        }
        // A blank line, an ATX heading, a thematic break or the start of an HTML block can't be the content of a setext heading
        if (pos.charsToNonWhitespace() == null
                || ATX_HEADER_PROVIDER.interruptsParagraph(pos, currentConstaints)
                || HorizontalRuleProvider.isHorizontalRule(pos.currentLine, pos.offsetInCurrentLine)
                || HTML_BLOCK_PROVIDER.startsHtmlBlock(pos, currentConstaints)) {
            return emptyList()
        }
        if (MarkerBlockProvider.isStartOfLineWithConstraints(pos, currentConstaints)
                && pos.nextLinePosition()?.let { isUnderlineNext(it, currentConstaints) } == true) {
            return listOf(SetextHeaderMarkerBlock(currentConstaints, productionHolder))
        } else {
            return emptyList()
        }
    }

    override fun interruptsParagraph(pos: LookaheadText.Position, constraints: MarkdownConstraints): Boolean {
        return false
    }

    /**
     * Whether the line after [endOfLine] is a setext heading underline inside the blocks of [constraints].
     */
    internal fun isUnderlineNext(endOfLine: LookaheadText.Position, constraints: MarkdownConstraints): Boolean {
        val nextLineConstraints = constraints.applyToNextLine(endOfLine)
        if (!nextLineConstraints.extendsPrev(constraints)) {
            return false
        }
        val content = nextLineConstraints.eatItselfFromString(endOfLine.currentLine)
        if (nextLineConstraints.isInListItem() && content.trim().contentEquals("-")) {
            return false
        }
        return REGEX.matches(content)
    }

    companion object {
        val REGEX: Regex = Regex("^ {0,3}(-+|=+) *$")

        private val ATX_HEADER_PROVIDER = AtxHeaderProvider()
        private val HTML_BLOCK_PROVIDER = HtmlBlockProvider()
    }
}
