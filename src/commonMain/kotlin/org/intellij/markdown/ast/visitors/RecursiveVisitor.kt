package org.intellij.markdown.ast.visitors

import org.intellij.markdown.ast.ASTNode

open class RecursiveVisitor : Visitor {
    override fun visitNode(node: ASTNode) {
        for (child in node.children) {
            visitNode(child)
        }
    }
}
