package com.nuvio.app.features.watching.domain

import android.content.Context
import android.content.SharedPreferences

internal actual object WatchedThresholdStorage {
    private const val preferencesName = "nuvio_watched_threshold"
    private const val percentKey = "watched_threshold_percent"
    private const val moviePercentKey = "watched_threshold_movie_percent"
    private const val seriesPercentKey = "watched_threshold_series_percent"

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    }

    actual val isReady: Boolean
        get() = preferences != null

    actual fun loadMovie(): Int? = loadWithFallback(moviePercentKey)

    actual fun loadSeries(): Int? = loadWithFallback(seriesPercentKey)

    actual fun saveMovie(value: Int) {
        preferences?.edit()?.putInt(moviePercentKey, value)?.apply()
    }

    actual fun saveSeries(value: Int) {
        preferences?.edit()?.putInt(seriesPercentKey, value)?.apply()
    }

    private fun loadWithFallback(primaryKey: String): Int? {
        val prefs = preferences ?: return null
        return when {
            prefs.contains(primaryKey) -> prefs.getInt(primaryKey, 0)
            prefs.contains(percentKey) -> prefs.getInt(percentKey, 0)
            else -> null
        }
    }
}
