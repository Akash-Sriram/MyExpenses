package org.totschnig.myexpenses.db2

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import org.totschnig.myexpenses.provider.KEY_ACCOUNTID
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.getLong
import org.totschnig.myexpenses.provider.getStringOrNull
import org.totschnig.myexpenses.provider.useAndMapToList
import org.totschnig.myexpenses.provider.useAndMapToOne
import javax.inject.Inject
import javax.inject.Singleton

data class BankAccountDetail(
    val id: Long = 0L,
    val accountId: Long,
    val accountLast4: String? = null,
    val bankSubType: String? = null
)

@Singleton
class RepositoryBankAccount @Inject constructor(
    private val openHelper: SupportSQLiteOpenHelper
) {
    private val invalidation = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    @Volatile
    private var schemaEnsured = false

    private fun ensureSchema(db: SupportSQLiteDatabase) {
        if (!schemaEnsured) {
            synchronized(this) {
                if (!schemaEnsured) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS $TABLE_BANK_ACCOUNT_DETAILS (
                            $KEY_ROWID INTEGER PRIMARY KEY AUTOINCREMENT,
                            $KEY_ACCOUNTID INTEGER NOT NULL UNIQUE REFERENCES $TABLE_ACCOUNTS($KEY_ROWID) ON DELETE CASCADE,
                            account_last4 TEXT,
                            bank_subtype TEXT
                        );
                        """.trimIndent()
                    )
                    schemaEnsured = true
                }
            }
        }
    }

    fun getBankAccountDetail(accountId: Long): Flow<BankAccountDetail?> =
        invalidation.onStart { emit(Unit) }.map {
            withContext(Dispatchers.IO) {
                val db = openHelper.readableDatabase
                ensureSchema(db)
                db.query(
                    "SELECT $KEY_ROWID, $KEY_ACCOUNTID, account_last4, bank_subtype FROM $TABLE_BANK_ACCOUNT_DETAILS WHERE $KEY_ACCOUNTID = ?",
                    arrayOf(accountId.toString())
                ).useAndMapToOne {
                    BankAccountDetail(
                        id = it.getLong(KEY_ROWID),
                        accountId = it.getLong(KEY_ACCOUNTID),
                        accountLast4 = it.getStringOrNull("account_last4"),
                        bankSubType = it.getStringOrNull("bank_subtype")
                    )
                }
            }
        }.flowOn(Dispatchers.IO)

    fun getAllBankAccountDetails(): Flow<List<BankAccountDetail>> =
        invalidation.onStart { emit(Unit) }.map {
            withContext(Dispatchers.IO) {
                val db = openHelper.readableDatabase
                ensureSchema(db)
                db.query(
                    "SELECT $KEY_ROWID, $KEY_ACCOUNTID, account_last4, bank_subtype FROM $TABLE_BANK_ACCOUNT_DETAILS",
                    emptyArray()
                ).useAndMapToList {
                    BankAccountDetail(
                        id = it.getLong(KEY_ROWID),
                        accountId = it.getLong(KEY_ACCOUNTID),
                        accountLast4 = it.getStringOrNull("account_last4"),
                        bankSubType = it.getStringOrNull("bank_subtype")
                    )
                }
            }
        }.flowOn(Dispatchers.IO)

    suspend fun saveBankAccountDetail(detail: BankAccountDetail) = withContext(Dispatchers.IO) {
        val db = openHelper.writableDatabase
        ensureSchema(db)
        val cleanLast4 = detail.accountLast4?.trim()?.takeIf { it.length == 4 }
        val cleanSubType = detail.bankSubType?.trim()?.takeIf { it.isNotBlank() }
        val cv = ContentValues().apply {
            put(KEY_ACCOUNTID, detail.accountId)
            if (cleanLast4 != null) put("account_last4", cleanLast4) else putNull("account_last4")
            if (cleanSubType != null) put("bank_subtype", cleanSubType) else putNull("bank_subtype")
        }
        val rowsUpdated = db.update(
            TABLE_BANK_ACCOUNT_DETAILS,
            SQLiteDatabase.CONFLICT_NONE,
            cv,
            "$KEY_ACCOUNTID = ?",
            arrayOf(detail.accountId.toString())
        )
        if (rowsUpdated == 0) {
            db.insert(TABLE_BANK_ACCOUNT_DETAILS, SQLiteDatabase.CONFLICT_REPLACE, cv)
        }
        invalidation.tryEmit(Unit)
    }

    companion object {
        const val TABLE_BANK_ACCOUNT_DETAILS = "bank_account_details"
    }
}
