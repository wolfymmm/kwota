package com.example.smartresidentialcomplex.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.smartresidentialcomplex.data.records.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class StationRecordsUiState(
    val visible: List<StationRecord> = emptyList(),
    val totalCount: Int = 0,
    val summary: RecordSummary = RecordSummary(),
    val daily: List<DailyPower> = emptyList(),
    val query: RecordQuery = RecordQuery(),
    val format: RecordFileFormat = RecordFileFormat.CSV,
    val message: String? = null,
    val isError: Boolean = false
)

/** Стан історії показників (Завдання 22): файл → фільтр → список, підсумки та графік. */
class StationRecordsViewModel(
    private val repository: StationRecordRepository,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val query = MutableStateFlow(RecordQuery())

    private val _form = MutableStateFlow(emptyForm())
    val form: StateFlow<RecordForm> = _form.asStateFlow()

    private val _formErrors = MutableStateFlow(RecordFormErrors())
    val formErrors: StateFlow<RecordFormErrors> = _formErrors.asStateFlow()

    // Будь-яка зміна файлу чи фільтра автоматично перераховує весь екран
    val uiState: StateFlow<StationRecordsUiState> =
        combine(repository.state, query) { file, q ->
            val visible = RecordAnalytics.apply(file.records, q, clock())
            StationRecordsUiState(
                visible = visible,
                totalCount = file.records.size,
                summary = RecordAnalytics.summarize(visible),
                daily = RecordAnalytics.dailyPower(visible),
                query = q,
                format = file.format,
                message = file.message,
                isError = file.isError
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StationRecordsUiState())

    init {
        selectFormat(RecordFileFormat.CSV)
    }

    fun selectFormat(format: RecordFileFormat) {
        viewModelScope.launch { repository.load(format) }
    }

    fun updateQuery(transform: (RecordQuery) -> RecordQuery) = query.update(transform)

    fun updateForm(transform: (RecordForm) -> RecordForm) {
        _form.update(transform)
        _formErrors.value = RecordFormErrors()
    }

    fun submitForm() {
        val now = clock()
        val current = _form.value
        _formErrors.value = RecordValidator.validate(current, now)
        val record = RecordValidator.toRecord(current, now) ?: return
        viewModelScope.launch {
            if (repository.add(record)) _form.value = emptyForm().copy(kind = current.kind)
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun addDemoData() {
        viewModelScope.launch { repository.addAll(DemoRecords.generate(clock())) }
    }

    private fun emptyForm() = RecordForm(dateTime = RecordDates.format(clock()))

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                StationRecordsViewModel(StationRecordRepository(File(app.filesDir, "records")))
            }
        }
    }
}
