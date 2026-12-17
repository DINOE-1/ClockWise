package com.dinoe.clockwise.ai

/**
 * Splits the trailing `NEXT: a | b | c` line off a model reply. The model writes its follow-up
 * suggestions inside its own answer, so the app needs no second request: this parser removes the
 * marker from the visible text and hands the items to the screen.
 *
 * Only the last non-blank line may be the marker. The token itself tolerates the Markdown a model
 * adds on its own — emphasis, heading marks and any case — and a line without items is not a marker
 * at all, so a reply that merely mentions NEXT keeps its text unchanged.
 */
object AiSuggestionParser {
    /** A reply can offer at most this many follow-up messages. */
    const val MAX_SUGGESTIONS = 3

    /** Longer items are cut, because a pill has one line. */
    const val MAX_SUGGESTION_CHARS = 60

    /** Marks models wrap the token in: headings, emphasis, quotes and code ticks. */
    private const val MARKS = "#*_`~>"

    /** The model text split into what the reader sees and the suggestions beside it. */
    data class Parsed(
        val text: String,
        val suggestions: List<String>,
    )

    fun parse(raw: String): Parsed {
        val lines = raw.lines()
        val markerIndex = lines.indexOfLast { it.isNotBlank() }
        if (markerIndex < 0) return Parsed(raw, emptyList())
        val body = markerBodyOf(lines[markerIndex]) ?: return Parsed(raw, emptyList())
        val suggestions = body
            .split('|')
            .map { item -> trimMarks(item) }
            .filter { it.isNotEmpty() }
            .take(MAX_SUGGESTIONS)
            .map { it.take(MAX_SUGGESTION_CHARS) }
        if (suggestions.isEmpty()) return Parsed(raw, emptyList())
        val text = lines.take(markerIndex).joinToString("\n").trimEnd()
        return Parsed(text, suggestions)
    }

    /** The reply as it should be shown, marker removed. */
    fun strip(raw: String): String = parse(raw).text

    /**
     * What follows the marker token on [line], or null when the line is not a marker. Leading and
     * trailing marks are ignored so `**NEXT:**` and `### NEXT:` read the same as `NEXT:`.
     */
    private fun markerBodyOf(line: String): String? {
        var start = 0
        while (start < line.length && (line[start].isWhitespace() || line[start] in MARKS)) start++
        if (!line.regionMatches(start, "next", 0, 4, ignoreCase = true)) return null
        var colon = start + 4
        while (colon < line.length && line[colon] in MARKS) colon++
        if (colon >= line.length || line[colon] != ':') return null
        return line.substring(colon + 1)
    }

    /** An item without the whitespace and emphasis a model may wrap it in. */
    private fun trimMarks(item: String): String = item.trim { it.isWhitespace() || it in MARKS }
}
