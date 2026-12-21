package org.intellij.markdown.parser

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.CompositeASTNode
import org.intellij.markdown.ast.LeafASTNode

// A normal parse can expose its fence through a stable sibling's parent. Only a fence
// under its own root can grow in place, and only until the file first exposes it.
internal class StreamingCodeFence(private val leaves: ArrayList<LeafASTNode>) :
    CompositeASTNode(MarkdownElementTypes.CODE_FENCE, leaves) {
    val root: CompositeASTNode = FenceRoot(this)
    var published = false
        private set

    override val endOffset: Int
        get() = leaves.last().endOffset

    fun publish() {
        published = true
    }

    fun appendIfPrivate(suffix: List<LeafASTNode>, partial: Boolean): Boolean {
        if (published) return false
        val prefixSize = if (partial) leaves.lastIndex else leaves.size
        leaves.ensureCapacity(prefixSize + suffix.size)
        if (partial) leaves.removeAt(leaves.lastIndex)
        for (i in suffix.indices) {
            val leaf = suffix[i]
            leaf.parent = this
            leaves.add(leaf)
        }
        return true
    }

    private class FenceRoot(private val fence: StreamingCodeFence) :
        CompositeASTNode(MarkdownElementTypes.MARKDOWN_FILE, listOf(fence)) {
        override val endOffset: Int
            get() = fence.endOffset
    }
}
