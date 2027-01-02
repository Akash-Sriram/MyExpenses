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
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CandidateTransaction
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.DueCommitmentInfo
import org.totschnig.myexpenses.domain.commitment.PaymentRecordStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringPayment
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.commitment.SuggestedTransactionMatch
import org.totschnig.myexpenses.model.generateUuid
import org.totschnig.myexpenses.provider.KEY_ACCOUNTID
import org.totschnig.myexpenses.provider.KEY_AMOUNT
import org.totschnig.myexpenses.provider.KEY_AUTO_DEBIT
import org.totschnig.myexpenses.provider.KEY_CATID
import org.totschnig.myexpenses.provider.KEY_COLOR
import org.totschnig.myexpenses.provider.KEY_COMMENT
import org.totschnig.myexpenses.provider.KEY_COMMITMENT_ID
import org.totschnig.myexpenses.provider.KEY_COMMITMENT_TYPE
import org.totschnig.myexpenses.provider.KEY_CREATED_AT
import org.totschnig.myexpenses.provider.KEY_DATE
import org.totschnig.myexpenses.provider.KEY_DUE_DATE
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_LINKED_ACCOUNT_ID
import org.totschnig.myexpenses.provider.KEY_NOTES
import org.totschnig.myexpenses.provider.KEY_PAID_DATE
import org.totschnig.myexpenses.provider.KEY_PARENTID
import org.totschnig.myexpenses.provider.KEY_PAYEEID
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_REFERENCE_NUMBER
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_SEALED
import org.totschnig.myexpenses.provider.KEY_STATUS
import org.totschnig.myexpenses.provider.KEY_TRANSACTION_ID
import org.totschnig.myexpenses.provider.KEY_TRANSFER_PEER
import org.totschnig.myexpenses.provider.KEY_VISIBLE
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.TABLE_ACCOUNT_FLAGS
import org.totschnig.myexpenses.provider.TABLE_CATEGORIES
import org.totschnig.myexpenses.provider.TABLE_DISMISSED_COMMITMENT_SUGGESTIONS
import org.totschnig.myexpenses.provider.TABLE_PAYEES
import org.totschnig.myexpenses.provider.TABLE_RECURRING_COMMITMENTS
import org.totschnig.myexpenses.provider.TABLE_RECURRING_PAYMENTS
import org.totschnig.myexpenses.provider.TABLE_TAGS
import org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS
import org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS_TAGS
import org.totschnig.myexpenses.provider.getInt
import org.totschnig.myexpenses.provider.getLong
import org.totschnig.myexpenses.provider.getLongOrNull
import org.totschnig.myexpenses.provider.getString
import org.totschnig.myexpenses.provider.getStringOrNull
import org.totschnig.myexpenses.provider.useAndMapToList
import org.totschnig.myexpenses.provider.useAndMapToOne
import org.totschnig.myexpenses.util.enumValueOrDefault
import org.totschnig.myexpenses.viewmodel.data.Tag
import timber.log.Timber
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class RepositoryCommitment @Inject constructor(
    private val openHelper: SupportSQLiteOpenHelper,
    private val repository: Repository,
    private val coroutineDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _invalidation = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    @Volatile
    private var migrationEnsured = false

    private fun ensureReady(db: SupportSQLiteDatabase) {
        if (!migrationEnsured) {
            synchronized(this) {
                if (!migrationEnsured) {
                    CommitmentMigrationHelper.ensureTablesAndMigrate(db)
                    migrationEnsured = true
                }
            }
        }
    }

    fun refresh() {
        _invalidation.tryEmit(Unit)
    }

    private fun invalidate() {
        _invalidation.tryEmit(Unit)
    }

    // ==================== COMMITMENTS CRUD ====================

    fun observeAllCommitments(): Flow<List<RecurringCommitment>> = _invalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                loadAllCommitmentsInternal()
            }
        }
        .flowOn(coroutineDispatcher)

    suspend fun getCommitmentById(id: Long): RecurringCommitment? = withContext(coroutineDispatcher) {
        val db = openHelper.readableDatabase
        ensureReady(db)
        db.query(
            "$COMMITMENT_SELECT_BASE WHERE c.$KEY_ROWID = ?",
            arrayOf(id.toString())
        ).useAndMapToOne { it.toRecurringCommitment() }
    }

    suspend fun saveCommitment(commitment: RecurringCommitment): Long = withContext(coroutineDispatcher) {
        val db = openHelper.writableDatabase
        ensureReady(db)

        val effectiveNextDue = if (
            commitment.status == CommitmentStatus.ACTIVE &&
            commitment.cycle != RecurringCycle.ON_DEMAND
        ) {
            commitment.nextDueDate
        } else {
            null
        }

        val effectiveCustomDays = when (commitment.cycle) {
            RecurringCycle.CUSTOM_DAYS -> (commitment.customIntervalDays ?: 30).coerceAtLeast(1)
            RecurringCycle.MULTI_YEAR -> (commitment.customIntervalDays ?: 2).coerceAtLeast(1)
            else -> null
        }

        val cv = ContentValues().apply {
            put("name", commitment.name.trim())
            put(KEY_COMMITMENT_TYPE, commitment.type.name)
            put(KEY_STATUS, commitment.status.name)
            put("cycle", commitment.cycle.name)
            if (effectiveCustomDays != null) put("custom_interval_days", effectiveCustomDays) else putNull("custom_interval_days")
            put("amount_mode", commitment.amountMode.name)
            put(KEY_AMOUNT, if (commitment.amountMode == AmountMode.FIXED) abs(commitment.amount) else 0L)
            if (effectiveNextDue != null) put("next_due_date", effectiveNextDue) else putNull("next_due_date")
            val ref = commitment.referenceNumber?.trim()?.takeIf { it.isNotBlank() }
            if (ref != null) put("reference_number", ref) else putNull("reference_number")
            if (commitment.linkedAccountId != null && commitment.linkedAccountId > 0L) {
                put(KEY_LINKED_ACCOUNT_ID, commitment.linkedAccountId)
            } else {
                putNull(KEY_LINKED_ACCOUNT_ID)
            }
            if (commitment.categoryId != null && commitment.categoryId > 0L) {
                put(KEY_CATID, commitment.categoryId)
            } else {
                putNull(KEY_CATID)
            }
            if (commitment.payeeId != null && commitment.payeeId > 0L) {
                put(KEY_PAYEEID, commitment.payeeId)
            } else {
                putNull(KEY_PAYEEID)
            }
            put(KEY_AUTO_DEBIT, if (commitment.autoDebit) 1 else 0)
            put("cancel_before_renewal", if (commitment.cancelBeforeRenewal) 1 else 0)
            val noteText = commitment.notes?.trim()?.takeIf { it.isNotBlank() }
            if (noteText != null) put(KEY_NOTES, noteText) else putNull(KEY_NOTES)
        }

        val savedId = if (commitment.id > 0L) {
            db.update(
                TABLE_RECURRING_COMMITMENTS,
                SQLiteDatabase.CONFLICT_NONE,
                cv,
                "$KEY_ROWID = ?",
                arrayOf(commitment.id.toString())
            )
            commitment.id
        } else {
            cv.put(KEY_CREATED_AT, commitment.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis())
            db.insert(TABLE_RECURRING_COMMITMENTS, SQLiteDatabase.CONFLICT_NONE, cv)
        }

        invalidate()
        savedId
    }

    suspend fun updateStatus(
        commitmentId: Long,
        status: CommitmentStatus,
        nextDueDate: Long? = null
    ): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            val current = getCommitmentById(commitmentId)
                ?: throw IllegalArgumentException("Commitment $commitmentId not found")

            val effectiveNextDue = when {
                status != CommitmentStatus.ACTIVE -> null
                current.cycle == RecurringCycle.ON_DEMAND -> null
                nextDueDate != null -> nextDueDate
                current.nextDueDate != null -> current.nextDueDate
                else -> CommitmentSchedule.computeSafeNextDueDate(
                    cycle = current.cycle,
                    customIntervalDays = current.customIntervalDays,
                    lastPaidMillis = current.lastPaidDate,
                    rawNextDueMillis = null
                )
            }

            val cv = ContentValues().apply {
                put(KEY_STATUS, status.name)
                if (effectiveNextDue != null) put("next_due_date", effectiveNextDue) else putNull("next_due_date")
            }
            db.update(
                TABLE_RECURRING_COMMITMENTS,
                SQLiteDatabase.CONFLICT_NONE,
                cv,
                "$KEY_ROWID = ?",
                arrayOf(commitmentId.toString())
            )
            invalidate()
        }
    }

    suspend fun deleteCommitment(commitmentId: Long): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            db.delete(
                TABLE_RECURRING_COMMITMENTS,
                "$KEY_ROWID = ?",
                arrayOf(commitmentId.toString())
            )
            invalidate()
        }
    }

    // ==================== PAYMENTS & LINKING ====================

    fun observePaymentsForCommitment(commitmentId: Long): Flow<List<RecurringPayment>> = _invalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                val db = openHelper.readableDatabase
                ensureReady(db)
                db.query(
                    """
                    SELECT $KEY_ROWID, $KEY_COMMITMENT_ID, $KEY_DUE_DATE, $KEY_PAID_DATE,
                           $KEY_AMOUNT, $KEY_STATUS, $KEY_TRANSACTION_ID, $KEY_NOTES
                    FROM $TABLE_RECURRING_PAYMENTS
                    WHERE $KEY_COMMITMENT_ID = ?
                    ORDER BY $KEY_PAID_DATE DESC, $KEY_ROWID DESC
                    """.trimIndent(),
                    arrayOf(commitmentId.toString())
                ).useAndMapToList { it.toRecurringPayment() }
            }
        }
        .flowOn(coroutineDispatcher)

    fun observePaymentsInRange(startMillis: Long, endMillis: Long): Flow<List<RecurringPayment>> = _invalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                val db = openHelper.readableDatabase
                ensureReady(db)
                db.query(
                    """
                    SELECT $KEY_ROWID, $KEY_COMMITMENT_ID, $KEY_DUE_DATE, $KEY_PAID_DATE,
                           $KEY_AMOUNT, $KEY_STATUS, $KEY_TRANSACTION_ID, $KEY_NOTES
                    FROM $TABLE_RECURRING_PAYMENTS
                    WHERE $KEY_PAID_DATE >= ? AND $KEY_PAID_DATE <= ?
                    ORDER BY $KEY_PAID_DATE DESC, $KEY_ROWID DESC
                    """.trimIndent(),
                    arrayOf(startMillis.toString(), endMillis.toString())
                ).useAndMapToList { it.toRecurringPayment() }
            }
        }
        .flowOn(coroutineDispatcher)

    /**
     * Records a payment for [commitmentId], optionally creating an actual expense transaction,
     * and advances `next_due_date` strictly once by the commitment's cycle.
     * Returns the created transaction ID if one was created.
     */
    suspend fun recordPayment(
        commitmentId: Long,
        amount: Long,
        paidDateMillis: Long = System.currentTimeMillis(),
        createTransaction: Boolean = true,
        accountId: Long? = null,
        notes: String? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Result<Long?> = withContext(coroutineDispatcher) {
        runCatching {
            val commitment = getCommitmentById(commitmentId)
                ?: throw IllegalArgumentException("Commitment $commitmentId not found")

            val absAmount = abs(amount).takeIf { it > 0L } ?: commitment.displayAmount
            val targetAccountId = accountId?.takeIf { it > 0L } ?: commitment.linkedAccountId

            var createdTxId: Long? = null
            if (createTransaction && targetAccountId != null && targetAccountId > 0L && absAmount > 0L) {
                val tx = Transaction(
                    accountId = targetAccountId,
                    amount = -absAmount,
                    date = paidDateMillis / 1000L,
                    uuid = generateUuid(),
                    comment = notes?.trim()?.takeIf { it.isNotBlank() } ?: commitment.name,
                    payeeId = commitment.payeeId,
                    categoryId = commitment.categoryId
                )
                val created = repository.createTransaction(tx)
                createdTxId = created.id
            }

            val db = openHelper.writableDatabase
            db.beginTransaction()
            try {
                val payValues = ContentValues().apply {
                    put(KEY_COMMITMENT_ID, commitmentId)
                    if (commitment.nextDueDate != null) put(KEY_DUE_DATE, commitment.nextDueDate) else putNull(KEY_DUE_DATE)
                    put(KEY_PAID_DATE, paidDateMillis)
                    put(KEY_AMOUNT, absAmount)
                    put(KEY_STATUS, PaymentRecordStatus.PAID.name)
                    if (createdTxId != null) put(KEY_TRANSACTION_ID, createdTxId) else putNull(KEY_TRANSACTION_ID)
                    val cleanNote = notes?.trim()?.takeIf { it.isNotBlank() }
                    if (cleanNote != null) put(KEY_NOTES, cleanNote) else putNull(KEY_NOTES)
                }
                db.insert(TABLE_RECURRING_PAYMENTS, SQLiteDatabase.CONFLICT_NONE, payValues)

                advanceCommitmentNextDueLocked(db, commitment, paidDateMillis, zoneId)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            invalidate()
            createdTxId
        }
    }

    /**
     * Links an existing transaction to [commitmentId] as a paid cycle and advances `next_due_date`
     * strictly once (when [advanceNextDue] is true).
     */
    suspend fun linkExistingTransaction(
        commitmentId: Long,
        transactionId: Long,
        amount: Long,
        paidDateMillis: Long,
        advanceNextDue: Boolean = true,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val commitment = getCommitmentById(commitmentId)
                ?: throw IllegalArgumentException("Commitment $commitmentId not found")

            val absAmount = abs(amount)
            val db = openHelper.writableDatabase
            db.beginTransaction()
            try {
                // Reassign cleanly if this transaction was previously linked to another commitment
                db.delete(
                    TABLE_RECURRING_PAYMENTS,
                    "$KEY_TRANSACTION_ID = ?",
                    arrayOf(transactionId.toString())
                )

                val payValues = ContentValues().apply {
                    put(KEY_COMMITMENT_ID, commitmentId)
                    if (commitment.nextDueDate != null) put(KEY_DUE_DATE, commitment.nextDueDate) else putNull(KEY_DUE_DATE)
                    put(KEY_PAID_DATE, paidDateMillis)
                    put(KEY_AMOUNT, absAmount)
                    put(KEY_STATUS, PaymentRecordStatus.PAID.name)
                    put(KEY_TRANSACTION_ID, transactionId)
                    putNull(KEY_NOTES)
                }
                db.insert(TABLE_RECURRING_PAYMENTS, SQLiteDatabase.CONFLICT_NONE, payValues)

                // Clean up any dismissed record for this pair if it existed
                db.delete(
                    TABLE_DISMISSED_COMMITMENT_SUGGESTIONS,
                    "$KEY_COMMITMENT_ID = ? AND $KEY_TRANSACTION_ID = ?",
                    arrayOf(commitmentId.toString(), transactionId.toString())
                )

                if (advanceNextDue) {
                    advanceCommitmentNextDueLocked(db, commitment, paidDateMillis, zoneId)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            invalidate()
        }
    }

    /**
     * Skips the current due cycle of [commitmentId] without creating a transaction
     * and advances `next_due_date` by exactly one cycle.
     */
    suspend fun skipCurrentCycle(
        commitmentId: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val commitment = getCommitmentById(commitmentId)
                ?: throw IllegalArgumentException("Commitment $commitmentId not found")
            val currentDue = commitment.nextDueDate ?: return@runCatching

            val nextDue = CommitmentSchedule.advanceDate(
                baseMillis = currentDue,
                cycle = commitment.cycle,
                customIntervalDays = commitment.customIntervalDays,
                anchorDayOfMonth = CommitmentSchedule.toLocalDate(currentDue, zoneId).dayOfMonth,
                zoneId = zoneId
            )

            val db = openHelper.writableDatabase
            db.beginTransaction()
            try {
                val payValues = ContentValues().apply {
                    put(KEY_COMMITMENT_ID, commitmentId)
                    put(KEY_DUE_DATE, currentDue)
                    put(KEY_PAID_DATE, System.currentTimeMillis())
                    put(KEY_AMOUNT, 0L)
                    put(KEY_STATUS, PaymentRecordStatus.SKIPPED.name)
                    putNull(KEY_TRANSACTION_ID)
                    put(KEY_NOTES, "Skipped")
                }
                db.insert(TABLE_RECURRING_PAYMENTS, SQLiteDatabase.CONFLICT_NONE, payValues)

                val updateValues = ContentValues().apply {
                    if (nextDue != null) put("next_due_date", nextDue) else putNull("next_due_date")
                }
                db.update(
                    TABLE_RECURRING_COMMITMENTS,
                    SQLiteDatabase.CONFLICT_NONE,
                    updateValues,
                    "$KEY_ROWID = ?",
                    arrayOf(commitmentId.toString())
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            invalidate()
        }
    }

    /**
     * Removes a recorded payment entry (does not delete any underlying transaction)
     * and restores the previous `next_due_date` if it was the latest payment.
     */
    suspend fun undoPayment(paymentId: Long): Result<Unit> = withContext(coroutineDispatcher) {
        runCatching {
            val db = openHelper.writableDatabase
            db.beginTransaction()
            try {
                val payment = db.query(
                    """
                    SELECT $KEY_ROWID, $KEY_COMMITMENT_ID, $KEY_DUE_DATE, $KEY_PAID_DATE,
                           $KEY_AMOUNT, $KEY_STATUS, $KEY_TRANSACTION_ID, $KEY_NOTES
                    FROM $TABLE_RECURRING_PAYMENTS
                    WHERE $KEY_ROWID = ?
                    """.trimIndent(),
                    arrayOf(paymentId.toString())
                ).useAndMapToOne { it.toRecurringPayment() }
                    ?: throw IllegalArgumentException("Payment $paymentId not found")

                val latestPaymentId = db.query(
                    """
                    SELECT $KEY_ROWID FROM $TABLE_RECURRING_PAYMENTS
                    WHERE $KEY_COMMITMENT_ID = ?
                    ORDER BY $KEY_PAID_DATE DESC, $KEY_ROWID DESC
                    LIMIT 1
                    """.trimIndent(),
                    arrayOf(payment.commitmentId.toString())
                ).use { if (it.moveToFirst()) it.getLong(0) else null }

                db.delete(
                    TABLE_RECURRING_PAYMENTS,
                    "$KEY_ROWID = ?",
                    arrayOf(paymentId.toString())
                )

                if (latestPaymentId == paymentId && payment.dueDate != null) {
                    val cv = ContentValues().apply {
                        put("next_due_date", payment.dueDate)
                    }
                    db.update(
                        TABLE_RECURRING_COMMITMENTS,
                        SQLiteDatabase.CONFLICT_NONE,
                        cv,
                        "$KEY_ROWID = ? AND $KEY_STATUS = ?",
                        arrayOf(payment.commitmentId.toString(), CommitmentStatus.ACTIVE.name)
                    )
                }

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            invalidate()
        }
    }

    suspend fun getLinkedCommitmentForTransaction(transactionId: Long): Pair<Long, String>? = withContext(coroutineDispatcher) {
        val db = openHelper.readableDatabase
        ensureReady(db)
        db.query(
            """
            SELECT rc.$KEY_ROWID, rc.name
            FROM $TABLE_RECURRING_PAYMENTS rp
            JOIN $TABLE_RECURRING_COMMITMENTS rc ON rp.$KEY_COMMITMENT_ID = rc.$KEY_ROWID
            WHERE rp.$KEY_TRANSACTION_ID = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(transactionId.toString())
        ).use { c ->
            if (c.moveToFirst()) c.getLong(0) to c.getString(1) else null
        }
    }

    suspend fun unlinkTransactionFromAllCommitments(transactionId: Long) = withContext(coroutineDispatcher) {
        val db = openHelper.readableDatabase
        ensureReady(db)
        val paymentIds = db.query(
            "SELECT $KEY_ROWID FROM $TABLE_RECURRING_PAYMENTS WHERE $KEY_TRANSACTION_ID = ?",
            arrayOf(transactionId.toString())
        ).useAndMapToList { it.getLong(0) }
        for (pid in paymentIds) {
            undoPayment(pid)
        }
    }

    // ==================== NON-MUTATING 1-TAP SUGGESTIONS & PICKER ====================

    /**
     * Read-only scan for recent unlinked expense transactions that match an active commitment's
     * user-configured Payee and/or Category. Never modifies any table.
     */
    fun observeSuggestedMatches(lookbackDays: Int = 45): Flow<List<SuggestedTransactionMatch>> = _invalidation
        .onStart { emit(Unit) }
        .map {
            withContext(coroutineDispatcher) {
                findSuggestedMatchesInternal(lookbackDays)
            }
        }
        .flowOn(coroutineDispatcher)

    suspend fun dismissSuggestion(commitmentId: Long, transactionId: Long) = withContext(coroutineDispatcher) {
        val db = openHelper.writableDatabase
        val cv = ContentValues().apply {
            put(KEY_COMMITMENT_ID, commitmentId)
            put(KEY_TRANSACTION_ID, transactionId)
        }
        db.insert(TABLE_DISMISSED_COMMITMENT_SUGGESTIONS, SQLiteDatabase.CONFLICT_IGNORE, cv)
        invalidate()
    }

    suspend fun getCandidateTransactions(
        searchQuery: String = "",
        accountId: Long? = null,
        includeArchivedAccounts: Boolean = false,
        includeLinked: Boolean = false,
        limit: Int = 120
    ): List<CandidateTransaction> = withContext(coroutineDispatcher) {
        val db = openHelper.readableDatabase
        ensureReady(db)

        val whereParts = mutableListOf(
            "t.$KEY_AMOUNT < 0",
            "t.$KEY_PARENTID IS NULL"
        )
        val q = searchQuery.trim()
        // When user types a search or explicitly toggles Include Linked, show linked transactions too so nothing is hidden
        if (!includeLinked && q.isEmpty()) {
            whereParts.add("NOT EXISTS (SELECT 1 FROM $TABLE_RECURRING_PAYMENTS rp WHERE rp.$KEY_TRANSACTION_ID = t.$KEY_ROWID)")
        }

        val args = mutableListOf<String>()

        if (accountId != null && accountId > 0L) {
            whereParts.add("t.$KEY_ACCOUNTID = ?")
            args.add(accountId.toString())
        } else if (!includeArchivedAccounts) {
            whereParts.add("COALESCE(a.$KEY_SEALED, 0) = 0")
            whereParts.add("COALESCE(af.$KEY_VISIBLE, 1) = 1")
        }
        if (q.isNotEmpty()) {
            whereParts.add(
                """(
                    COALESCE(p.$KEY_PAYEE_NAME, '') LIKE ?
                    OR COALESCE(t.$KEY_COMMENT, '') LIKE ?
                    OR COALESCE(cat.$KEY_LABEL, '') LIKE ?
                    OR COALESCE(a.$KEY_LABEL, '') LIKE ?
                    OR CAST(ABS(t.$KEY_AMOUNT) / 100 AS TEXT) LIKE ?
                    OR printf('%.2f', ABS(t.$KEY_AMOUNT) / 100.0) LIKE ?
                )""".trimIndent()
            )
            val like = "%$q%"
            repeat(6) { args.add(like) }
        }
        args.add(limit.toString())

        val sql = """
            SELECT t.$KEY_ROWID, t.$KEY_DATE, ABS(t.$KEY_AMOUNT),
                   a.$KEY_LABEL, p.$KEY_PAYEE_NAME,
                   $CATEGORY_FULL_PATH_EXPR,
                   t.$KEY_COMMENT,
                   (SELECT rc.name FROM $TABLE_RECURRING_PAYMENTS rp2
                    JOIN $TABLE_RECURRING_COMMITMENTS rc ON rp2.$KEY_COMMITMENT_ID = rc.$KEY_ROWID
                    WHERE rp2.$KEY_TRANSACTION_ID = t.$KEY_ROWID
                    LIMIT 1) AS linked_name
            FROM $TABLE_TRANSACTIONS t
            LEFT JOIN $TABLE_ACCOUNTS a ON t.$KEY_ACCOUNTID = a.$KEY_ROWID
            LEFT JOIN $TABLE_ACCOUNT_FLAGS af ON a.flag = af.$KEY_ROWID
            LEFT JOIN $TABLE_PAYEES p ON t.$KEY_PAYEEID = p.$KEY_ROWID
            $CATEGORY_JOINS_FROM_TX
            WHERE ${whereParts.joinToString(" AND ")}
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
                categoryLabel = if (c.isNull(5)) null else c.getString(5),
                comment = if (c.isNull(6)) null else c.getString(6),
                linkedCommitmentName = if (c.isNull(7)) null else c.getString(7)
            )
        }
    }

    // ==================== WORKER / NOTIFICATION SUPPORT ====================

    suspend fun getDueCommitments(upToMillis: Long): List<DueCommitmentInfo> = withContext(coroutineDispatcher) {
        val all = loadAllCommitmentsInternal()
        all.filter {
            it.status == CommitmentStatus.ACTIVE &&
                it.cycle != RecurringCycle.ON_DEMAND &&
                it.nextDueDate != null &&
                it.nextDueDate <= upToMillis
        }.map { c ->
            DueCommitmentInfo(
                commitment = c,
                accountLabel = c.accountLabel,
                dueDate = c.nextDueDate!!,
                amount = c.displayAmount
            )
        }.sortedBy { it.dueDate }
    }

    suspend fun markCommitmentPaid(
        commitmentId: Long,
        paidDate: Long = System.currentTimeMillis(),
        createTransaction: Boolean = true
    ): Result<Long?> {
        val current = getCommitmentById(commitmentId)
            ?: return Result.failure(IllegalArgumentException("Commitment $commitmentId not found"))
        return recordPayment(
            commitmentId = commitmentId,
            amount = current.displayAmount,
            paidDateMillis = paidDate,
            createTransaction = createTransaction,
            accountId = current.linkedAccountId
        )
    }

    /**
     * Suggests frequently used tags for a payee/category context.
     */
    fun getSuggestedTagsForContext(payeeId: Long?, catId: Long?): List<Tag> {
        val results = LinkedHashMap<Long, Tag>()
        val db = openHelper.readableDatabase
        val maxSuggestions = 8

        try {
            if (payeeId != null && payeeId > 0) {
                db.query(
                    """
                    SELECT tg._id, tg.label, tg.color, count(*) as freq, max(tr.date) as last_used
                    FROM $TABLE_TRANSACTIONS_TAGS tt
                    JOIN $TABLE_TRANSACTIONS tr ON tt.transaction_id = tr._id
                    JOIN $TABLE_TAGS tg ON tt.tag_id = tg._id
                    WHERE tr.$KEY_PAYEEID IN (
                        SELECT _id FROM $TABLE_PAYEES
                        WHERE _id = ?
                           OR parent_id = ?
                           OR (parent_id IS NOT NULL AND parent_id = (SELECT parent_id FROM $TABLE_PAYEES WHERE _id = ?))
                           OR _id = (SELECT parent_id FROM $TABLE_PAYEES WHERE _id = ?)
                    )
                    GROUP BY tt.tag_id
                    ORDER BY freq DESC, last_used DESC
                    LIMIT $maxSuggestions
                    """.trimIndent(),
                    arrayOf(payeeId.toString(), payeeId.toString(), payeeId.toString(), payeeId.toString())
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow("_id")
                    val labelIdx = cursor.getColumnIndexOrThrow(KEY_LABEL)
                    val colorIdx = cursor.getColumnIndexOrThrow(KEY_COLOR)
                    while (cursor.moveToNext() && results.size < maxSuggestions) {
                        val id = cursor.getLong(idIdx)
                        val label = cursor.getString(labelIdx)
                        val color = if (cursor.isNull(colorIdx)) null else cursor.getInt(colorIdx)
                        results[id] = Tag(id, label, color)
                    }
                }
            }

            if (results.size < maxSuggestions && catId != null && catId > 0) {
                db.query(
                    """
                    SELECT tg._id, tg.label, tg.color, count(*) as freq, max(tr.date) as last_used
                    FROM $TABLE_TRANSACTIONS_TAGS tt
                    JOIN $TABLE_TRANSACTIONS tr ON tt.transaction_id = tr._id
                    JOIN $TABLE_TAGS tg ON tt.tag_id = tg._id
                    WHERE tr.$KEY_CATID = ?
                    GROUP BY tt.tag_id
                    ORDER BY freq DESC, last_used DESC
                    LIMIT $maxSuggestions
                    """.trimIndent(),
                    arrayOf(catId.toString())
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow("_id")
                    val labelIdx = cursor.getColumnIndexOrThrow(KEY_LABEL)
                    val colorIdx = cursor.getColumnIndexOrThrow(KEY_COLOR)
                    while (cursor.moveToNext() && results.size < maxSuggestions) {
                        val id = cursor.getLong(idIdx)
                        if (!results.containsKey(id)) {
                            val label = cursor.getString(labelIdx)
                            val color = if (cursor.isNull(colorIdx)) null else cursor.getInt(colorIdx)
                            results[id] = Tag(id, label, color)
                        }
                    }
                }
            }

            if (results.size < maxSuggestions) {
                db.query(
                    """
                    SELECT tg._id, tg.label, tg.color, count(*) as freq, max(tr.date) as last_used
                    FROM $TABLE_TRANSACTIONS_TAGS tt
                    JOIN $TABLE_TRANSACTIONS tr ON tt.transaction_id = tr._id
                    JOIN $TABLE_TAGS tg ON tt.tag_id = tg._id
                    GROUP BY tt.tag_id
                    ORDER BY freq DESC, last_used DESC
                    LIMIT $maxSuggestions
                    """.trimIndent(),
                    emptyArray()
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow("_id")
                    val labelIdx = cursor.getColumnIndexOrThrow(KEY_LABEL)
                    val colorIdx = cursor.getColumnIndexOrThrow(KEY_COLOR)
                    while (cursor.moveToNext() && results.size < 4) {
                        val id = cursor.getLong(idIdx)
                        if (!results.containsKey(id)) {
                            val label = cursor.getString(labelIdx)
                            val color = if (cursor.isNull(colorIdx)) null else cursor.getInt(colorIdx)
                            results[id] = Tag(id, label, color)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error loading suggested tags")
        }

        return results.values.toList()
    }

    // ==================== INTERNAL HELPERS ====================

    private fun advanceCommitmentNextDueLocked(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        commitment: RecurringCommitment,
        paidDateMillis: Long,
        zoneId: ZoneId
    ) {
        val nextDue = if (commitment.status == CommitmentStatus.ACTIVE) {
            CommitmentSchedule.nextDueDateAfterPayment(
                cycle = commitment.cycle,
                customIntervalDays = commitment.customIntervalDays,
                currentDueDateMillis = commitment.nextDueDate,
                paidDateMillis = paidDateMillis,
                zoneId = zoneId
            )
        } else {
            null
        }

        val cv = ContentValues().apply {
            if (nextDue != null) put("next_due_date", nextDue) else putNull("next_due_date")
        }
        db.update(
            TABLE_RECURRING_COMMITMENTS,
            SQLiteDatabase.CONFLICT_NONE,
            cv,
            "$KEY_ROWID = ?",
            arrayOf(commitment.id.toString())
        )
    }

    private fun loadAllCommitmentsInternal(): List<RecurringCommitment> {
        val db = openHelper.readableDatabase
        ensureReady(db)
        return db.query(
            "$COMMITMENT_SELECT_BASE ORDER BY CASE WHEN c.$KEY_STATUS = 'ACTIVE' THEN 0 WHEN c.$KEY_STATUS = 'PAUSED' THEN 1 ELSE 2 END, COALESCE(c.next_due_date, 9223372036854775807) ASC, c.name COLLATE NOCASE ASC",
            emptyArray()
        ).useAndMapToList { it.toRecurringCommitment() }
    }

    private fun findSuggestedMatchesInternal(lookbackDays: Int): List<SuggestedTransactionMatch> {
        val db = openHelper.readableDatabase
        ensureReady(db)
        val cutoffSeconds = (System.currentTimeMillis() - lookbackDays.toLong() * 86_400_000L) / 1000L

        val commitments = loadAllCommitmentsInternal().filter {
            it.status == CommitmentStatus.ACTIVE &&
                (it.payeeId != null || it.categoryId != null || !it.referenceNumber.isNullOrBlank())
        }
        if (commitments.isEmpty()) return emptyList()

        val suggestions = mutableListOf<SuggestedTransactionMatch>()
        for (c in commitments) {
            val where = mutableListOf(
                "t.$KEY_AMOUNT < 0",
                "t.$KEY_TRANSFER_PEER IS NULL",
                "t.$KEY_PARENTID IS NULL",
                "t.$KEY_DATE >= ?",
                "NOT EXISTS (SELECT 1 FROM $TABLE_RECURRING_PAYMENTS rp WHERE rp.$KEY_TRANSACTION_ID = t.$KEY_ROWID)",
                "NOT EXISTS (SELECT 1 FROM $TABLE_DISMISSED_COMMITMENT_SUGGESTIONS ds WHERE ds.$KEY_COMMITMENT_ID = ? AND ds.$KEY_TRANSACTION_ID = t.$KEY_ROWID)"
            )
            val minSeconds = maxOf(
                cutoffSeconds,
                (c.lastPaidDate ?: 0L) / 1000L
            )
            val args = mutableListOf(minSeconds.toString(), c.id.toString())

            val matchConditions = mutableListOf<String>()
            val ref = c.referenceNumber?.trim()?.takeIf { it.length >= 3 }
            if (ref != null) {
                val likeRef = "%${ref.lowercase()}%"
                matchConditions.add("(LOWER(COALESCE(t.$KEY_COMMENT, '')) LIKE ? OR LOWER(COALESCE(t.$KEY_REFERENCE_NUMBER, '')) LIKE ?)")
                args.add(likeRef)
                args.add(likeRef)
            }
            if (c.payeeId != null && c.categoryId != null) {
                matchConditions.add("(t.$KEY_PAYEEID = ? AND t.$KEY_CATID = ?)")
                args.add(c.payeeId.toString())
                args.add(c.categoryId.toString())
            } else if (c.payeeId != null) {
                matchConditions.add("t.$KEY_PAYEEID = ?")
                args.add(c.payeeId.toString())
            } else if (c.categoryId != null) {
                matchConditions.add("t.$KEY_CATID = ?")
                args.add(c.categoryId.toString())
            }
            if (matchConditions.isEmpty()) continue
            where.add("(${matchConditions.joinToString(" OR ")})")

            val sql = """
                SELECT t.$KEY_ROWID, t.$KEY_DATE, ABS(t.$KEY_AMOUNT),
                       p.$KEY_PAYEE_NAME,
                       $CATEGORY_FULL_PATH_EXPR,
                       a.$KEY_LABEL, t.$KEY_COMMENT
                FROM $TABLE_TRANSACTIONS t
                LEFT JOIN $TABLE_PAYEES p ON t.$KEY_PAYEEID = p.$KEY_ROWID
                $CATEGORY_JOINS_FROM_TX
                LEFT JOIN $TABLE_ACCOUNTS a ON t.$KEY_ACCOUNTID = a.$KEY_ROWID
                WHERE ${where.joinToString(" AND ")}
                ORDER BY t.$KEY_DATE DESC
                LIMIT 2
            """.trimIndent()

            db.query(sql, args.toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) {
                    suggestions.add(
                        SuggestedTransactionMatch(
                            commitmentId = c.id,
                            commitmentName = c.name,
                            commitmentType = c.type,
                            transactionId = cursor.getLong(0),
                            transactionDateMillis = cursor.getLong(1) * 1000L,
                            transactionAmount = cursor.getLong(2),
                            payeeName = if (cursor.isNull(3)) null else cursor.getString(3),
                            categoryLabel = if (cursor.isNull(4)) null else cursor.getString(4),
                            accountLabel = if (cursor.isNull(5)) null else cursor.getString(5),
                            comment = if (cursor.isNull(6)) null else cursor.getString(6)
                        )
                    )
                }
            }
        }

        return suggestions
            .distinctBy { it.commitmentId to it.transactionId }
            .sortedByDescending { it.transactionDateMillis }
    }

    private fun Cursor.toRecurringCommitment(): RecurringCommitment = RecurringCommitment(
        id = getLong(KEY_ROWID),
        name = getString("name"),
        type = enumValueOrDefault(getString(KEY_COMMITMENT_TYPE), RecurringType.BILL),
        status = enumValueOrDefault(getString(KEY_STATUS), CommitmentStatus.ACTIVE),
        cycle = enumValueOrDefault(getString("cycle"), RecurringCycle.MONTHLY),
        customIntervalDays = getLongOrNull("custom_interval_days")?.toInt(),
        amountMode = enumValueOrDefault(getString("amount_mode"), AmountMode.FIXED),
        amount = getLong(KEY_AMOUNT),
        nextDueDate = getLongOrNull("next_due_date"),
        referenceNumber = getStringOrNull("reference_number"),
        linkedAccountId = getLongOrNull(KEY_LINKED_ACCOUNT_ID),
        categoryId = getLongOrNull(KEY_CATID),
        payeeId = getLongOrNull(KEY_PAYEEID),
        autoDebit = getInt(KEY_AUTO_DEBIT) == 1,
        cancelBeforeRenewal = getInt("cancel_before_renewal") == 1,
        notes = getStringOrNull(KEY_NOTES),
        createdAt = getLong(KEY_CREATED_AT),
        lastPaidDate = getLongOrNull("last_paid_date"),
        lastPaidAmount = getLongOrNull("last_paid_amount"),
        paidCount = getInt("paid_count"),
        accountLabel = getStringOrNull("account_label"),
        categoryLabel = getStringOrNull("category_label"),
        payeeName = getStringOrNull("payee_name")
    )

    private fun Cursor.toRecurringPayment(): RecurringPayment = RecurringPayment(
        id = getLong(KEY_ROWID),
        commitmentId = getLong(KEY_COMMITMENT_ID),
        dueDate = getLongOrNull(KEY_DUE_DATE),
        paidDate = getLong(KEY_PAID_DATE),
        amount = getLong(KEY_AMOUNT),
        status = enumValueOrDefault(getString(KEY_STATUS), PaymentRecordStatus.PAID),
        transactionId = getLongOrNull(KEY_TRANSACTION_ID),
        notes = getStringOrNull(KEY_NOTES)
    )

    companion object {
        private const val CATEGORY_FULL_PATH_EXPR =
            "CASE WHEN pcat.$KEY_LABEL IS NOT NULL THEN pcat.$KEY_LABEL || ' > ' || cat.$KEY_LABEL ELSE cat.$KEY_LABEL END"
        private const val CATEGORY_JOINS_FROM_TX = """
            LEFT JOIN $TABLE_CATEGORIES cat ON t.$KEY_CATID = cat.$KEY_ROWID
            LEFT JOIN $TABLE_CATEGORIES pcat ON cat.$KEY_PARENTID = pcat.$KEY_ROWID
        """

        private val COMMITMENT_SELECT_BASE = """
            SELECT c.$KEY_ROWID, c.name, c.$KEY_COMMITMENT_TYPE, c.$KEY_STATUS, c.cycle,
                   c.custom_interval_days, c.amount_mode, c.$KEY_AMOUNT, c.next_due_date,
                   c.reference_number, c.$KEY_LINKED_ACCOUNT_ID, c.$KEY_CATID, c.$KEY_PAYEEID,
                   c.$KEY_AUTO_DEBIT, c.cancel_before_renewal, c.$KEY_NOTES, c.$KEY_CREATED_AT,
                   a.$KEY_LABEL AS account_label,
                   $CATEGORY_FULL_PATH_EXPR AS category_label,
                   p.$KEY_PAYEE_NAME AS payee_name,
                   (SELECT rp.$KEY_PAID_DATE FROM $TABLE_RECURRING_PAYMENTS rp
                    WHERE rp.$KEY_COMMITMENT_ID = c.$KEY_ROWID AND rp.$KEY_STATUS = 'PAID'
                    ORDER BY rp.$KEY_PAID_DATE DESC, rp.$KEY_ROWID DESC LIMIT 1) AS last_paid_date,
                   (SELECT rp.$KEY_AMOUNT FROM $TABLE_RECURRING_PAYMENTS rp
                    WHERE rp.$KEY_COMMITMENT_ID = c.$KEY_ROWID AND rp.$KEY_STATUS = 'PAID'
                    ORDER BY rp.$KEY_PAID_DATE DESC, rp.$KEY_ROWID DESC LIMIT 1) AS last_paid_amount,
                   (SELECT COUNT(*) FROM $TABLE_RECURRING_PAYMENTS rp
                    WHERE rp.$KEY_COMMITMENT_ID = c.$KEY_ROWID AND rp.$KEY_STATUS = 'PAID') AS paid_count
            FROM $TABLE_RECURRING_COMMITMENTS c
            LEFT JOIN $TABLE_ACCOUNTS a ON c.$KEY_LINKED_ACCOUNT_ID = a.$KEY_ROWID
            LEFT JOIN $TABLE_CATEGORIES cat ON c.$KEY_CATID = cat.$KEY_ROWID
            LEFT JOIN $TABLE_CATEGORIES pcat ON cat.$KEY_PARENTID = pcat.$KEY_ROWID
            LEFT JOIN $TABLE_PAYEES p ON c.$KEY_PAYEEID = p.$KEY_ROWID
        """.trimIndent()
    }
}
