package com.dextral.recorder.service

import com.dextral.recorder.core.QualityPreset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Status { IDLE, RECORDING, PAUSED, SAVING }

data class RecState(
    val status: Status = Status.IDLE,
    val elapsedMs: Long = 0,
    val interrupted: Boolean = false,
    val preset: QualityPreset = QualityPreset.AAC_128,
)

/** In-process bridge between [RecorderService] and the UI. The service is the only writer. */
object RecorderState {
    private val _state = MutableStateFlow(RecState())
    val state: StateFlow<RecState> = _state.asStateFlow()

    private val _levels = MutableStateFlow<List<Float>>(emptyList())

    /** Most recent input levels (0..1), newest last, for the waveform. */
    val levels: StateFlow<List<Float>> = _levels.asStateFlow()

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 8)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    sealed class Event {
        data class Saved(val name: String) : Event()
        data class Message(val text: String) : Event()
    }

    const val MAX_LEVELS = 90

    val isActive: Boolean get() = _state.value.status != Status.IDLE

    internal fun update(t: (RecState) -> RecState) = _state.update(t)
    internal fun pushLevel(v: Float) { _levels.value = (_levels.value + v).takeLast(MAX_LEVELS) }
    internal fun clearLevels() { _levels.value = emptyList() }
    internal fun emit(e: Event) { _events.tryEmit(e) }

    private inline fun <T> MutableStateFlow<T>.update(f: (T) -> T) { value = f(value) }
}
