package org.intellij.markdown.html.entities

import org.intellij.markdown.lexer.Compat
import kotlin.text.Regex

object EntityConverter {
    private const val escapeAllowedString = """!"#\$%&'\(\)\*\+,\-.\/:;<=>\?@\[\\\]\^_`{\|}~"""
    private val replacements: Map<Char, String> = mapOf(
        '"' to "&quot;",
        '&' to "&amp;",
        '<' to "&lt;",
        '>' to "&gt;"
    )

    private val REGEX = Regex("""&(?:([a-zA-Z0-9]+)|#([0-9]{1,7})|#[xX]([a-fA-F0-9]{1,6}));|(["&<>])""")
    private val REGEX_ESCAPES = Regex("${REGEX.pattern}|\\\\([${escapeAllowedString}])")

    internal fun isEntityReference(text: CharSequence, start: Int, end: Int): Boolean {
        // The longest HTML name has 31 characters, plus '&' and ';'.
        if (end - start !in 3..33 || text[start] != '&' || text[end - 1] != ';') return false
        val candidate = text.subSequence(start, end).toString()
        return if (candidate[1] == '#') REGEX.matches(candidate) else candidate in Entities.map
    }

    fun replaceEntities(text: CharSequence, processEntities: Boolean, processEscapes: Boolean): String {
        return (if (processEscapes)
            REGEX_ESCAPES
        else
            REGEX).replace(text) { match ->
            val g = match.groups
            if (g.size > 5 && g[5] != null) {
                val char = g[5]!!.value[0]
                replacements[char] ?: char.toString()
            } else
                if (g[4] != null) {
                    replacements[g[4]!!.value[0]] ?: match.value
                } else {
                    // A few named references expand to more than one code point, such as `&ngE;`.
                    // They cannot be represented in [Entities.map], which holds one code point.
                    val expansion = if (processEntities && g[1] != null) Entities.multi[match.value] else null
                    if (expansion != null) {
                        // The expansion is escaped like any other text. `&nvlt;` is `<` followed by a combining
                        // character, and its `<` must not reach the HTML raw.
                        return@replace expansion.map { replacements[it] ?: it.toString() }.joinToString("")
                    }

                    val code = if (!processEntities) {
                        null
                    } else if (g[1] != null) {
                        Entities.map[match.value]
                    } else if (g[2] != null) {
                        g[2]!!.value.toInt()
                    } else if (g[3] != null) {
                        g[3]!!.value.toInt(16)
                    } else {
                        null
                    }

                    if (code != null) {
                        val string = Compat.codePointToString(if (isValidCodePoint(code)) code else REPLACEMENT_CHARACTER)
                        replacements[string[0]] ?: string
                    } else {
                        "&amp;${match.value.substring(1)}"
                    }

                }
        }
    }

    /**
     * Escapes `"`, `&`, `<` and `>` in [text], but keeps a numeric character reference and a known named one, such as `&lt;`.
     * The browser then decodes a reference with all its code points.
     */
    internal fun escapeKeepingEntities(text: CharSequence): String {
        return REGEX.replace(text) { match ->
            when {
                match.groups[4] != null -> replacements.getValue(match.value[0])
                match.groups[1] != null && match.value !in Entities.map -> "&amp;${match.value.substring(1)}"
                else -> match.value
            }
        }
    }

    private const val REPLACEMENT_CHARACTER = 0xFFFD

    private fun isValidCodePoint(code: Int): Boolean =
        code in 1..0x10FFFF && code !in 0xD800..0xDFFF
}
