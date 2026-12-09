package com.ficusflower.pomodoroasmr.domain.engines

import com.ficusflower.pomodoroasmr.MainDispatcherRule
import com.ficusflower.pomodoroasmr.R
import com.ficusflower.pomodoroasmr.domain.repository.FakeSessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroEngineTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var fakeRepository: FakeSessionRepository
    private lateinit var engine: PomodoroEngine

    @Before
    fun setUp() {
        fakeRepository = FakeSessionRepository()
        engine = PomodoroEngine(
            repository = fakeRepository,
            scope = CoroutineScope(mainDispatcherRule.testDispatcher)
        )
    }

    @After
    fun tearDown() {
        if (::engine.isInitialized) {
            engine.stop()
        }
    }

    @Test
    fun `initial state should be IDLE`() = runTest(mainDispatcherRule.testDispatcher) {
        val initialState = engine.state.value
        assertEquals(PomodoroStatus.IDLE, initialState.status)
    }

    @Test
    fun `startTimer should change status to RUNNING and set initial time`() = runTest(mainDispatcherRule.testDispatcher) {
        val config = PomodoroConfig(workDurationMillis = 10000L)
        engine.start(config)

        val state = engine.state.value
        engine.stop()

        assertEquals(PomodoroStatus.RUNNING, state.status)
        assertEquals(10000L, state.millisLeft)
    }

    @Test
    fun `pauseTimer should change status to PAUSED`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start(PomodoroConfig())

        engine.pause()
        val state = engine.state.value

        assertEquals(PomodoroStatus.PAUSED, state.status)
        engine.stop()
    }

    @Test
    fun `stopTimer should reset state and set initial time`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start(PomodoroConfig())
        engine.stop()
        val state = engine.state.value
        assertEquals(PomodoroStatus.IDLE, state.status)
        assertEquals(25 * 60 * 1000L, state.millisLeft)
    }

    @Test
    fun `timer finishing naturally should update buffer and change period`() = runTest(mainDispatcherRule.testDispatcher) {
        val config = PomodoroConfig(workDurationMillis = 25 * 60 * 1000L, shortBreakDurationMillis = 5 * 60 * 1000L)
        engine.start(config)

        advanceTimeBy(26 * 60 * 1000L)
        runCurrent()

        val state = engine.state.value
        val workDuration = engine.pendingWorkDuration.value

        assertTrue(state.period is PomodoroPeriod.ShortBreak)
        assertEquals(R.string.short_break_state_text_label, state.period.label)
        assertEquals(4 * 60 * 1000L, state.millisLeft)
        assertEquals(25 * 60 * 1000L, workDuration)
        assertEquals(1, engine.cycleCount)

        engine.stop()
    }

    @Test
    fun `stopTimer after 0 minutes should save 0 to work duration`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start(PomodoroConfig())
        engine.stop()
        val workDuration = engine.pendingWorkDuration.value
        assertEquals(0L, workDuration)
    }

    @Test
    fun `stopTimer after 10 minutes should save 10 minutes to buffer`() = runTest(mainDispatcherRule.testDispatcher) {
        val config = PomodoroConfig(workDurationMillis = 25 * 60 * 1000L)
        engine.start(config)
        advanceTimeBy(10 * 60 * 1000L)
        runCurrent()
        engine.stop()

        val workDuration = engine.pendingWorkDuration.value
        assertEquals(10 * 60 * 1000L, workDuration)
    }

    @Test
    fun `break period shouldn't save to work duration`() = runTest(mainDispatcherRule.testDispatcher) {
        val config = PomodoroConfig(workDurationMillis = 25 * 60 * 1000L, shortBreakDurationMillis = 5 * 60 * 1000L)
        engine.start(config)

        advanceTimeBy(36 * 60 * 1000L)
        runCurrent()
        engine.stop()

        val workDuration = engine.pendingWorkDuration.value

        assertEquals(31 * 60 * 1000L, workDuration)
    }

    @Test
    fun `work duration should accumulate`() = runTest(mainDispatcherRule.testDispatcher) {
        val config = PomodoroConfig(workDurationMillis = 25 * 60 * 1000L)
        engine.start(config)

        advanceTimeBy(10 * 60 * 1000L)
        runCurrent()
        engine.stop()

        engine.start(config)
        advanceTimeBy(5 * 60 * 1000L)
        runCurrent()
        engine.stop()

        val workDuration = engine.pendingWorkDuration.value

        assertEquals(15 * 60 * 1000L, workDuration)
    }

    @Test
    fun `work duration should reset correctly`() = runTest(mainDispatcherRule.testDispatcher) {
        val config = PomodoroConfig(workDurationMillis = 25 * 60 * 1000L)
        engine.start(config)

        advanceTimeBy(15 * 60 * 1000L)
        runCurrent()
        engine.stop()

        engine.resetWorkDuration()
        val workDuration = engine.pendingWorkDuration.value

        assertEquals(0L, workDuration)
    }
}