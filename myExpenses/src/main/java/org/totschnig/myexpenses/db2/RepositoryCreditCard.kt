package org.totschnig.myexpenses.db2

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import org.totschnig.myexpenses.db2.entities.Transaction
import org.totschnig.myexpenses.domain.commitment.CandidateTransaction
import org.totschnig.myexpenses.domain.loan.CreditCardDetail
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.model.generateUuid
import org.totschnig.myexpenses.provider.KEY_ACCOUNTID
import org.totschnig.myexpenses.provider.KEY_AMOUNT
import org.totschnig.myexpenses.provider.KEY_COMMENT
import org.totschnig.myexpenses.provider.KEY_CREATED_AT
import org.totschnig.myexpenses.provider.KEY_CREDIT_LIMIT
import org.totschnig.myexpenses.provider.KEY_DATE
import org.totschnig.myexpenses.provider.KEY_DUE_DAY_OF_MONTH
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_LAST_DUE_DATE
import org.totschnig.myexpenses.provider.KEY_LAST_STATEMENT_DATE
import org.totschnig.myexpenses.provider.KEY_MINIMUM_DUE_AMOUNT
import org.totschnig.myexpenses.provider.KEY_PARENTID
import org.totschnig.myexpenses.provider.KEY_PAYEEID
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_STATEMENT_DAY_OF_MONTH
import org.totschnig.myexpenses.provider.KEY_TOTAL_DUE_AMOUNT
import org.totschnig.myexpenses.provider.KEY_TRANSFER_ACCOUNT
import org.totschnig.myexpenses.provider.KEY_TRANSFER_PEER
import org.totschnig.myexpenses.provider.KEY_UNBILLED_AMOUNT
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.TABLE_CREDIT_CARD_DETAILS
import org.totschnig.myexpenses.provider.TABLE_PAYEES
import org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS
import org.totschnig.myexpenses.provider.getInt
import org.totschnig.myexpenses.provider.getLong
import org.totschnig.myexpenses.provider.getLongOrNull
import org.totschnig.myexpenses.provider.getStringOrNull
import org.totschnig.myexpenses.provider.useAndMapToList
import org.totschnig.myexpenses.provider.useAndMapToOne
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RepositoryCreditCard @Inject constructor(
    private val openHelper: SupportSQLiteOpenHelper,
    private val repository: Repository,
    private val coroutineDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val _creditCardInvalidation = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    @Volatile
    private var schemaEnsured = false

    private fun ensureSchema(db: SupportSQLiteDatabase) {
        if (!schemaEnsured) {
            synchronized(this) {
                if (!schemaEnsured) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS $TABLE_CREDIT_CARD_STATEMENTS (
                            $KEY_ROWID INTEGER PRIMARY KEY AUTOINCREMENT,
                            $KEY_ACCOUNTID INTEGER NOT NULL REFERENCES $TABLE_ACCOUNTS($KEY_ROWID) ON DELETE CASCADE,
                            statement_date INTEGER NOT NULL,
                            due_date INTEGER NOT NULL,
                            total_due_amount INTEGER NOT NULL DEFAULT 0,
                            min_due_amount INTEGER NOT NULL DEFAULT 0,
                            statement_pdf_uri TEXT,
                            is_paid INTEGER NOT NULL DEFAULT 0,
                            payment_transaction_id INTEGER REFERENCES $TABLE_TRANSACTIONS($KEY_ROWID) ON DELETE SET NULL,
                            $KEY_CREATED_AT INTEGER NOT NULL DEFAULT 0
                        );
                        """.trimIndent()
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS cc_statements_account_idx ON $TABLE_CREDIT_CARD_STATEMENTS($KEY_ACCOUNTID, due_date)"
                    )
                    val hasLast4 = db.query("PRAGMA table_info($TABLE_CREDIT_CARD_DETAILS)").use { c ->
                        val nameIdx = c.getColumnIndex("name")
                        var found = false
                        while (c.moveToNext()) {
                            if (nameIdx >= 0 && c.getString(nameIdx) == COL_CARD_LAST4) {
                                found = true
                                break
                            }
                        }
                        found
                    }
                    if (!hasLast4) {
                        db.execSQL("ALTER TABLE $TABLE_CREDIT_CARD_DETAILS ADD COLUMN $COL_CARD_LAST4 TEXT")
                    }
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

    private fun invalidate() {
        _creditCardInvalidation.tryEmit(Unit)
    }

    /**
     * Observes credit card details for a specific account.
     */
    fun getCreditCardDetails(accountId: Long): Flow<CreditCardDetail?> = _creditCardInvalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                val db = openHelper.readableDatabase
                ensureSchema(db)
                db.query(
                    "SELECT * FROM $TABLE_CREDIT_CARD_DETAILS WHERE $KEY_ACCOUNTID = ?",
                    arrayOf(accountId)
                ).useAndMapToOne { it.toCreditCardDetail() }
            }
        }.flowOn(coroutineDispatcher)

    /**
     * Observes all configured credit card accounts.
     */
    fun getAllCreditCardDetails(): Flow<List<CreditCardDetail>> = _creditCardInvalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                val db = openHelper.readableDatabase
                ensureSchema(db)
                db.query(
                    "SELECT * FROM $TABLE_CREDIT_CARD_DETAILS ORDER BY $KEY_ACCOUNTID ASC",
                    emptyArray()
                ).useAndMapToList { it.toCreditCardDetail() }
            }
        }.flowOn(coroutineDispatcher)

    /**
     * Saves or updates credit card metadata and billing cycle configuration.
     */
    suspend fun saveCreditCardDetail(detail: CreditCardDetail): Long = withContext(coroutineDispatcher) {
        val db = openHelper.writableDatabase
        ensureSchema(db)
        val values = ContentValues().apply {
            put(KEY_ACCOUNTID, detail.accountId)
            put(KEY_CREDIT_LIMIT, detail.creditLimit)
            put(KEY_STATEMENT_DAY_OF_MONTH, detail.statementDayOfMonth)
            put(KEY_DUE_DAY_OF_MONTH, detail.dueDayOfMonth)
            put(KEY_TOTAL_DUE_AMOUNT, detail.totalDueAmount)
            put(KEY_MINIMUM_DUE_AMOUNT, detail.minimumDueAmount)
            put(KEY_UNBILLED_AMOUNT, detail.unbilledAmount)
            put(KEY_LAST_STATEMENT_DATE, detail.lastStatementDate)
            put(KEY_LAST_DUE_DATE, detail.lastDueDate)
            val cleanLast4 = detail.cardLast4?.trim()?.takeIf { it.length == 4 }
            if (cleanLast4 != null) put(COL_CARD_LAST4, cleanLast4) else putNull(COL_CARD_LAST4)
        }

        val id = db.insert(
            TABLE_CREDIT_CARD_DETAILS,
            SQLiteDatabase.CONFLICT_REPLACE,
            values
        )
        invalidate()
        id
    }

    /**
     * Updates statement figures (total due, minimum due, unbilled spends).
     */
    suspend fun updateCreditCardStatement(
        accountId: Long,
        totalDue: Long,
        minDue: Long,
        unbilled: Long,
        statementDate: Long? = null,
        dueDate: Long? = null
    ): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            val values = ContentValues().apply {
                put(KEY_TOTAL_DUE_AMOUNT, totalDue)
                put(KEY_MINIMUM_DUE_AMOUNT, minDue)
                put(KEY_UNBILLED_AMOUNT, unbilled)
                if (statementDate != null) put(KEY_LAST_STATEMENT_DATE, statementDate)
                if (dueDate != null) put(KEY_LAST_DUE_DATE, dueDate)
            }

            val rows = db.update(
                TABLE_CREDIT_CARD_DETAILS,
                SQLiteDatabase.CONFLICT_NONE,
                values,
                "$KEY_ACCOUNTID = ?",
                arrayOf(accountId)
            )

            if (rows == 0) {
                values.put(KEY_ACCOUNTID, accountId)
                db.insert(TABLE_CREDIT_CARD_DETAILS, SQLiteDatabase.CONFLICT_NONE, values)
            }
            invalidate()
        }
    }

    /**
     * Settles credit card due by creating a transfer transaction from a bank/payment account
     * into the credit card account, automatically reducing the outstanding total due.
     */
    suspend fun settleCreditCardDue(
        creditCardAccountId: Long,
        fromAccountId: Long,
        amount: Long,
        date: Long = System.currentTimeMillis(),
        referenceNumber: String? = null,
        attachmentUri: android.net.Uri? = null
    ): Result<Long> = withContext(coroutineDispatcher) {
        runCatching {
            require(creditCardAccountId != fromAccountId) { "Cannot settle credit card from itself" }
            require(amount > 0L) { "Settlement amount must be positive" }

            val epochSeconds = date / 1000L
            val uuid = generateUuid()

            val sourceTx = Transaction(
                accountId = fromAccountId,
                transferAccountId = creditCardAccountId,
                amount = -amount,
                date = epochSeconds,
                uuid = uuid,
                comment = "Credit Card Bill Payment"
            )

            val destTx = Transaction(
                accountId = creditCardAccountId,
                transferAccountId = fromAccountId,
                amount = amount,
                date = epochSeconds,
                uuid = uuid,
                comment = "Credit Card Bill Payment"
            )

            val transferResult = repository.createTransfer(sourceTx, destTx)
            val cleanRef = referenceNumber?.trim()?.takeIf { it.isNotBlank() }
            if (cleanRef != null) {
                val refCv = ContentValues().apply { put(org.totschnig.myexpenses.provider.KEY_REFERENCE_NUMBER, cleanRef) }
                openHelper.writableDatabase.update(
                    org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS,
                    SQLiteDatabase.CONFLICT_NONE,
                    refCv,
                    "$KEY_ROWID = ? OR $KEY_TRANSFER_PEER = ?",
                    arrayOf(transferResult.id.toString(), transferResult.id.toString())
                )
            }
            if (attachmentUri != null) {
                runCatching {
                    repository.addAttachments(transferResult.id, listOf(attachmentUri))
                    transferResult.transferPeer?.id?.let { peerId ->
                        repository.addAttachments(peerId, listOf(attachmentUri))
                    }
                }
            }

            // Reduce total due on credit card
            val db = openHelper.writableDatabase
            val currentDetail = db.query(
                "SELECT * FROM $TABLE_CREDIT_CARD_DETAILS WHERE $KEY_ACCOUNTID = ?",
                arrayOf(creditCardAccountId)
            ).useAndMapToOne { it.toCreditCardDetail() }

            if (currentDetail != null) {
                val updatedDue = (currentDetail.totalDueAmount - amount).coerceAtLeast(0L)
                val updatedMinDue = (currentDetail.minimumDueAmount - amount).coerceAtLeast(0L)
                val values = ContentValues().apply {
                    put(KEY_TOTAL_DUE_AMOUNT, updatedDue)
                    put(KEY_MINIMUM_DUE_AMOUNT, updatedMinDue)
                }
                db.update(
                    TABLE_CREDIT_CARD_DETAILS,
                    SQLiteDatabase.CONFLICT_NONE,
                    values,
                    "$KEY_ACCOUNTID = ?",
                    arrayOf(creditCardAccountId)
                )
            }

            invalidate()
            transferResult.id
        }
    }

    /**
     * Removes credit card metadata for an account.
     */
    suspend fun deleteCreditCardDetail(accountId: Long): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            db.delete(TABLE_CREDIT_CARD_DETAILS, "$KEY_ACCOUNTID = ?", arrayOf(accountId))
            invalidate()
        }
    }

    fun refresh() {
        invalidate()
    }

    // ==================== MONTHLY STATEMENT CYCLES ====================

    fun observeAllStatements(): Flow<List<CreditCardStatement>> = _creditCardInvalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                val db = openHelper.readableDatabase
                ensureSchema(db)
                db.query(
                    """
                    SELECT s.$KEY_ROWID, s.$KEY_ACCOUNTID, s.statement_date, s.due_date,
                           s.total_due_amount, s.min_due_amount, s.statement_pdf_uri,
                           s.is_paid, s.payment_transaction_id, s.$KEY_CREATED_AT,
                           a.$KEY_LABEL AS account_label,
                           d.$COL_CARD_LAST4 AS card_last4
                    FROM $TABLE_CREDIT_CARD_STATEMENTS s
                    LEFT JOIN $TABLE_ACCOUNTS a ON s.$KEY_ACCOUNTID = a.$KEY_ROWID
                    LEFT JOIN $TABLE_CREDIT_CARD_DETAILS d ON s.$KEY_ACCOUNTID = d.$KEY_ACCOUNTID
                    ORDER BY s.is_paid ASC, s.due_date ASC, s.$KEY_ROWID DESC
                    """.trimIndent(),
                    emptyArray()
                ).useAndMapToList { it.toCreditCardStatement() }
            }
        }
        .flowOn(coroutineDispatcher)

    suspend fun saveStatement(statement: CreditCardStatement): Long = withContext(coroutineDispatcher) {
        val db = openHelper.writableDatabase
        ensureSchema(db)
        val cv = ContentValues().apply {
            put(KEY_ACCOUNTID, statement.accountId)
            put("statement_date", statement.statementDate)
            put("due_date", statement.dueDate)
            put("total_due_amount", statement.totalDueAmount)
            put("min_due_amount", statement.minDueAmount)
            val cleanUri = statement.statementPdfUri?.takeIf { it.isNotBlank() }
            if (cleanUri != null) put("statement_pdf_uri", cleanUri) else putNull("statement_pdf_uri")
            put("is_paid", if (statement.isPaid) 1 else 0)
            if (statement.paymentTransactionId != null) put("payment_transaction_id", statement.paymentTransactionId)
            else putNull("payment_transaction_id")
            put(KEY_CREATED_AT, statement.createdAt)
        }
        val rowId = if (statement.id > 0L) {
            db.update(
                TABLE_CREDIT_CARD_STATEMENTS,
                SQLiteDatabase.CONFLICT_NONE,
                cv,
                "$KEY_ROWID = ?",
                arrayOf(statement.id.toString())
            )
            statement.id
        } else {
            db.insert(TABLE_CREDIT_CARD_STATEMENTS, SQLiteDatabase.CONFLICT_NONE, cv)
        }

        updateCreditCardStatement(
            accountId = statement.accountId,
            totalDue = if (statement.isPaid) 0L else statement.totalDueAmount,
            minDue = if (statement.isPaid) 0L else statement.minDueAmount,
            unbilled = 0L,
            statementDate = statement.statementDate,
            dueDate = statement.dueDate
        )
        invalidate()
        rowId
    }

    suspend fun payStatement(
        statementId: Long,
        fromAccountId: Long,
        amount: Long,
        paidDateMillis: Long = System.currentTimeMillis(),
        referenceNumber: String? = null,
        attachmentUri: android.net.Uri? = null
    ): Result<Long> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            ensureSchema(db)
            val stmt = db.query(
                """
                SELECT s.$KEY_ROWID, s.$KEY_ACCOUNTID, s.statement_date, s.due_date,
                       s.total_due_amount, s.min_due_amount, s.statement_pdf_uri,
                       s.is_paid, s.payment_transaction_id, s.$KEY_CREATED_AT,
                       a.$KEY_LABEL AS account_label,
                       d.$COL_CARD_LAST4 AS card_last4
                FROM $TABLE_CREDIT_CARD_STATEMENTS s
                LEFT JOIN $TABLE_ACCOUNTS a ON s.$KEY_ACCOUNTID = a.$KEY_ROWID
                LEFT JOIN $TABLE_CREDIT_CARD_DETAILS d ON s.$KEY_ACCOUNTID = d.$KEY_ACCOUNTID
                WHERE s.$KEY_ROWID = ?
                """.trimIndent(),
                arrayOf(statementId.toString())
            ).useAndMapToOne { it.toCreditCardStatement() }
                ?: throw IllegalArgumentException("Statement $statementId not found")

            val txId = settleCreditCardDue(
                creditCardAccountId = stmt.accountId,
                fromAccountId = fromAccountId,
                amount = amount,
                date = paidDateMillis,
                referenceNumber = referenceNumber,
                attachmentUri = attachmentUri
            ).getOrThrow()

            val update = ContentValues().apply {
                put("is_paid", 1)
                put("payment_transaction_id", txId)
            }
            db.update(
                TABLE_CREDIT_CARD_STATEMENTS,
                SQLiteDatabase.CONFLICT_NONE,
                update,
                "$KEY_ROWID = ?",
                arrayOf(statementId.toString())
            )
            invalidate()
            txId
        }
    }

    suspend fun linkTransferToStatement(
        statementId: Long,
        transactionId: Long
    ): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            ensureSchema(db)
            val update = ContentValues().apply {
                put("is_paid", 1)
                put("payment_transaction_id", transactionId)
            }
            db.update(
                TABLE_CREDIT_CARD_STATEMENTS,
                SQLiteDatabase.CONFLICT_NONE,
                update,
                "$KEY_ROWID = ?",
                arrayOf(statementId.toString())
            )
            invalidate()
        }
    }

    suspend fun unmarkStatementPaid(statementId: Long): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            ensureSchema(db)
            val update = ContentValues().apply {
                put("is_paid", 0)
                putNull("payment_transaction_id")
            }
            db.update(
                TABLE_CREDIT_CARD_STATEMENTS,
                SQLiteDatabase.CONFLICT_NONE,
                update,
                "$KEY_ROWID = ?",
                arrayOf(statementId.toString())
            )
            invalidate()
        }
    }

    suspend fun getLinkedStatementForTransaction(transactionId: Long): Pair<Long, String>? =
        withContext(coroutineDispatcher) {
            val db = openHelper.readableDatabase
            ensureSchema(db)
            db.query(
                """
                SELECT s.$KEY_ROWID, a.$KEY_LABEL
                FROM $TABLE_CREDIT_CARD_STATEMENTS s
                LEFT JOIN $TABLE_ACCOUNTS a ON s.$KEY_ACCOUNTID = a.$KEY_ROWID
                WHERE s.payment_transaction_id = ?
                   OR s.payment_transaction_id = (SELECT $KEY_TRANSFER_PEER FROM $TABLE_TRANSACTIONS WHERE $KEY_ROWID = ?)
                LIMIT 1
                """.trimIndent(),
                arrayOf(transactionId.toString(), transactionId.toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val label = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Credit Card Bill"
                    id to label
                } else null
            }
        }

    suspend fun unlinkTransactionFromAllStatements(transactionId: Long) = withContext(coroutineDispatcher) {
        val db = openHelper.writableDatabase
        ensureSchema(db)
        val update = ContentValues().apply {
            put("is_paid", 0)
            putNull("payment_transaction_id")
        }
        val changed = db.update(
            TABLE_CREDIT_CARD_STATEMENTS,
            SQLiteDatabase.CONFLICT_NONE,
            update,
            "payment_transaction_id = ? OR payment_transaction_id = (SELECT $KEY_TRANSFER_PEER FROM $TABLE_TRANSACTIONS WHERE $KEY_ROWID = ?)",
            arrayOf(transactionId.toString(), transactionId.toString())
        )
        if (changed > 0) invalidate()
    }

    suspend fun deleteStatement(statementId: Long): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            ensureSchema(db)
            db.delete(TABLE_CREDIT_CARD_STATEMENTS, "$KEY_ROWID = ?", arrayOf(statementId.toString()))
            invalidate()
        }
    }

    suspend fun getCandidatePaymentTransactions(
        creditCardAccountId: Long,
        searchQuery: String = "",
        limit: Int = 80
    ): List<CandidateTransaction> = withContext(coroutineDispatcher) {
        val db = openHelper.readableDatabase
        ensureSchema(db)
        val where = mutableListOf(
            "t.$KEY_PARENTID IS NULL",
            "(t.$KEY_ACCOUNTID = ? AND t.$KEY_AMOUNT > 0 OR t.$KEY_TRANSFER_ACCOUNT = ? AND t.$KEY_AMOUNT < 0)"
        )
        val args = mutableListOf(creditCardAccountId.toString(), creditCardAccountId.toString())
        val q = searchQuery.trim()
        if (q.isNotEmpty()) {
            where.add(
                """(
                    COALESCE(a.$KEY_LABEL, '') LIKE ?
                    OR COALESCE(t.$KEY_COMMENT, '') LIKE ?
                    OR COALESCE(p.$KEY_PAYEE_NAME, '') LIKE ?
                    OR CAST(ABS(t.$KEY_AMOUNT) / 100 AS TEXT) LIKE ?
                )""".trimIndent()
            )
            val like = "%$q%"
            repeat(4) { args.add(like) }
        }
        args.add(limit.toString())

        val sql = """
            SELECT t.$KEY_ROWID, t.$KEY_DATE, ABS(t.$KEY_AMOUNT),
                   a.$KEY_LABEL, p.$KEY_PAYEE_NAME, t.$KEY_COMMENT
            FROM $TABLE_TRANSACTIONS t
            LEFT JOIN $TABLE_ACCOUNTS a ON t.$KEY_ACCOUNTID = a.$KEY_ROWID
            LEFT JOIN $TABLE_PAYEES p ON t.$KEY_PAYEEID = p.$KEY_ROWID
            WHERE ${where.joinToString(" AND ")}
            ORDER BY t.$KEY_DATE DESC
            LIMIT ?
        """.trimIndent()

        db.query(sql, args.toTypedArray()).useAndMapToList { c ->
            CandidateTransaction(
                id = c.getLong(0),
                dateMillis = c.getLong(1) * 1000L,
                amount = c.getLong(2),
                accountLabel = if (c.isNull(3)) null else c.getString(3),
                payeeName = if (c.isNull(4)) null else c.getString(4),
                comment = if (c.isNull(5)) null else c.getString(5)
            )
        }
    }

    /**
     * Observes active credit cards that currently have an outstanding unpaid balance (balance < 0).
     */
    fun getCreditCardDues(): Flow<List<CreditCardDueInfo>> = _creditCardInvalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                val db = openHelper.readableDatabase
                val list = mutableListOf<CreditCardDueInfo>()
                val query = """
                    SELECT a._id, a.label, a.currency, (coalesce(a.opening_balance, 0) + coalesce(sum(t.amount), 0)) as current_balance
                    FROM accounts a
                    JOIN account_types at ON a.type = at._id
                    LEFT JOIN transactions t ON a._id = t.account_id
                    WHERE at.label = '_CCARD_' AND a.sealed = 0
                    GROUP BY a._id
                    HAVING current_balance < 0
                """.trimIndent()
                db.query(query, emptyArray()).use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow("_id")
                    val labelIdx = cursor.getColumnIndexOrThrow("label")
                    val currIdx = cursor.getColumnIndexOrThrow("currency")
                    val balIdx = cursor.getColumnIndexOrThrow("current_balance")
                    while (cursor.moveToNext()) {
                        val bal = cursor.getLong(balIdx)
                        list.add(
                            CreditCardDueInfo(
                                accountId = cursor.getLong(idIdx),
                                accountLabel = cursor.getString(labelIdx),
                                currency = cursor.getString(currIdx),
                                currentBalancePaise = bal,
                                outstandingAmountPaise = -bal
                            )
                        )
                    }
                }
                list
            }
        }.flowOn(coroutineDispatcher)

    private fun Cursor.toCreditCardDetail(): CreditCardDetail = CreditCardDetail(
        id = getLong(KEY_ROWID),
        accountId = getLong(KEY_ACCOUNTID),
        creditLimit = getLong(KEY_CREDIT_LIMIT),
        statementDayOfMonth = getInt(KEY_STATEMENT_DAY_OF_MONTH),
        dueDayOfMonth = getInt(KEY_DUE_DAY_OF_MONTH),
        totalDueAmount = getLong(KEY_TOTAL_DUE_AMOUNT),
        minimumDueAmount = getLong(KEY_MINIMUM_DUE_AMOUNT),
        unbilledAmount = getLong(KEY_UNBILLED_AMOUNT),
        lastStatementDate = getLongOrNull(KEY_LAST_STATEMENT_DATE),
        lastDueDate = getLongOrNull(KEY_LAST_DUE_DATE),
        cardLast4 = getStringOrNull(COL_CARD_LAST4)
    )

    private fun Cursor.toCreditCardStatement(): CreditCardStatement = CreditCardStatement(
        id = getLong(KEY_ROWID),
        accountId = getLong(KEY_ACCOUNTID),
        statementDate = getLong("statement_date"),
        dueDate = getLong("due_date"),
        totalDueAmount = getLong("total_due_amount"),
        minDueAmount = getLong("min_due_amount"),
        statementPdfUri = getStringOrNull("statement_pdf_uri"),
        isPaid = getInt("is_paid") == 1,
        paymentTransactionId = getLongOrNull("payment_transaction_id"),
        createdAt = getLong(KEY_CREATED_AT),
        accountLabel = getStringOrNull("account_label"),
        cardLast4 = getStringOrNull("card_last4")
    )

    fun getBankAccountDetail(accountId: Long): Flow<BankAccountDetail?> =
        _creditCardInvalidation.onStart { emit(Unit) }.map {
            withContext(coroutineDispatcher) {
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
        }.flowOn(coroutineDispatcher)

    fun getAllBankAccountDetails(): Flow<List<BankAccountDetail>> =
        _creditCardInvalidation.onStart { emit(Unit) }.map {
            withContext(coroutineDispatcher) {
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
        }.flowOn(coroutineDispatcher)

    suspend fun saveBankAccountDetail(detail: BankAccountDetail) = withContext(coroutineDispatcher) {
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
        invalidate()
    }

    companion object {
        const val TABLE_CREDIT_CARD_STATEMENTS = "credit_card_statements"
        const val TABLE_BANK_ACCOUNT_DETAILS = "bank_account_details"
        const val COL_CARD_LAST4 = "card_last4"
    }
}

data class BankAccountDetail(
    val id: Long = 0L,
    val accountId: Long,
    val accountLast4: String? = null,
    val bankSubType: String? = null
)

data class CreditCardDueInfo(
    val accountId: Long,
    val accountLabel: String,
    val currency: String,
    val currentBalancePaise: Long,
    val outstandingAmountPaise: Long
)

