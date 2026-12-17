package com.dinoe.clockwise.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reply/marker split: what the transcript shows and what the pills carry. */
class AiSuggestionParserTest {
    @Test
    fun markerLineIsStrippedAndItemsReturned() {
        val parsed = AiSuggestionParser.parse(
            "已幫你加好鬧鐘。\nNEXT: 查看明天的行程 | 幫我加 7:30 的鬧鐘",
        )

        assertEquals("已幫你加好鬧鐘。", parsed.text)
        assertEquals(listOf("查看明天的行程", "幫我加 7:30 的鬧鐘"), parsed.suggestions)
    }

    @Test
    fun replyWithoutAMarkerIsUnchanged() {
        val raw = "鬧鐘設好了，還有別的事嗎？"

        val parsed = AiSuggestionParser.parse(raw)

        assertEquals(raw, parsed.text)
        assertTrue(parsed.suggestions.isEmpty())
    }

    @Test
    fun emphasisLowercaseAndHeadingMarkersAreAllRecognized() {
        assertEquals(listOf("a", "b"), AiSuggestionParser.parse("ok\n**NEXT:** a | b").suggestions)
        assertEquals("ok", AiSuggestionParser.parse("ok\n**NEXT:** a | b").text)
        assertEquals(listOf("x"), AiSuggestionParser.parse("ok\nnext: x").suggestions)
        assertEquals(listOf("y"), AiSuggestionParser.parse("ok\n### NEXT: y").suggestions)
    }

    @Test
    fun moreThanThreeItemsKeepsTheFirstThree() {
        val parsed = AiSuggestionParser.parse("done\nNEXT: a | b | c | d | e")

        assertEquals(listOf("a", "b", "c"), parsed.suggestions)
        assertEquals("done", parsed.text)
    }

    @Test
    fun blankItemsAreDroppedAndLongItemsAreCapped() {
        val long = "長".repeat(80)

        val parsed = AiSuggestionParser.parse("done\nNEXT: a |  | $long |   | b")

        assertEquals(3, parsed.suggestions.size)
        assertEquals("a", parsed.suggestions[0])
        assertEquals(AiSuggestionParser.MAX_SUGGESTION_CHARS, parsed.suggestions[1].length)
        assertEquals(long.take(AiSuggestionParser.MAX_SUGGESTION_CHARS), parsed.suggestions[1])
        assertEquals("b", parsed.suggestions[2])
    }

    @Test
    fun markerWithoutItemsLeavesTheTextAlone() {
        val raw = "done\nNEXT:"

        val parsed = AiSuggestionParser.parse(raw)

        assertEquals(raw, parsed.text)
        assertTrue(parsed.suggestions.isEmpty())

        val blanks = AiSuggestionParser.parse("done\nNEXT:  |  ")
        assertEquals("done\nNEXT:  |  ", blanks.text)
        assertTrue(blanks.suggestions.isEmpty())
    }

    @Test
    fun theWordNextMidLineIsNotAMarker() {
        val raw = "The NEXT step is to pick a time."

        val parsed = AiSuggestionParser.parse(raw)

        assertEquals(raw, parsed.text)
        assertTrue(parsed.suggestions.isEmpty())
    }

    @Test
    fun onlyTheLastNonBlankLineCanBeTheMarker() {
        val raw = "NEXT: a | b\n中間的行\n最後一行"

        val parsed = AiSuggestionParser.parse(raw)

        assertEquals(raw, parsed.text)
        assertTrue(parsed.suggestions.isEmpty())
    }

    @Test
    fun blankLinesAfterTheMarkerAreTrimmed() {
        assertEquals("done", AiSuggestionParser.parse("done\n\nNEXT: a | b\n\n").text)
        assertEquals("done", AiSuggestionParser.strip("done\nNEXT: a | b"))
    }
}
