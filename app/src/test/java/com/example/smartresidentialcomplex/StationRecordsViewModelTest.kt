package com.example.smartresidentialcomplex

import com.example.smartresidentialcomplex.data.records.*
import com.example.smartresidentialcomplex.viewmodel.StationRecordsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Асинхронна логіка ViewModel на віртуальному часі, без реальних затримок. */
@OptIn(ExperimentalCoroutinesApi::class)
class StationRecordsViewModelTest {
    @get:Rule val temp = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val now = checkNotNull(RecordDates.parse("20.12.2026 12:00"))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.createViewModel(): StationRecordsViewModel {
        val vm = StationRecordsViewModel(StationRecordRepository(temp.root, dispatcher)) { now }
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    @Test fun submit_savesRecordAndClearsForm() = runTest(dispatcher) {
        val vm = createViewModel()
        vm.updateForm { it.copy(kind = StationKind.EV_HUB, power = "20", temperature = "25") }
        vm.submitForm()
        advanceUntilIdle()
        assertEquals(listOf(20.0), vm.uiState.value.visible.map { it.powerKw })
        assertEquals("", vm.form.value.power)
        assertEquals(StationKind.EV_HUB, vm.form.value.kind)
    }

    @Test fun invalidSubmit_showsErrors_thenEditingClearsThem() = runTest(dispatcher) {
        val vm = createViewModel()
        vm.submitForm()
        advanceUntilIdle()
        assertTrue(vm.formErrors.value.hasErrors)
        assertEquals(0, vm.uiState.value.totalCount)
        vm.updateForm { it.copy(power = "1") }
        assertFalse(vm.formErrors.value.hasErrors)
    }

    @Test fun query_recalculatesListSummaryAndChart() = runTest(dispatcher) {
        val vm = createViewModel()
        vm.addDemoData()
        advanceUntilIdle()
        vm.updateQuery { it.copy(period = RecordPeriod.DAY, kind = StationKind.SOLAR) }
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(2, state.visible.size)
        assertEquals(140, state.totalCount)
        assertEquals(state.visible.maxOf { it.powerKw }, state.summary.peakKw, 0.0)
        assertTrue(state.daily.isNotEmpty())
    }

    @Test fun delete_updatesState() = runTest(dispatcher) {
        val vm = createViewModel()
        vm.addDemoData()
        advanceUntilIdle()
        vm.delete(vm.uiState.value.visible.first().id)
        advanceUntilIdle()
        assertEquals(139, vm.uiState.value.totalCount)
    }
}
