package org.totschnig.myexpenses.reconcile

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BillPdfParserTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun parseStatementSummary_handlesMultiLineLayoutAndBacktickRupee() {
        val sampleText = """
            CREDIT CARD STATEMENT
            STATEMENT DATE
            All communications are sent to your registered email
            December 12, 2026
            PAYMENT DUE DATE
            To update mobile number, visit nearest branch
            Click here to access One View Statement
            December 30, 2026
            STATEMENT SUMMARY
            Total Amount due
            Previous Balance
            =
            `3,990.00
            Minimum Amount due
            `200.00
        """.trimIndent()

        val result = BillPdfHelper.parseStatementSummary(sampleText, zone)

        assertThat(result.statementDateMillis).isEqualTo(
            LocalDate.of(2026, 12, 12).atStartOfDay(zone).toInstant().toEpochMilli()
        )
        assertThat(result.dueDateMillis).isEqualTo(
            LocalDate.of(2026, 12, 30).atStartOfDay(zone).toInstant().toEpochMilli()
        )
        assertThat(result.totalAmountDuePaise).isEqualTo(399_000L)
        assertThat(result.minimumAmountDuePaise).isEqualTo(20_000L)
    }

    @Test
    fun parseStatementSummary_handlesInlineNumericDatesAndRsPrefix() {
        val sampleText = """
            Bill Date: 05-Dec-2026
            Payment Due Date: 23/12/2026
            Total Amount Due: Rs. 12,450.75
            Minimum Amount Due: ₹625.00
        """.trimIndent()

        val result = BillPdfHelper.parseStatementSummary(sampleText, zone)

        assertThat(result.statementDateMillis).isEqualTo(
            LocalDate.of(2026, 12, 5).atStartOfDay(zone).toInstant().toEpochMilli()
        )
        assertThat(result.dueDateMillis).isEqualTo(
            LocalDate.of(2026, 12, 23).atStartOfDay(zone).toInstant().toEpochMilli()
        )
        assertThat(result.totalAmountDuePaise).isEqualTo(1_245_075L)
        assertThat(result.minimumAmountDuePaise).isEqualTo(62_500L)
    }
}
