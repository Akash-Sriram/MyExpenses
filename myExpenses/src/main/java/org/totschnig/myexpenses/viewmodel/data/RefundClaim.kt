package org.totschnig.myexpenses.viewmodel.data

import android.database.Cursor
import android.os.Parcelable
import androidx.compose.runtime.Immutable
import kotlinx.parcelize.Parcelize
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.model.Money
import org.totschnig.myexpenses.provider.KEY_COMMENT
import org.totschnig.myexpenses.provider.KEY_CREDIT_TX_ID
import org.totschnig.myexpenses.provider.KEY_DEBIT_TX_ID
import org.totschnig.myexpenses.provider.KEY_EXPECTED_AMOUNT
import org.totschnig.myexpenses.provider.KEY_INITIATED_DATE
import org.totschnig.myexpenses.provider.KEY_PAYEEID
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_REFERENCE_NUMBER
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_SETTLED_DATE
import org.totschnig.myexpenses.provider.KEY_STATUS
import org.totschnig.myexpenses.provider.getLong
import org.totschnig.myexpenses.provider.getLongOrNull
import org.totschnig.myexpenses.provider.getString
import org.totschnig.myexpenses.provider.getStringIfExists
import org.totschnig.myexpenses.provider.getStringOrNull

@Parcelize
@Immutable
data class RefundClaim(
    val id: Long = 0,
    val debitTxId: Long,
    val creditTxId: Long? = null,
    val payeeId: Long? = null,
    val payeeName: String? = null,
    val expectedAmount: Money,
    val status: String = "PENDING", // PENDING, SETTLED
    val initiatedDate: Long,
    val settledDate: Long? = null,
    val referenceNumber: String? = null,
    val notes: String? = null
) : Parcelable {
    val isPending: Boolean get() = status == "PENDING"
    val isSettled: Boolean get() = status == "SETTLED"

    companion object {
        fun fromCursor(cursor: Cursor, currencyUnit: CurrencyUnit): RefundClaim {
            val amountRaw = cursor.getLong(KEY_EXPECTED_AMOUNT)
            return RefundClaim(
                id = cursor.getLong(KEY_ROWID),
                debitTxId = cursor.getLong(KEY_DEBIT_TX_ID),
                creditTxId = cursor.getLongOrNull(KEY_CREDIT_TX_ID),
                payeeId = cursor.getLongOrNull(KEY_PAYEEID),
                payeeName = cursor.getStringIfExists(KEY_PAYEE_NAME),
                expectedAmount = Money(currencyUnit, amountRaw),
                status = cursor.getString(KEY_STATUS),
                initiatedDate = cursor.getLong(KEY_INITIATED_DATE),
                settledDate = cursor.getLongOrNull(KEY_SETTLED_DATE),
                referenceNumber = cursor.getStringOrNull(KEY_REFERENCE_NUMBER),
                notes = cursor.getStringOrNull(KEY_COMMENT)
            )
        }
    }
}
