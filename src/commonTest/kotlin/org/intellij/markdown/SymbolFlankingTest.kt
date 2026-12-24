package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import kotlin.test.Test

class SymbolFlankingTest {
    private fun doTest(markdown: String, html: String) {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(markdown, html)
    }

    private fun doGfmTest(markdown: String, html: String) {
        object : SpecTest(GFMFlavourDescriptor()) {}.doTest(markdown, html)
    }

    @Test
    fun testCurrencySymbolBeforeLetterDoesNotClose() = doTest(
        markdown = "*$*alpha.\n\n*£*bravo.\n\n*€*charlie.\n",
        html = "<p>*$*alpha.</p>\n<p>*£*bravo.</p>\n<p>*€*charlie.</p>\n"
    )

    @Test
    fun testOtherSymbolBeforeLetterDoesNotClose() = doTest(
        markdown = "**Name™**x\n",
        html = "<p>**Name™**x</p>\n"
    )

    @Test
    fun testEmojiBeforeLetterDoesNotClose() = doTest(
        markdown = "**hot 🔥**x\n",
        html = "<p>**hot 🔥**x</p>\n"
    )

    @Test
    fun testEmojiAfterLetterDoesNotOpen() = doTest(
        markdown = "x**🔥 hot**\n",
        html = "<p>x**🔥 hot**</p>\n"
    )

    @Test
    fun testUnderscoreOpensAfterEmojiAndClosesBeforeEmoji() = doTest(
        markdown = "🔥_hot_🔥\n",
        html = "<p>🔥<em>hot</em>🔥</p>\n"
    )

    @Test
    fun testSymbolBeforeSpaceCloses() = doTest(
        markdown = "**hot 🔥** and **5 €** x\n",
        html = "<p><strong>hot 🔥</strong> and <strong>5 €</strong> x</p>\n"
    )

    @Test
    fun testSupplementaryLetterBeforeLetterCloses() = doTest(
        markdown = "*𝐀*x\n",
        html = "<p><em>𝐀</em>x</p>\n"
    )

    @Test
    fun testSymbolsAreNotPunctuationInGfm() = doGfmTest(
        markdown = "*£*bravo and **hot 🔥**x\n",
        html = "<p><em>£</em>bravo and <strong>hot 🔥</strong>x</p>\n"
    )
}
