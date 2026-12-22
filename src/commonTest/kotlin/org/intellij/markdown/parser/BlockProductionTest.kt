package org.intellij.markdown.parser

import org.intellij.markdown.MarkdownElementTypes.MARKDOWN_FILE
import org.intellij.markdown.flavours.gfm.GFMElementTypes.ROW
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes.CELL
import org.intellij.markdown.flavours.gfm.GFMTokenTypes.TABLE_SEPARATOR
import org.intellij.markdown.parser.sequentialparsers.SequentialParser.Node
import kotlin.test.Test
import kotlin.test.assertEquals

class BlockProductionTest {
    @Test
    fun tableRowPrecedesItsCellsAndSeparators() {
        val holder = ProductionHolder()
        val text = "a|b\n---|---\nx|y"
        collectBlockProduction(GFMFlavourDescriptor(), MARKDOWN_FILE, text, holder, CancellationToken.NonCancellable)

        assertEquals(
            listOf(Node(12..15, ROW), Node(12..13, CELL), Node(13..14, TABLE_SEPARATOR), Node(14..15, CELL)),
            holder.production.dropWhile { it.type != ROW }.take(4)
        )
    }
}
