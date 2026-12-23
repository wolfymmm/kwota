package com.example.smartresidentialcomplex.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartresidentialcomplex.data.resources.ResourceMonitor
import com.example.smartresidentialcomplex.data.resources.ResourceSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

data class ResourceUiState(
    val current: ResourceSnapshot? = null,
    val history: List<ResourceSnapshot> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ResourceViewModel(application: Application) : AndroidViewModel(application) {
    private val monitor = ResourceMonitor(application)

    private val _intervalMs = MutableStateFlow(1000L)
    val intervalMs: StateFlow<Long> = _intervalMs.asStateFlow()

    private val _isStressRunning = MutableStateFlow(false)
    val isStressRunning: StateFlow<Boolean> = _isStressRunning.asStateFlow()

    // WhileSubscribed зупиняє опитування, коли вкладку закрито, і не витрачає батарею
    val uiState: StateFlow<ResourceUiState> = _intervalMs
        .flatMapLatest { monitor.observe(it) }
        .runningFold(ResourceUiState()) { state, snapshot ->
            ResourceUiState(snapshot, (state.history + snapshot).takeLast(HISTORY_SIZE))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2000), ResourceUiState())

    fun setInterval(ms: Long) {
        _intervalMs.value = ms
    }

    /** Коротке навантаження на половину ядер, щоб перевірити реакцію індикаторів. */
    fun runStressTest() {
        if (!_isStressRunning.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                val workers = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
                val deadline = System.nanoTime() + STRESS_NANOS
                List(workers) {
                    launch(Dispatchers.Default) {
                        var x = 1.0
                        while (isActive && System.nanoTime() < deadline) x = kotlin.math.sqrt(x + 2.0)
                    }
                }.joinAll()
            } finally {
                _isStressRunning.value = false
            }
        }
    }

    private companion object {
        const val HISTORY_SIZE = 40
        const val STRESS_NANOS = 6_000_000_000L
    }
}
