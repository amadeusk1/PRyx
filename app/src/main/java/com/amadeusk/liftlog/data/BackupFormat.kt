package com.amadeusk.liftlog.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The export/import file ("PRyx backup", JSON). Example:
 * {"app":"PRyx","format":1,"exportedAt":"2026-12-19T10:00:00",
 *  "prs":[{"id":1,"exercise":"Bench Press","weightKg":100.0,"reps":5,"date":"2026-12-19"}],
 *  "bodyweights":[{"id":2,"date":"2026-12-19","weightKg":80.0}]}
 */
data class BackupData(
    val prs: List<PR>,
    val bodyWeights: List<BodyWeightEntry>,
    /** Entries in the file that were invalid and ignored. */
    val skipped: Int = 0
)

data class MergeResult<T>(val merged: List<T>, val added: Int)

object BackupFormat {
    const val APP = "PRyx"
    const val FORMAT = 1

    fun toJson(prs: List<PR>, bodyWeights: List<BodyWeightEntry>, exportedAt: String): String {
        val root = JSONObject()
            .put("app", APP)
            .put("format", FORMAT)
            .put("exportedAt", exportedAt)
            .put("prs", JSONArray().apply {
                prs.forEach {
                    put(JSONObject().put("id", it.id).put("exercise", it.exercise)
                        .put("weightKg", it.weight).put("reps", it.reps).put("date", it.date))
                }
            })
            .put("bodyweights", JSONArray().apply {
                bodyWeights.forEach {
                    put(JSONObject().put("id", it.id).put("date", it.date).put("weightKg", it.weight))
                }
            })
        return root.toString(2)
    }

    /** Throws [IllegalArgumentException] if this isn't a PRyx backup this version can read. */
    fun fromJson(text: String): BackupData {
        val root = try { JSONObject(text) } catch (e: Exception) {
            throw IllegalArgumentException("Not a JSON file", e)
        }
        require(root.optString("app") == APP) { "Not a PRyx backup" }
        val format = root.optInt("format", -1)
        require(format in 1..FORMAT) { "Backup format $format is not supported" }

        var skipped = 0
        val prs = mutableListOf<PR>()
        root.optJSONArray("prs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)
                val pr = o?.let {
                    val exercise = LogFormat.cleanText(it.optString("exercise"))
                    val weight = it.optDouble("weightKg", Double.NaN)
                    val reps = it.optInt("reps", 0)
                    val date = LogFormat.cleanText(it.optString("date"))
                    if (exercise.isEmpty() || !LogFormat.isValidWeight(weight) || reps <= 0 || date.isEmpty()) null
                    else PR(id = it.optLong("id", 0L), exercise = exercise, weight = weight, reps = reps, date = date)
                }
                if (pr != null) prs += pr else skipped++
            }
        }
        val bws = mutableListOf<BodyWeightEntry>()
        root.optJSONArray("bodyweights")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)
                val bw = o?.let {
                    val weight = it.optDouble("weightKg", Double.NaN)
                    val date = LogFormat.cleanText(it.optString("date"))
                    if (!LogFormat.isValidWeight(weight) || date.isEmpty()) null
                    else BodyWeightEntry(id = it.optLong("id", 0L), date = date, weight = weight)
                }
                if (bw != null) bws += bw else skipped++
            }
        }
        return BackupData(prs, bws, skipped)
    }

    /**
     * Adds imported PRs that aren't already there (same exercise, weight, reps and date).
     * Existing records are never changed or removed. Clashing ids get new ones.
     */
    fun mergePrs(existing: List<PR>, incoming: List<PR>): MergeResult<PR> =
        merge(existing, incoming, { "${it.exercise.lowercase()}|${it.weight}|${it.reps}|${it.date}" },
            { it.id }, { pr, id -> pr.copy(id = id) })

    /** Adds imported bodyweight entries that aren't already there (same date and weight). */
    fun mergeBodyWeights(existing: List<BodyWeightEntry>, incoming: List<BodyWeightEntry>) =
        merge(existing, incoming, { "${it.date}|${it.weight}" }, { it.id }, { e, id -> e.copy(id = id) })

    private fun <T> merge(
        existing: List<T>, incoming: List<T>,
        key: (T) -> String, idOf: (T) -> Long, withId: (T, Long) -> T
    ): MergeResult<T> {
        val keys: Set<String> = existing.mapTo(HashSet(), key)
        val ids = existing.mapTo(HashSet(), idOf)
        var next = (existing.maxOfOrNull(idOf) ?: 0L)
        val added = mutableListOf<T>()
        incoming.forEach { item ->
            if (key(item) in keys) return@forEach // already in the app
            val id = idOf(item)
            val fixed = if (id > 0 && ids.add(id)) item else {
                next = maxOf(next, ids.maxOrNull() ?: 0L) + 1
                ids.add(next); withId(item, next)
            }
            added += fixed
        }
        return MergeResult(existing + added, added.size)
    }
}
