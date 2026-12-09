package org.totschnig.myexpenses.db2

import android.content.ContentValues
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.totschnig.myexpenses.BaseTestWithRepository
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.PaymentRecordStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.model.Grouping
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_SEALED
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.TABLE_SETTINGS
import org.totschnig.myexpenses.provider.TransactionProvider
import org.totschnig.myexpenses.provider.useAndMapToList
import org.totschnig.myexpenses.viewmodel.data.Transaction2
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class CommitmentRepositoryAndMigrationTest : BaseTestWithRepository() {

    private lateinit var provider: TransactionProvider
    private lateinit var repositoryCommitment: RepositoryCommitment
    private var account1: Long = 0L
    private var account2: Long = 0L
    private var archivedAccount: Long = 0L

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(TransactionProvider::class.java).create().get()
        repositoryCommitment = application.appComponent.repositoryCommitment()
        account1 = insertAccount("Primary Account", openingBalance = 100_000L)
        account2 = insertAccount("Secondary Account", openingBalance = 100_000L)
        archivedAccount = insertAccount("Archived Account", openingBalance = 50_000L)

        provider.openHelperForTest.writableDatabase.execSQL(
            "UPDATE $TABLE_ACCOUNTS SET $KEY_SEALED = 1 WHERE $KEY_ROWID = $archivedAccount"
        )
    }

    @Test
    fun variableCommitment_keepsZeroAmountAndNoEstimateAfterPayment() = runBlocking {
        val zone = ZoneId.of("UTC")
        val initialDue = LocalDate.now(zone).withDayOfMonth(5)
            .atStartOfDay(zone).toInstant().toEpochMilli()

        val id = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Utility Meter Alpha",
                type = RecurringType.UTILITY,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.VARIABLE,
                amount = 45_000L, // Should be sanitized to 0L for VARIABLE
                dueDayOfMonth = 5,
                startDate = initialDue,
                nextDueDate = initialDue,
                linkedAccountId = account1,
                status = CommitmentStatus.ACTIVE
            )
        )

        val saved = repositoryCommitment.getCommitmentById(id)!!
        assertThat(saved.amountMode).isEqualTo(AmountMode.VARIABLE)
        assertThat(saved.amount).isEqualTo(0L)
        assertThat(saved.displayAmount).isEqualTo(0L)
        assertThat(saved.isEstimatedAmount).isFalse()

        val payResult = repositoryCommitment.recordPayment(
            commitmentId = id,
            amount = 32_500L,
            paidDateMillis = initialDue,
            createTransaction = true,
            accountId = account1,
            notes = "Paid current cycle",
            zoneId = zone
        )
        assertThat(payResult.isSuccess).isTrue()
        val createdTxId = payResult.getOrThrow()!!
        assertThat(createdTxId).isGreaterThan(0L)

        val afterPay = repositoryCommitment.getCommitmentById(id)!!
        assertThat(afterPay.amount).isEqualTo(0L)
        assertThat(afterPay.displayAmount).isEqualTo(0L)
        assertThat(afterPay.isEstimatedAmount).isFalse()
        assertThat(afterPay.nextDueDate).isGreaterThan(initialDue)

        val payments = repositoryCommitment.observePaymentsForCommitment(id).first()
        assertThat(payments).hasSize(1)
        assertThat(payments.first().status).isEqualTo(PaymentRecordStatus.PAID)
        assertThat(payments.first().amount).isEqualTo(32_500L)
        assertThat(payments.first().transactionId).isEqualTo(createdTxId)
    }

    @Test
    fun fixedCommitment_recordSkipAndUndoLifecycle() = runBlocking {
        val zone = ZoneId.of("UTC")
        val initialDue = LocalDate.of(2026, 6, 10)
            .atStartOfDay(zone).toInstant().toEpochMilli()

        val id = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Fiber Internet",
                type = RecurringType.SUBSCRIPTION,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.FIXED,
                amount = 99_900L,
                dueDayOfMonth = 10,
                startDate = initialDue,
                nextDueDate = initialDue,
                linkedAccountId = account1
            )
        )

        val payResult = repositoryCommitment.recordPayment(
            commitmentId = id,
            amount = 99_900L,
            paidDateMillis = initialDue,
            createTransaction = true,
            accountId = account1,
            zoneId = zone
        )
        assertThat(payResult.isSuccess).isTrue()
        val txId = payResult.getOrThrow()!!

        val txLoaded = repository.loadTransaction(txId)
        assertThat(txLoaded.data.amount).isEqualTo(-99_900L)
        assertThat(repositoryCommitment.getLinkedCommitmentForTransaction(txId))
            .isEqualTo(id to "Fiber Internet")

        val afterPayDue = repositoryCommitment.getCommitmentById(id)!!.nextDueDate
        assertThat(afterPayDue).isEqualTo(
            LocalDate.of(2026, 7, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        )

        val skipResult = repositoryCommitment.skipCurrentCycle(id, zoneId = zone)
        assertThat(skipResult.isSuccess).isTrue()
        val afterSkipDue = repositoryCommitment.getCommitmentById(id)!!.nextDueDate
        assertThat(afterSkipDue).isEqualTo(
            LocalDate.of(2026, 8, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        )

        val paymentsBeforeUndo = repositoryCommitment.observePaymentsForCommitment(id).first()
        val paidRecord = paymentsBeforeUndo.first { it.status == PaymentRecordStatus.PAID }
        val undoResult = repositoryCommitment.undoPayment(paidRecord.id)
        assertThat(undoResult.isSuccess).isTrue()

        val paymentsAfterUndo = repositoryCommitment.observePaymentsForCommitment(id).first()
        assertThat(paymentsAfterUndo.none { it.id == paidRecord.id }).isTrue()
        // Undoing payment unlinks commitment log but preserves user's underlying transaction
        assertThat(repository.loadTransaction(txId).data.amount).isEqualTo(-99_900L)
        assertThat(repositoryCommitment.getLinkedCommitmentForTransaction(txId)).isNull()
    }

    @Test
    fun getCandidateTransactions_filtersArchivedAndLinkedAcrossAccounts() = runBlocking {
        val nowLocal = LocalDateTime.now().minusDays(2)
        val nowMillis = System.currentTimeMillis()

        val commitmentId = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Cloud Storage",
                type = RecurringType.SUBSCRIPTION,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.FIXED,
                amount = 15_000L,
                dueDayOfMonth = 15,
                startDate = nowMillis,
                nextDueDate = nowMillis,
                linkedAccountId = account1
            )
        )

        val linkedTxId = repository.insertTransaction(
            accountId = account1,
            amount = -15_000L,
            date = nowLocal,
            comment = "Linked receipt"
        ).id

        val unlinkedOtherAccTxId = repository.insertTransaction(
            accountId = account2,
            amount = -57_150L,
            date = nowLocal,
            comment = "Unlinked cross account"
        ).id

        val archivedTxId = repository.insertTransaction(
            accountId = archivedAccount,
            amount = -25_000L,
            date = nowLocal,
            comment = "Archived receipt"
        ).id

        repositoryCommitment.linkExistingTransaction(
            commitmentId = commitmentId,
            transactionId = linkedTxId,
            amount = 15_000L,
            paidDateMillis = nowMillis,
            advanceNextDue = false
        ).getOrThrow()

        val defaultCandidates = repositoryCommitment.getCandidateTransactions()
        assertThat(defaultCandidates.map { it.transactionId }).containsExactly(unlinkedOtherAccTxId)

        val withArchived = repositoryCommitment.getCandidateTransactions(includeArchivedAccounts = true)
        assertThat(withArchived.map { it.transactionId }).containsExactly(unlinkedOtherAccTxId, archivedTxId)

        val withLinked = repositoryCommitment.getCandidateTransactions(includeLinked = true)
        assertThat(withLinked.map { it.transactionId }).containsExactly(linkedTxId, unlinkedOtherAccTxId)
        assertThat(withLinked.first { it.transactionId == linkedTxId }.linkedCommitmentName)
            .isEqualTo("Cloud Storage")

        val searchByAmount = repositoryCommitment.getCandidateTransactions(searchQuery = "571.5")
        assertThat(searchByAmount.map { it.transactionId }).containsExactly(unlinkedOtherAccTxId)
    }

    @Test
    fun linkExistingTransaction_reassignsCommitmentAndPopulatesTransactionProjection() = runBlocking {
        val nowLocal = LocalDateTime.now().minusDays(1)
        val nowMillis = System.currentTimeMillis()

        val c1 = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Utility One",
                type = RecurringType.UTILITY,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.VARIABLE,
                amount = 0L,
                dueDayOfMonth = 5,
                startDate = nowMillis,
                nextDueDate = nowMillis,
                linkedAccountId = account1
            )
        )
        val c2 = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Utility Two",
                type = RecurringType.UTILITY,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.VARIABLE,
                amount = 0L,
                dueDayOfMonth = 5,
                startDate = nowMillis,
                nextDueDate = nowMillis,
                linkedAccountId = account2
            )
        )

        val txId = repository.insertTransaction(
            accountId = account2,
            amount = -49_800L,
            date = nowLocal,
            comment = "Cross-account utility payment"
        ).id

        repositoryCommitment.linkExistingTransaction(c1, txId, 49_800L, nowMillis, advanceNextDue = false).getOrThrow()
        assertThat(repositoryCommitment.getLinkedCommitmentForTransaction(txId)).isEqualTo(c1 to "Utility One")
        assertThat(queryTransactionCommitmentName(txId)).isEqualTo("Utility One")

        // Reassign the same transaction to Utility Two
        repositoryCommitment.linkExistingTransaction(c2, txId, 49_800L, nowMillis, advanceNextDue = false).getOrThrow()
        assertThat(repositoryCommitment.observePaymentsForCommitment(c1).first()).isEmpty()
        assertThat(repositoryCommitment.getLinkedCommitmentForTransaction(txId)).isEqualTo(c2 to "Utility Two")
        assertThat(queryTransactionCommitmentName(txId)).isEqualTo("Utility Two")

        // Unlink clears both link tables and Transaction2 projection
        repositoryCommitment.unlinkTransactionFromAllCommitments(txId)
        assertThat(repositoryCommitment.getLinkedCommitmentForTransaction(txId)).isNull()
        assertThat(queryTransactionCommitmentName(txId)).isNull()
    }

    @Test
    fun suggestedMatches_matchesPayeeAndReferenceNumber_andRespectsDismiss() = runBlocking {
        val nowLocal = LocalDateTime.now().minusDays(3)
        val nowMillis = System.currentTimeMillis()
        val payeeId = repository.requireParty("Vendor Alpha")

        val cByPayee = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Payee Matched Bill",
                type = RecurringType.SUBSCRIPTION,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.FIXED,
                amount = 10_000L,
                dueDayOfMonth = 1,
                startDate = nowMillis,
                nextDueDate = nowMillis,
                payeeId = payeeId
            )
        )

        val cByRef = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Meter Reference Bill",
                type = RecurringType.UTILITY,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.VARIABLE,
                amount = 0L,
                dueDayOfMonth = 5,
                startDate = nowMillis,
                nextDueDate = nowMillis,
                referenceNumber = "METER-9988"
            )
        )

        val txPayee = repository.insertTransaction(
            accountId = account1,
            amount = -10_000L,
            date = nowLocal,
            payeeId = payeeId,
            comment = "Auto renewal"
        ).id

        val txRef = repository.insertTransaction(
            accountId = account2,
            amount = -45_100L,
            date = nowLocal,
            comment = "Paid bill METER-9988 online"
        ).id

        val txAlreadyLinked = repository.insertTransaction(
            accountId = account1,
            amount = -12_000L,
            date = nowLocal,
            payeeId = payeeId,
            comment = "Already linked elsewhere"
        ).id
        val otherCommitment = repositoryCommitment.saveCommitment(
            RecurringCommitment(
                name = "Other Sub",
                type = RecurringType.OTHER,
                cycle = RecurringCycle.MONTHLY,
                amountMode = AmountMode.FIXED,
                amount = 12_000L,
                dueDayOfMonth = 2,
                startDate = nowMillis,
                nextDueDate = nowMillis
            )
        )
        repositoryCommitment.linkExistingTransaction(
            otherCommitment, txAlreadyLinked, 12_000L, nowMillis, advanceNextDue = false
        ).getOrThrow()

        val matches = repositoryCommitment.observeSuggestedMatches(lookbackDays = 30).first()
        assertThat(matches.any { it.commitment.id == cByPayee && it.transactionId == txPayee && it.matchReason.contains("Payee") }).isTrue()
        assertThat(matches.any { it.commitment.id == cByRef && it.transactionId == txRef && it.matchReason.contains("Reference") }).isTrue()
        assertThat(matches.none { it.transactionId == txAlreadyLinked }).isTrue()

        repositoryCommitment.dismissSuggestion(cByRef, txRef)
        val afterDismiss = repositoryCommitment.observeSuggestedMatches(lookbackDays = 30).first()
        assertThat(afterDismiss.none { it.commitment.id == cByRef && it.transactionId == txRef }).isTrue()
    }

    @Test
    fun legacyMigration_splitsMeters_distributesNullMeterPayments_andRepairsDatesIdempotently() {
        val db = provider.openHelperForTest.writableDatabase
        val zone = ZoneId.of("UTC")
        val nowMillis = LocalDate.of(2026, 12, 8).atStartOfDay(zone).toInstant().toEpochMilli()

        // Reset clean slate for migration verification
        db.execSQL("DELETE FROM recurring_payments")
        db.execSQL("DELETE FROM recurring_commitments")
        db.execSQL("DELETE FROM commitment_payments")
        db.execSQL("DELETE FROM utility_meters")
        db.execSQL("DELETE FROM subscriptions")
        db.execSQL("DELETE FROM insurance_policies")
        db.execSQL("DELETE FROM $TABLE_SETTINGS WHERE key IN ('legacy_commitments_migrated_v1', 'legacy_commitments_rebalanced_v2')")

        val year2036Millis = LocalDate.of(2036, 4, 15).atStartOfDay(zone).toInstant().toEpochMilli()
        val year2026Jan = LocalDate.of(2026, 1, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val paidDec5 = LocalDate.of(2026, 12, 5).atStartOfDay(zone).toInstant().toEpochMilli()

        // 1) Active insurance policy with corrupt far-future date + cancelled policy with stale PENDING row
        val activeInsId = db.insert("insurance_policies", 0, ContentValues().apply {
            put("policy_name", "Health Cover")
            put("policy_number", "POL-1001")
            put("insurer_name", "Insurer A")
            put("insurance_type", "HEALTH")
            put("premium_amount", 250_000L)
            put("frequency", "YEARLY")
            put("start_date", year2036Millis)
            put("due_day_of_month", 15)
            put("due_month", 4)
            put("status", "ACTIVE")
        })
        val cancelledInsId = db.insert("insurance_policies", 0, ContentValues().apply {
            put("policy_name", "Old Policy")
            put("insurer_name", "Insurer B")
            put("insurance_type", "TERM")
            put("premium_amount", 100_000L)
            put("frequency", "YEARLY")
            put("start_date", year2026Jan)
            put("due_day_of_month", 10)
            put("status", "CANCELLED")
        })
        db.insert("commitment_payments", 0, ContentValues().apply {
            put("commitment_type", "INSURANCE")
            put("commitment_id", cancelledInsId)
            put("due_date", year2026Jan)
            put("amount", 100_000L)
            put("status", "PENDING")
        })

        // 2) Utility subscription with 2 active meters + unassigned (meter_id IS NULL) PAID payments
        val utilitySubId = db.insert("subscriptions", 0, ContentValues().apply {
            put("service_name", "Electricity Board")
            put("billing_cycle", "MONTHLY")
            put("amount", 0L)
            put("start_date", year2026Jan)
            put("next_renewal_date", LocalDate.of(2026, 12, 5).atStartOfDay(zone).toInstant().toEpochMilli())
            put("status", "ACTIVE")
            put("is_variable_amount", 1)
        })
        db.insert("utility_meters", 0, ContentValues().apply {
            put("subscription_id", utilitySubId)
            put("meter_number", "MTR-111")
            put("meter_label", "Meter One")
            put("estimated_amount", 50_000L)
            put("created_at", nowMillis)
            put("is_active", 1)
        })
        db.insert("utility_meters", 0, ContentValues().apply {
            put("subscription_id", utilitySubId)
            put("meter_number", "MTR-222")
            put("meter_label", "Meter Two")
            put("estimated_amount", 30_000L)
            put("created_at", nowMillis + 1000L)
            put("is_active", 1)
        })
        val txA = repository.insertTransaction(
            accountId = account1,
            amount = -40_000L,
            date = LocalDateTime.of(2026, 12, 5, 10, 0)
        ).id
        val txB = repository.insertTransaction(
            accountId = account1,
            amount = -55_000L,
            date = LocalDateTime.of(2026, 12, 5, 11, 0)
        ).id
        db.insert("commitment_payments", 0, ContentValues().apply {
            put("commitment_type", "SUBSCRIPTION")
            put("commitment_id", utilitySubId)
            put("due_date", paidDec5)
            put("amount", 40_000L)
            put("paid_date", paidDec5)
            put("transaction_id", txA)
            put("status", "PAID")
        })
        db.insert("commitment_payments", 0, ContentValues().apply {
            put("commitment_type", "SUBSCRIPTION")
            put("commitment_id", utilitySubId)
            put("due_date", paidDec5)
            put("amount", 55_000L)
            put("paid_date", paidDec5)
            put("transaction_id", txB)
            put("status", "PAID")
        })

        // Run twice to ensure idempotency
        CommitmentMigrationHelper.ensureTablesAndMigrate(db, nowMillis, zone)
        CommitmentMigrationHelper.ensureTablesAndMigrate(db, nowMillis, zone)

        val migrated = runBlocking { repositoryCommitment.observeAllCommitments().first() }
        val health = migrated.first { it.name == "Health Cover" }
        val healthDueYear = Instant.ofEpochMilli(health.nextDueDate).atZone(ZoneOffset.UTC).year
        assertThat(healthDueYear).isLessThan(2030)
        assertThat(activeInsId).isGreaterThan(0L)

        // Cancelled policy's stale PENDING payment is dropped
        val oldPolicy = migrated.first { it.name == "Old Policy" }
        val oldPolicyPayments = runBlocking { repositoryCommitment.observePaymentsForCommitment(oldPolicy.id).first() }
        assertThat(oldPolicyPayments.none { it.status == PaymentRecordStatus.PENDING }).isTrue()

        // Two flat variable commitments created for the two meters (amount sanitized to 0)
        val meterOne = migrated.first { it.referenceNumber == "MTR-111" }
        val meterTwo = migrated.first { it.referenceNumber == "MTR-222" }
        assertThat(meterOne.amountMode).isEqualTo(AmountMode.VARIABLE)
        assertThat(meterTwo.amountMode).isEqualTo(AmountMode.VARIABLE)
        assertThat(meterOne.amount).isEqualTo(0L)
        assertThat(meterTwo.amount).isEqualTo(0L)

        // Two unassigned PAID payments distributed across the two meters rather than colliding on one
        val m1Payments = runBlocking { repositoryCommitment.observePaymentsForCommitment(meterOne.id).first() }
        val m2Payments = runBlocking { repositoryCommitment.observePaymentsForCommitment(meterTwo.id).first() }
        assertThat(m1Payments).hasSize(1)
        assertThat(m2Payments).hasSize(1)
    }

    private fun queryTransactionCommitmentName(transactionId: Long): String? {
        val projection = Transaction2.projection(
            isAggregate = false,
            grouping = Grouping.NONE,
            prefHandler = prefHandler,
            extended = true
        )
        return contentResolver.query(
            TransactionProvider.EXTENDED_URI,
            projection,
            "$KEY_ROWID = ?",
            arrayOf(transactionId.toString()),
            null
        )?.useAndMapToList { cursor ->
            Transaction2.fromCursor(
                currencyContext = currencyContext,
                cursor = cursor,
                grouping = Grouping.NONE,
                tags = emptyMap()
            ).commitmentName
        }?.firstOrNull()
    }
}
