# IntelliJ Markdown Changelog

## [Unreleased]
- Render reference links correctly when generating HTML from a `StreamingMarkdownFile` root
- Keep the document length in sync with the tree during cancellation checks and reject recursive appends to the same streaming file
- Drop the indentation of paragraph continuation lines from the rendered HTML (CommonMark examples 40, 192 and 193)
- Decode a named character reference that expands to more than one code point, such as `&ngE;`, as the whole expansion instead of its first code point
- Decode character references above U+FFFF, such as `&#x1F600;` or `&Afr;`, to the right character instead of a truncated one, and replace `&#0;`, surrogates and out of range numeric references with U+FFFD as required by CommonMark
- Parse an ATX heading followed by `---` or `===` as a heading, not as setext content (IJPL-94630)
- Close emphasis, strikethrough and highlight right after an escaped delimiter character, as in `**Name\***`
- Add `lazyContinuation` parameter to GFM flavor
- Strike through single-tilde text such as `~abc~` or `abc~abc~` when its opening tilde is the first emphasis-like delimiter of the paragraph
- Parse a thematic break followed by `---` or `===`, such as `----` before `--------`, as a thematic break, not as setext content
- End a code span at the first backtick string of the same length, also when it is inside an HTML tag, such as `` `Class<?>` `` (IJPL-262140)
- Parse GFM inline math delimited by dollar signs and backticks after punctuation, as in `` ($`x+y`$) ``
- Keep a `>` at the start of ATX heading content, as in `# > a`, as text instead of dropping it as a block quote marker; GFM table cells starting with `>` now get the same tokens
- Parse a link reference definition whose `<...>` destination contains spaces, such as `[foo]: <my url>` (IJPL-93503)
- Parse `[foo]: <bar>(baz)` as a paragraph, since a link title must be separated from its destination by whitespace
- Allow nested parentheses in the destination of a link reference definition, such as `[x]: /u(a(b))`, and reject a destination with an unclosed parenthesis
- Escape `<`, `>`, `&` and `"` in the HTML of math expressions, so that `$a <b$` keeps its text (IJPL-184013)
- Keep the extra indent of a GFM table separator line out of the `TABLE_SEPARATOR` token, as for the other rows (IJPL-61)
- Parse multiline HTML (IJPL-94560)
- Check for cancellation once per 1024 comparisons
- Render email autolinks such as `<foo@bar.example.com>` as `mailto:` links (IJPL-99067)
- Parse `[link](/url (a(b))` as text, since a link title in parentheses may contain `(` only if it is backslash-escaped; the same goes for images and link reference definitions
- Parse a link whose `<...>` destination contains a line ending as text, as in `[link](<foo` followed by `bar>)` on the next line
- Case fold link labels like commonmark.js, so that `[ẞ]` matches the definition `[SS]: /url`
- Parse only the innermost of nested links as a link, as in `[foo [bar](/uri)](/uri)` or `[foo [bar](/uri)][ref]`, since links may not contain other links
- Leave `StreamingMarkdownFile` unchanged when `append` is cancelled so the chunk can be retried (#274)
- Accept CRLF and bare CR line endings in `MarkdownParser#parse` and `StreamingMarkdownFile`; AST offsets still refer to the text that was passed in (#49)
- Parse a paragraph of several lines followed by `---` or `===` as one setext heading, as required by CommonMark, instead of a paragraph and a thematic break or literal `===`
- Keep a line without `>` right after the title of a GitHub alert in the alert, as GitHub does, if it can continue a paragraph (#270)
- Don't parse a line with only spaces or tabs followed by `---`, `-` or `===` as an empty setext heading (#297)
- Render CommonMark code spans as the spec requires: keep a trailing backslash, as in `` `C:\` ``, keep the literal backtick of ``` \``foo` ```, turn each line ending and the indentation after it into one space, and strip only one space from each side when the content both begins and ends with a space; the Space flavour (`SFMFlavourDescriptor`) now also keeps that backslash and backtick, and the GFM and Space flavours now also drop that indentation, and strip these spaces around whitespace such as a tab or a no-break space
- Deprecate `replaceNewLines` and `trimForCodeSpan` in `TableAwareCodeSpanGeneratingProvider`, which no longer calls them

## [0.7.18]

- Recognize a single indented `-` after a list item's text as an empty nested list item
- Add `MarkdownParser#parseBlock`, which parses one top-level block at the time

## [0.7.17]
- `StreamingMarkdownFile` tree differs from a full parse for indented code after a blank line
- Fix `"more than one root?"` parser exception on an unclosed HTML comment inside a block quote or list (for IJPL-258292)
- Fix quadratic parse time on long inputs, including emphasis delimiters, indented code blocks, blank-line runs, and Native URL destinations
- Keep ordered markers such as `2)` or `2.` inside an existing paragraph unless the list starts with `1`, as required by CommonMark/GFM (IJPL-96524)
- Keep a streamed paragraph whole across a line holding whitespace other than spaces and tabs, such as `\r` with CRLF line endings, instead of splitting it depending on how the text was chunked

## [0.7.16]
- Add `BlockQuoteProvider(lazyContinuation = false)`, which ends a block quote at a line without the `>` marker instead of continuing its paragraph
- Parse the `>` markers on the continuation lines of a block quote as `BLOCK_QUOTE` tokens instead of `WHITE_SPACE`
- Fix quadratic inline parse time on text full of link or image candidates that never form one, such as nested `[...]` brackets or `[...](` with an unclosed destination or title (IJPL-96392)

## [0.7.15]
- Add support for `==text==` highlighting to the GFM flavour, rendered as `<mark>` (IJPL-175082)
- Exclude a trailing entity reference like `&nbsp;` from a GFM autolink instead of swallowing it into the URL (IJPL-91041)
- Allow non-ASCII letters everywhere in a GFM autolink host, so a word following the domain is not split in the middle and Unicode domains are linked whole (IJPL-91081)
- Keep a block that spans the streaming parser's stable boundary whole instead of dropping it
- Keep a list at the end of the streamed text open, so a later item joins it instead of starting a second list
- Don't end a list at two consecutive blank lines — the rule was removed in CommonMark spec 0.26 (IJPL-96507)

## [0.7.14]
- Fix cubic parse time on deeply nested lists and block quotes in `CommonMarkdownConstraints`
- Accept a white space and a new line next to a `$$` block math delimiter (IJPL-255807)

## [0.7.13]
- Merge adjacent tokens inside a link destination so it stays a single `TEXT` node (IJPL-172056)

## [0.7.12]
- End a link label at a blank line, also when the line ends with a carriage return

## [0.7.11]
- Prevent intersecting nodes for broken links
- Don't include [] in a link label if on new line
- Remove lazy parsing experimental API
- Make the GFM tagfilter extension opt-in (disabled by default) via `GFMFlavourDescriptor(useTagFilter = true)`

## [0.7.10]
- [#211] Add support for the GFM tagfilter extension
- Treat emphasize inside link destination as text
- [#196] Fix GFM dollar math delimiter parsing
- Add experimental API for lazy parsing 

## [0.7.9]
- [#210] Accept a `CancellationToken` in `EmptyStreamingMarkdownFile`
- [#178] Fixed GraalVM Native 17 compilation issues caused by the large HTML entity map
- [#167] Generate HTML with `code-line line-added`/`line-deleted` classes for added/deleted lines in `diff` / `patch` blocks
- Support tables inside list items
- [#197] Android compatibility issues

## [0.7.8]
- Pass `CancellationToken` to `TopLevelBuilder`
- Render nested code fences correctly
- Recognize ‘username@host’ as part of url
- Require link label to immediately follow link text

## [0.7.7]
- [#201] Support rendering > as literal text inside GFM table cells

## [0.7.6]
- Use `CharSequence` where possible instead of `String`
- Fixed link-related parser freezes

## [0.7.5]
- Added support for GitHub alert syntax
- [#185] Added a streaming markdown parser
- [#182] Fixed HTML block parsing at the end of a file after a trailing blank line
- Fixed parsing of hyperlinks with double round brackets

## [0.7.4]
- [#165] Added support for GFM strikethrough inlines with a single tilde

## [0.7.3]
- Removed fastutil dependency
- Updated Kotlin version to `2.0.0`

## [0.7.2]
- Fixed handling of html entities inside mathematical expressions 

## [0.7.1]
- Fixed parsing of code spans with backslashes and spaces
- Updated mathematical expressions in GFM to trim surrounding backticks and whitespaces

## [0.7.0]
- [#133] Added support for mathematical expressions in GFM
- [#140] Added wasmJs target
- [#146] Added linuxArm64 target
- [#149] Fixed parsing of code spans with backslashes and spaces

## [0.6.1]
- [#141] Added support for cancellation of the parsing process

## [0.6.0]
- [#135] Fixed node creation for zero-length table cells

## [0.5.2]
- [#130] Fixed segfault caused by lexer companion object initialization on native targets

## [0.5.1]
- [#127] Migrated lexer to the optional BitSet
- [#129] Fixed parsing of auto-link lexing to stop at opening angle bracket

## [0.5.0]
- Updated Kotlin version to `1.9.0` and set the project language level to `1.7`
- [#121] Fixed legacy mode warnings from JS artifacts

## [0.4.1]
- [#117] Fixed exceptions caused by the table pipes regex in Safari

## [0.4.0]
- Added the ability to provide a custom way of obtaining opening info for code fence delimiters

## [0.3.6]
- [#114] Added support for HTTPS urls in GFM auto links without explicitly defined schema
- Fixed binary compatibility issues caused by `MarkdownParser(MarkdownFlavourDescriptor)` constructor

## [0.3.5]
- [#48] Updated table parsing constraints to allow creating tables with less than 3 dashes in delimiter row

## [0.3.4]
- [[IDEA-283181](https://youtrack.jetbrains.com/issue/IDEA-283181)] Fixed incorrect handling of escaped pipes in code spans inside table cells

## [0.3.3]
- [#108] Fixed incorrect handling of escaped pipes inside tables
- [#111] Fixed public type of `GFMFlavourDescriptor.markerProcessorFactory`
