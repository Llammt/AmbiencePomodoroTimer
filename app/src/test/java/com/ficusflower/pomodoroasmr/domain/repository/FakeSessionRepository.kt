package com.ficusflower.pomodoroasmr.domain.repository

import com.ficusflower.pomodoroasmr.domain.model.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeSessionRepository : SessionRepository {
    private val _sessions = MutableStateFlow<List<Session>>(emptyList())

    override suspend fun insert(session: Session) {
        _sessions.value = _sessions.value + session
    }

    override fun getAllSessions(): Flow<List<Session>> {
        return _sessions.map { list ->
            list.sortedByDescending { it.date }
        }
    }

    override fun getTotalWorkDuration(): Flow<Long?> {
        return _sessions.map { list ->
            if (list.isEmpty()) null else list.sumOf { it.workDuration }
        }
    }

    override fun getDailyWorkDuration(date: String): Flow<Long?> {
        return _sessions.map { list ->
            val dailySessions = list.filter { it.date == date }
            if (dailySessions.isEmpty()) null else dailySessions.sumOf { it.workDuration }
        }
    }

    override fun getSessionsBetweenDates(startDate: String, endDate: String): Flow<List<Session>> {
        return _sessions.map { list ->
            list.filter { it.date in startDate..endDate }
                .sortedByDescending { it.date }
        }
    }
}