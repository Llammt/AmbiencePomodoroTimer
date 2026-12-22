package com.ficusflower.pomodoroasmr.domain.engines

import com.ficusflower.pomodoroasmr.MainDispatcherRule
import com.ficusflower.pomodoroasmr.domain.repository.FakeSessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StopwatchEngineTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var fakeRepository: FakeSessionRepository
    private lateinit var engine: StopwatchEngine

    @Before
    fun setUp() {
        fakeRepository = FakeSessionRepository()
        engine = StopwatchEngine(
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
    fun `initial state should be IDLE with zero elapsed time`() = runTest(mainDispatcherRule.testDispatcher) {
        val state = engine.state.value
        assertEquals(StopwatchStatus.IDLE, state.status)
        assertEquals(0L, state.elapsedMillis)
    }

    @Test
    fun `accumulates time correctly across multiple start pause resume cycles`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start()
        advanceTimeBy(3000L)
        runCurrent()

        assertEquals(StopwatchStatus.RUNNING, engine.state.value.status)
        assertEquals(3000L, engine.state.value.elapsedMillis)

        engine.pause()
        advanceTimeBy(5000L)
        runCurrent()

        assertEquals(StopwatchStatus.PAUSED, engine.state.value.status)
        assertEquals(3000L, engine.state.value.elapsedMillis)

        engine.start()
        advanceTimeBy(4000L)
        runCurrent()

        assertEquals(StopwatchStatus.RUNNING, engine.state.value.status)
        assertEquals(7000L, engine.state.value.elapsedMillis)

        engine.pause()
        advanceTimeBy(2000L)
        runCurrent()

        engine.start()
        advanceTimeBy(2000L)
        runCurrent()

        assertEquals(StopwatchStatus.RUNNING, engine.state.value.status)
        assertEquals(9000L, engine.state.value.elapsedMillis)

        engine.stop()
    }

    @Test
    fun `pausing for save dialog preserves accumulated duration without resetting until stop`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start()
        advanceTimeBy(10000L)
        runCurrent()

        engine.pause()
        assertEquals(StopwatchStatus.PAUSED, engine.state.value.status)
        assertEquals(10000L, engine.state.value.elapsedMillis)

        advanceTimeBy(5000L)
        runCurrent()
        assertEquals(10000L, engine.state.value.elapsedMillis)

        engine.stop()
        assertEquals(StopwatchStatus.IDLE, engine.state.value.status)
        assertEquals(0L, engine.state.value.elapsedMillis)
    }

    @Test
    fun `saveSession writes session record to FakeSessionRepository`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start()
        advanceTimeBy(12000L)
        runCurrent()

        engine.pause()
        val durationToSave = engine.state.value.elapsedMillis
        engine.saveSession(durationToSave)

        val totalSaved = fakeRepository.getTotalWorkDuration().first()
        assertEquals(12000L, totalSaved)

        val sessions = fakeRepository.getAllSessions().first()
        assertEquals(1, sessions.size)
        assertEquals(12000L, sessions[0].workDuration)

        engine.stop()
    }

    @Test
    fun `stopping without saveSession does not write to FakeSessionRepository`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start()
        advanceTimeBy(8000L)
        runCurrent()

        engine.pause()
        engine.stop()

        val totalSaved = fakeRepository.getTotalWorkDuration().first()
        assertNull(totalSaved)

        val sessions = fakeRepository.getAllSessions().first()
        assertEquals(0, sessions.size)
    }

    @Test
    fun `duplicate calls to start pause and stop in boundary states behave safely`() = runTest(mainDispatcherRule.testDispatcher) {
        engine.start()
        advanceTimeBy(2000L)
        runCurrent()

        engine.start()
        advanceTimeBy(2000L)
        runCurrent()

        assertEquals(StopwatchStatus.RUNNING, engine.state.value.status)
        assertEquals(4000L, engine.state.value.elapsedMillis)

        engine.pause()
        assertEquals(StopwatchStatus.PAUSED, engine.state.value.status)

        engine.pause()
        assertEquals(StopwatchStatus.PAUSED, engine.state.value.status)
        assertEquals(4000L, engine.state.value.elapsedMillis)

        engine.stop()
        assertEquals(StopwatchStatus.IDLE, engine.state.value.status)
        assertEquals(0L, engine.state.value.elapsedMillis)

        engine.stop()
        assertEquals(StopwatchStatus.IDLE, engine.state.value.status)
        assertEquals(0L, engine.state.value.elapsedMillis)
    }
}