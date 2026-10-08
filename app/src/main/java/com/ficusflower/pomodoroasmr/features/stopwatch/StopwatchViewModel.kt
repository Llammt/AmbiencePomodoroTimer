package com.ficusflower.pomodoroasmr.features.stopwatch

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ficusflower.pomodoroasmr.domain.audio.mapIndexToAudioMode
import com.ficusflower.pomodoroasmr.domain.engines.AppMode
import com.ficusflower.pomodoroasmr.domain.engines.StopwatchStatus
import com.ficusflower.pomodoroasmr.domain.engines.TrackingManager
import com.ficusflower.pomodoroasmr.infrastructure.service.TimeTrackingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StopwatchViewModel(
    private val trackingManager: TrackingManager,
    private val context: Context
) : ViewModel() {

    private val stopwatchEngine = trackingManager.stopwatchEngine

    private val _showSaveDialog = MutableStateFlow(false)
    private val _selectedAudioIndex = MutableStateFlow(0)

    val uiState: StateFlow<StopwatchUiState> = combine(
        stopwatchEngine.state,
        _showSaveDialog,
        _selectedAudioIndex
    ) { engineState, showDialog, audioIndex ->
        val canSelectAudio = engineState.status == StopwatchStatus.IDLE ||
                engineState.status == StopwatchStatus.PAUSED

        StopwatchUiState(
            status = engineState.status,
            elapsedMillis = engineState.elapsedMillis,
            formattedTime = formatMillisToTime(engineState.elapsedMillis),
            showSaveDialog = showDialog,
            selectedAudioIndex = audioIndex,
            isAudioSelectionEnabled = canSelectAudio
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StopwatchUiState()
    )

    fun onStart() {
        trackingManager.setMode(AppMode.STOPWATCH)
        val audioMode = mapIndexToAudioMode(_selectedAudioIndex.value)
        trackingManager.setStopwatchAudioMode(audioMode)
        trackingManager.startCurrent()
        sendCommand(TimeTrackingService.ACTION_START)
    }

    fun onPause() {
        trackingManager.pauseCurrent()
        sendCommand(TimeTrackingService.ACTION_PAUSE)
    }

    fun onStopClicked() {
        sendCommand(TimeTrackingService.ACTION_STOP)
        _showSaveDialog.value = true
    }

    fun onConfirmSave() {
        val durationToSave = stopwatchEngine.state.value.elapsedMillis

        viewModelScope.launch {
            stopwatchEngine.saveSession(durationToSave)
            trackingManager.stopCurrent()
        }

        _showSaveDialog.value = false
    }

    fun onDiscardSave() {
        trackingManager.stopCurrent()
        _showSaveDialog.value = false
    }

    fun onDismissDialog() {
        _showSaveDialog.value = false
    }

    fun onAudioSelected(index: Int) {
        _selectedAudioIndex.value = index
        val audioMode = mapIndexToAudioMode(index)
        trackingManager.setStopwatchAudioMode(audioMode)
    }

    private fun formatMillisToTime(millis: Long): String {
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        return if (hours > 0) {
            String.format("%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    private fun sendCommand(action: String) {
        val intent = Intent(context, TimeTrackingService::class.java).apply {
            this.action = action
        }
        ContextCompat.startForegroundService(context, intent)
    }
}

data class StopwatchUiState(
    val status: StopwatchStatus = StopwatchStatus.IDLE,
    val elapsedMillis: Long = 0L,
    val formattedTime: String = "00:00",
    val showSaveDialog: Boolean = false,
    val selectedAudioIndex: Int = 0,
    val isAudioSelectionEnabled: Boolean = true
)