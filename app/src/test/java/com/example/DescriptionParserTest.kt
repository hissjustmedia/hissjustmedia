package com.example

import com.example.data.model.DescriptionParser
import com.example.data.model.DescriptionToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DescriptionParserTest {

    @Test
    fun `extractFeaturedHashtags returns 0, 1, 2, or max 3 unique hashtags and ignores url fragments`() {
        assertEquals(emptyList<String>(), DescriptionParser.extractFeaturedHashtags(""))
        assertEquals(
            emptyList<String>(),
            DescriptionParser.extractFeaturedHashtags("Visit https://example.com/page#sectionNow for details")
        )
        assertEquals(
            listOf("#Baku"),
            DescriptionParser.extractFeaturedHashtags("Salam #Baku dostlar")
        )
        assertEquals(
            listOf("#Baku", "#Music"),
            DescriptionParser.extractFeaturedHashtags("Salam #Baku #Music #baku")
        )
        assertEquals(
            listOf("#First", "#Second", "#Third"),
            DescriptionParser.extractFeaturedHashtags("Text #First #Second #Third #Fourth #Fifth")
        )
    }

    @Test
    fun `cleanDescriptionHtml unwraps youtube redirect links and preserves hashtags`() {
        val rawHtml = """
            Salam dostlar!<br><br>
            Sayt: <a href="https://www.youtube.com/redirect?event=video_description&amp;q=https%3A%2F%2Fexample.com%2Ftest&amp;redir_token=abc">example.com/test</a><br>
            <a href="/hashtag/azerbaijan">#Azerbaijan</a> <a href="/hashtag/music">#Music</a>
        """.trimIndent()

        val cleaned = DescriptionParser.cleanDescriptionHtml(rawHtml)
        assertTrue(cleaned.contains("https://example.com/test"))
        assertTrue(cleaned.contains("#Azerbaijan #Music"))
    }

    @Test
    fun `tokenizeDescription separates links hashtags timestamps and plain text cleanly`() {
        val text = "01:15 Intro https://youtu.be/abc123 #Baku"
        val tokens = DescriptionParser.tokenizeDescription(text)

        assertTrue(tokens.any { it == DescriptionToken.Timestamp("01:15", 75L) })
        assertTrue(tokens.any { it == DescriptionToken.Link("https://youtu.be/abc123", "https://youtu.be/abc123") })
        assertTrue(tokens.any { it == DescriptionToken.Hashtag("#Baku") })
    }

    @Test
    fun `formatExactNumber formats thousands with spaces`() {
        assertEquals("—", DescriptionParser.formatExactNumber(-1L))
        assertEquals("0", DescriptionParser.formatExactNumber(0L))
        assertEquals("950", DescriptionParser.formatExactNumber(950L))
        assertEquals("12 345", DescriptionParser.formatExactNumber(12345L))
        assertEquals("1 234 567", DescriptionParser.formatExactNumber(1234567L))
    }

    @Test
    fun `formatStatDateParts and formatFullDateAz format iso timestamps in Azerbaijani`() {
        val ts = DescriptionParser.parseIsoTimestampMs("2026-12-11T10:00:00Z")
        val (top, bottom) = DescriptionParser.formatStatDateParts(ts, "")
        assertEquals("11 Dek", top)
        assertEquals("2026", bottom)
        assertEquals("11 Dekabr 2026", DescriptionParser.formatFullDateAz(ts, ""))
    }

    @Test
    fun `formatExactNumberDots formats thousands with dots`() {
        assertEquals("—", DescriptionParser.formatExactNumberDots(-1L))
        assertEquals("0", DescriptionParser.formatExactNumberDots(0L))
        assertEquals("7.018.727", DescriptionParser.formatExactNumberDots(7_018_727L))
        assertEquals("20.072.494", DescriptionParser.formatExactNumberDots(20_072_494L))
    }

    @Test
    fun `formatYouTubeStatDateParts places year on top and lowercase day-month below`() {
        val ts = DescriptionParser.parseIsoTimestampMs("2025-01-05T10:00:00Z")
        val (top, bottom) = DescriptionParser.formatYouTubeStatDateParts(ts, "")
        assertEquals("2025", top)
        assertEquals("5 yan", bottom)
    }
}
