package org.intellij.markdown

import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.lexer._GFMLexer
import org.intellij.markdown.flavours.space.SFMFlavourDescriptor
import org.intellij.markdown.lexer.MarkdownLexer
import org.intellij.markdown.lexer._MarkdownLexer
import kotlin.test.Test
import kotlin.test.assertEquals

class GfmTest: SpecTest(org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor()) {
    // An ordered list may interrupt a paragraph only when it starts with 1.
    @Test
    fun testOrderedListStartingWithTwoDoesNotInterruptParagraph() = doTest(
        markdown = "To repro, 1) the line must contain a number as shown, and furthermore,\n" +
                "2) it must be of a length that breaks exactly before the number.",
        html = "<p>To repro, 1) the line must contain a number as shown, and furthermore,\n" +
                "2) it must be of a length that breaks exactly before the number.</p>"
    )

    @Test
    fun testNonOneOrderedMarkersStayInParagraph() {
        for (marker in listOf("0.", "2.", "2)", "123456789)", "   2)")) {
            // The indentation of a continuation line is not part of the paragraph text.
            doTest(markdown = "paragraph\n$marker text", html = "<p>paragraph\n${marker.trimStart()} text</p>")
        }
    }

    @Test
    fun testOrderedListStartingWithTwoDoesNotInterruptNestedParagraph() = doTest(
        markdown = "- paragraph\n  2) text",
        html = "<ul>\n<li>paragraph\n2) text</li>\n</ul>"
    )

    @Test
    fun testOrderedListInterruptionAllowsOneAndPreservesOtherListStarts() {
        for (marker in listOf("1.", "1)", "01)")) {
            doTest(markdown = "paragraph\n$marker text", html = "<p>paragraph</p>\n<ol>\n<li>text</li>\n</ol>")
        }
        doTest(markdown = "paragraph\n\n2) text", html = "<p>paragraph</p>\n<ol start=\"2\">\n<li>text</li>\n</ol>")
        doTest(markdown = "1) first\n2) second", html = "<ol>\n<li>first</li>\n<li>second</li>\n</ol>")
    }

    @Test
    fun testAutolinkInsideATag() = doTest(
        markdown = "<a href=\"https://jb.gg\">https://www.jb.gg/?q=19</a>",
        html = "<p><a href=\"https://jb.gg\"><a href=\"https://www.jb.gg/?q=19\">https://www.jb.gg/?q=19</a></a></p>"
    )

    // A single tilde run that is the first delimiter in the paragraph must still open a strikethrough
    @Test
    fun testSingleTildeStrikethroughAsFirstDelimiter() {
        doTest(markdown = "~abc~", html = "<p><span class=\"user-del\">abc</span></p>")
        doTest(markdown = "abc~abc~", html = "<p>abc<span class=\"user-del\">abc</span></p>")
        doTest(markdown = "~abc~**", html = "<p><span class=\"user-del\">abc</span>**</p>")
        doTest(markdown = "* abc~abc~", html = "<ul><li>abc<span class=\"user-del\">abc</span></li></ul>")
        doTest(markdown = "*abc~abc~", html = "<p>*abc<span class=\"user-del\">abc</span></p>")
        doTest(markdown = "*~abc~*", html = "<p><em><span class=\"user-del\">abc</span></em></p>")
    }

    // Strikethrough must be wrapped in a matching pair of one or two tildes:
    // tilde runs of different lengths never match, and runs of three or more never open or close
    @Test
    fun testStrikethroughTildeRunsMustHaveSameLength() {
        doTest(markdown = "No ~mismatch~~", html = "<p>No ~mismatch~~</p>")
        doTest(markdown = "No ~~mismatch~", html = "<p>No ~~mismatch~</p>")
        doTest(markdown = "*~mismatch~~", html = "<p>*~mismatch~~</p>")
        doTest(markdown = "a ~~abc~~~", html = "<p>a ~~abc~~~</p>")
        doTest(markdown = "a ~~~abc~~", html = "<p>a ~~~abc~~</p>")
        doTest(markdown = "a ~~~abc~~~", html = "<p>a ~~~abc~~~</p>")
        doTest(markdown = "a ~x~~~", html = "<p>a ~x~~~</p>")
        doTest(markdown = "~~abc~~~ d", html = "<p>~~abc~~~ d</p>")
        doTest(markdown = "a ~~abc~ d~", html = "<p>a ~~abc~ d~</p>")
    }

    // A tilde run of a different length is skipped while looking for a matching opener
    @Test
    fun testStrikethroughSkipsTildeRunsOfDifferentLength() {
        doTest(markdown = "a ~abc~~def~", html = "<p>a <span class=\"user-del\">abc~~def</span></p>")
        doTest(markdown = "a ~~abc~def~~", html = "<p>a <span class=\"user-del\">abc~def</span></p>")
        doTest(markdown = "a ~abc~~def~~", html = "<p>a ~abc<span class=\"user-del\">def</span></p>")
        doTest(
            markdown = "a ~abc ~~def~~ ghi~",
            html = "<p>a <span class=\"user-del\">abc <span class=\"user-del\">def</span> ghi</span></p>"
        )
        doTest(
            markdown = "a ~~abc~~ ~d~",
            html = "<p>a <span class=\"user-del\">abc</span> <span class=\"user-del\">d</span></p>"
        )
    }

    // IJPL-91082: the GFM autolink lexer used to swallow the closing paren of an inline link
    // destination together with the non-ASCII separator and the following link's text
    @Test
    fun testInlineLinksSeparatedByIdeographicComma() = doTest(
        markdown = "[zenblo](https://github.com/zenblo)、[samyu2000](https://github.com/samyu2000)",
        html = "<p><a href=\"https://github.com/zenblo\">zenblo</a>、<a href=\"https://github.com/samyu2000\">samyu2000</a></p>"
    )

    @Test
    fun testRawHtmlIsNotFilteredByDefault() = doTest(
        markdown = "before <title> <TEXTAREA rows=\"2\"> </style> <xmp> <iframe> <noembed> <noframes> <script> <plaintext> after",
        html = "<p>before <title> <TEXTAREA rows=\"2\"> </style> <xmp> <iframe> <noembed> <noframes> <script> <plaintext> after</p>"
    )

    @Test
    fun testRawHtmlBlocksAreNotFilteredByDefault() = doTest(
        markdown = "<script>\nalert('test');\n</script>\n",
        html = "<script>\nalert('test');\n</script>\n"
    )

    @Test
    fun testCommonMarkRawHtmlIsNotFiltered() {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(
            markdown = "before <title> <script> after",
            html = "<p>before <title> <script> after</p>"
        )
    }

    @Test
    fun testSfmRawHtmlIsNotFilteredByDefault() {
        object : SpecTest(SFMFlavourDescriptor()) {}.doTest(
            markdown = "before <title> <script> after\n\n<script>\nalert('test');\n</script>\n",
            html = "<p>before <title> <script> after</p>\n<script>\nalert('test');\n</script>\n"
        )
    }

    @Test
    fun testDollarInsideStrongIsNotMath() = doTest(
        markdown = "**$0.85 EPS** (vs. $0.70 est.)",
        html = "<p><strong>$0.85 EPS</strong> (vs. $0.70 est.)</p>"
    )

    @Test
    fun testInlineMathDoesNotStartInsideWordsOrAfterPunctuation() = doPlainParagraphTests(
        "foo$1+2$ bar",
        ".$1+2$",
        "-$1+2$",
        "_$1+2$",
        "/$1+2$",
        "+$1+2$",
        "@$1+2$",
        "#$1+2$",
    )

    @Test
    fun testProtectedInlineMathAfterPunctuation() = doTest(
        markdown = "**\$`v_0`\$** (\$`x+y`\$) fixed-\$`k`\$",
        html = "<p><strong><span class=\"math\" inline = \"true\">v_0</span></strong> " +
                "(<span class=\"math\" inline = \"true\">x+y</span>) " +
                "fixed-<span class=\"math\" inline = \"true\">k</span></p>"
    )

    @Test
    fun testProtectedInlineMathAfterPunctuationRequiresMatchingDelimiters() = doTest(
        markdown = "(\$`x+y`) costs 5\$.",
        html = "<p>(\$<code>x+y</code>) costs 5\$.</p>"
    )

    @Test
    fun testProtectedInlineMathAfterPunctuationDoesNotJoinCodeSpans() = doTest(
        markdown = "(\$`x` `y`\$)",
        html = "<p>(\$<code>x</code> <code>y</code>\$)</p>"
    )

    @Test
    fun testProtectedInlineMathAfterPunctuationMatchesBacktickRunLength() = doTest(
        markdown = "(\$``x` + y``\$)",
        html = "<p>(<span class=\"math\" inline = \"true\">x` + y</span>)</p>"
    )

    @Test
    fun testInlineMathDoesNotEndBeforeWordCharacters() = doPlainParagraphTests(
        "$1+2$3",
        "$1+2\$a",
        "\$x\$_",
    )

    @Test
    fun testDollarSignsInCodeDoNotAffectSurroundingMarkup() = doTest(
        markdown = "[one](url) `$1+2$` **two**",
        html = "<p><a href=\"url\">one</a> <code>$1+2$</code> <strong>two</strong></p>"
    )

    @Test
    fun testMathIsNotParsedInsideLinkText() = doTest(
        markdown = "[$1+2$](https://example.com)",
        html = "<p><a href=\"https://example.com\">$1+2$</a></p>"
    )

    @Test
    fun testMathIsNotParsedInsideLinkDestination() = doTest(
        markdown = "[x](https://example.com/$1+2$) $1+2$",
        html = "<p><a href=\"https://example.com/$1+2$\">x</a> <span class=\"math\" inline = \"true\">1+2</span></p>"
    )

    @Test
    fun testMathIsNotParsedInsideImageText() = doTest(
        markdown = "![$1+2$](x.png)",
        html = "<p><img src=\"x.png\" alt=\"$1+2$\" /></p>"
    )

    @Test
    fun testBlockMathDoesNotStartInsideWords() = doPlainParagraphTests(
        "foo\$\$x+y\$\$bar",
    )

    @Test
    fun testBlockMathDoesNotEndBeforeWordCharacters() = doPlainParagraphTests(
        "\$\$x+y\$\$3",
        "\$\$x+y\$\$a",
    )

    @Test
    fun testBlockMathAllowsSurroundingWhitespace() = doTest(
        markdown = "\$\$ x+y \$\$",
        html = "<p><span class=\"math\" inline = \"false\">x+y</span></p>"
    )

    @Test
    fun testBlockMathAllowsDelimitersOnOwnLines() = doTest(
        markdown = "\$\$\nx+y\n\$\$",
        html = "<p><span class=\"math\" inline = \"false\">x+y</span></p>"
    )

    @Test
    fun testInlineMathDoesNotAllowSurroundingWhitespace() = doPlainParagraphTests(
        "\$ x+y \$",
    )

    @Test
    fun testBlockMathDoesNotPairCurrencyAmounts() = doPlainParagraphTests(
        "Cost is \$\$5 and \$\$10",
    )

    @Test
    fun testMathEscapesHtml() = doTest(
        markdown = "\$A_{earliest} <A_{latest} <B_{earliest} <B_{latest}\$ \$a &lt; &NotEqualTilde; &foo; b\$\n\n\$\$x<y\$\$",
        html = "<p><span class=\"math\" inline = \"true\">A_{earliest} &lt;A_{latest} &lt;B_{earliest} &lt;B_{latest}</span> " +
                "<span class=\"math\" inline = \"true\">a &lt; &NotEqualTilde; &amp;foo; b</span></p>\n" +
                "<p><span class=\"math\" inline = \"false\">x&lt;y</span></p>"
    )

    // IJPL-91081: a link followed immediately by a word (no space or punctuation in between,
    // as is usual in Korean or Japanese) must still be parsed as a link
    @Test
    fun testInlineLinkFollowedByWordCharacters() = doTest(
        markdown = "Check [here](https://www.jetbrains.com/)asdf",
        html = "<p>Check <a href=\"https://www.jetbrains.com/\">here</a>asdf</p>"
    )

    @Test
    fun testInlineLinkFollowedByKoreanText() = doTest(
        markdown = "[여기](https://www.jetbrains.com/)에서 확인하세요.",
        html = "<p><a href=\"https://www.jetbrains.com/\">여기</a>에서 확인하세요.</p>"
    )

    // IJPL-91081: an autolink must not end in the middle of a word following the domain.
    // Like on github.com, the whole run of non-space characters becomes part of the link.
    @Test
    fun testAutolinkFollowedByKoreanTextDoesNotSplitTheWord() = doTest(
        markdown = "https://www.jetbrains.com에서 확인",
        html = "<p><a href=\"https://www.jetbrains.com%EC%97%90%EC%84%9C\">https://www.jetbrains.com에서</a> 확인</p>"
    )

    @Test
    fun testAutolinkWithUnicodeDomain() = doTest(
        markdown = "https://例え.テスト/ link",
        html = "<p><a href=\"https://%E4%BE%8B%E3%81%88.%E3%83%86%E3%82%B9%E3%83%88/\">https://例え.テスト/</a> link</p>"
    )

    // #122: an autolink used to end before the second of two closing parentheses, even if both are matched inside the link
    @Test
    fun testAutolinkWithNestedParentheses() {
        for (url in listOf(
            "https://example.com/a_(b_(c))",
            "https://example.com/((a)(b(c)))/d",
            "https://example.com/(1(2(3(4(5(6(7(8(9(10(11(12))))))))))))",
            "https://example.com/app#/view?_g=(filters:!(),time:(from:now-15m,to:now))"
        )) {
            doTest(markdown = "$url tail", html = "<p><a href=\"$url\">$url</a> tail</p>")
            doTest(markdown = "(see $url)", html = "<p>(see <a href=\"$url\">$url</a>)</p>")
        }
    }

    @Test
    fun testAutolinkWithNestedAndUnclosedParentheses() {
        val url = "https://example.com/?_g=(time:(from:now-15m,to:now))&_a=(columns:!(_source),filters:!("
        val escaped = url.replace("&", "&amp;")
        doTest(markdown = url, html = "<p><a href=\"$escaped\">$escaped</a></p>")
    }

    @Test
    fun testAutolinkEndsBeforeUnmatchedClosingParenthesis() {
        for ((url, tail) in listOf(
            "https://example.com/a" to ")b",
            "https://example.com/a_(b)" to "))",
            "https://example.com/a_(b_(c))" to ")d",
            "https://example.com/a_(b_(c))" to ")."
        )) {
            doTest(markdown = "$url$tail", html = "<p><a href=\"$url\">$url</a>$tail</p>")
        }
    }

    @Test
    fun testInlineLinkWithNestedParenthesesInDestination() {
        for (url in listOf(
            "https://example.com/a_(b)",
            "https://example.com/a_(b_(c))",
            "https://example.com/(1(2(3(4(5(6(7(8(9(10(11(12))))))))))))"
        )) {
            doTest(markdown = "[x]($url)", html = "<p><a href=\"$url\">x</a></p>")
            doTest(markdown = "[x]($url)y", html = "<p><a href=\"$url\">x</a>y</p>")
            doTest(markdown = "[x]($url)[y]($url)", html = "<p><a href=\"$url\">x</a><a href=\"$url\">y</a></p>")
        }
    }

    @Test
    fun testAutolinkWithNestedParenthesesEndsAtDelimiter() {
        val url = "https://example.com/a_(b_(c))"
        doTest(markdown = "[$url](/u)", html = "<p><a href=\"/u\">$url</a></p>")
        for (tail in listOf("\nb", " b)", "\u00A0b", "<br>", "|b")) {
            doTest(markdown = "$url$tail", html = "<p><a href=\"$url\">$url</a>$tail</p>")
            doTest(markdown = "$url/d$tail", html = "<p><a href=\"$url/d\">$url/d</a>$tail</p>")
        }
        doTest(markdown = "$url*emph*", html = "<p><a href=\"$url*emph\">$url*emph</a>*</p>")
    }

    // The backticks that close a code span must not become a part of the link
    @Test
    fun testAutolinkWithNestedParenthesesInCodeSpan() {
        val url = "https://example.com/a_(b_(c))"
        doTest(markdown = "`$url`x)", html = "<p><code>$url</code>x)</p>")
        doTest(markdown = "``$url`d``x)", html = "<p><code>$url`d</code>x)</p>")
        doTest(markdown = "`https://example.com/a_(b_(c)`)", html = "<p><code>https://example.com/a_(b_(c)</code>)</p>")
        // The first opener is never closed, the second one is
        doTest(markdown = "`` a `$url`x)", html = "<p>`` a <code>$url</code>x)</p>")
    }

    @Test
    fun testAutolinkWithNestedParenthesesAfterUnclosedCodeSpanOpener() {
        val url = "https://example.com/a_(b_(c))"
        doTest(markdown = "`$url", html = "<p>`<a href=\"$url\">$url</a></p>")
        doTest(markdown = "`a $url/d b", html = "<p>`a <a href=\"$url/d\">$url/d</a> b</p>")
    }

    // The link must not run on over characters that can mean something else in Markdown
    @Test
    fun testAutolinkWithNestedParenthesesBeforeCodeSpan() {
        val url = "https://example.com/a_(b_(c))"
        doTest(markdown = "$url`code` x", html = "<p><a href=\"$url\">$url</a><code>code</code> x</p>")
        doTest(markdown = "$url/d`a b` x", html = "<p><a href=\"$url/d\">$url/d</a><code>a b</code> x</p>")
    }

    @Test
    fun testAutolinkWithNestedParenthesesInTableCell() {
        val url = "https://example.com/a_(b_(c))"
        for ((cell, html) in listOf(
            url to "<a href=\"$url\">$url</a>",
            "$url`c`" to "<a href=\"$url\">$url</a><code>c</code>",
            "$url\\|d" to "<a href=\"$url\">$url</a>|d"
        )) {
            doTest(
                markdown = "| a | b |\n|---|---|\n| $cell| next |",
                html = "<table><thead><tr><th>a</th><th>b</th></tr></thead><tbody><tr><td>$html</td><td>next</td></tr></tbody></table>"
            )
        }
    }

    @Test
    fun testInlineLinkWithEscapedAndNestedParenthesesInDestination() {
        doTest(markdown = "[x](https://example.com/a\\(b_(c)))", html = "<p><a href=\"https://example.com/a(b_(c)\">x</a>)</p>")
        doTest(markdown = "[x](https://example.com/a_(b_(c))\\))", html = "<p><a href=\"https://example.com/a_(b_(c)))\">x</a></p>")
    }

    @Test
    fun testAutolinkWithNestedParenthesesNextToBrackets() {
        val url = "https://example.com/a_(b_(c))"
        doTest(markdown = "[$url]x\n\n[$url]: /u", html = "<p><a href=\"/u\">$url</a>x</p>")
        doTest(markdown = "$url[y](/u)", html = "<p><a href=\"$url\">$url</a><a href=\"/u\">y</a></p>")
    }

    @Test
    fun testAutolinkWithNestedParenthesesInAngleBrackets() {
        val url = "www.example.com/a_(b_(c))"
        doTest(markdown = "<$url>", html = "<p><a href=\"$url\">$url</a></p>")
        doTest(markdown = "https://$url>b", html = "<p><a href=\"https://$url\">https://$url</a>&gt;b</p>")
    }

    @Test
    fun testAutolinkWithNestedParenthesesInTitle() {
        val url = "https://example.com/((a)"
        doTest(markdown = "[x](/u \"$url\")", html = "<p><a href=\"/u\" title=\"$url\">x</a></p>")
    }

    // The grammar takes a ")" after a "]" as plain text, so it matches these links as a whole, and nothing is added
    @Test
    fun testInlineLinkWithBracketsInsideNestedParenthesesInDestination() {
        for (url in listOf("https://example.com/(a(b[c]))", "https://example.com/(a(b[c])d)")) {
            doTest(markdown = "[x]($url)y", html = "<p><a href=\"$url\">x</a>y</p>")
        }
    }

    // A "$" or "=" after the last ")" may close math or a highlight, so it isn't a part of the link
    @Test
    fun testAutolinkWithNestedParenthesesInMath() {
        val url = "https://example.com/(a(b))"
        for (tail in listOf("", " text", ".", ", x", "&amp;")) {
            doTest(markdown = "\$$url\$$tail", html = "<p><span class=\"math\" inline = \"true\">$url</span>$tail</p>")
            doTest(markdown = "\$\$$url\$\$$tail", html = "<p><span class=\"math\" inline = \"false\">$url</span>$tail</p>")
            doTest(markdown = "\$$url/d\$$tail", html = "<p><span class=\"math\" inline = \"true\">$url/d</span>$tail</p>")
        }
    }

    @Test
    fun testAutolinkWithNestedParenthesesInHighlightAndStrikethrough() {
        val url = "https://example.com/a_(b_(c))"
        for (tail in listOf("", " text", ".", ", x", "&amp;")) {
            doTest(markdown = "==$url==$tail", html = "<p><mark><a href=\"$url\">$url</a></mark>$tail</p>")
            doTest(markdown = "~~$url~~$tail", html = "<p><span class=\"user-del\"><a href=\"$url\">$url</a></span>$tail</p>")
        }
    }

    @Test
    fun testAutolinkWithNestedParenthesesAndDollarOrEqualsSignInside() {
        for (url in listOf(
            "https://example.com/Products?\$filter=contains(tolower(Name),'x')&\$top=5",
            "https://example.com/Orders(Id=1,Items(Sku=(2)))/\$value",
            "https://example.com/?f=(a:(b:c))&q==1"
        )) {
            val escaped = url.replace("&", "&amp;")
            doTest(markdown = "$url tail", html = "<p><a href=\"$escaped\">$escaped</a> tail</p>")
            doTest(markdown = "[x]($url)y", html = "<p><a href=\"$escaped\">x</a>y</p>")
        }
    }

    // Without nested parentheses the grammar matches the whole link, and a "$" or "=" at its end is a part of it
    @Test
    fun testAutolinkWithoutNestedParenthesesEndsWithDollarOrEqualsSign() {
        for (url in listOf("https://example.com/a_(b)?c=", "https://example.com/a_(b)\$")) {
            doTest(markdown = "$url d", html = "<p><a href=\"$url\">$url</a> d</p>")
            doTest(markdown = "($url)", html = "<p>(<a href=\"$url\">$url</a>)</p>")
        }
    }

    // A character that ends the added part doesn't matter if the grammar has matched it
    @Test
    fun testAutolinkWithDelimiterBeforeNestedParentheses() {
        for ((char, href, text) in listOf(
            Triple("|", "%7C", "|"),
            Triple(">", "&gt;", "&gt;"),
            Triple("\"", "&quot;", "&quot;"),
            Triple("`", "%60", "`"),
            Triple("[", "[", "["),
            Triple("]", "]", "]"),
            Triple("\\", "%5C", "\\")
        )) {
            doTest(
                markdown = "https://example.com/x${char}y_(b_(c)) tail",
                html = "<p><a href=\"https://example.com/x${href}y_(b_(c))\">https://example.com/x${text}y_(b_(c))</a> tail</p>"
            )
        }
        for (url in listOf("https://example.com/?q[]=1&f=(a:(b:c))", "https://example.com/(a(b(c[d])))")) {
            val escaped = url.replace("&", "&amp;")
            doTest(markdown = "$url tail", html = "<p><a href=\"$escaped\">$escaped</a> tail</p>")
            doTest(markdown = "[x]($url)y", html = "<p><a href=\"$escaped\">x</a>y</p>")
        }
    }

    // A quote or a backtick at the end of what the grammar matches is no part of the link, even if a "(" is open
    @Test
    fun testAutolinkWithUnclosedParenthesisBeforeClosingQuoteOrBacktick() {
        val url = "https://example.com/((a)"
        doTest(markdown = "[x](/u \"$url.\")", html = "<p><a href=\"/u\" title=\"$url.\">x</a></p>")
        doTest(markdown = "`$url`&amp;)", html = "<p><code>$url</code>&amp;)</p>")
        doTest(markdown = "$url//\") b", html = "<p><a href=\"$url//\">$url//</a>&quot;) b</p>")
    }

    @Test
    fun testAutolinkWithSlashesBeforeUnmatchedClosingParenthesis() {
        val url = "https://example.com/a_(b)/"
        doTest(markdown = "$url/) b", html = "<p><a href=\"$url\">$url</a>/) b</p>")
    }

    private fun doPlainParagraphTests(vararg markdowns: String) {
        markdowns.forEach { markdown ->
            doTest(markdown = markdown, html = "<p>$markdown</p>")
        }
    }

    // IJPL-91041: a trailing entity reference is excluded from an autolink as a whole,
    // not just its closing semicolon
    @Test
    fun testAutolinkFollowedByEntityReference() = doTest(
        markdown = "https://travis-ci.com/TheAlgorithms/Java&nbsp;",
        html = "<p><a href=\"https://travis-ci.com/TheAlgorithms/Java\">https://travis-ci.com/TheAlgorithms/Java</a>\u00A0</p>"
    )

    @Test
    fun testLinkedImageFollowedByEntityReference() = doTest(
        markdown = "[![Build Status](https://api.travis-ci.com/TheAlgorithms/Java.svg?branch=master)](https://travis-ci.com/TheAlgorithms/Java)&nbsp;",
        html = "<p><a href=\"https://travis-ci.com/TheAlgorithms/Java\">" +
                "<img src=\"https://api.travis-ci.com/TheAlgorithms/Java.svg?branch=master\" alt=\"Build Status\" /></a>\u00A0</p>"
    )

    @Test
    fun testAutolinkFollowedByMultipleEntityReferences() = doTest(
        markdown = "https://example.com/a&amp;&nbsp;",
        html = "<p><a href=\"https://example.com/a\">https://example.com/a</a>&amp;\u00A0</p>"
    )

    @Test
    fun testAutolinkKeepsAmpersandWithoutEntityName() = doTest(
        markdown = "https://example.com/foo&;",
        html = "<p><a href=\"https://example.com/foo&amp;\">https://example.com/foo&amp;</a>;</p>"
    )

    @Test
    fun testSfmAutolinkFollowedByEntityReference() {
        // SFM only linkifies a URL followed by whitespace or punctuation; with the entity
        // excluded from the autolink, the following '&' glues into a word, so no link is made
        // (just like `www.foo.com&nbsp;`), instead of an autolink with `&nbsp` inside the URL
        object : SpecTest(SFMFlavourDescriptor()) {}.doTest(
            markdown = "https://travis-ci.com/TheAlgorithms/Java&nbsp;",
            html = "<p>https://travis-ci.com/TheAlgorithms/Java\u00A0</p>"
        )
    }

    // A backtick inside an autolink cannot open a code span, so it must not split a later HTML tag
    @Test
    fun testCommonMarkBacktickInAutolinkDoesNotSplitHtmlTag() {
        object : SpecTest(CommonMarkFlavourDescriptor()) {}.doTest(
            markdown = "<http://foo/`> <a title=\"`\">x</a>",
            html = "<p><a href=\"http://foo/%60\">http://foo/`</a> <a title=\"`\">x</a></p>"
        )
    }

    // IJPL-99067: an email autolink may start with a character that otherwise opens an inline element
    @Test
    fun testEmailAutolinkStartingWithInlineDelimiter() {
        for (flavour in listOf(CommonMarkFlavourDescriptor(), org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor(), SFMFlavourDescriptor())) {
            for (email in listOf("*foo@bar.com", "_foo@bar.com", "`foo@bar.com", "~foo@bar.com", "a_b*c@bar.com")) {
                object : SpecTest(flavour) {}.doTest(
                    markdown = "<$email>",
                    html = "<p><a href=\"mailto:${email.replace("`", "%60")}\">$email</a></p>"
                )
            }
        }
    }

    // A restarted lexer must not remember a code span opener from the previous input
    @Test
    fun testLexerResetClearsCodeSpanTracking() {
        for (lexer in listOf(MarkdownLexer(_MarkdownLexer()), MarkdownLexer(_GFMLexer()))) {
            lexer.start("`unclosed")
            lexer.start("<a title=\"`\">x</a>")
            assertEquals(MarkdownTokenTypes.HTML_TAG, lexer.type)
        }
    }

    // Only the first tag crossing a code span closer is split after "<"; a later one crossing the same closer
    // is returned up to the closer at once, so a run of such tags is not rescanned quadratically
    @Test
    fun testTagsCrossingSameCodeSpanCloserAreNotRescanned() {
        for (lexer in listOf(MarkdownLexer(_MarkdownLexer()), MarkdownLexer(_GFMLexer()))) {
            lexer.start("`<?<?`?>")
            val tokens = mutableListOf<String>()
            while (lexer.type != null) {
                tokens += "${lexer.type}('${lexer.originalText.subSequence(lexer.tokenStart, lexer.tokenEnd)}')"
                lexer.advance()
            }
            assertEquals(
                listOf("Markdown:BACKTICK('`')", "Markdown:<('<')", "Markdown:TEXT('?<?')", "Markdown:BACKTICK('`')",
                    "Markdown:TEXT('?')", "Markdown:>('>')"),
                tokens
            )
        }
    }

    @Test
    fun testLinkDefinitionDestinationWithSpaces() = doTest(
        markdown = "[document]: <./docs/path with spaces>\n\n[link][document]",
        html = "<p><a href=\"./docs/path%20with%20spaces\">link</a></p>"
    )

    // IJPL-94560
    @Test
    fun testHtmlTagWithAttributesOnSeparateLines() {
        for (tag in listOf(
            "<img alt=\"Choose network storage subtype.\" \nwidth=\"1000\" \nsrc=\"Images/a.png\" \ntitle=\"Select.\"/>",
            "<img\n  src=\"a.png\"\n  alt=\"a\"\n/>"
        )) {
            doTest(markdown = tag, html = "<p>$tag</p>")
        }
        doTest(
            markdown = "- <img src=\"a.png\"\n  alt=\"a\"/>",
            html = "<ul>\n<li><img src=\"a.png\"\n  alt=\"a\"/></li>\n</ul>"
        )
    }
}
