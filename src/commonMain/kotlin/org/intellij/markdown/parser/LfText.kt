package org.intellij.markdown.parser

/**
 * A text whose line endings are all LF, the only ones that the lexers and the block parser know, and the way back from
 * its offsets to those of the source it was made from.
 *
 * @param crlfOffsets the offset in [text] of every LF that is a CRLF in the source, in ascending order
 */
internal class LfText(val text: CharSequence, private val crlfOffsets: List<Int> = emptyList()) {
    fun sourceOffset(offset: Int): Int {
        val index = crlfOffsets.binarySearch(offset)
        val crlfsBefore = if (index < 0) -index - 1 else index
        return offset + crlfsBefore
    }

    companion object {
        /** Replaces each CRLF and each lone CR of [source] by LF. Does not copy a text without CR. */
        fun from(source: CharSequence): LfText {
            if (source.indexOf('\r') == -1) return LfText(source)

            val text = StringBuilder(source.length)
            val crlfOffsets = ArrayList<Int>()
            for (i in source.indices) {
                val c = source[i]
                if (c == '\n' && i > 0 && source[i - 1] == '\r') {
                    crlfOffsets.add(text.length - 1)
                } else {
                    text.append(if (c == '\r') '\n' else c)
                }
            }
            return LfText(text, crlfOffsets)
        }
    }
}
