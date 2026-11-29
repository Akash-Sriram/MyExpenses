package org.totschnig.myexpenses.viewmodel.data

import android.database.Cursor
import android.os.Parcelable
import androidx.compose.runtime.Immutable
import kotlinx.parcelize.Parcelize
import org.totschnig.myexpenses.provider.KEY_BUDGET
import org.totschnig.myexpenses.provider.KEY_COLOR
import org.totschnig.myexpenses.provider.KEY_END_DATE
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_PURPOSE
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_START_DATE
import org.totschnig.myexpenses.provider.KEY_STATUS
import org.totschnig.myexpenses.provider.getDoubleIfExists
import org.totschnig.myexpenses.provider.getIntIfExists
import org.totschnig.myexpenses.provider.getLong
import org.totschnig.myexpenses.provider.getString
import org.totschnig.myexpenses.provider.getStringOrNull

@Parcelize
@Immutable
data class TripEvent(
    val id: Long = 0,
    val name: String,
    val purpose: String? = null,
    val startDate: Long,
    val endDate: Long,
    val status: String = "ACTIVE", // ACTIVE, COMPLETED, ARCHIVED
    val budget: Double = 0.0,
    val color: Int = 0
) : Parcelable {
    val isActive: Boolean get() = status == "ACTIVE"

    companion object {
        fun fromCursor(cursor: Cursor): TripEvent {
            return TripEvent(
                id = cursor.getLong(KEY_ROWID),
                name = cursor.getString(KEY_LABEL),
                purpose = cursor.getStringOrNull(KEY_PURPOSE),
                startDate = cursor.getLong(KEY_START_DATE),
                endDate = cursor.getLong(KEY_END_DATE),
                status = cursor.getString(KEY_STATUS),
                budget = cursor.getDoubleIfExists(KEY_BUDGET) ?: 0.0,
                color = cursor.getIntIfExists(KEY_COLOR) ?: 0
            )
        }
    }
}
