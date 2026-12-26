package org.intellij.markdown.flavours.gfm.table

import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

enum class TableColumnAlignment { DEFAULT, LEFT, CENTER, RIGHT }

/**
 * Returns the alignments of a [GFMElementTypes.TABLE] in column order.
 * Pass the full source [text] corresponding to the node offsets.
 * A delimiter without colons gives [TableColumnAlignment.DEFAULT].
 */
fun ASTNode.getTableColumnAlignments(text: CharSequence): List<TableColumnAlignment> {
    require(type == GFMElementTypes.TABLE) { "Expected a GFM table" }
    val separator = findChildOfType(GFMTokenTypes.TABLE_SEPARATOR)
        ?: error("Could not find table separator")
    val line = separator.getTextInNode(text)
    val result = ArrayList<TableColumnAlignment>()
    line.forEachPipeSegment { start, end ->
        if (line.isTableCell(start, end)) {
            val cell = line.subSequence(start, end).trim()
            val left = cell.startsWith(':')
            val right = cell.endsWith(':')
            result.add(when {
                left && right -> TableColumnAlignment.CENTER
                left -> TableColumnAlignment.LEFT
                right -> TableColumnAlignment.RIGHT
                else -> TableColumnAlignment.DEFAULT
            })
        }
    }
    return result
}
