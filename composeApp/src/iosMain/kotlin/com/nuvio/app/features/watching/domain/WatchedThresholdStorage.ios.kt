package com.nuvio.app.features.watching.domain

import platform.Foundation.NSUserDefaults

internal actual object WatchedThresholdStorage {
    private const val percentKey = "watched_threshold_percent"
    private const val moviePercentKey = "watched_threshold_movie_percent"
    private const val seriesPercentKey = "watched_threshold_series_percent"

    actual val isReady: Boolean = true

    actual fun loadMovie(): Int? = loadWithFallback(moviePercentKey)

    actual fun loadSeries(): Int? = loadWithFallback(seriesPercentKey)

    actual fun saveMovie(value: Int) {
        NSUserDefaults.standardUserDefaults.setInteger(value.toLong(), forKey = moviePercentKey)
    }

    actual fun saveSeries(value: Int) {
        NSUserDefaults.standardUserDefaults.setInteger(value.toLong(), forKey = seriesPercentKey)
    }

    private fun loadWithFallback(primaryKey: String): Int? {
        val defaults = NSUserDefaults.standardUserDefaults
        return when {
            defaults.objectForKey(primaryKey) != null -> defaults.integerForKey(primaryKey).toInt()
            defaults.objectForKey(percentKey) != null -> defaults.integerForKey(percentKey).toInt()
            else -> null
        }
    }
}
