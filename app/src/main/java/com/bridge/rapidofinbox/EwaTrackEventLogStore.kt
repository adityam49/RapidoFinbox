package com.bridge.rapidofinbox

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EwaTrackEventLogEntry(
    val timestampMs: Long,
    val eventName: String,
    val properties: Map<String, Any>,
)

class EwaTrackEventLogStore(
    private val maxEntries: Int = 300,
) {
    private val _events = MutableStateFlow<List<EwaTrackEventLogEntry>>(emptyList())
    val events: StateFlow<List<EwaTrackEventLogEntry>> = _events.asStateFlow()

    fun record(eventName: String, eventProperties: Map<String, Any>) {
        val entry = EwaTrackEventLogEntry(
            timestampMs = System.currentTimeMillis(),
            eventName = eventName,
            properties = eventProperties,
        )
        _events.update { current -> (current + entry).takeLast(maxEntries) }
    }

    fun clear() {
        _events.value = emptyList()
    }
}
