package com.amadeusk.liftlog.data

/**
 * Text formats of the on-device data files. These must stay compatible with every
 * released version of the app, so existing users' files keep loading:
 *
 *   prs.txt         id|exercise|weightKg|reps|date
 *   bodyweight.txt  id|date|weightKg
 *
 * Pure functions only (no Android APIs), so they're covered by JVM unit tests.
 */
data class Parsed<T>(
    val items: List<T>,
    /** Non-empty lines that couldn't be read. They're kept aside, never thrown away. */
    val badLines: List<String>
)

object LogFormat {

    /** Removes characters that would break the line format. */
    fun cleanText(value: String): String =
        value.replace("|", "/").replace(Regex("[\\r\\n]+"), " ").trim()

    fun isValidWeight(weight: Double): Boolean = weight.isFinite() && weight > 0.0

    // ---- PRs ----------------------------------------------------------------

    fun serializePrs(prs: List<PR>): String = buildString {
        prs.forEach { pr ->
            append(pr.id).append('|')
                .append(cleanText(pr.exercise)).append('|')
                .append(pr.weight).append('|')
                .append(pr.reps).append('|')
                .append(cleanText(pr.date)).append('\n')
        }
    }

    fun parsePrs(text: String): Parsed<PR> {
        val items = mutableListOf<PR>()
        val bad = mutableListOf<String>()
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val pr = parsePrLine(line)
            if (pr != null) items += pr else bad += line
        }
        return Parsed(withUniqueIds(items, { it.id }, { pr, id -> pr.copy(id = id) }), bad)
    }

    private fun parsePrLine(line: String): PR? {
        val parts = line.split("|")
        if (parts.size != 5) return null
        val id = parts[0].toLongOrNull() ?: return null
        val exercise = parts[1].trim().takeIf { it.isNotEmpty() } ?: return null
        val weight = parts[2].toDoubleOrNull()?.takeIf(::isValidWeight) ?: return null
        val reps = parts[3].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val date = parts[4].trim().takeIf { it.isNotEmpty() } ?: return null
        return PR(id = id, exercise = exercise, weight = weight, reps = reps, date = date)
    }

    // ---- Bodyweight ---------------------------------------------------------

    fun serializeBodyWeights(entries: List<BodyWeightEntry>): String = buildString {
        entries.forEach { e ->
            append(e.id).append('|')
                .append(cleanText(e.date)).append('|')
                .append(e.weight).append('\n')
        }
    }

    fun parseBodyWeights(text: String): Parsed<BodyWeightEntry> {
        val items = mutableListOf<BodyWeightEntry>()
        val bad = mutableListOf<String>()
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val entry = parseBodyWeightLine(line)
            if (entry != null) items += entry else bad += line
        }
        return Parsed(withUniqueIds(items, { it.id }, { e, id -> e.copy(id = id) }), bad)
    }

    private fun parseBodyWeightLine(line: String): BodyWeightEntry? {
        val parts = line.split("|")
        if (parts.size != 3) return null
        val id = parts[0].toLongOrNull() ?: return null
        val date = parts[1].trim().takeIf { it.isNotEmpty() } ?: return null
        val weight = parts[2].toDoubleOrNull()?.takeIf(::isValidWeight) ?: return null
        return BodyWeightEntry(id = id, date = date, weight = weight)
    }

    // ---- IDs ----------------------------------------------------------------

    /** A new id that is unique within [existingIds] and roughly time-ordered. */
    fun nextId(existingIds: Collection<Long>, now: Long = System.currentTimeMillis()): Long =
        maxOf(now, (existingIds.maxOrNull() ?: 0L) + 1)

    /**
     * Older versions could give two records the same id (same millisecond), which made
     * edit/delete hit both. Keeps the first and re-numbers the later duplicates.
     */
    fun <T> withUniqueIds(items: List<T>, idOf: (T) -> Long, withId: (T, Long) -> T): List<T> {
        val seen = HashSet<Long>()
        var next = (items.maxOfOrNull(idOf) ?: 0L) + 1
        return items.map { item ->
            if (seen.add(idOf(item))) item
            else withId(item, next).also { seen.add(next); next++ }
        }
    }
}
