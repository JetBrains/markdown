package org.intellij.markdown.flavours.gfm

import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.flavours.commonmark.CommonMarkMarkerProcessor
import org.intellij.markdown.flavours.gfm.alert.GitHubAlertMarkerBlock
import org.intellij.markdown.flavours.gfm.alert.GitHubAlertMarkerProvider
import org.intellij.markdown.flavours.gfm.table.GitHubTableMarkerProvider
import org.intellij.markdown.parser.LookaheadText
import org.intellij.markdown.parser.MarkerProcessor
import org.intellij.markdown.parser.MarkerProcessorFactory
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.constraints.CommonMarkdownConstraints
import org.intellij.markdown.parser.constraints.MarkdownConstraints
import org.intellij.markdown.parser.constraints.extendsPrev
import org.intellij.markdown.parser.constraints.getCharsEaten
import org.intellij.markdown.parser.markerblocks.MarkerBlock
import org.intellij.markdown.parser.markerblocks.MarkerBlockProvider
import org.intellij.markdown.parser.markerblocks.providers.BlockQuoteProvider
import org.intellij.markdown.parser.markerblocks.providers.HtmlBlockProvider
import kotlin.math.min

class GFMMarkerProcessor(
    productionHolder: ProductionHolder,
    constraintsBase: CommonMarkdownConstraints,
    private val lazyContinuation: Boolean,
)
: CommonMarkMarkerProcessor(productionHolder, constraintsBase) {

    constructor(productionHolder: ProductionHolder, constraintsBase: CommonMarkdownConstraints) :
            this(productionHolder, constraintsBase, lazyContinuation = true)

    private val htmlBlockProvider = HtmlBlockProvider()
    private val markerBlockProviders = listOf(GitHubAlertMarkerProvider(interruptsParagraph))
            .plus(super.getMarkerBlockProviders().map {
                if (it is BlockQuoteProvider) BlockQuoteProvider(lazyContinuation) else it
            })
            .plus(GitHubTableMarkerProvider { pos, constraints ->
                interruptsParagraph(pos, constraints) || htmlBlockProvider.startsHtmlBlock(pos, constraints)
            })

    override fun getMarkerBlockProviders(): List<MarkerBlockProvider<StateInfo>> {
        return markerBlockProviders
    }

    override fun createNewMarkerBlocks(pos: LookaheadText.Position,
                                       productionHolder: ProductionHolder): List<MarkerBlock> {
        val alert = stateInfo.lastBlock as? GitHubAlertMarkerBlock
        if (alert != null && !stateInfo.currentConstraints.extendsPrev(alert.getBlockConstraints())) {
            // The alert is still open on a line without its marker, so the line lazily continues the title paragraph
            return listOf(createParagraph(alert.getBlockConstraints()))
        }

        return super.createNewMarkerBlocks(pos, productionHolder)
    }

    override fun populateConstraintsTokens(pos: LookaheadText.Position,
                                           constraints: MarkdownConstraints,
                                           productionHolder: ProductionHolder) {
        if (constraints !is GFMConstraints || !constraints.hasCheckbox()) {
            super.populateConstraintsTokens(pos, constraints, productionHolder)
            return
        }

        val line = pos.currentLine
        var offset = pos.offsetInCurrentLine
        while (offset < line.length && line[offset] != '[') {
            offset++
        }
        if (offset == line.length) {
            super.populateConstraintsTokens(pos, constraints, productionHolder)
            return
        }

        val type = when (constraints.types.lastOrNull()) {
            '>' ->
                MarkdownTokenTypes.BLOCK_QUOTE
            '.', ')' ->
                MarkdownTokenTypes.LIST_NUMBER
            else ->
                MarkdownTokenTypes.LIST_BULLET
        }
        val middleOffset = pos.offset - pos.offsetInCurrentLine + offset
        val endOffset = min(pos.offset - pos.offsetInCurrentLine + constraints.getCharsEaten(pos.currentLine),
                pos.nextLineOrEofOffset)

        productionHolder.addNode(pos.offset..middleOffset, type)
        productionHolder.addNode(middleOffset..endOffset, GFMTokenTypes.CHECK_BOX)
    }

    object Factory : MarkerProcessorFactory {
        override fun createMarkerProcessor(productionHolder: ProductionHolder): MarkerProcessor<*> {
            return GFMMarkerProcessor(productionHolder, GFMConstraints.BASE)
        }

        internal fun withLazyContinuation(lazyContinuation: Boolean): MarkerProcessorFactory {
            return if (lazyContinuation) this else ConfiguredFactory(lazyContinuation)
        }
    }

    private class ConfiguredFactory(private val lazyContinuation: Boolean) : MarkerProcessorFactory {
        override fun createMarkerProcessor(productionHolder: ProductionHolder): MarkerProcessor<*> {
            return GFMMarkerProcessor(productionHolder, GFMConstraints.BASE, lazyContinuation)
        }
    }
}
