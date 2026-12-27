package com.nuvio.tv.core.island

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object StatusIsland {
    const val RESUME_CARD_TTL_MS: Long = 30 * 60_000L

    data class ResumeCard(
        val contentId: String,
        val title: String,
        val episodeLabel: String? = null,
        val poster: String? = null,
        val positionMs: Long,
        val durationMs: Long,
        val setAtMs: Long = System.currentTimeMillis()
    ) {
        val progressFraction: Float
            get() = if (durationMs > 0L) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

        val remainingMs: Long
            get() = (durationMs - positionMs).coerceAtLeast(0L)
    }

    private val _resume = MutableStateFlow<ResumeCard?>(null)
    val resume: StateFlow<ResumeCard?> = _resume.asStateFlow()

    fun setResume(
        contentId: String,
        title: String,
        episodeLabel: String? = null,
        poster: String? = null,
        positionMs: Long,
        durationMs: Long,
        setAtMs: Long = System.currentTimeMillis()
    ) {
        if (contentId.isBlank() || durationMs <= 0L) return
        _resume.value = ResumeCard(
            contentId = contentId,
            title = title,
            episodeLabel = episodeLabel,
            poster = poster,
            positionMs = positionMs,
            durationMs = durationMs,
            setAtMs = setAtMs
        )
    }

    fun clearResume() {
        _resume.value = null
    }

    fun clearResumeIf(contentId: String) {
        if (contentId.isNotBlank() && _resume.value?.contentId == contentId) {
            _resume.value = null
        }
    }
}
