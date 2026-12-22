package com.ficusflower.pomodoroasmr.features.statistics

import com.ficusflower.pomodoroasmr.MainDispatcherRule
import com.ficusflower.pomodoroasmr.domain.model.Session
import com.ficusflower.pomodoroasmr.domain.repository.FakeSessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var fakeRepository: FakeSessionRepository
    private lateinit var viewModel: StatsViewModel

    @Before
    fun setUp() {
        fakeRepository = FakeSessionRepository()
        viewModel = StatsViewModel(repository = fakeRepository)
    }

    @Test
    fun `initial state and empty repository return default formatted values`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.dailyWorkDuration.collect {} }
        backgroundScope.launch { viewModel.totalWorkDuration.collect {} }
        backgroundScope.launch { viewModel.weeklyMinutes.collect {} }
        runCurrent()

        assertEquals(LocalDate.now().toString(), viewModel.selectedDate.value)
        assertEquals(YearMonth.now(), viewModel.viewedMonth.value)
        assertEquals("0m 0s", viewModel.dailyWorkDuration.value)
        assertEquals("0m 0s", viewModel.totalWorkDuration.value)
        assertEquals(List(7) { 0 }, viewModel.weeklyMinutes.value)
    }

    @Test
    fun `viewedMonth filtering displays daily duration for current month and resets when month changes`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.dailyWorkDuration.collect {} }

        val today = LocalDate.now()
        val durationMillis = 10 * 60 * 1000L
        fakeRepository.insert(Session(date = today.toString(), workDuration = durationMillis))
        runCurrent()

        assertEquals("10m 0s", viewModel.dailyWorkDuration.value)

        viewModel.prevMonth()
        runCurrent()
        assertEquals("0m 0s", viewModel.dailyWorkDuration.value)

        viewModel.nextMonth()
        runCurrent()
        assertEquals("10m 0s", viewModel.dailyWorkDuration.value)
    }

    @Test
    fun `future date returns zero formatted duration`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.dailyWorkDuration.collect {} }

        val tomorrow = LocalDate.now().plusDays(1)
        fakeRepository.insert(Session(date = tomorrow.toString(), workDuration = 20 * 60 * 1000L))

        viewModel.onDateSelected(tomorrow.toString())
        runCurrent()

        assertEquals("0m 0s", viewModel.dailyWorkDuration.value)
    }

    @Test
    fun `formatDuration formats under one hour and over one hour correctly`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.dailyWorkDuration.collect {} }

        val today = LocalDate.now()

        fakeRepository.insert(Session(date = today.toString(), workDuration = 5 * 60 * 1000L + 30 * 1000L))
        runCurrent()
        assertEquals("5m 30s", viewModel.dailyWorkDuration.value)

        val yesterday = today.minusDays(1)
        fakeRepository.insert(Session(date = yesterday.toString(), workDuration = 1 * 3600 * 1000L + 15 * 60 * 1000L))

        viewModel.onDateSelected(yesterday.toString())
        runCurrent()
        assertEquals("1h 15m", viewModel.dailyWorkDuration.value)
    }

    @Test
    fun `totalWorkDuration accumulates sessions across different dates and months`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.totalWorkDuration.collect {} }

        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val lastMonthDate = today.minusMonths(1)

        fakeRepository.insert(Session(date = today.toString(), workDuration = 10 * 60 * 1000L))
        fakeRepository.insert(Session(date = yesterday.toString(), workDuration = 25 * 60 * 1000L))
        fakeRepository.insert(Session(date = lastMonthDate.toString(), workDuration = 1 * 3600 * 1000L))
        runCurrent()

        assertEquals("1h 35m", viewModel.totalWorkDuration.value)
    }

    @Test
    fun `weeklyMinutes calculates and distributes minutes across Monday to Sunday for current week`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.weeklyMinutes.collect {} }

        val monday = LocalDate.now().with(DayOfWeek.MONDAY)
        val wednesday = monday.plusDays(2)
        val sunday = monday.plusDays(6)
        val prevWeekSunday = monday.minusDays(1)

        fakeRepository.insert(Session(date = monday.toString(), workDuration = 15 * 60 * 1000L))
        fakeRepository.insert(Session(date = monday.toString(), workDuration = 10 * 60 * 1000L))

        fakeRepository.insert(Session(date = wednesday.toString(), workDuration = 40 * 60 * 1000L))

        fakeRepository.insert(Session(date = sunday.toString(), workDuration = 60 * 60 * 1000L))

        fakeRepository.insert(Session(date = prevWeekSunday.toString(), workDuration = 30 * 60 * 1000L))

        viewModel.onDateSelected(monday.toString())
        runCurrent()

        val expected = listOf(25, 0, 40, 0, 0, 0, 60)
        assertEquals(expected, viewModel.weeklyMinutes.value)
    }
}