package io.github.h1son5633.melo

import io.github.h1son5633.melo.util.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesStandardLrc() {
        val lyrics = LrcParser.parse("[00:01.00]第一行\n[00:02.50]第二行\n[ti:标题]")
        assertEquals(2, lyrics.lines.size)
        assertEquals(1000L, lyrics.lines[0].timeMs)
        assertEquals(2500L, lyrics.lines[1].timeMs)
        assertEquals("第二行", lyrics.lines[1].text)
    }

    @Test
    fun parsesWordTimed() {
        val lyrics = LrcParser.parse("[00:01.00]<00:01.00>逐<00:01.50>字")
        assertTrue(lyrics.wordTimed)
        assertEquals("逐字", lyrics.lines[0].text)
    }

    @Test
    fun emptyInput() {
        assertTrue(LrcParser.parse(null).lines.isEmpty())
        assertTrue(LrcParser.parse("").lines.isEmpty())
    }
}
