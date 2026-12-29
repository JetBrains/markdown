package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

/**
 * Declarations and tag names that start an HTML block are case-insensitive, `CDATA` is not.
 */
class HtmlBlockCaseTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testLowercaseDoctype() = doTest(
        markdown = "<!doctype html>\n*a*\n",
        html = "<!doctype html>\n<p><em>a</em></p>\n"
    )

    @Test
    fun testUppercasePre() = doTest(
        markdown = "<PRE>\n\n*a*\n</PRE>\n",
        html = "<PRE>\n\n*a*\n</PRE>\n"
    )

    @Test
    fun testUppercaseDivWithText() = doTest(
        markdown = "<DIV>*a*\n</DIV>\n",
        html = "<DIV>*a*\n</DIV>\n"
    )

    @Test
    fun testLowercaseCdataIsText() = doTest(
        markdown = "<![cdata[a]]>\n",
        html = "<p>&lt;![cdata[a]]&gt;</p>\n"
    )
}
