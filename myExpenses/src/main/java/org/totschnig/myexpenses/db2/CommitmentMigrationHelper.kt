package org.totschnig.myexpenses.db2

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.PaymentRecordStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.provider.KEY_AMOUNT
import org.totschnig.myexpenses.provider.KEY_AUTO_DEBIT
import org.totschnig.myexpenses.provider.KEY_CATID
import org.totschnig.myexpenses.provider.KEY_COMMITMENT_ID
import org.totschnig.myexpenses.provider.KEY_COMMITMENT_TYPE
import org.totschnig.myexpenses.provider.KEY_CREATED_AT
import org.totschnig.myexpenses.provider.KEY_DUE_DATE
import org.totschnig.myexpenses.provider.KEY_KEY
import org.totschnig.myexpenses.provider.KEY_LINKED_ACCOUNT_ID
import org.totschnig.myexpenses.provider.KEY_NOTES
import org.totschnig.myexpenses.provider.KEY_PAID_DATE
import org.totschnig.myexpenses.provider.KEY_PAYEEID
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_STATUS
import org.totschnig.myexpenses.provider.KEY_TRANSACTION_ID
import org.totschnig.myexpenses.provider.KEY_VALUE
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.TABLE_CATEGORIES
import org.totschnig.myexpenses.provider.TABLE_COMMITMENT_PAYMENTS
import org.totschnig.myexpenses.provider.TABLE_DISMISSED_COMMITMENT_SUGGESTIONS
import org.totschnig.myexpenses.provider.TABLE_INSURANCE_POLICIES
import org.totschnig.myexpenses.provider.TABLE_PAYEES
import org.totschnig.myexpenses.provider.TABLE_RECURRING_COMMITMENTS
import org.totschnig.myexpenses.provider.TABLE_RECURRING_PAYMENTS
import org.totschnig.myexpenses.provider.TABLE_SETTINGS
import org.totschnig.myexpenses.provider.TABLE_SUBSCRIPTIONS
import org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS
import org.totschnig.myexpenses.provider.TABLE_UTILITY_METERS
import timber.log.Timber
import java.time.ZoneId
import kotlin.math.abs

/**
 * Ensures the unified flat commitment tables exist and performs a one-time,
 * 100% generic migration from legacy commitment tables while auto-repairing
 * drifted due dates and preserving all historical payment records.
 */
object CommitmentMigrationHelper {

    private const val SETTING_MIGRATED_V1 = "legacy_commitments_migrated_v1"
    private const val SETTING_REBALANCED_V2 = "legacy_commitments_rebalanced_v2"

    fun ensureTablesAndMigrate(
        db: SupportSQLiteDatabase,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        createTables(db)
        migrateLegacyCommitmentsIfNeeded(db, nowMillis, zoneId)
        rebalanceDuplicateSameCycleLinksV2(db)
    }

    fun createTables(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_RECURRING_COMMITMENTS (
                $KEY_ROWID INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                $KEY_COMMITMENT_TYPE TEXT NOT NULL DEFAULT 'BILL',
                $KEY_STATUS TEXT NOT NULL DEFAULT 'ACTIVE',
                cycle TEXT NOT NULL DEFAULT 'MONTHLY',
                custom_interval_days INTEGER,
                amount_mode TEXT NOT NULL DEFAULT 'FIXED',
                $KEY_AMOUNT INTEGER NOT NULL DEFAULT 0,
                next_due_date INTEGER,
                reference_number TEXT,
                $KEY_LINKED_ACCOUNT_ID INTEGER REFERENCES $TABLE_ACCOUNTS($KEY_ROWID) ON DELETE SET NULL,
                $KEY_CATID INTEGER REFERENCES $TABLE_CATEGORIES($KEY_ROWID) ON DELETE SET NULL,
                $KEY_PAYEEID INTEGER REFERENCES $TABLE_PAYEES($KEY_ROWID) ON DELETE SET NULL,
                $KEY_AUTO_DEBIT INTEGER NOT NULL DEFAULT 0,
                cancel_before_renewal INTEGER NOT NULL DEFAULT 0,
                $KEY_NOTES TEXT,
                $KEY_CREATED_AT INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_RECURRING_PAYMENTS (
                $KEY_ROWID INTEGER PRIMARY KEY AUTOINCREMENT,
                $KEY_COMMITMENT_ID INTEGER NOT NULL REFERENCES $TABLE_RECURRING_COMMITMENTS($KEY_ROWID) ON DELETE CASCADE,
                $KEY_DUE_DATE INTEGER,
                $KEY_PAID_DATE INTEGER NOT NULL,
                $KEY_AMOUNT INTEGER NOT NULL,
                $KEY_STATUS TEXT NOT NULL DEFAULT 'PAID',
                $KEY_TRANSACTION_ID INTEGER REFERENCES $TABLE_TRANSACTIONS($KEY_ROWID) ON DELETE SET NULL,
                $KEY_NOTES TEXT
            );
            """.trimIndent()
        )

        db.execSQL(
            "CREATE INDEX IF NOT EXISTS recurring_payments_commitment_idx ON $TABLE_RECURRING_PAYMENTS($KEY_COMMITMENT_ID, $KEY_PAID_DATE DESC);"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS recurring_payments_tx_idx ON $TABLE_RECURRING_PAYMENTS($KEY_TRANSACTION_ID);"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DISMISSED_COMMITMENT_SUGGESTIONS (
                $KEY_COMMITMENT_ID INTEGER NOT NULL REFERENCES $TABLE_RECURRING_COMMITMENTS($KEY_ROWID) ON DELETE CASCADE,
                $KEY_TRANSACTION_ID INTEGER NOT NULL REFERENCES $TABLE_TRANSACTIONS($KEY_ROWID) ON DELETE CASCADE,
                PRIMARY KEY ($KEY_COMMITMENT_ID, $KEY_TRANSACTION_ID)
            );
            """.trimIndent()
        )
    }

    internal fun migrateLegacyCommitmentsIfNeeded(
        db: SupportSQLiteDatabase,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        runCatching {
            if (isSettingMarked(db, SETTING_MIGRATED_V1)) return

            val existingNewCount = db.query("SELECT COUNT(*) FROM $TABLE_RECURRING_COMMITMENTS").use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
            if (existingNewCount > 0) {
                markSetting(db, SETTING_MIGRATED_V1)
                return
            }

            val hasInsurance = tableExists(db, TABLE_INSURANCE_POLICIES)
            val hasSubscriptions = tableExists(db, TABLE_SUBSCRIPTIONS)
            val hasMeters = tableExists(db, TABLE_UTILITY_METERS)
            val hasLegacyPayments = tableExists(db, TABLE_COMMITMENT_PAYMENTS)

            if (!hasInsurance && !hasSubscriptions) {
                markSetting(db, SETTING_MIGRATED_V1)
                return
            }

            db.beginTransaction()
            try {
                if (hasInsurance) {
                    migrateInsurancePolicies(db, hasLegacyPayments, nowMillis, zoneId)
                }
                if (hasSubscriptions) {
                    migrateSubscriptionsAndMeters(db, hasMeters, hasLegacyPayments, nowMillis, zoneId)
                }
                markSetting(db, SETTING_MIGRATED_V1)
                db.setTransactionSuccessful()
                Timber.i("Generic legacy commitments migration completed successfully")
            } finally {
                db.endTransaction()
            }
        }.onFailure { e ->
            Timber.e(e, "Failed to migrate legacy commitments")
        }
    }

    /**
     * One-time idempotent cleanup for already-migrated DBs where an ambiguous unassigned
     * historical payment row (same due_date as an existing payment on a multi-meter group)
     * was attached onto the first meter, freeing that colliding transaction to be linked
     * manually to whichever sibling commitment it belongs to.
     */
    internal fun rebalanceDuplicateSameCycleLinksV2(
        db: SupportSQLiteDatabase
    ) {
        runCatching {
            if (isSettingMarked(db, SETTING_REBALANCED_V2)) return
            if (!tableExists(db, TABLE_RECURRING_COMMITMENTS) || !tableExists(db, TABLE_RECURRING_PAYMENTS)) {
                markSetting(db, SETTING_REBALANCED_V2)
                return
            }

            db.beginTransaction()
            try {
                // Find any commitment + due_date pair having > 1 PAID row where at least one sibling sharing category & payee exists
                val collisions = mutableListOf<Triple<Long, Long, Long>>() // commitmentId, dueDate, targetAmount
                db.query(
                    """
                    SELECT rp.$KEY_COMMITMENT_ID, rp.$KEY_DUE_DATE, rc.$KEY_AMOUNT
                    FROM $TABLE_RECURRING_PAYMENTS rp
                    JOIN $TABLE_RECURRING_COMMITMENTS rc ON rp.$KEY_COMMITMENT_ID = rc.$KEY_ROWID
                    WHERE rp.$KEY_STATUS = 'PAID'
                      AND rp.$KEY_DUE_DATE IS NOT NULL
                      AND rp.$KEY_TRANSACTION_ID IS NOT NULL
                      AND EXISTS (
                          SELECT 1 FROM $TABLE_RECURRING_COMMITMENTS sib
                          WHERE sib.$KEY_ROWID != rc.$KEY_ROWID
                            AND sib.$KEY_STATUS = 'ACTIVE'
                            AND sib.cycle = rc.cycle
                            AND sib.$KEY_CATID IS NOT NULL AND sib.$KEY_CATID = rc.$KEY_CATID
                            AND sib.$KEY_PAYEEID IS NOT NULL AND sib.$KEY_PAYEEID = rc.$KEY_PAYEEID
                      )
                    GROUP BY rp.$KEY_COMMITMENT_ID, rp.$KEY_DUE_DATE
                    HAVING COUNT(*) > 1
                    """.trimIndent()
                ).use { c ->
                    while (c.moveToNext()) {
                        collisions.add(Triple(c.getLong(0), c.getLong(1), c.getLong(2)))
                    }
                }

                for ((commitmentId, dueDate, targetAmount) in collisions) {
                    val rows = mutableListOf<Pair<Long, Long>>() // paymentId, amount
                    db.query(
                        """
                        SELECT $KEY_ROWID, $KEY_AMOUNT
                        FROM $TABLE_RECURRING_PAYMENTS
                        WHERE $KEY_COMMITMENT_ID = ? AND $KEY_DUE_DATE = ? AND $KEY_STATUS = 'PAID'
                        ORDER BY $KEY_ROWID ASC
                        """.trimIndent(),
                        arrayOf(commitmentId.toString(), dueDate.toString())
                    ).use { c ->
                        while (c.moveToNext()) {
                            rows.add(c.getLong(0) to c.getLong(1))
                        }
                    }
                    if (rows.size <= 1) continue

                    // Keep the single row closest to the commitment's configured amount; detach colliding extras
                    val keepId = if (targetAmount > 0L) {
                        rows.minByOrNull { abs(it.second - targetAmount) }?.first ?: rows.first().first
                    } else {
                        rows.first().first
                    }
                    for ((payId, _) in rows) {
                        if (payId != keepId) {
                            db.delete(
                                TABLE_RECURRING_PAYMENTS,
                                "$KEY_ROWID = ?",
                                arrayOf(payId.toString())
                            )
                        }
                    }
                }

                markSetting(db, SETTING_REBALANCED_V2)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }.onFailure { e ->
            Timber.e(e, "Failed to run rebalanceDuplicateSameCycleLinksV2")
        }
    }

    private fun migrateInsurancePolicies(
        db: SupportSQLiteDatabase,
        hasLegacyPayments: Boolean,
        nowMillis: Long,
        zoneId: ZoneId
    ) {
        val rows = mutableListOf<LegacyInsuranceRow>()
        db.query(
            """
            SELECT _id, policy_name, policy_number, insurer_name, insurance_type,
                   premium_amount, frequency, start_date, end_date, due_day_of_month,
                   linked_account_id, auto_debit, status, payee_id
            FROM $TABLE_INSURANCE_POLICIES
            ORDER BY _id ASC
            """.trimIndent()
        ).use { c ->
            while (c.moveToNext()) {
                rows.add(
                    LegacyInsuranceRow(
                        id = c.getLong(0),
                        policyName = c.getString(1) ?: "",
                        policyNumber = if (c.isNull(2)) null else c.getString(2),
                        insurerName = c.getString(3) ?: "",
                        insuranceType = c.getString(4) ?: "",
                        premiumAmount = c.getLong(5),
                        frequency = c.getString(6) ?: "YEARLY",
                        startDate = c.getLong(7),
                        endDate = if (c.isNull(8)) null else c.getLong(8),
                        dueDayOfMonth = c.getInt(9),
                        linkedAccountId = if (c.isNull(10)) null else c.getLong(10),
                        autoDebit = c.getInt(11) == 1,
                        status = c.getString(12) ?: "ACTIVE",
                        payeeId = if (c.isNull(13)) null else c.getLong(13)
                    )
                )
            }
        }

        for (policy in rows) {
            val status = mapLegacyStatus(policy.status)
            val cycle = mapLegacyCycle(policy.frequency)
            val payments = if (hasLegacyPayments) {
                loadLegacyPayments(db, "INSURANCE", policy.id, meterId = null, filterByMeter = false)
            } else emptyList()

            val paidPayments = payments.filter { it.status == "PAID" }
            val pendingDue = payments.firstOrNull { it.status == "PENDING" }?.dueDate
            val latestPaid = paidPayments.maxByOrNull { it.paidDate ?: it.dueDate }
            val lastPaidMillis = latestPaid?.let { it.paidDate ?: it.dueDate }

            val amountMode = if (policy.premiumAmount > 0L) AmountMode.FIXED else AmountMode.VARIABLE
            val effectiveAmount = policy.premiumAmount.takeIf { it > 0L }
                ?: latestPaid?.amount
                ?: 0L

            val nextDueDate = if (status == CommitmentStatus.ACTIVE) {
                CommitmentSchedule.computeSafeNextDueDate(
                    cycle = cycle,
                    customIntervalDays = null,
                    lastPaidMillis = lastPaidMillis,
                    rawNextDueMillis = pendingDue ?: policy.endDate,
                    anchorDayOfMonth = policy.dueDayOfMonth.takeIf { it in 1..31 },
                    fallbackMillis = nowMillis,
                    zoneId = zoneId
                )
            } else {
                null
            }

            val displayName = policy.policyName.trim().ifBlank { policy.insurerName.trim().ifBlank { "Insurance" } }
            val noteParts = buildList {
                if (policy.insurerName.isNotBlank() && !displayName.contains(policy.insurerName, ignoreCase = true)) {
                    add(policy.insurerName.trim())
                }
                if (policy.insuranceType.isNotBlank()) {
                    add(policy.insuranceType.trim())
                }
            }

            val newId = insertRecurringCommitment(
                db = db,
                name = displayName,
                type = RecurringType.INSURANCE,
                status = status,
                cycle = cycle,
                customIntervalDays = null,
                amountMode = amountMode,
                amount = effectiveAmount,
                nextDueDate = nextDueDate,
                referenceNumber = policy.policyNumber?.trim()?.takeIf { it.isNotBlank() },
                linkedAccountId = policy.linkedAccountId,
                categoryId = null,
                payeeId = policy.payeeId,
                autoDebit = policy.autoDebit,
                cancelBeforeRenewal = false,
                notes = noteParts.joinToString(" • ").takeIf { it.isNotBlank() },
                createdAt = policy.startDate.takeIf { it > 0L } ?: nowMillis
            )

            insertMigratedPayments(db, newId, paidPayments)
        }
    }

    private fun migrateSubscriptionsAndMeters(
        db: SupportSQLiteDatabase,
        hasMeters: Boolean,
        hasLegacyPayments: Boolean,
        nowMillis: Long,
        zoneId: ZoneId
    ) {
        val hasCancelCol = columnExists(db, TABLE_SUBSCRIPTIONS, "cancel_before_renewal")
        val hasVariableCol = columnExists(db, TABLE_SUBSCRIPTIONS, "is_variable_amount")
        val hasMeterIsActiveCol = hasMeters && columnExists(db, TABLE_UTILITY_METERS, "is_active")

        val subs = mutableListOf<LegacySubscriptionRow>()
        val cancelExpr = if (hasCancelCol) "cancel_before_renewal" else "0"
        val variableExpr = if (hasVariableCol) "is_variable_amount" else "0"
        db.query(
            """
            SELECT _id, service_name, billing_cycle, amount, cat_id, start_date,
                   next_renewal_date, linked_account_id, auto_debit, status, notes,
                   payee_id, $variableExpr, $cancelExpr
            FROM $TABLE_SUBSCRIPTIONS
            ORDER BY _id ASC
            """.trimIndent()
        ).use { c ->
            while (c.moveToNext()) {
                subs.add(
                    LegacySubscriptionRow(
                        id = c.getLong(0),
                        serviceName = c.getString(1) ?: "",
                        billingCycle = c.getString(2) ?: "MONTHLY",
                        amount = c.getLong(3),
                        catId = if (c.isNull(4)) null else c.getLong(4),
                        startDate = c.getLong(5),
                        nextRenewalDate = c.getLong(6),
                        linkedAccountId = if (c.isNull(7)) null else c.getLong(7),
                        autoDebit = c.getInt(8) == 1,
                        status = c.getString(9) ?: "ACTIVE",
                        notes = if (c.isNull(10)) null else c.getString(10),
                        payeeId = if (c.isNull(11)) null else c.getLong(11),
                        isVariable = c.getInt(12) == 1,
                        cancelBeforeRenewal = c.getInt(13) == 1
                    )
                )
            }
        }

        for (sub in subs) {
            val status = mapLegacyStatus(sub.status)
            val cycle = mapLegacyCycle(sub.billingCycle)
            val meters = if (hasMeters) {
                loadMetersForSubscription(db, sub.id, hasMeterIsActiveCol)
            } else emptyList()

            val activeMeters = meters.filter { it.isActive }
            val allSubPayments = if (hasLegacyPayments) {
                loadLegacyPayments(db, "SUBSCRIPTION", sub.id, meterId = null, filterByMeter = false)
            } else emptyList()

            if (activeMeters.size > 1) {
                // Expand multi-meter utility generically into clean flat Bill items,
                // distributing any unassigned (meter_id IS NULL) historical rows to unpaid sibling meters in the same cycle.
                val unassignedPaid = allSubPayments.filter { it.status == "PAID" && it.meterId == null }
                val paidPerMeter = activeMeters.associate { it.id to mutableListOf<LegacyPaymentRow>() }
                val coveredDueDatesByMeter = activeMeters.associate { it.id to mutableSetOf<Long>() }

                for (meter in activeMeters) {
                    val meterPaid = allSubPayments.filter { it.status == "PAID" && it.meterId == meter.id }
                    paidPerMeter.getValue(meter.id).addAll(meterPaid)
                    coveredDueDatesByMeter.getValue(meter.id).addAll(meterPaid.map { it.dueDate })
                }

                for (orphan in unassignedPaid) {
                    val uncovered = activeMeters.filter { orphan.dueDate !in coveredDueDatesByMeter.getValue(it.id) }
                    val pool = uncovered.ifEmpty { activeMeters }
                    val bestMeter = pool.minByOrNull { m ->
                        if (m.estimatedAmount > 0L && orphan.amount > 0L) {
                            abs(m.estimatedAmount - orphan.amount)
                        } else {
                            Long.MAX_VALUE
                        }
                    } ?: activeMeters.first()
                    paidPerMeter.getValue(bestMeter.id).add(orphan)
                    coveredDueDatesByMeter.getValue(bestMeter.id).add(orphan.dueDate)
                }

                for (meter in activeMeters) {
                    val meterPaid = paidPerMeter.getValue(meter.id)
                    val latestPaid = meterPaid.maxByOrNull { it.paidDate ?: it.dueDate }
                    val lastPaidMillis = latestPaid?.let { it.paidDate ?: it.dueDate }
                    val effectiveAmount = meter.estimatedAmount.takeIf { it > 0L }
                        ?: latestPaid?.amount?.takeIf { it > 0L }
                        ?: 0L

                    val nextDueDate = if (status == CommitmentStatus.ACTIVE) {
                        CommitmentSchedule.computeSafeNextDueDate(
                            cycle = cycle,
                            customIntervalDays = null,
                            lastPaidMillis = lastPaidMillis,
                            rawNextDueMillis = sub.nextRenewalDate,
                            fallbackMillis = nowMillis,
                            zoneId = zoneId
                        )
                    } else null

                    val flatName = buildString {
                        val base = sub.serviceName.trim()
                        val lbl = meter.label.trim()
                        if (base.isNotEmpty() && lbl.isNotEmpty()) {
                            append(base).append(" - ").append(lbl)
                        } else {
                            append(lbl.ifEmpty { base.ifEmpty { "Bill" } })
                        }
                    }

                    val newId = insertRecurringCommitment(
                        db = db,
                        name = flatName,
                        type = RecurringType.BILL,
                        status = status,
                        cycle = cycle,
                        customIntervalDays = null,
                        amountMode = AmountMode.VARIABLE,
                        amount = effectiveAmount,
                        nextDueDate = nextDueDate,
                        referenceNumber = meter.number.trim().takeIf { it.isNotBlank() },
                        linkedAccountId = sub.linkedAccountId,
                        categoryId = sub.catId,
                        payeeId = sub.payeeId,
                        autoDebit = sub.autoDebit,
                        cancelBeforeRenewal = sub.cancelBeforeRenewal,
                        notes = sub.notes?.trim()?.takeIf { it.isNotBlank() },
                        createdAt = sub.startDate.takeIf { it > 0L } ?: nowMillis
                    )
                    insertMigratedPayments(db, newId, meterPaid)
                }
            } else {
                val singleMeter = activeMeters.firstOrNull()
                val paidPayments = allSubPayments.filter { it.status == "PAID" }
                val latestPaid = paidPayments.maxByOrNull { it.paidDate ?: it.dueDate }
                val lastPaidMillis = latestPaid?.let { it.paidDate ?: it.dueDate }

                val type = if (sub.isVariable || singleMeter != null) RecurringType.BILL else RecurringType.SUBSCRIPTION
                val amountMode = if (sub.isVariable) AmountMode.VARIABLE else AmountMode.FIXED
                val effectiveAmount = sub.amount.takeIf { it > 0L }
                    ?: latestPaid?.amount?.takeIf { it > 0L }
                    ?: singleMeter?.estimatedAmount
                    ?: 0L

                val nextDueDate = if (status == CommitmentStatus.ACTIVE) {
                    CommitmentSchedule.computeSafeNextDueDate(
                        cycle = cycle,
                        customIntervalDays = null,
                        lastPaidMillis = lastPaidMillis,
                        rawNextDueMillis = sub.nextRenewalDate,
                        fallbackMillis = nowMillis,
                        zoneId = zoneId
                    )
                } else null

                val newId = insertRecurringCommitment(
                    db = db,
                    name = sub.serviceName.trim().ifBlank { "Commitment" },
                    type = type,
                    status = status,
                    cycle = cycle,
                    customIntervalDays = null,
                    amountMode = amountMode,
                    amount = effectiveAmount,
                    nextDueDate = nextDueDate,
                    referenceNumber = singleMeter?.number?.trim()?.takeIf { it.isNotBlank() },
                    linkedAccountId = sub.linkedAccountId,
                    categoryId = sub.catId,
                    payeeId = sub.payeeId,
                    autoDebit = sub.autoDebit,
                    cancelBeforeRenewal = sub.cancelBeforeRenewal,
                    notes = sub.notes?.trim()?.takeIf { it.isNotBlank() },
                    createdAt = sub.startDate.takeIf { it > 0L } ?: nowMillis
                )
                insertMigratedPayments(db, newId, paidPayments)
            }
        }
    }

    private fun insertRecurringCommitment(
        db: SupportSQLiteDatabase,
        name: String,
        type: RecurringType,
        status: CommitmentStatus,
        cycle: RecurringCycle,
        customIntervalDays: Int?,
        amountMode: AmountMode,
        amount: Long,
        nextDueDate: Long?,
        referenceNumber: String?,
        linkedAccountId: Long?,
        categoryId: Long?,
        payeeId: Long?,
        autoDebit: Boolean,
        cancelBeforeRenewal: Boolean,
        notes: String?,
        createdAt: Long
    ): Long {
        val cv = ContentValues().apply {
            put("name", name)
            put(KEY_COMMITMENT_TYPE, type.name)
            put(KEY_STATUS, status.name)
            put("cycle", cycle.name)
            if (customIntervalDays != null) put("custom_interval_days", customIntervalDays) else putNull("custom_interval_days")
            put("amount_mode", amountMode.name)
            put(KEY_AMOUNT, amount)
            if (nextDueDate != null) put("next_due_date", nextDueDate) else putNull("next_due_date")
            if (referenceNumber != null) put("reference_number", referenceNumber) else putNull("reference_number")
            if (linkedAccountId != null && linkedAccountId > 0L) put(KEY_LINKED_ACCOUNT_ID, linkedAccountId) else putNull(KEY_LINKED_ACCOUNT_ID)
            if (categoryId != null && categoryId > 0L) put(KEY_CATID, categoryId) else putNull(KEY_CATID)
            if (payeeId != null && payeeId > 0L) put(KEY_PAYEEID, payeeId) else putNull(KEY_PAYEEID)
            put(KEY_AUTO_DEBIT, if (autoDebit) 1 else 0)
            put("cancel_before_renewal", if (cancelBeforeRenewal) 1 else 0)
            if (notes != null) put(KEY_NOTES, notes) else putNull(KEY_NOTES)
            put(KEY_CREATED_AT, createdAt)
        }
        return db.insert(TABLE_RECURRING_COMMITMENTS, SQLiteDatabase.CONFLICT_NONE, cv)
    }

    private fun insertMigratedPayments(
        db: SupportSQLiteDatabase,
        newCommitmentId: Long,
        payments: List<LegacyPaymentRow>
    ) {
        for (p in payments) {
            val cv = ContentValues().apply {
                put(KEY_COMMITMENT_ID, newCommitmentId)
                put(KEY_DUE_DATE, p.dueDate)
                put(KEY_PAID_DATE, p.paidDate ?: p.dueDate)
                put(KEY_AMOUNT, p.amount)
                put(KEY_STATUS, PaymentRecordStatus.PAID.name)
                if (p.transactionId != null && p.transactionId > 0L) {
                    put(KEY_TRANSACTION_ID, p.transactionId)
                } else {
                    putNull(KEY_TRANSACTION_ID)
                }
                if (!p.notes.isNullOrBlank()) put(KEY_NOTES, p.notes) else putNull(KEY_NOTES)
            }
            db.insert(TABLE_RECURRING_PAYMENTS, SQLiteDatabase.CONFLICT_NONE, cv)
        }
    }

    private fun loadLegacyPayments(
        db: SupportSQLiteDatabase,
        legacyType: String,
        legacyId: Long,
        meterId: Long?,
        filterByMeter: Boolean
    ): List<LegacyPaymentRow> {
        val hasMeterIdCol = columnExists(db, TABLE_COMMITMENT_PAYMENTS, "meter_id")
        val meterExpr = if (hasMeterIdCol) "meter_id" else "NULL"
        val selection = buildString {
            append("$KEY_COMMITMENT_TYPE = ? AND $KEY_COMMITMENT_ID = ?")
            if (filterByMeter && hasMeterIdCol) {
                if (meterId != null) append(" AND meter_id = ?") else append(" AND meter_id IS NULL")
            }
        }
        val args = buildList<Any> {
            add(legacyType)
            add(legacyId)
            if (filterByMeter && hasMeterIdCol && meterId != null) add(meterId)
        }.toTypedArray()

        val list = mutableListOf<LegacyPaymentRow>()
        db.query(
            "SELECT due_date, amount, paid_date, transaction_id, status, notes, $meterExpr FROM $TABLE_COMMITMENT_PAYMENTS WHERE $selection ORDER BY due_date ASC",
            args
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    LegacyPaymentRow(
                        dueDate = c.getLong(0),
                        amount = c.getLong(1),
                        paidDate = if (c.isNull(2)) null else c.getLong(2),
                        transactionId = if (c.isNull(3)) null else c.getLong(3),
                        status = c.getString(4) ?: "PENDING",
                        notes = if (c.isNull(5)) null else c.getString(5),
                        meterId = if (c.isNull(6)) null else c.getLong(6)
                    )
                )
            }
        }
        return list
    }

    private fun loadMetersForSubscription(
        db: SupportSQLiteDatabase,
        subscriptionId: Long,
        hasIsActiveCol: Boolean
    ): List<LegacyMeterRow> {
        val activeExpr = if (hasIsActiveCol) "is_active" else "1"
        val list = mutableListOf<LegacyMeterRow>()
        db.query(
            "SELECT _id, meter_number, meter_label, estimated_amount, $activeExpr FROM $TABLE_UTILITY_METERS WHERE subscription_id = ? ORDER BY _id ASC",
            arrayOf(subscriptionId)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    LegacyMeterRow(
                        id = c.getLong(0),
                        number = c.getString(1) ?: "",
                        label = c.getString(2) ?: "",
                        estimatedAmount = c.getLong(3),
                        isActive = c.getInt(4) == 1
                    )
                )
            }
        }
        return list
    }

    private fun mapLegacyStatus(raw: String): CommitmentStatus = when (raw.uppercase()) {
        "ACTIVE" -> CommitmentStatus.ACTIVE
        "PAUSED" -> CommitmentStatus.PAUSED
        else -> CommitmentStatus.CANCELLED
    }

    private fun mapLegacyCycle(raw: String): RecurringCycle = when (raw.uppercase()) {
        "WEEKLY" -> RecurringCycle.WEEKLY
        "MONTHLY" -> RecurringCycle.MONTHLY
        "BI_MONTHLY" -> RecurringCycle.BI_MONTHLY
        "QUARTERLY" -> RecurringCycle.QUARTERLY
        "HALF_YEARLY" -> RecurringCycle.HALF_YEARLY
        "YEARLY" -> RecurringCycle.YEARLY
        "ON_DEMAND" -> RecurringCycle.ON_DEMAND
        else -> RecurringCycle.MONTHLY
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        return db.query(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(tableName)
        ).use { it.moveToFirst() }
    }

    private fun columnExists(db: SupportSQLiteDatabase, tableName: String, columnName: String): Boolean {
        return db.query("PRAGMA table_info($tableName)").use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (nameIdx >= 0 && c.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                    return@use true
                }
            }
            false
        }
    }

    private fun isSettingMarked(db: SupportSQLiteDatabase, key: String): Boolean {
        if (!tableExists(db, TABLE_SETTINGS)) return false
        return db.query(
            "SELECT $KEY_VALUE FROM $TABLE_SETTINGS WHERE $KEY_KEY = ?",
            arrayOf(key)
        ).use { it.moveToFirst() && it.getString(0) == "1" }
    }

    private fun markSetting(db: SupportSQLiteDatabase, key: String) {
        if (!tableExists(db, TABLE_SETTINGS)) return
        val cv = ContentValues().apply {
            put(KEY_KEY, key)
            put(KEY_VALUE, "1")
        }
        db.insert(TABLE_SETTINGS, SQLiteDatabase.CONFLICT_REPLACE, cv)
    }

    private data class LegacyInsuranceRow(
        val id: Long,
        val policyName: String,
        val policyNumber: String?,
        val insurerName: String,
        val insuranceType: String,
        val premiumAmount: Long,
        val frequency: String,
        val startDate: Long,
        val endDate: Long?,
        val dueDayOfMonth: Int,
        val linkedAccountId: Long?,
        val autoDebit: Boolean,
        val status: String,
        val payeeId: Long?
    )

    private data class LegacySubscriptionRow(
        val id: Long,
        val serviceName: String,
        val billingCycle: String,
        val amount: Long,
        val catId: Long?,
        val startDate: Long,
        val nextRenewalDate: Long,
        val linkedAccountId: Long?,
        val autoDebit: Boolean,
        val status: String,
        val notes: String?,
        val payeeId: Long?,
        val isVariable: Boolean,
        val cancelBeforeRenewal: Boolean
    )

    private data class LegacyMeterRow(
        val id: Long,
        val number: String,
        val label: String,
        val estimatedAmount: Long,
        val isActive: Boolean
    )

    private data class LegacyPaymentRow(
        val dueDate: Long,
        val amount: Long,
        val paidDate: Long?,
        val transactionId: Long?,
        val status: String,
        val notes: String?,
        val meterId: Long?
    )
}
