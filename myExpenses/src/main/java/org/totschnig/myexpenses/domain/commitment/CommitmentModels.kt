package org.totschnig.myexpenses.domain.commitment

import androidx.compose.runtime.Immutable
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.Loan
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class RecurringType(val label: String) {
    BILL("Bill"),
    SUBSCRIPTION("Subscription"),
    INSURANCE("Insurance"),
    PREPAID("Prepaid"),
    OTHER("Other")
}

enum class RecurringCycle(val label: String, val shortLabel: String) {
    WEEKLY("Weekly", "Weekly"),
    MONTHLY("Monthly", "Monthly"),
    BI_MONTHLY("Bi-Monthly", "Every 2 mos"),
    QUARTERLY("Quarterly", "Quarterly"),
    HALF_YEARLY("Half-Yearly", "Every 6 mos"),
    YEARLY("Yearly", "Yearly"),
    MULTI_YEAR("Every N Years", "Multi-year"),
    CUSTOM_DAYS("Custom (Every N Days)", "Custom"),
    ONE_TIME("One-Time / Expiry Only", "One-time"),
    ON_DEMAND("On-Demand", "On-demand");

    fun displayLabel(customIntervalDays: Int?): String = when (this) {
        CUSTOM_DAYS -> "Every ${customIntervalDays?.coerceAtLeast(1) ?: 30} days"
        MULTI_YEAR -> {
            val yrs = customIntervalDays?.coerceAtLeast(1) ?: 2
            if (yrs == 1) "Yearly" else "Every $yrs years"
        }
        else -> shortLabel
    }
}

enum class AmountMode(val label: String) {
    FIXED("Fixed"),
    VARIABLE("Variable")
}

enum class CommitmentStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    CANCELLED("Cancelled")
}

enum class PaymentRecordStatus {
    PAID,
    SKIPPED
}

enum class UpcomingStatus {
    OVERDUE,
    DUE,
    PAID
}

@Immutable
data class RecurringCommitment(
    val id: Long = 0,
    val name: String,
    val type: RecurringType = RecurringType.BILL,
    val status: CommitmentStatus = CommitmentStatus.ACTIVE,
    val cycle: RecurringCycle = RecurringCycle.MONTHLY,
    val customIntervalDays: Int? = null,
    val amountMode: AmountMode = AmountMode.FIXED,
    val amount: Long = 0L,
    val nextDueDate: Long? = null,
    val referenceNumber: String? = null,
    val linkedAccountId: Long? = null,
    val categoryId: Long? = null,
    val payeeId: Long? = null,
    val autoDebit: Boolean = false,
    val cancelBeforeRenewal: Boolean = false,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    // Enriched read-only display metadata from joins
    val lastPaidDate: Long? = null,
    val lastPaidAmount: Long? = null,
    val paidCount: Int = 0,
    val accountLabel: String? = null,
    val categoryLabel: String? = null,
    val payeeName: String? = null
) {
    val displayAmount: Long
        get() = if (amountMode == AmountMode.FIXED) amount else 0L

    val isEstimatedAmount: Boolean
        get() = false

    val cycleLabel: String
        get() = cycle.displayLabel(customIntervalDays)
}

@Immutable
data class RecurringPayment(
    val id: Long = 0,
    val commitmentId: Long,
    val dueDate: Long? = null,
    val paidDate: Long,
    val amount: Long,
    val status: PaymentRecordStatus = PaymentRecordStatus.PAID,
    val transactionId: Long? = null,
    val notes: String? = null
)

@Immutable
data class SuggestedTransactionMatch(
    val commitmentId: Long,
    val commitmentName: String,
    val commitmentType: RecurringType,
    val transactionId: Long,
    val transactionDateMillis: Long,
    val transactionAmount: Long,
    val payeeName: String? = null,
    val categoryLabel: String? = null,
    val accountLabel: String? = null,
    val comment: String? = null
)

@Immutable
data class CandidateTransaction(
    val id: Long,
    val dateMillis: Long,
    val amount: Long,
    val accountLabel: String? = null,
    val payeeName: String? = null,
    val categoryLabel: String? = null,
    val comment: String? = null,
    val linkedCommitmentName: String? = null
)

@Immutable
data class DueCommitmentInfo(
    val commitment: RecurringCommitment,
    val accountLabel: String?,
    val dueDate: Long,
    val amount: Long
)

@Immutable
sealed interface UpcomingRow {
    val stableKey: String
    val title: String
    val dueDate: Long
    val amount: Long
    val isEstimated: Boolean
    val status: UpcomingStatus

    @Immutable
    data class LoanEmiRow(
        val loan: Loan,
        val installment: EmiInstallment,
        override val dueDate: Long,
        override val amount: Long,
        override val status: UpcomingStatus,
        val accountLabel: String? = null
    ) : UpcomingRow {
        override val stableKey: String = "loan_${loan.id}_inst_${installment.id}"
        override val title: String = loan.label
        override val isEstimated: Boolean = false
    }

    @Immutable
    data class RecurringRow(
        val commitment: RecurringCommitment,
        override val dueDate: Long,
        override val amount: Long,
        override val isEstimated: Boolean,
        override val status: UpcomingStatus,
        val payment: RecurringPayment? = null,
        val isProjected: Boolean = false
    ) : UpcomingRow {
        override val stableKey: String = when {
            payment != null -> "rec_pay_${payment.id}"
            else -> "rec_${commitment.id}_due_$dueDate"
        }
        override val title: String = commitment.name
    }

    @Immutable
    data class CreditCardBillRow(
        val statement: CreditCardStatement,
        override val dueDate: Long,
        override val amount: Long,
        override val status: UpcomingStatus
    ) : UpcomingRow {
        override val stableKey: String = "cc_stmt_${statement.id}"
        override val title: String = statement.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card Bill"
        override val isEstimated: Boolean = false
    }
}

@Immutable
data class MonthlyRunwaySummary(
    val paidTotal: Long = 0L,
    val remainingFixedTotal: Long = 0L,
    val remainingEstimatedTotal: Long = 0L,
    val overdueCount: Int = 0,
    val dueCount: Int = 0,
    val paidCount: Int = 0
) {
    val remainingTotal: Long get() = remainingFixedTotal + remainingEstimatedTotal
    val grandTotal: Long get() = paidTotal + remainingTotal
}

/**
 * Pure schedule & date calculation helpers for recurring commitments.
 * Strictly advances one cycle at a time — never loops over historical payments.
 */
object CommitmentSchedule {

    fun toLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun toStartOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    /**
     * Advances [baseMillis] by exactly one [cycle]. Returns null for [RecurringCycle.ON_DEMAND].
     */
    fun advanceDate(
        baseMillis: Long,
        cycle: RecurringCycle,
        customIntervalDays: Int? = null,
        anchorDayOfMonth: Int? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (cycle == RecurringCycle.ON_DEMAND || cycle == RecurringCycle.ONE_TIME) return null
        val baseDate = toLocalDate(baseMillis, zoneId)
        val nextDate = when (cycle) {
            RecurringCycle.WEEKLY -> baseDate.plusWeeks(1)
            RecurringCycle.MONTHLY -> applyAnchorDay(baseDate.plusMonths(1), anchorDayOfMonth)
            RecurringCycle.BI_MONTHLY -> applyAnchorDay(baseDate.plusMonths(2), anchorDayOfMonth)
            RecurringCycle.QUARTERLY -> applyAnchorDay(baseDate.plusMonths(3), anchorDayOfMonth)
            RecurringCycle.HALF_YEARLY -> applyAnchorDay(baseDate.plusMonths(6), anchorDayOfMonth)
            RecurringCycle.YEARLY -> applyAnchorDay(baseDate.plusYears(1), anchorDayOfMonth)
            RecurringCycle.MULTI_YEAR -> applyAnchorDay(
                baseDate.plusYears((customIntervalDays ?: 2).coerceAtLeast(1).toLong()),
                anchorDayOfMonth
            )
            RecurringCycle.CUSTOM_DAYS -> baseDate.plusDays((customIntervalDays ?: 30).coerceAtLeast(1).toLong())
            RecurringCycle.ONE_TIME, RecurringCycle.ON_DEMAND -> return null
        }
        return toStartOfDayMillis(nextDate, zoneId)
    }

    /**
     * Computes the next due date after confirming a payment for [commitment].
     * - For [RecurringCycle.CUSTOM_DAYS], advances N days from [paidDateMillis] (validity starts when recharged/paid).
     * - For calendar cycles, advances 1 cycle from the scheduled [dueDateMillis] (or [paidDateMillis] if none),
     *   ensuring the resulting due date is not older than [paidDateMillis].
     */
    fun nextDueDateAfterPayment(
        cycle: RecurringCycle,
        customIntervalDays: Int?,
        currentDueDateMillis: Long?,
        paidDateMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (cycle == RecurringCycle.ON_DEMAND || cycle == RecurringCycle.ONE_TIME) return null
        if (cycle == RecurringCycle.CUSTOM_DAYS) {
            return advanceDate(paidDateMillis, cycle, customIntervalDays, null, zoneId)
        }
        val base = currentDueDateMillis ?: paidDateMillis
        val anchorDay = toLocalDate(base, zoneId).dayOfMonth
        var next = advanceDate(base, cycle, customIntervalDays, anchorDay, zoneId) ?: return null
        // If paying a severely overdue cycle (e.g., 3 months late), step forward until after paidDate
        // capped to avoid any runaway loop.
        var safety = 0
        while (next <= paidDateMillis && safety < 24) {
            next = advanceDate(next, cycle, customIntervalDays, anchorDay, zoneId) ?: break
            safety++
        }
        return next
    }

    /**
     * Repairs or validates a next due date generically during migration.
     * Prevents drifted future dates (e.g., years ahead of the last paid cycle).
     */
    fun computeSafeNextDueDate(
        cycle: RecurringCycle,
        customIntervalDays: Int?,
        lastPaidMillis: Long?,
        rawNextDueMillis: Long?,
        anchorDayOfMonth: Int? = null,
        fallbackMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (cycle == RecurringCycle.ON_DEMAND) return null
        if (lastPaidMillis != null && lastPaidMillis > 0L) {
            val expected = advanceDate(lastPaidMillis, cycle, customIntervalDays, anchorDayOfMonth, zoneId)
                ?: return null
            val upperBound = advanceDate(expected, cycle, customIntervalDays, anchorDayOfMonth, zoneId)
                ?: expected
            return if (rawNextDueMillis != null &&
                rawNextDueMillis > lastPaidMillis &&
                rawNextDueMillis <= upperBound
            ) {
                rawNextDueMillis
            } else {
                expected
            }
        }
        if (rawNextDueMillis != null && rawNextDueMillis > 0L) {
            val maxReasonable = toStartOfDayMillis(
                toLocalDate(fallbackMillis, zoneId).plusYears(
                    if (cycle == RecurringCycle.MULTI_YEAR || cycle == RecurringCycle.ONE_TIME) 15 else 2
                ),
                zoneId
            )
            if (rawNextDueMillis <= maxReasonable) {
                return rawNextDueMillis
            }
        }
        return advanceDate(fallbackMillis, cycle, customIntervalDays, anchorDayOfMonth, zoneId)
            ?: fallbackMillis
    }

    /**
     * Projects due dates falling within [targetMonth] for a future-month preview
     * without mutating or inserting database rows.
     */
    fun projectDueDatesInMonth(
        nextDueMillis: Long,
        cycle: RecurringCycle,
        customIntervalDays: Int?,
        targetMonth: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Long> {
        if (cycle == RecurringCycle.ON_DEMAND || cycle == RecurringCycle.ONE_TIME) return emptyList()
        val firstDue = toLocalDate(nextDueMillis, zoneId)
        val monthStart = targetMonth.atDay(1)
        val monthEnd = targetMonth.atEndOfMonth()
        if (firstDue.isAfter(monthEnd)) return emptyList()

        val results = mutableListOf<Long>()
        val anchorDay = firstDue.dayOfMonth
        var cursor = nextDueMillis
        var guard = 0
        while (guard < 60) {
            val d = toLocalDate(cursor, zoneId)
            if (d.isAfter(monthEnd)) break
            if (!d.isBefore(monthStart)) {
                results.add(cursor)
            }
            cursor = advanceDate(cursor, cycle, customIntervalDays, anchorDay, zoneId) ?: break
            guard++
        }
        return results
    }

    fun daysBetween(fromMillis: Long, toMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        ChronoUnit.DAYS.between(toLocalDate(fromMillis, zoneId), toLocalDate(toMillis, zoneId))

    private fun applyAnchorDay(date: LocalDate, anchorDay: Int?): LocalDate {
        if (anchorDay == null || anchorDay <= 0) return date
        return date.withDayOfMonth(anchorDay.coerceAtMost(date.lengthOfMonth()))
    }
}
