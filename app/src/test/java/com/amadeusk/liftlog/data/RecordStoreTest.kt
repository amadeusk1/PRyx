package com.amadeusk.liftlog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** In-memory files. [failingReads] makes a file unreadable; [failWrites] makes every write throw. */
private class FakeFiles : TextFiles {
    val data = mutableMapOf<String, String>()
    val failingReads = mutableSetOf<String>()
    var failWrites = false

    override fun read(name: String): ReadResult = when {
        name in failingReads -> ReadResult.Failed(IOException("disk error"))
        name in data -> ReadResult.Ok(data.getValue(name))
        else -> ReadResult.Missing
    }

    override fun write(name: String, text: String) {
        if (failWrites) throw IOException("disk full")
        data[name] = text
    }
}

class RecordStoreTest {
    private val files = FakeFiles()
    private val store = RecordStore(files, "prs.txt", LogFormat::parsePrs, LogFormat::serializePrs, clock = { 42L })

    private fun loaded(outcome: LoadOutcome<PR>) = outcome as LoadOutcome.Loaded<PR>

    @Test
    fun `first launch with no file loads empty and allows saving`() {
        assertEquals(emptyList<PR>(), loaded(store.load()).items)
    }

    @Test
    fun `good load keeps a last-good copy`() {
        files.data["prs.txt"] = "1|Bench|100.0|5|2026-12-19\n"
        store.load()
        assertEquals(files.data["prs.txt"], files.data["prs.txt.lastgood"])
    }

    @Test
    fun `unreadable file falls back to the last good copy`() {
        files.data["prs.txt.lastgood"] = "1|Bench|100.0|5|2026-12-19\n"
        files.failingReads += "prs.txt"
        val result = loaded(store.load())
        assertTrue(result.restoredFromCopy)
        assertEquals(1, result.items.size)
    }

    @Test
    fun `unreadable file with no copy fails instead of looking empty`() {
        files.failingReads += "prs.txt"
        assertTrue(store.load() is LoadOutcome.Failed)
    }

    @Test
    fun `fully garbled file fails, and its lines are kept aside`() {
        files.data["prs.txt"] = "garbage\nmore garbage\n"
        assertTrue(store.load() is LoadOutcome.Failed)
        assertEquals("garbage\nmore garbage\n", files.data["prs.txt.recovered-42"])
        assertEquals("garbage\nmore garbage\n", files.data["prs.txt"]) // untouched
    }

    @Test
    fun `partly damaged file loads the good lines and keeps the bad ones`() {
        files.data["prs.txt.lastgood"] = "old copy"
        files.data["prs.txt"] = "1|Bench|100.0|5|2026-12-19\nbroken line\n"
        val result = loaded(store.load())
        assertEquals(1, result.items.size)
        assertEquals(1, result.skippedLines)
        assertEquals("broken line\n", files.data["prs.txt.recovered-42"])
        assertEquals("old copy", files.data["prs.txt.lastgood"]) // not replaced by a damaged file
        // Main file cleaned once, so the warning doesn't repeat on the next launch
        assertEquals("1|Bench|100.0|5|2026-12-19\n", files.data["prs.txt"])
        assertEquals(0, loaded(store.load()).skippedLines)
    }

    @Test
    fun `main file is not cleaned if the bad lines could not be set aside`() {
        val original = "1|Bench|100.0|5|2026-12-19\nbroken line\n"
        files.data["prs.txt"] = original
        files.failWrites = true
        assertEquals(1, loaded(store.load()).skippedLines)
        assertEquals(original, files.data["prs.txt"])
    }

    @Test
    fun `empty main file does not wipe a good copy`() {
        files.data["prs.txt.lastgood"] = "1|Bench|100.0|5|2026-12-19\n"
        files.data["prs.txt"] = ""
        store.load()
        assertEquals("1|Bench|100.0|5|2026-12-19\n", files.data["prs.txt.lastgood"])
    }

    @Test
    fun `deleted main file is restored from the copy`() {
        files.data["prs.txt.lastgood"] = "1|Bench|100.0|5|2026-12-19\n"
        val result = loaded(store.load())
        assertTrue(result.restoredFromCopy)
        assertEquals(1, result.items.size)
    }

    @Test
    fun `failed save throws and leaves the previous file`() {
        files.data["prs.txt"] = "1|Bench|100.0|5|2026-12-19\n"
        files.failWrites = true
        var threw = false
        try { store.save(emptyList()) } catch (_: IOException) { threw = true }
        assertTrue(threw)
        assertFalse(files.data.getValue("prs.txt").isEmpty())
    }
}
