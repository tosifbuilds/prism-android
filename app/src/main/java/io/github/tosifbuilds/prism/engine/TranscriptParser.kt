package io.github.tosifbuilds.prism.engine

import io.github.tosifbuilds.prism.model.TranscriptCue
import java.util.Locale

object TranscriptParser {

    private val cueTimingRegex = Regex(
        """((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})"""
    )
    private val inlineTagRegex = Regex("""<[^>]+>""")
    private val plainTimestampLineRegex = Regex("""^\s*\[?((?:\d{1,2}:)?\d{1,2}:\d{2})]?\s*[-–:]?\s*(.+)$""")

    fun parseVtt(rawVtt: String): List<TranscriptCue> {
        if (rawVtt.isBlank()) return emptyList()

        val lines = rawVtt
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')

        val rawCues = mutableListOf<TranscriptCue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()

            // Skip header and metadata blocks
            if (line.isEmpty() ||
                line.startsWith("WEBVTT", ignoreCase = true) ||
                line.startsWith("Kind:", ignoreCase = true) ||
                line.startsWith("Language:", ignoreCase = true)
            ) {
                i++
                continue
            }

            if (line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
                i++
                while (i < lines.size && lines[i].trim().isNotEmpty()) {
                    i++
                }
                continue
            }

            val timingMatch = cueTimingRegex.find(line)
            if (timingMatch != null) {
                val startMs = parseTimestampMs(timingMatch.groupValues[1])
                val endMs = parseTimestampMs(timingMatch.groupValues[2]).coerceAtLeast(startMs + 400L)
                i++
                val textLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().isNotEmpty()) {
                    val candidate = lines[i]
                    if (cueTimingRegex.containsMatchIn(candidate)) break
                    val cleaned = cleanCaptionLine(candidate)
                    if (cleaned.isNotBlank()) {
                        textLines.add(cleaned)
                    }
                    i++
                }
                val joined = textLines.distinct().joinToString(" ").replace(Regex("""\s+"""), " ").trim()
                if (joined.isNotBlank()) {
                    rawCues.add(
                        TranscriptCue(
                            startMs = startMs,
                            endMs = endMs,
                            timestampLabel = formatShortTimestamp(startMs),
                            text = joined
                        )
                    )
                }
            } else {
                i++
            }
        }

        return deduplicateRollingCaptions(rawCues)
    }

    fun parseTimestampedText(rawText: String): List<TranscriptCue> {
        if (rawText.isBlank()) return emptyList()
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val result = mutableListOf<TranscriptCue>()

        for ((index, line) in lines.withIndex()) {
            val match = plainTimestampLineRegex.find(line)
            if (match != null) {
                val startMs = parseLooseTimestampMs(match.groupValues[1])
                val text = cleanCaptionLine(match.groupValues[2])
                if (text.isNotBlank()) {
                    result.add(
                        TranscriptCue(
                            startMs = startMs,
                            endMs = startMs + 4000L,
                            timestampLabel = formatShortTimestamp(startMs),
                            text = text
                        )
                    )
                }
            } else {
                val cleaned = cleanCaptionLine(line)
                if (cleaned.isNotBlank()) {
                    val estimatedStart = index * 4000L
                    result.add(
                        TranscriptCue(
                            startMs = estimatedStart,
                            endMs = estimatedStart + 4000L,
                            timestampLabel = formatShortTimestamp(estimatedStart),
                            text = cleaned
                        )
                    )
                }
            }
        }

        // Fix end times sequentially
        return result.mapIndexed { idx, cue ->
            val nextStart = result.getOrNull(idx + 1)?.startMs
            val resolvedEnd = if (nextStart != null && nextStart > cue.startMs) {
                nextStart
            } else {
                cue.startMs + 4000L
            }
            cue.copy(endMs = resolvedEnd)
        }
    }

    private fun deduplicateRollingCaptions(cues: List<TranscriptCue>): List<TranscriptCue> {
        if (cues.isEmpty()) return emptyList()
        val cleaned = mutableListOf<TranscriptCue>()

        for (cue in cues) {
            val prev = cleaned.lastOrNull()
            if (prev == null) {
                cleaned.add(cue)
                continue
            }

            // Skip exact immediate duplicates
            if (cue.text.equals(prev.text, ignoreCase = true)) {
                if (cue.endMs > prev.endMs) {
                    cleaned[cleaned.lastIndex] = prev.copy(endMs = cue.endMs)
                }
                continue
            }

            // If previous cue was a tiny transition frame (< 60ms) whose text is contained in this cue, replace it
            if ((prev.endMs - prev.startMs) < 60L && cue.text.startsWith(prev.text, ignoreCase = true)) {
                cleaned[cleaned.lastIndex] = cue
                continue
            }

            // Strip rolling prefix when YouTube auto-captions repeat the previous line at the top of the next cue
            if (cue.text.startsWith(prev.text, ignoreCase = true) && cue.text.length > prev.text.length) {
                val remainder = cue.text.substring(prev.text.length).trim()
                if (remainder.isNotBlank()) {
                    cleaned.add(cue.copy(text = remainder))
                }
                continue
            }

            // Check overlap where suffix of prev matches prefix of current
            val overlapTrimmed = stripWordOverlap(prev.text, cue.text)
            if (overlapTrimmed.isNotBlank()) {
                cleaned.add(cue.copy(text = overlapTrimmed))
            }
        }
        return cleaned
    }

    private fun stripWordOverlap(prev: String, current: String): String {
        val prevWords = prev.split(' ')
        val currWords = current.split(' ')
        val maxOverlap = minOf(prevWords.size, currWords.size - 1, 10)
        for (len in maxOverlap downTo 3) {
            val prevTail = prevWords.takeLast(len).joinToString(" ")
            val currHead = currWords.take(len).joinToString(" ")
            if (prevTail.equals(currHead, ignoreCase = true)) {
                return currWords.drop(len).joinToString(" ").trim()
            }
        }
        return current
    }

    fun toPlainText(cues: List<TranscriptCue>, includeTimestamps: Boolean): String {
        return cues.joinToString("\n") { cue ->
            if (includeTimestamps) {
                "[${cue.timestampLabel}] ${cue.text}"
            } else {
                cue.text
            }
        }
    }

    fun toSrt(cues: List<TranscriptCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { index, cue ->
            val nextStart = cues.getOrNull(index + 1)?.startMs
            val safeEnd = when {
                nextStart != null && cue.endMs > nextStart && nextStart > cue.startMs -> nextStart
                cue.endMs <= cue.startMs -> cue.startMs + 2500L
                else -> cue.endMs
            }
            sb.append(index + 1).append('\n')
            sb.append(formatSrtTimestamp(cue.startMs))
                .append(" --> ")
                .append(formatSrtTimestamp(safeEnd))
                .append('\n')
            sb.append(cue.text).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun formatShortTimestamp(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun formatSrtTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1000L
        val millis = safe % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private fun parseTimestampMs(raw: String): Long {
        val normalized = raw.trim().replace(',', '.')
        val parts = normalized.split(':')
        return runCatching {
            val secParts = parts.last().split('.')
            val seconds = secParts[0].toLong()
            val millis = secParts.getOrElse(1) { "0" }.padEnd(3, '0').take(3).toLong()
            val minutes = if (parts.size >= 2) parts[parts.size - 2].toLong() else 0L
            val hours = if (parts.size >= 3) parts[parts.size - 3].toLong() else 0L
            (hours * 3600L + minutes * 60L + seconds) * 1000L + millis
        }.getOrDefault(0L)
    }

    private fun parseLooseTimestampMs(raw: String): Long {
        val parts = raw.trim().split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            else -> 0L
        }
    }

    private fun cleanCaptionLine(raw: String): String {
        val withoutTags = inlineTagRegex.replace(raw, "")
        return decodeHtmlEntities(withoutTags)
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        var text = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&#x27;", "'")
        text = Regex("""&#(\d+);""").replace(text) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else ""
        }
        return text
    }
}
