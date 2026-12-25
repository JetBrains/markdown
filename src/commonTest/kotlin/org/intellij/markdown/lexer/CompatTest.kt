package org.intellij.markdown.lexer

import org.intellij.markdown.lexer.Compat.forEachCodePoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class CompatTest {
    @Test
    fun testMixedCodePoints() {
        val codes = mutableListOf<Int>()
        "A\uD83D\uDE00\u03A9\uD834\uDD1Ez".forEachCodePoint { codes.add(it) }

        assertEquals(listOf(0x41, 0x1F600, 0x03A9, 0x1D11E, 0x7A), codes)
    }

    @Test
    fun testEmptySequence() {
        "".forEachCodePoint { fail("Unexpected code point $it") }
    }
}
