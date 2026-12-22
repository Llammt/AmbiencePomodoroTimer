package com.ficusflower.pomodoroasmr.features.stopwatch

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.ficusflower.pomodoroasmr.MainDispatcherRule
import com.ficusflower.pomodoroasmr.domain.audio.AudioMode
import com.ficusflower.pomodoroasmr.domain.engines.PomodoroEngine
import com.ficusflower.pomodoroasmr.domain.engines.StopwatchEngine
import com.ficusflower.pomodoroasmr.domain.engines.StopwatchStatus
import com.ficusflower.pomodoroasmr.domain.engines.TrackingManager
import com.ficusflower.pomodoroasmr.domain.repository.FakeSessionRepository
import com.ficusflower.pomodoroasmr.infrastructure.service.TimeTrackingService
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StopwatchViewModelTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setUpClass() {
            mockkStatic(ContextCompat::class)
            mockkConstructor(Intent::class)
        }

        @JvmStatic
        @AfterClass
        fun tearDownClass() {
            unmockkAll()
        }
    }

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var pomodoroEngine: PomodoroEngine
    private lateinit var stopwatchEngine: StopwatchEngine
    private lateinit var trackingManager: TrackingManager
    private val context: Context = mockk(relaxed = true)
    private lateinit var viewModel: StopwatchViewModel
    private lateinit var fakeRepository: FakeSessionRepository

    @Before
    fun setUp() {
        clearAllMocks()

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

        var capturedAction: String? = null

        every { anyConstructed<Intent>().setAction(any()) } answers {
            capturedAction = firstArg<String>()
            it.invocation.self as Intent
        }

        every { ContextCompat.startForegroundService(any(), any()) } answers {
            when (capturedAction) {
                TimeTrackingService.ACTION_START -> trackingManager.startCurrent()
                TimeTrackingService.ACTION_PAUSE -> trackingManager.pauseCurrent()
                TimeTrackingService.ACTION_STOP -> trackingManager.stopCurrent()
            }
            Unit
        }

        viewModel = StopwatchViewModel(
            trackingManager = trackingManager,
            context = context
        )
    }

    @After
    fun tearDown() {
        if (::stopwatchEngine.isInitialized) {
            stopwatchEngine.stop()
        }
    }

    @Test
    fun `state transitions from IDLE to RUNNING to PAUSED to RUNNING to stopped`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        assertEquals(StopwatchStatus.IDLE, viewModel.uiState.value.status)

        viewModel.onStart()
        advanceTimeBy(5000L)
        runCurrent()

        assertEquals(StopwatchStatus.RUNNING, viewModel.uiState.value.status)
        assertEquals(5000L, viewModel.uiState.value.elapsedMillis)

        viewModel.onPause()
        advanceTimeBy(5000L)
        runCurrent()

        assertEquals(StopwatchStatus.PAUSED, viewModel.uiState.value.status)
        assertEquals(5000L, viewModel.uiState.value.elapsedMillis)

        viewModel.onStart()
        advanceTimeBy(3000L)
        runCurrent()

        assertEquals(StopwatchStatus.RUNNING, viewModel.uiState.value.status)
        assertEquals(8000L, viewModel.uiState.value.elapsedMillis)

        viewModel.onDiscardSave()
        runCurrent()

        assertEquals(StopwatchStatus.IDLE, viewModel.uiState.value.status)
        assertEquals(0L, viewModel.uiState.value.elapsedMillis)
    }

    @Test
    fun `onStopClicked pauses stopwatch, preserves accumulated time, and shows save dialog`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onStart()
        advanceTimeBy(10000L)
        runCurrent()

        viewModel.onStopClicked()

        assertTrue(viewModel.uiState.value.showSaveDialog)
        assertEquals(StopwatchStatus.PAUSED, viewModel.uiState.value.status)
        assertEquals(10000L, viewModel.uiState.value.elapsedMillis)
    }

    @Test
    fun `onConfirmSave saves session to FakeSessionRepository and resets stopwatch`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onStart()
        advanceTimeBy(15000L)
        runCurrent()

        viewModel.onStopClicked()
        viewModel.onConfirmSave()
        runCurrent()

        assertFalse(viewModel.uiState.value.showSaveDialog)
        assertEquals(StopwatchStatus.IDLE, viewModel.uiState.value.status)
        assertEquals(0L, viewModel.uiState.value.elapsedMillis)

        val totalSaved = fakeRepository.getTotalWorkDuration().first()
        assertEquals(15000L, totalSaved)
    }

    @Test
    fun `onDiscardSave hides save dialog and resets time without saving to repository`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onStart()
        advanceTimeBy(20000L)
        runCurrent()

        viewModel.onStopClicked()
        viewModel.onDiscardSave()
        runCurrent()

        assertFalse(viewModel.uiState.value.showSaveDialog)
        assertEquals(StopwatchStatus.IDLE, viewModel.uiState.value.status)
        assertEquals(0L, viewModel.uiState.value.elapsedMillis)

        val totalSaved = fakeRepository.getTotalWorkDuration().first()
        assertNull(totalSaved)
    }

    @Test
    fun `onStopClicked or onDiscardSave when IDLE does not show save dialog or break state`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onDiscardSave()
        runCurrent()

        assertFalse(viewModel.uiState.value.showSaveDialog)
        assertEquals(StopwatchStatus.IDLE, viewModel.uiState.value.status)
        assertEquals(0L, viewModel.uiState.value.elapsedMillis)

        viewModel.onDismissDialog()
        assertFalse(viewModel.uiState.value.showSaveDialog)
    }

    @Test
    fun `onAudioSelected with custom URI and standard modes updates uiState and TrackingManager`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        val customAudio = AudioMode.CustomAmbient("content://media/external/audio/media/123")
        viewModel.onAudioSelected(customAudio)

        assertEquals(customAudio, viewModel.uiState.value.currentAudioMode)
        assertEquals(customAudio, trackingManager.stopwatchAudioMode.value)

        val silenceAudio = AudioMode.Silence
        viewModel.onAudioSelected(silenceAudio)

        assertEquals(silenceAudio, viewModel.uiState.value.currentAudioMode)
        assertEquals(silenceAudio, trackingManager.stopwatchAudioMode.value)
    }

    @Test
    fun `onStart and onPause send service commands correctly`() = runTest(mainDispatcherRule.testDispatcher) {
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onStart()
        viewModel.onPause()
        viewModel.onDiscardSave()

        verify(exactly = 1) {
            anyConstructed<Intent>().setAction(TimeTrackingService.ACTION_START)
        }

        verify(exactly = 1) {
            anyConstructed<Intent>().setAction(TimeTrackingService.ACTION_PAUSE)
        }

        verify(exactly = 1) {
            anyConstructed<Intent>().setAction(TimeTrackingService.ACTION_STOP)
        }

        verify(atLeast = 3) {
            ContextCompat.startForegroundService(any(), any())
        }
    }
}