package com.nuvio.app.core.time

import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale

/**
 * A formatter for fixed ISO patterns in the phone's time zone. Without the fixed locale, the phone's
 * 12/24-hour setting and calendar change what the pattern means.
 */
internal fun isoDateFormatter(pattern: String): NSDateFormatter = NSDateFormatter().apply {
    locale = NSLocale(localeIdentifier = "en_US_POSIX")
    dateFormat = pattern
}
