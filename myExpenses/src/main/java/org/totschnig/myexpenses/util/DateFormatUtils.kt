package org.totschnig.myexpenses.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Cached thread-safe [DateTimeFormatter] instances to avoid per-recomposition allocations in Compose UI.
 */
object DateFormatUtils {
    val MMM_DD: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd", Locale.getDefault())
    val MMM_DD_YYYY: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.getDefault())
    val EEEE_MMM_DD_YYYY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM dd, yyyy", Locale.getDefault())
    val MMM_DD_H_MM_A: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd, h:mm a", Locale.getDefault())
    val DD_MMM_YYYY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())
    val DD_MMM_YYYY_HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault())
    val DD_MMM_YYYY_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val H_MM_A: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun formatMillis(millis: Long, formatter: DateTimeFormatter, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(formatter)
}
