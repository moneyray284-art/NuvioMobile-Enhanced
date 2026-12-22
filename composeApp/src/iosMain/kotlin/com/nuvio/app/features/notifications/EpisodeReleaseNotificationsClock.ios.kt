package com.nuvio.app.features.notifications

import com.nuvio.app.core.time.isoDateFormatter
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSince1970

internal actual object EpisodeReleaseNotificationsClock {
    actual fun isoDateFromEpochMs(epochMs: Long): String {
        return isoDateFormatter("yyyy-MM-dd").stringFromDate(
            NSDate.dateWithTimeIntervalSince1970(epochMs.toDouble() / 1000.0),
        )
    }
}