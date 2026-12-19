package com.example.audio

import com.example.model.SrtCue
import com.example.model.SrtGranularity
import kotlin.math.max
import kotlin.math.roundToLong

object SrtGenerator {

    private val sentenceBoundaryRegex = Regex("(?<=[।۔.!?\\n])\\s+")
    private val wordSplitRegex = Regex("\\s+")

    /**
     * Generates a UTF-8 SubRip (.srt) string synchronized to the real audio duration.
     * Preserves Bengali, Hindi, English, and Urdu Unicode scripts cleanly.
     */
    fun generateSrt(
        text: String,
        totalDurationMs: Long,
        granularity: SrtGranularity
    ): String {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return ""

        val safeDurationMs = max(totalDurationMs, 1000L)
        val segments = when (granularity) {
            SrtGranularity.SENTENCE -> splitIntoSentences(cleaned)
            SrtGranularity.WORD -> splitIntoWords(cleaned)
        }.ifEmpty { listOf(cleaned) }

        val weights = segments.map { segment ->
            val charWeight = segment.codePointCount(0, segment.length).coerceAtLeast(1)
            val pauseWeight = when {
                segment.endsWith("।") || segment.endsWith("۔") || segment.endsWith(".") -> 6
                segment.endsWith("!") || segment.endsWith("?") -> 7
                segment.endsWith(",") || segment.endsWith("،") || segment.endsWith(";") -> 3
                else -> 1
            }
            (charWeight + pauseWeight).toDouble()
        }
        val totalWeight = weights.sum().coerceAtLeast(1.0)

        var cursorMs = 0L
        val cues = segments.mapIndexed { idx, segment ->
            val rawSlice = ((weights[idx] / totalWeight) * safeDurationMs).roundToLong()
            val minSlice = if (granularity == SrtGranularity.WORD) 140L else 500L
            val endMs = if (idx == segments.lastIndex) {
                safeDurationMs
            } else {
                (cursorMs + max(rawSlice, minSlice)).coerceAtMost(safeDurationMs)
            }
            val startMs = cursorMs.coerceAtMost(endMs)
            cursorMs = endMs
            SrtCue(
                index = idx + 1,
                startMs = startMs,
                endMs = max(endMs, startMs + 80L),
                text = segment.trim()
            )
        }

        return formatCues(cues)
    }

    fun formatCues(cues: List<SrtCue>): String = buildString {
        cues.forEachIndexed { i, cue ->
            append(cue.index)
            append('\n')
            append(formatTimestamp(cue.startMs))
            append(" --> ")
            append(formatTimestamp(cue.endMs))
            append('\n')
            append(cue.text)
            append('\n')
            if (i < cues.lastIndex) append('\n')
        }
    }

    fun parseSrtCues(srtContent: String): List<SrtCue> {
        if (srtContent.isBlank()) return emptyList()
        val blocks = srtContent.trim().split(Regex("\\r?\\n\\r?\\n"))
        return blocks.mapNotNull { block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 3) return@mapNotNull null
            val index = lines[0].toIntOrNull() ?: return@mapNotNull null
            val timeParts = lines[1].split("-->").map { it.trim() }
            if (timeParts.size != 2) return@mapNotNull null
            val startMs = parseTimestamp(timeParts[0]) ?: return@mapNotNull null
            val endMs = parseTimestamp(timeParts[1]) ?: return@mapNotNull null
            val text = lines.drop(2).joinToString(" ")
            SrtCue(index = index, startMs = startMs, endMs = endMs, text = text)
        }
    }

    fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return "%02d:%02d:%02d,%03d".format(hours, minutes, seconds, millis)
    }

    fun formatDisplayTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d".format(minutes, seconds)
    }

    private fun parseTimestamp(raw: String): Long? {
        val match = Regex("(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})").matchEntire(raw) ?: return null
        val (h, m, s, ms) = match.destructured
        return h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()
    }

    private fun splitIntoSentences(text: String): List<String> {
        val raw = text.split(sentenceBoundaryRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Break very long sentences into natural subtitle lines (~10-12 words)
        val result = mutableListOf<String>()
        for (sentence in raw) {
            val words = splitIntoWords(sentence)
            if (words.size <= 11) {
                result.add(sentence)
            } else {
                var chunk = mutableListOf<String>()
                for (w in words) {
                    chunk.add(w)
                    val endsClause = w.endsWith(",") || w.endsWith("،") || w.endsWith(";") || w.endsWith(":")
                    if (chunk.size >= 9 || (endsClause && chunk.size >= 5)) {
                        result.add(chunk.joinToString(" "))
                        chunk = mutableListOf()
                    }
                }
                if (chunk.isNotEmpty()) result.add(chunk.joinToString(" "))
            }
        }
        return result
    }

    private fun splitIntoWords(text: String): List<String> =
        text.split(wordSplitRegex).map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Estimates speech duration in ms before synthesis completes (for quota pre-checks).
     */
    fun estimateDurationMs(text: String, speed: Float): Long {
        val wordCount = splitIntoWords(text).size.coerceAtLeast(1)
        val wordsPerSecond = 2.4f * speed.coerceIn(0.5f, 2.0f)
        return ((wordCount / wordsPerSecond) * 1000f).roundToLong().coerceAtLeast(1200L)
    }
}
