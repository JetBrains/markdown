package org.intellij.markdown.flavours.gfm.table

import org.intellij.markdown.MarkdownElementTypes.MARKDOWN_FILE
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes.CELL
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.ProductionHolder
import org.intellij.markdown.parser.collectBlockProduction
import kotlin.test.Test
import kotlin.test.assertEquals

class TableCellsTest {
    @Test
    fun quotedTableKeepsEmptyMiddleCellsAndIgnoresExtraColumns() {
        val text = "> |a\\|b||c|  \n> |---|---|---|\n> |x||y|extra|"
        val holder = ProductionHolder()
        collectBlockProduction(GFMFlavourDescriptor(), MARKDOWN_FILE, text, holder, CancellationToken.NonCancellable)

        val cells = holder.production.filter { it.type == CELL }
        assertEquals(listOf("a\\|b", "", "c", "x", "", "y"),
                cells.map { text.substring(it.range.first, it.range.last) })
    }

    @Test
    fun splitByPipesKeepsOuterSegments() {
        assertEquals(listOf("", "a\\|b", "", "c", " "), GitHubTableMarkerBlock.splitByPipes("|a\\|b||c| "))
    }
}
