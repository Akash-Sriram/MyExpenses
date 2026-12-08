package org.totschnig.myexpenses.domain.commitment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CommitmentScheduleTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    private fun millisOf(year: Int, month: Int, day: Int): Long =
        CommitmentSchedule.toStartOfDayMillis(LocalDate.of(year, month, day), zone)

    @Test
    fun advanceDate_handlesAllCycles() {
        val base = millisOf(2026, 1, 15)

        assertEquals(millisOf(2026, 1, 22), CommitmentSchedule.advanceDate(base, RecurringCycle.WEEKLY, null, null, zone))
        assertEquals(millisOf(2026, 2, 15), CommitmentSchedule.advanceDate(base, RecurringCycle.MONTHLY, null, 15, zone))
        assertEquals(millisOf(2026, 3, 15), CommitmentSchedule.advanceDate(base, RecurringCycle.BI_MONTHLY, null, 15, zone))
        assertEquals(millisOf(2026, 4, 15), CommitmentSchedule.advanceDate(base, RecurringCycle.QUARTERLY, null, 15, zone))
        assertEquals(millisOf(2026, 7, 15), CommitmentSchedule.advanceDate(base, RecurringCycle.HALF_YEARLY, null, 15, zone))
        assertEquals(millisOf(2027, 1, 15), CommitmentSchedule.advanceDate(base, RecurringCycle.YEARLY, null, 15, zone))
        assertEquals(millisOf(2026, 4, 9), CommitmentSchedule.advanceDate(base, RecurringCycle.CUSTOM_DAYS, 84, null, zone))
        assertNull(CommitmentSchedule.advanceDate(base, RecurringCycle.ON_DEMAND, null, null, zone))
    }

    @Test
    fun advanceDate_clampsMonthEndDaysCleanly() {
        val jan31 = millisOf(2026, 1, 31)
        val feb = CommitmentSchedule.advanceDate(jan31, RecurringCycle.MONTHLY, null, 31, zone)
        assertEquals(millisOf(2026, 2, 28), feb)
    }

    @Test
    fun nextDueDateAfterPayment_customDaysStartsFromPaidDate() {
        val oldDue = millisOf(2026, 10, 1)
        val paidLate = millisOf(2026, 10, 10)
        val next = CommitmentSchedule.nextDueDateAfterPayment(
            cycle = RecurringCycle.CUSTOM_DAYS,
            customIntervalDays = 28,
            currentDueDateMillis = oldDue,
            paidDateMillis = paidLate,
            zoneId = zone
        )
        assertEquals(millisOf(2026, 11, 7), next)
    }

    @Test
    fun nextDueDateAfterPayment_calendarCycleAdvancesOnce() {
        val due = millisOf(2026, 12, 8)
        val paidOnTime = millisOf(2026, 12, 7)
        val next = CommitmentSchedule.nextDueDateAfterPayment(
            cycle = RecurringCycle.MONTHLY,
            customIntervalDays = null,
            currentDueDateMillis = due,
            paidDateMillis = paidOnTime,
            zoneId = zone
        )
        assertEquals(millisOf(2027, 1, 8), next)
    }

    @Test
    fun computeSafeNextDueDate_repairsDriftedFarFutureDates() {
        val lastPaid = millisOf(2026, 11, 8)
        val driftedYear2036 = millisOf(2036, 10, 8)

        val repaired = CommitmentSchedule.computeSafeNextDueDate(
            cycle = RecurringCycle.MONTHLY,
            customIntervalDays = null,
            lastPaidMillis = lastPaid,
            rawNextDueMillis = driftedYear2036,
            fallbackMillis = millisOf(2026, 12, 8),
            zoneId = zone
        )
        assertEquals(millisOf(2026, 12, 8), repaired)
    }

    @Test
    fun computeSafeNextDueDate_repairsBiMonthlyDriftedYear2044() {
        val lastPaid = millisOf(2026, 12, 8)
        val driftedYear2044 = millisOf(2044, 2, 8)

        val repaired = CommitmentSchedule.computeSafeNextDueDate(
            cycle = RecurringCycle.BI_MONTHLY,
            customIntervalDays = null,
            lastPaidMillis = lastPaid,
            rawNextDueMillis = driftedYear2044,
            fallbackMillis = millisOf(2026, 12, 8),
            zoneId = zone
        )
        assertEquals(millisOf(2027, 2, 8), repaired)
    }

    @Test
    fun computeSafeNextDueDate_preservesValidUpcomingDate() {
        val lastPaid = millisOf(2026, 11, 23)
        val validNext = millisOf(2026, 12, 23)

        val result = CommitmentSchedule.computeSafeNextDueDate(
            cycle = RecurringCycle.MONTHLY,
            customIntervalDays = null,
            lastPaidMillis = lastPaid,
            rawNextDueMillis = validNext,
            fallbackMillis = millisOf(2026, 12, 8),
            zoneId = zone
        )
        assertEquals(validNext, result)
    }

    @Test
    fun projectDueDatesInMonth_projectsFutureMonthlyAndWeeklyCycles() {
        val dec5 = millisOf(2026, 12, 5)
        val feb2027 = CommitmentSchedule.projectDueDatesInMonth(
            nextDueMillis = dec5,
            cycle = RecurringCycle.MONTHLY,
            customIntervalDays = null,
            targetMonth = YearMonth.of(2027, 2),
            zoneId = zone
        )
        assertEquals(listOf(millisOf(2027, 2, 5)), feb2027)

        val weeklyJan2027 = CommitmentSchedule.projectDueDatesInMonth(
            nextDueMillis = millisOf(2026, 12, 28),
            cycle = RecurringCycle.WEEKLY,
            customIntervalDays = null,
            targetMonth = YearMonth.of(2027, 1),
            zoneId = zone
        )
        assertEquals(4, weeklyJan2027.size)
        assertTrue(weeklyJan2027.contains(millisOf(2027, 1, 4)))
        assertTrue(weeklyJan2027.contains(millisOf(2027, 1, 25)))
    }
}
