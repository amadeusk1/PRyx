package com.amadeusk.liftlog.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupFormatTest {
    private val prs = listOf(PR(1, "Bench Press", 142.88, 1, "2025-12-10"), PR(2, "Squat", 100.0, 5, "2026-12-19"))
    private val bws = listOf(BodyWeightEntry(3, "2026-12-19", 82.5))

    @Test
    fun `export then import gives the same records`() {
        val back = BackupFormat.fromJson(BackupFormat.toJson(prs, bws, "2026-12-19T10:00:00"))
        assertEquals(prs, back.prs)
        assertEquals(bws, back.bodyWeights)
        assertEquals(0, back.skipped)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects files that are not JSON`() { BackupFormat.fromJson("hello") }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects JSON from other apps`() { BackupFormat.fromJson("""{"app":"Other","format":1}""") }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects newer backup formats`() { BackupFormat.fromJson("""{"app":"PRyx","format":99}""") }

    @Test
    fun `invalid entries are skipped and counted`() {
        val json = """{"app":"PRyx","format":1,"prs":[
            {"id":1,"exercise":"Bench","weightKg":100,"reps":5,"date":"2026-12-19"},
            {"id":2,"exercise":"","weightKg":100,"reps":5,"date":"2026-12-19"},
            {"id":3,"exercise":"Squat","weightKg":-1,"reps":5,"date":"2026-12-19"}],
            "bodyweights":[{"id":4,"date":"2026-12-19"}]}"""
        val back = BackupFormat.fromJson(json)
        assertEquals(1, back.prs.size)
        assertEquals(3, back.skipped)
    }

    @Test
    fun `importing the same backup twice adds nothing the second time`() {
        val first = BackupFormat.mergePrs(emptyList(), prs)
        assertEquals(2, first.added)
        val second = BackupFormat.mergePrs(first.merged, prs)
        assertEquals(0, second.added)
        assertEquals(2, second.merged.size)
    }

    @Test
    fun `merge keeps existing records and gives clashing ids new ones`() {
        val existing = listOf(PR(1, "Deadlift", 180.0, 1, "2026-01-01"))
        val result = BackupFormat.mergePrs(existing, prs) // prs[0] also has id 1
        assertEquals(3, result.merged.size)
        assertEquals(existing[0], result.merged[0])
        assertEquals(3, result.merged.map { it.id }.toSet().size)
    }

    @Test
    fun `identical entries inside one backup are both imported`() {
        val twins = listOf(PR(1, "Bench", 100.0, 5, "2026-12-19"), PR(2, "Bench", 100.0, 5, "2026-12-19"))
        assertEquals(2, BackupFormat.mergePrs(emptyList(), twins).added)
    }

    @Test
    fun `bodyweight merge skips entries already present`() {
        val result = BackupFormat.mergeBodyWeights(bws, bws + BodyWeightEntry(9, "2026-12-20", 82.0))
        assertEquals(1, result.added)
    }
}
