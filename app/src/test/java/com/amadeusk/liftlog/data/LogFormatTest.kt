package com.amadeusk.liftlog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogFormatTest {

    @Test
    fun `reads files written by older app versions`() {
        // Exactly what v3.1 writes: id|exercise|weight|reps|date
        val v31 = "1733824000000|Bench Press|142.88|1|2025-12-10\n" +
            "1733910400000|Incline Barbell|108.86|3|2025-12-11\n"
        val parsed = LogFormat.parsePrs(v31)
        assertEquals(2, parsed.items.size)
        assertTrue(parsed.badLines.isEmpty())
        assertEquals(PR(1733824000000, "Bench Press", 142.88, 1, "2025-12-10"), parsed.items[0])
    }

    @Test
    fun `round trip keeps every PR`() {
        val prs = listOf(
            PR(1, "Bench Press", 100.0, 5, "2026-12-19"),
            PR(2, "Squat", 142.5, 3, "2026-12-18")
        )
        assertEquals(prs, LogFormat.parsePrs(LogFormat.serializePrs(prs)).items)
    }

    @Test
    fun `separator and newlines in names cannot break the file`() {
        val prs = listOf(PR(1, "Bench | Close\ngrip", 80.0, 8, "2026-12-19"))
        val back = LogFormat.parsePrs(LogFormat.serializePrs(prs))
        assertEquals(1, back.items.size)
        assertEquals("Bench / Close grip", back.items[0].exercise)
    }

    @Test
    fun `damaged lines are reported, not turned into 0 kg PRs`() {
        val text = "1|Bench|100.0|5|2026-12-19\n" +
            "garbage\n" +
            "x|Squat|100|5|2026-12-19\n" +       // bad id
            "3|Squat|abc|5|2026-12-19\n" +       // bad weight
            "4|Squat|Infinity|5|2026-12-19\n" +  // not finite
            "5|Squat|100|0|2026-12-19\n" +       // zero reps
            "\n"                                  // blank lines are fine
        val parsed = LogFormat.parsePrs(text)
        assertEquals(1, parsed.items.size)
        assertEquals(5, parsed.badLines.size)
    }

    @Test
    fun `duplicate ids are renumbered so edit and delete hit one record`() {
        val text = "7|Bench|100|5|2026-12-19\n7|Squat|120|5|2026-12-19\n"
        val ids = LogFormat.parsePrs(text).items.map { it.id }
        assertEquals(2, ids.toSet().size)
        assertEquals(7L, ids[0]) // the first keeps its id
    }

    @Test
    fun `bodyweight round trip and damaged lines`() {
        val entries = listOf(BodyWeightEntry(1, "2026-12-19", 82.5))
        assertEquals(entries, LogFormat.parseBodyWeights(LogFormat.serializeBodyWeights(entries)).items)

        val parsed = LogFormat.parseBodyWeights("1|2026-12-19|82.5\n2|2026-12-20|NaN\nbroken\n")
        assertEquals(1, parsed.items.size)
        assertEquals(2, parsed.badLines.size)
    }

    @Test
    fun `nextId is unique even within the same millisecond`() {
        val now = 1_000L
        assertEquals(1_000L, LogFormat.nextId(listOf(5L), now))
        assertEquals(1_001L, LogFormat.nextId(listOf(1_000L), now))
        assertEquals(5_001L, LogFormat.nextId(listOf(5_000L), now))
    }
}
