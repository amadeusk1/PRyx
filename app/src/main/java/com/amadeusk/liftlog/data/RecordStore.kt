package com.amadeusk.liftlog.data

import androidx.core.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/** Result of reading one text file. */
sealed interface ReadResult {
    data object Missing : ReadResult
    data class Ok(val text: String) : ReadResult
    data class Failed(val error: Throwable) : ReadResult
}

/** Minimal file access, so the safety logic below can be unit-tested with a fake. */
interface TextFiles {
    fun read(name: String): ReadResult
    /** Must be all-or-nothing: on failure the previous file stays intact. Throws on failure. */
    fun write(name: String, text: String)
}

/**
 * Atomic files in the app's private directory: data goes to a temporary file, is synced
 * to disk, then renamed over the old file. A crash or full disk mid-save leaves the old
 * file untouched. Reads plain files written by older app versions too.
 */
class AtomicTextFiles(private val dir: File) : TextFiles {

    override fun read(name: String): ReadResult = try {
        ReadResult.Ok(AtomicFile(File(dir, name)).readFully().toString(Charsets.UTF_8))
    } catch (_: FileNotFoundException) {
        ReadResult.Missing
    } catch (e: Exception) {
        ReadResult.Failed(e)
    }

    override fun write(name: String, text: String) {
        val file = AtomicFile(File(dir, name))
        val out = file.startWrite()
        try {
            out.write(text.toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }
}

sealed interface LoadOutcome<T> {
    data class Loaded<T>(
        val items: List<T>,
        /** Lines that couldn't be read; they were saved to a ".recovered" file. */
        val skippedLines: Int = 0,
        /** The main file was unreadable and the last good copy was used instead. */
        val restoredFromCopy: Boolean = false
    ) : LoadOutcome<T>

    /** Nothing usable could be read. The caller must NOT save over the file. */
    data class Failed<T>(val error: Throwable?) : LoadOutcome<T>
}

/**
 * Loads and saves one record file with these guarantees:
 * - Saves are atomic.
 * - After every good load, a copy is kept in "<name>.lastgood"; it's used if the main
 *   file can't be read later.
 * - Unreadable lines are written to "<name>.recovered-<time>" instead of being dropped.
 * - If nothing can be read, [LoadOutcome.Failed] is returned and the file is left alone.
 */
class RecordStore<T>(
    private val files: TextFiles,
    private val name: String,
    private val parse: (String) -> Parsed<T>,
    private val serialize: (List<T>) -> String,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val copyName = "$name.lastgood"

    fun load(): LoadOutcome<T> {
        return when (val main = files.read(name)) {
            is ReadResult.Missing -> fromCopyOr(LoadOutcome.Loaded(emptyList()))
            is ReadResult.Failed -> fromCopyOr(LoadOutcome.Failed(main.error))
            is ReadResult.Ok -> {
                val parsed = parse(main.text)
                val setAside = parsed.badLines.isNotEmpty() && keepAside(parsed.badLines)
                when {
                    // The whole file is unreadable: don't treat it as "no records".
                    parsed.items.isEmpty() && parsed.badLines.isNotEmpty() ->
                        fromCopyOr(LoadOutcome.Failed(null))
                    else -> {
                        // Clean the main file once, but only after the bad lines are safely
                        // set aside, so the warning doesn't repeat on every launch.
                        if (setAside) tryWrite(name, serialize(parsed.items))
                        // Refresh the copy only from a fully clean file, and never with an
                        // empty one (a truncated file must not replace the good copy).
                        if (parsed.items.isNotEmpty() && parsed.badLines.isEmpty()) {
                            tryWrite(copyName, serialize(parsed.items))
                        }
                        LoadOutcome.Loaded(parsed.items, skippedLines = parsed.badLines.size)
                    }
                }
            }
        }
    }

    /** Throws if the save failed; the previous file is then still intact. */
    fun save(items: List<T>) = files.write(name, serialize(items))

    /**
     * Falls back to the last good copy. A missing main file with a copy present means the
     * file was lost (e.g. deleted), so the copy wins over "empty".
     */
    private fun fromCopyOr(otherwise: LoadOutcome<T>): LoadOutcome<T> {
        val copy = files.read(copyName) as? ReadResult.Ok ?: return otherwise
        val parsed = parse(copy.text)
        if (parsed.items.isEmpty()) return otherwise
        return LoadOutcome.Loaded(parsed.items, parsed.badLines.size, restoredFromCopy = true)
    }

    private fun keepAside(lines: List<String>): Boolean =
        tryWrite("$name.recovered-${clock()}", lines.joinToString("\n", postfix = "\n"))

    private fun tryWrite(fileName: String, text: String): Boolean =
        try { files.write(fileName, text); true } catch (_: Exception) { false }
}
