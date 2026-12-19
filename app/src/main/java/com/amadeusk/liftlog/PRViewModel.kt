package com.amadeusk.liftlog

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amadeusk.liftlog.data.BackupFormat
import com.amadeusk.liftlog.data.BodyWeightEntry
import com.amadeusk.liftlog.data.LoadOutcome
import com.amadeusk.liftlog.data.LogFormat
import com.amadeusk.liftlog.data.PR
import com.amadeusk.liftlog.data.RecordStore
import com.amadeusk.liftlog.data.bodyWeightStore
import com.amadeusk.liftlog.data.prStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Something the UI should tell the user about storage. */
sealed interface StorageNotice {
    /** A data file couldn't be read. Editing that data is blocked so nothing is overwritten. */
    data class LoadFailed(val prs: Boolean, val bodyWeights: Boolean) : StorageNotice
    /** Some saved lines couldn't be read; they were kept in a separate file. */
    data class LinesSkipped(val count: Int) : StorageNotice
    /** The main file was unreadable; the last good copy was loaded. */
    data object RestoredFromCopy : StorageNotice
    data object SaveFailed : StorageNotice
    data class ExportDone(val prs: Int, val bodyWeights: Int) : StorageNotice
    data object ExportFailed : StorageNotice
    data class ImportDone(val prsAdded: Int, val bodyWeightsAdded: Int, val skipped: Int) : StorageNotice
    data class ImportFailed(val reason: String?) : StorageNotice
}

data class PRUiState(
    val prs: List<PR> = emptyList(),
    val bodyWeights: List<BodyWeightEntry> = emptyList(),
    /** False until the files have been read. Don't allow edits before that. */
    val isLoaded: Boolean = false,
    val notice: StorageNotice? = null
)

class PRViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(PRUiState())
    val uiState: StateFlow<PRUiState> = _uiState.asStateFlow()

    private val prStore: RecordStore<PR> = prStore(application)
    private val bodyWeightStore: RecordStore<BodyWeightEntry> = bodyWeightStore(application)

    // Only true after a successful load: we never save over a file we couldn't read.
    @Volatile private var prsWritable = false
    @Volatile private var bodyWeightsWritable = false

    /** Save requests. CONFLATED: many quick edits collapse into one write of the latest state. */
    private val saveRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            load()
            // Single writer: saves run one at a time, always with the newest state.
            for (request in saveRequests) writeFiles()
        }
    }

    private fun load() {
        val prOutcome = prStore.load()
        val bwOutcome = bodyWeightStore.load()

        val prs = (prOutcome as? LoadOutcome.Loaded)?.items.orEmpty()
        val bws = (bwOutcome as? LoadOutcome.Loaded)?.items.orEmpty()
        prsWritable = prOutcome is LoadOutcome.Loaded
        bodyWeightsWritable = bwOutcome is LoadOutcome.Loaded

        val loaded = listOfNotNull(prOutcome as? LoadOutcome.Loaded, bwOutcome as? LoadOutcome.Loaded)
        val notice = when {
            !prsWritable || !bodyWeightsWritable ->
                StorageNotice.LoadFailed(prs = !prsWritable, bodyWeights = !bodyWeightsWritable)
            loaded.any { it.restoredFromCopy } -> StorageNotice.RestoredFromCopy
            loaded.sumOf { it.skippedLines } > 0 -> StorageNotice.LinesSkipped(loaded.sumOf { it.skippedLines })
            else -> null
        }
        _uiState.update { it.copy(prs = prs, bodyWeights = bws, isLoaded = true, notice = notice) }
    }

    private fun writeFiles() {
        val state = _uiState.value
        try {
            if (prsWritable) prStore.save(state.prs)
            if (bodyWeightsWritable) bodyWeightStore.save(state.bodyWeights)
        } catch (_: Exception) {
            _uiState.update { it.copy(notice = StorageNotice.SaveFailed) }
        }
    }

    private fun requestSave() { saveRequests.trySend(Unit) }

    /** Runs [change] only if PR data was loaded safely; otherwise re-shows the problem. */
    private fun editPrs(change: (List<PR>) -> List<PR>) {
        if (!_uiState.value.isLoaded) return
        if (!prsWritable) { _uiState.update { it.copy(notice = StorageNotice.LoadFailed(true, !bodyWeightsWritable)) }; return }
        _uiState.update { it.copy(prs = change(it.prs)) }
        requestSave()
    }

    private fun editBodyWeights(change: (List<BodyWeightEntry>) -> List<BodyWeightEntry>) {
        if (!_uiState.value.isLoaded) return
        if (!bodyWeightsWritable) { _uiState.update { it.copy(notice = StorageNotice.LoadFailed(!prsWritable, true)) }; return }
        _uiState.update { it.copy(bodyWeights = change(it.bodyWeights)) }
        requestSave()
    }

    fun dismissNotice() = _uiState.update { it.copy(notice = null) }

    // ---- PRs ----------------------------------------------------------------

    fun addPr(exercise: String, weight: Double, reps: Int, date: String) = editPrs { prs ->
        prs + PR(
            id = LogFormat.nextId(prs.map { it.id }),
            exercise = exercise.trim(), weight = weight, reps = reps, date = date.trim()
        )
    }

    fun deletePr(pr: PR) = editPrs { prs -> prs.filter { it.id != pr.id } }

    /** Undo for [deletePr]: puts the PR back with its original id (no-op if it's still there). */
    fun restorePr(pr: PR) = editPrs { prs -> if (prs.any { it.id == pr.id }) prs else prs + pr }

    /** Delete all PRs for an exercise (custom exercise removal). */
    fun deleteExercise(exercise: String) = editPrs { prs -> prs.filter { it.exercise != exercise } }

    /** Update an existing PR entry (matched by id). */
    fun updatePr(updated: PR) = editPrs { prs -> prs.map { if (it.id == updated.id) updated else it } }

    // ---- Bodyweight ---------------------------------------------------------

    fun addBodyWeight(date: String, weightKg: Double) = editBodyWeights { list ->
        list + BodyWeightEntry(id = LogFormat.nextId(list.map { it.id }), date = date.trim(), weight = weightKg)
    }

    fun updateBodyWeight(updated: BodyWeightEntry) =
        editBodyWeights { list -> list.map { if (it.id == updated.id) updated else it } }

    fun deleteBodyWeight(entry: BodyWeightEntry) =
        editBodyWeights { list -> list.filter { it.id != entry.id } }

    /** Undo for [deleteBodyWeight]: puts the entry back with its original id. */
    fun restoreBodyWeight(entry: BodyWeightEntry) =
        editBodyWeights { list -> if (list.any { it.id == entry.id }) list else list + entry }

    // ---- Backup -------------------------------------------------------------

    /** Writes all PRs and bodyweight entries as a JSON backup to [uri] (from ACTION_CREATE_DOCUMENT). */
    fun exportTo(uri: Uri) = viewModelScope.launch {
        val state = _uiState.value
        if (!state.isLoaded) return@launch
        if (!prsWritable || !bodyWeightsWritable) {
            // A backup of half-loaded data would look complete but isn't.
            _uiState.update { it.copy(notice = StorageNotice.LoadFailed(!prsWritable, !bodyWeightsWritable)) }
            return@launch
        }
        val notice = withContext(Dispatchers.IO) {
            try {
                val json = BackupFormat.toJson(
                    state.prs, state.bodyWeights,
                    LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                )
                val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                    ?: error("Can't open file")
                out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                StorageNotice.ExportDone(state.prs.size, state.bodyWeights.size)
            } catch (_: Exception) {
                StorageNotice.ExportFailed
            }
        }
        _uiState.update { it.copy(notice = notice) }
    }

    /**
     * Adds the records from a JSON backup at [uri] (from ACTION_OPEN_DOCUMENT).
     * Merges: existing records are kept, duplicates are skipped, nothing is deleted.
     */
    fun importFrom(uri: Uri) = viewModelScope.launch {
        if (!_uiState.value.isLoaded) return@launch
        if (!prsWritable || !bodyWeightsWritable) {
            _uiState.update { it.copy(notice = StorageNotice.LoadFailed(!prsWritable, !bodyWeightsWritable)) }
            return@launch
        }
        val backup = withContext(Dispatchers.IO) {
            try {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Can't open file")
                Result.success(BackupFormat.fromJson(text))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        backup.onFailure { e ->
            _uiState.update { it.copy(notice = StorageNotice.ImportFailed(e.message)) }
        }
        backup.onSuccess { data ->
            var prsAdded = 0
            var bwAdded = 0
            _uiState.update { state ->
                val prs = BackupFormat.mergePrs(state.prs, data.prs)
                val bws = BackupFormat.mergeBodyWeights(state.bodyWeights, data.bodyWeights)
                prsAdded = prs.added; bwAdded = bws.added
                state.copy(
                    prs = prs.merged, bodyWeights = bws.merged,
                    notice = StorageNotice.ImportDone(prs.added, bws.added, data.skipped)
                )
            }
            if (prsAdded + bwAdded > 0) requestSave()
        }
    }
}
