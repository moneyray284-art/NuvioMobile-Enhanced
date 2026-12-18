package com.nuvio.app.features.watching.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal expect object WatchedThresholdStorage {
    val isReady: Boolean
    fun loadMovie(): Int?
    fun loadSeries(): Int?
    fun saveMovie(value: Int)
    fun saveSeries(value: Int)
}

object WatchedThresholdSettings {
    const val MIN_PERCENT = 80
    const val MAX_PERCENT = 99
    const val DEFAULT_PERCENT = 90

    private val _moviePercent = MutableStateFlow(DEFAULT_PERCENT)
    val moviePercent: StateFlow<Int> = _moviePercent.asStateFlow()

    private val _seriesPercent = MutableStateFlow(DEFAULT_PERCENT)
    val seriesPercent: StateFlow<Int> = _seriesPercent.asStateFlow()

    private var loaded = false

    fun currentMoviePercent(): Int {
        ensureLoaded()
        return _moviePercent.value
    }

    fun currentSeriesPercent(): Int {
        ensureLoaded()
        return _seriesPercent.value
    }

    fun currentPercent(contentType: String? = null): Int {
        ensureLoaded()
        val normalized = contentType?.trim()
        val isSeries = contentType.isSeriesLikeWatchingContentType() ||
            normalized.equals("episode", ignoreCase = true) ||
            normalized.equals("anime", ignoreCase = true)
        return if (isSeries) _seriesPercent.value else _moviePercent.value
    }

    fun setMoviePercent(value: Int) {
        ensureLoaded()
        val clamped = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
        if (_moviePercent.value == clamped) return
        _moviePercent.value = clamped
        runCatching { WatchedThresholdStorage.saveMovie(clamped) }
    }

    fun setSeriesPercent(value: Int) {
        ensureLoaded()
        val clamped = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
        if (_seriesPercent.value == clamped) return
        _seriesPercent.value = clamped
        runCatching { WatchedThresholdStorage.saveSeries(clamped) }
    }

    private fun ensureLoaded() {
        if (loaded) return
        if (!runCatching { WatchedThresholdStorage.isReady }.getOrDefault(false)) return
        loaded = true
        _moviePercent.value = runCatching { WatchedThresholdStorage.loadMovie() }.getOrNull()
            ?.coerceIn(MIN_PERCENT, MAX_PERCENT)
            ?: DEFAULT_PERCENT
        _seriesPercent.value = runCatching { WatchedThresholdStorage.loadSeries() }.getOrNull()
            ?.coerceIn(MIN_PERCENT, MAX_PERCENT)
            ?: DEFAULT_PERCENT
    }
}
