package com.example.gymlog.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.repository.BackupRepository
import com.example.gymlog.data.repository.ExportResult
import com.example.gymlog.data.repository.ImportPrepareResult
import com.example.gymlog.data.repository.ImportPreview
import com.example.gymlog.data.repository.ImportResult
import com.example.gymlog.ui.util.formatBytes
import com.example.gymlog.ui.util.formatDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BackupUiState(
    val busy: Boolean = false,
    val pending: ImportPreview? = null,
    val lastBackupAt: Long = 0L,
    val importCompleted: Int = 0
)

class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = BackupRepository(app, GymDbHelper.get(app))
    private val prefs = app.getSharedPreferences("gymlog_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(BackupUiState(lastBackupAt = prefs.getLong(KEY_LAST_BACKUP, 0L)))
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun export(uri: Uri) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            when (val result = repo.export(uri)) {
                is ExportResult.Success -> {
                    val now = System.currentTimeMillis()
                    prefs.edit().putLong(KEY_LAST_BACKUP, now).apply()
                    _state.value = _state.value.copy(lastBackupAt = now)
                    val rows = result.summary.counts.values.sum()
                    _message.value = "Готово. Файл: ${formatBytes(result.summary.bytes)}, записей: $rows"
                }
                is ExportResult.Error -> _message.value = result.message
            }
            _state.value = _state.value.copy(busy = false)
        }
    }

    fun prepareImport(uri: Uri, fileName: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, pending = null)
            when (val result = repo.prepareImport(uri, fileName)) {
                is ImportPrepareResult.Ready -> _state.value = _state.value.copy(pending = result.preview, busy = false)
                is ImportPrepareResult.Error -> {
                    _message.value = result.message
                    _state.value = _state.value.copy(busy = false)
                }
            }
        }
    }

    fun cancelImport() {
        repo.cancelPending()
        _state.value = _state.value.copy(pending = null)
    }

    fun confirmImport() {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            when (val result = repo.confirmImport()) {
                is ImportResult.Success -> {
                    val counts = result.counts
                    val summary = "тренировок: ${counts["workouts"] ?: 0}, замеров: ${counts["body_measurements"] ?: 0}, " +
                        "продуктов: ${counts["foods"] ?: 0}, записей дневника: ${counts["diary_entries"] ?: 0}"
                    _message.value = "Импортировано: $summary. Данные обновлены"
                    _state.value = _state.value.copy(
                        pending = null,
                        busy = false,
                        importCompleted = _state.value.importCompleted + 1
                    )
                }
                is ImportResult.Error -> {
                    _message.value = result.message
                    _state.value = _state.value.copy(pending = null, busy = false)
                }
            }
        }
    }

    fun lastBackupLabel(): String? =
        _state.value.lastBackupAt.takeIf { it > 0L }?.let { formatDateTime(it) }

    companion object {
        private const val KEY_LAST_BACKUP = "last_backup_at"
    }
}
