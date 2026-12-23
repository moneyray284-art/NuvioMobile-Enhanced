package com.nuvio.app.features.player

import kotlin.math.roundToInt

/**
 * Where libmpv opens a file (its `start` option), so that a resume never shows the beginning first.
 * A position wins over a share of the running time. Null opens it at the beginning.
 */
internal fun mpvStartPosition(positionMs: Long?, progressFraction: Float?): String? {
    if (positionMs != null && positionMs > 0L) {
        return "+${positionMs / 1000L}.${(positionMs % 1000L).toString().padStart(3, '0')}"
    }
    val fraction = progressFraction?.takeIf { it > 0f && it < 1f } ?: return null
    val hundredths = (fraction * 10_000f).roundToInt().coerceIn(1, 9_999)
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}%"
}
