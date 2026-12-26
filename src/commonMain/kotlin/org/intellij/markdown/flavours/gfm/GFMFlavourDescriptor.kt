package org.intellij.markdown.flavours.gfm

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getParentOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.commonmark.CommonMarkFlavourDescriptor
import org.intellij.markdown.flavours.gfm.lexer.LatexDelimiterLexer
import org.intellij.markdown.flavours.gfm.lexer._GFMLexer
import org.intellij.markdown.html.*
import org.intellij.markdown.html.entities.EntityConverter
import org.intellij.markdown.lexer.MarkdownLexer
import org.intellij.markdown.parser.LinkMap
import org.intellij.markdown.parser.MarkerProcessorFactory
import org.intellij.markdown.parser.sequentialparsers.EmphasisLikeParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParser
import org.intellij.markdown.parser.sequentialparsers.SequentialParserManager
import org.intellij.markdown.parser.sequentialparsers.impl.*

/**
 * GitHub Markdown spec based flavour, to be used as a base for other flavours.
 *
 * @param useSafeLinks `true` if all rendered links should be checked for XSS and `false` otherwise.
 * See [makeXssSafeDestination]
 *
 * @param absolutizeAnchorLinks `true` if anchor links (e.g. `#foo`) should be resolved against `baseURI` and
 * `false` otherwise
 *
 * @param makeHttpsAutoLinks enables use of HTTPS schema for auto links.
 *
 * @param useTagFilter `true` if the GFM tagfilter extension should be applied when rendering raw HTML and `false`
 * otherwise. When enabled, the leading `<` of the disallowed raw HTML tags (`title`, `textarea`, `style`, `xmp`,
 * `iframe`, `noembed`, `noframes`, `script`, `plaintext`) is replaced with `&lt;`.
 * See [Disallowed Raw HTML (extension)](https://github.github.com/gfm/#disallowed-raw-html-extension-)
 *
 * @param lazyContinuation `true` if an unmarked line may continue a paragraph inside a block quote.
 *
 * @param useLatexDelimiters recognize `\(...\)` and `\[...\]` as inline and block math within a paragraph.
 */
open class GFMFlavourDescriptor(
        useSafeLinks: Boolean = true,
        absolutizeAnchorLinks: Boolean = false,
        private val makeHttpsAutoLinks: Boolean = false,
        private val useTagFilter: Boolean = false,
        private val lazyContinuation: Boolean = true,
        private val useLatexDelimiters: Boolean = false,
) : CommonMarkFlavourDescriptor(useSafeLinks, absolutizeAnchorLinks) {
    /**
     * For ABI compatibility.
     */
    constructor(
            useSafeLinks: Boolean = true,
            absolutizeAnchorLinks: Boolean = false,
            makeHttpsAutoLinks: Boolean = false
    ) : this(useSafeLinks, absolutizeAnchorLinks, makeHttpsAutoLinks, useTagFilter = false)

    constructor(
            useSafeLinks: Boolean = true,
            absolutizeAnchorLinks: Boolean = false,
            makeHttpsAutoLinks: Boolean = false,
            useTagFilter: Boolean = false,
    ) : this(useSafeLinks, absolutizeAnchorLinks, makeHttpsAutoLinks, useTagFilter, lazyContinuation = true)

    constructor(
            useSafeLinks: Boolean = true,
            absolutizeAnchorLinks: Boolean = false,
            makeHttpsAutoLinks: Boolean = false,
            useTagFilter: Boolean = false,
            lazyContinuation: Boolean = true,
    ) : this(useSafeLinks, absolutizeAnchorLinks, makeHttpsAutoLinks, useTagFilter, lazyContinuation, false)

    override val markerProcessorFactory: MarkerProcessorFactory =
            GFMMarkerProcessor.Factory.withLazyContinuation(lazyContinuation)

    override fun createInlinesLexer(): MarkdownLexer {
        val lexer = _GFMLexer()
        return MarkdownLexer(if (useLatexDelimiters) LatexDelimiterLexer(lexer, mathParsers) else lexer)
    }

    private val mathParsers = object : SequentialParserManager() {
        override fun getParserSequence(): List<SequentialParser> {
            return listOf(AutolinkParser(listOf(MarkdownTokenTypes.AUTOLINK, MarkdownTokenTypes.EMAIL_AUTOLINK, GFMTokenTypes.GFM_AUTOLINK)),
                    BacktickParser(),
                    MathParser())
        }
    }

    override val sequentialParserManager = object : SequentialParserManager() {
        override fun getParserSequence(): List<SequentialParser> {
            return mathParsers.getParserSequence() + listOf(
                    ImageParser(),
                    InlineLinkParser(),
                    ReferenceLinkParser(),
                    EmphasisLikeParser(EmphStrongDelimiterParser(), StrikeThroughDelimiterParser(), HighlightDelimiterParser()))
        }
    }

    override fun createHtmlGeneratingProviders(linkMap: LinkMap,
                                               baseURI: URI?): Map<IElementType, GeneratingProvider> {
        val tagFilterProviders: Map<IElementType, GeneratingProvider> = if (useTagFilter) {
            hashMapOf(
                    MarkdownElementTypes.HTML_BLOCK to GFMHtmlBlockGeneratingProvider,
                    MarkdownTokenTypes.HTML_TAG to GFMInlineHtmlGeneratingProvider
            )
        } else {
            emptyMap()
        }

        return super.createHtmlGeneratingProviders(linkMap, baseURI) + tagFilterProviders + hashMapOf(
                GFMElementTypes.STRIKETHROUGH to object : EqualDelimiterTrimmingInlineTagProvider("span", GFMTokenTypes.TILDE) {
                    override fun openTag(visitor: HtmlGenerator.HtmlGeneratingVisitor, text: String, node: ASTNode) {
                        visitor.consumeTagOpen(node, tagName, "class=\"user-del\"")
                    }
                },

                GFMElementTypes.HIGHLIGHT to EqualDelimiterTrimmingInlineTagProvider("mark", GFMTokenTypes.EQUALS),

                GFMElementTypes.TABLE to TablesGeneratingProvider(),

                GFMTokenTypes.CELL to TrimmingInlineHolderProvider(),
                MarkdownTokenTypes.BLOCK_QUOTE to TableAwareBlockQuoteMarkerProvider(),
                MarkdownElementTypes.CODE_SPAN to TableAwareCodeSpanGeneratingProvider(),

                GFMTokenTypes.GFM_AUTOLINK to object : GeneratingProvider {
                    override fun processNode(visitor: HtmlGenerator.HtmlGeneratingVisitor, text: String, node: ASTNode) {
                        val linkText = node.getTextInNode(text)

                        // #28: do not render GFM autolinks under link titles
                        // (though it's "OK" according to CommonMark spec)
                        if (node.getParentOfType(MarkdownElementTypes.LINK_LABEL,
                                        MarkdownElementTypes.LINK_TEXT) != null) {
                            visitor.consumeHtml(linkText)
                            return
                        }

                        // according to GFM_AUTOLINK rule in lexer, link either starts with scheme or with 'www.'
                        val absoluteLink = if (hasSchema(linkText)) linkText else {
                            if (makeHttpsAutoLinks) {
                                "https://$linkText"
                            } else {
                                "http://$linkText"
                            }
                        }

                        val link = EntityConverter.replaceEntities(linkText, true, false)
                        val normalizedDestination = LinkMap.normalizeDestination(absoluteLink, false).let {
                            if (useSafeLinks) makeXssSafeDestination(it) else it
                        }
                        visitor.consumeTagOpen(node, "a", "href=\"$normalizedDestination\"")
                        visitor.consumeHtml(link)
                        visitor.consumeTagClose("a")
                    }

                    private fun hasSchema(linkText: CharSequence): Boolean {
                        val index = linkText.indexOf('/')
                        if (index == -1) return false
                        return index != 0
                                && index + 1 < linkText.length
                                && linkText[index - 1] == ':'
                                && linkText[index + 1] == '/'
                    }
                },

                MarkdownElementTypes.LIST_ITEM to CheckedListItemGeneratingProvider(),

                GFMElementTypes.INLINE_MATH to MathGeneratingProvider(inline = true),
                GFMElementTypes.BLOCK_MATH to MathGeneratingProvider()
          )
    }
}
