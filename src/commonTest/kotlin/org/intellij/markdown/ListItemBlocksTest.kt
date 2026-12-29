package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * Both flavours render the blocks of a list item in the same way.
 */
class ListItemBlocksTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testThematicBreakInLooseItem() = doTest(
        markdown = "- a\n\n  ---\n\n  b\n",
        html = "<ul>\n<li>\n<p>a</p>\n<hr />\n<p>b</p>\n</li>\n</ul>\n"
    )

    @Test
    fun testThematicBreakInTightItem() = doTest(
        markdown = "1. a\n   ***\n   b\n",
        html = "<ol>\n<li>a\n<hr />\nb</li>\n</ol>\n"
    )

    @Test
    fun testThematicBreakBeforeText() = doTest(
        markdown = "- ***\n  a\n",
        html = "<ul>\n<li>\n<hr />\na</li>\n</ul>\n"
    )

    @Test
    fun testTextAfterHeadingInTightItem() = doTest(
        markdown = "- # a\n  b\n",
        html = "<ul>\n<li>\n<h1>a</h1>\nb</li>\n</ul>\n"
    )

    @Test
    fun testThematicBreakInTaskListItem() = object : SpecTest(GFMFlavourDescriptor()) {}.doTest(
        markdown = "- [x] a\n  ***\n  b\n",
        html = "<ul>\n<li class=\"task-list-item\">" +
                "<input type=\"checkbox\" class=\"task-list-item-checkbox\" checked disabled />a\n<hr />\nb</li>\n</ul>\n"
    )
}
