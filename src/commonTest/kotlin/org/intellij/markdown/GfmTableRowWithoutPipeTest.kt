package org.intellij.markdown

import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

class GfmTableRowWithoutPipeTest : SpecTest(GFMFlavourDescriptor()) {
    private val header = "| a | b |\n| - | - |\n"
    private val table = header + "| 1 | 2 |\n"
    private val quotedTable = "> | a | b |\n> | - | - |\n> | 1 | 2 |\n"
    private val start = "<table><thead><tr><th>a</th><th>b</th></tr></thead><tbody>"
    private val firstRow = "<tr><td>1</td><td>2</td></tr>"
    private val end = "</tbody></table>"

    private fun row(content: String) = "<tr><td>$content</td><td></td></tr>"

    @Test
    fun testBetweenRows() = doTest(
        markdown = table + "bar\n3 | 4\n",
        html = start + firstRow + "<tr class=\"intellij-row-even\"><td>bar</td><td></td></tr>" +
                "<tr><td>3</td><td>4</td></tr>" + end
    )

    @Test
    fun testFirstRow() {
        doTest(header + "   bar\n", start + row("bar") + end)
        doTest(header + "*bar* `x`\n", start + row("<em>bar</em> <code>x</code>") + end)
        doTest(header + "===\n", start + row("===") + end)
        doTest(header + "[a]: /u\n", start + row("[a]: /u") + end)
        doTest(header + "<span>x</span>\n", start + row("<span>x</span>") + end)
    }

    @Test
    fun testThematicBreakAfterRow() = doTest(
        markdown = header + "bar\n---\n",
        html = start + row("bar") + end + "<hr />"
    )

    @Test
    fun testNewBlock() {
        val html = start + firstRow + end
        doTest(table + "# h\n", html + "<h1>h</h1>")
        doTest(table + "***\n", html + "<hr />")
        doTest(table + "~~~\nx\n~~~\n", html + "<pre><code>x\n</code></pre>")
        doTest(table + "<div>\n", html + "<div>")
        doTest(table + "> q\n", html + "<blockquote><p>q</p></blockquote>")
        doTest(table + "- i\n", html + "<ul><li>i</li></ul>")
        doTest(table + "1. i\n", html + "<ol><li>i</li></ol>")
        doTest(table + "2. i\n", html + "<ol start=\"2\"><li>i</li></ol>")
        doTest(table + "-\n", html + "<ul><li></li></ul>")
        doTest(table + "    x\n", html + "<pre><code>x\n</code></pre>")
        doTest(table + "\tx\n", html + "<pre><code>x\n</code></pre>")
    }

    @Test
    fun testIndentedBlock() {
        val html = start + firstRow + end
        val code = "<pre><code>x\n</code></pre>"
        for (indent in listOf(" ", "  ", "   ")) {
            doTest(table + "$indent~~~\nx\n$indent~~~\n", html + code)
            doTest(table + "$indent***\n", html + "<hr />")
            doTest(table + "$indent# h\n", html + "<h1>h</h1>")
            doTest(table + "$indent> q\n", html + "<blockquote><p>q</p></blockquote>")
            doTest(table + "$indent</details>\n", html + "$indent</details>")
            doTest(table + "$indent<!-- c -->\n", html + "$indent<!-- c -->")
        }
        doTest(quotedTable + ">   ~~~\n> x\n>   ~~~\n", "<blockquote>" + html + code + "</blockquote>")
    }

    @Test
    fun testSingleHtmlTag() {
        val html = start + firstRow + end
        for (tag in listOf("<br>", "  <br>", "</span>", "<img src=\"x.png\">")) {
            doTest(table + "$tag\n", html + tag)
        }
        doTest(header + "<br> text\n", start + row("<br> text") + end)
        doTest(quotedTable + "> <br>\n", "<blockquote>" + html + "<br></blockquote>")
    }

    @Test
    fun testBlankLine() {
        val html = start + firstRow + end + "<p>bar</p>"
        doTest(table + "\nbar\n", html)
        doTest(table + "   \nbar\n", html)
    }

    @Test
    fun testInBlockQuote() = doTest(
        markdown = "> | a | b |\n> | - | - |\n> bar\noutside\n",
        html = "<blockquote>" + start + row("bar") + end + "</blockquote><p>outside</p>"
    )

    @Test
    fun testInListItem() = doTest(
        markdown = "- | a | b |\n  | - | - |\n  bar\noutside\n",
        html = "<ul><li>" + start + row("bar") + end + "</li></ul><p>outside</p>"
    )
}
