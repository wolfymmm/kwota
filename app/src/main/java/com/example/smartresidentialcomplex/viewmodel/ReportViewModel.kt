package com.example.smartresidentialcomplex.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartresidentialcomplex.data.auth.AuthSessionManager
import com.example.smartresidentialcomplex.data.records.RecordQuery
import com.example.smartresidentialcomplex.data.records.StationRecord
import com.example.smartresidentialcomplex.data.report.PdfReportGenerator
import com.example.smartresidentialcomplex.data.report.ReportComposer
import com.example.smartresidentialcomplex.data.report.ReportInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class ReportUiState(
    val input: ReportInput = ReportInput(),
    val showErrors: Boolean = false,
    val isGenerating: Boolean = false,
    val reports: List<File> = emptyList(),
    val message: String? = null,
    val isError: Boolean = false
)

/** Керує введенням параметрів і фоновою генерацією PDF-звітів (Завдання 24). */
class ReportViewModel(application: Application) : AndroidViewModel(application) {
    private val directory = File(application.filesDir, "reports")
    private val generator = PdfReportGenerator(directory)

    // Автором за замовчуванням є користувач, який увійшов у систему
    private val _uiState = MutableStateFlow(
        ReportUiState(ReportInput(author = AuthSessionManager.getUserDisplayName()))
    )
    val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { refreshList() }
    }

    fun updateInput(transform: (ReportInput) -> ReportInput) =
        _uiState.update { it.copy(input = transform(it.input), showErrors = false) }

    fun generate(query: RecordQuery, records: List<StationRecord>) {
        val state = _uiState.value
        if (state.isGenerating) return
        if (!state.input.isValid) {
            _uiState.update { it.copy(showErrors = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, message = null) }
            try {
                val content = withContext(Dispatchers.Default) {
                    ReportComposer.compose(state.input, query, records, System.currentTimeMillis())
                }
                val result = generator.generate(content)
                refreshList()
                _uiState.update { it.copy(message = "Звіт збережено, сторінок: ${result.pageCount}", isError = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(message = "Не вдалося створити PDF: ${e.message}", isError = true) }
            } finally {
                _uiState.update { it.copy(isGenerating = false) }
            }
        }
    }

    fun delete(file: File) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { file.delete() }
            refreshList()
        }
    }

    /** Копіює звіт у місце, яке користувач обрав у системному діалозі. */
    fun export(file: File, target: Uri) {
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(target)
                        ?.use { out -> file.inputStream().use { it.copyTo(out) } }
                        ?: throw IOException("файл недоступний")
                }.exceptionOrNull()
            }
            _uiState.update {
                it.copy(
                    message = if (error == null) "Копію збережено" else "Помилка експорту: ${error.message}",
                    isError = error != null
                )
            }
        }
    }

    private suspend fun refreshList() {
        val files = withContext(Dispatchers.IO) {
            directory.listFiles { f -> f.extension == "pdf" }.orEmpty().sortedByDescending { it.name }
        }
        _uiState.update { it.copy(reports = files) }
    }
}
