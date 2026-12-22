package com.ficusflower.pomodoroasmr.domain.engines

import com.ficusflower.pomodoroasmr.MainDispatcherRule
import com.ficusflower.pomodoroasmr.R
import com.ficusflower.pomodoroasmr.domain.audio.AudioMode
import com.ficusflower.pomodoroasmr.domain.repository.FakeSessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackingManagerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var fakeRepository: FakeSessionRepository
    private lateinit var pomodoroEngine: PomodoroEngine
    private lateinit var stopwatchEngine: StopwatchEngine
    private lateinit var trackingManager: TrackingManager

    @Before
    fun setUp() {
        fakeRepository = FakeSessionRepository()
        pomodoroEngine = PomodoroEngine(
            repository = fakeRepository,
            scope = CoroutineScope(mainDispatcherRule.testDispatcher)
        )
        stopwatchEngine = StopwatchEngine(
            repository = fakeRepository,
            scope = CoroutineScope(mainDispatcherRule.testDispatcher)
        )
        trackingManager = TrackingManager(
            pomodoroEngine = pomodoroEngine,
            stopwatchEngine = stopwatchEngine
        )
    }

    @After
    fun tearDown() {
        if (::pomodoroEngine.isInitialized) {
            pomodoroEngine.stop()
        }
        if (::stopwatchEngine.isInitialized) {
            stopwatchEngine.stop()
        }
    }

    @Test
    fun `switching mode between Pomodoro and Stopwatch preserves independent states and audio modes`() = runTest(mainDispatcherRule.testDispatcher) {
        val customStopwatchAudio = AudioMode.CustomAmbient("content://media/custom_sound")
        trackingManager.setStopwatchAudioMode(customStopwatchAudio)

        val initialActiveState = trackingManager.activeState.first()
        assertEquals(AppMode.POMODORO, trackingManager.currentMode.value)
        assertEquals(R.string.work_state_text_label, initialActiveState.title)
        assertEquals(AudioMode.SessionEndAlert, initialActiveState.audioMode)

        trackingManager.setMode(AppMode.STOPWATCH)
        val stopwatchActiveState = trackingManager.activeState.first()
        assertEquals(AppMode.STOPWATCH, trackingManager.currentMode.value)
        assertEquals(R.string.stopwatch_text_label, stopwatchActiveState.title)
        assertEquals(customStopwatchAudio, stopwatchActiveState.audioMode)

        trackingManager.setMode(AppMode.POMODORO)
        val pomodoroActiveState = trackingManager.activeState.first()
        assertEquals(AppMode.POMODORO, trackingManager.currentMode.value)
        assertEquals(R.string.work_state_text_label, pomodoroActiveState.title)
        assertEquals(AudioMode.SessionEndAlert, pomodoroActiveState.audioMode)
    }

    @Test
    fun `delegates start pause and stop commands to active engine`() = runTest(mainDispatcherRule.testDispatcher) {
        // Pomodoro mode active by default
        trackingManager.startCurrent()
        assertEquals(PomodoroStatus.RUNNING, pomodoroEngine.state.value.status)
        assertEquals(StopwatchStatus.IDLE, stopwatchEngine.state.value.status)

        trackingManager.pauseCurrent()
        assertEquals(PomodoroStatus.PAUSED, pomodoroEngine.state.value.status)

        trackingManager.stopCurrent()
        assertEquals(PomodoroStatus.IDLE, pomodoroEngine.state.value.status)

        // Switch to Stopwatch mode
        trackingManager.setMode(AppMode.STOPWATCH)
        trackingManager.startCurrent()
        assertEquals(StopwatchStatus.RUNNING, stopwatchEngine.state.value.status)
        assertEquals(PomodoroStatus.IDLE, pomodoroEngine.state.value.status)

        trackingManager.pauseCurrent()
        assertEquals(StopwatchStatus.PAUSED, stopwatchEngine.state.value.status)

        trackingManager.stopCurrent()
        assertEquals(StopwatchStatus.IDLE, stopwatchEngine.state.value.status)
    }

    @Test
    fun `switching mode stops currently running engine`() = runTest(mainDispatcherRule.testDispatcher) {
        trackingManager.startCurrent()
        assertEquals(PomodoroStatus.RUNNING, pomodoroEngine.state.value.status)

        trackingManager.setMode(AppMode.STOPWATCH)
        assertEquals(PomodoroStatus.IDLE, pomodoroEngine.state.value.status)
        assertEquals(AppMode.STOPWATCH, trackingManager.currentMode.value)
    }
}