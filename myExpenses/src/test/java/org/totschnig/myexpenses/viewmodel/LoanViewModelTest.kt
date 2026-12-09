package org.totschnig.myexpenses.viewmodel

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.commitment.UpcomingRow
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_SEALED
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.TransactionProvider
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LoanViewModelTest : BaseViewModelTest() {

    private lateinit var provider: TransactionProvider
    private lateinit var viewModel: LoanViewModel
    private var checkingId: Long = 0L
    private var sealedAccountId: Long = 0L

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(TransactionProvider::class.java).create().get()
        checkingId = insertAccount("Checking Account", openingBalance = 100_000L)
        sealedAccountId = insertAccount("Archived Account", openingBalance = 50_000L)
        provider.openHelperForTest.writableDatabase.execSQL(
            "UPDATE $TABLE_ACCOUNTS SET $KEY_SEALED = 1 WHERE $KEY_ROWID = $sealedAccountId"
        )
        contentResolver.notifyChange(TransactionProvider.ACCOUNTS_URI, null, 0)
        viewModel = LoanViewModel(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun accounts_excludesSealedAccounts_whileAllAccountsIncludesThem() {
        val all = awaitState(viewModel.allAccounts) { list ->
            list.any { it.id == sealedAccountId } && list.any { it.id == checkingId }
        }
        val active = awaitState(viewModel.accounts) { list ->
            list.any { it.id == checkingId }
        }

        assertThat(all.map { it.id }).containsAtLeast(checkingId, sealedAccountId)
        assertThat(active.map { it.id }).contains(checkingId)
        assertThat(active.map { it.id }).doesNotContain(sealedAccountId)
    }

    @Test
    fun upcomingState_groupsOverdueDuePaidAndWatchlist_andNavigatesMonths() {
        val repoCommitment = application.appComponent.repositoryCommitment()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val currentMonth = YearMonth.from(today)
        val yesterdayMillis = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val monthEndMillis = currentMonth.atEndOfMonth().atStartOfDay(zone).toInstant().toEpochMilli()

        runBlocking {
            // 1) Overdue fixed commitment
            repoCommitment.saveCommitment(
                RecurringCommitment(
                    name = "Overdue Utility",
                    type = RecurringType.BILL,
                    cycle = RecurringCycle.MONTHLY,
                    amountMode = AmountMode.FIXED,
                    amount = 25_000L,
                    nextDueDate = yesterdayMillis,
                    linkedAccountId = checkingId,
                    status = CommitmentStatus.ACTIVE
                )
            )

            // 2) Due-this-month variable commitment flagged on Watchlist
            repoCommitment.saveCommitment(
                RecurringCommitment(
                    name = "Variable Watchlist Sub",
                    type = RecurringType.SUBSCRIPTION,
                    cycle = RecurringCycle.MONTHLY,
                    amountMode = AmountMode.VARIABLE,
                    amount = 0L,
                    nextDueDate = monthEndMillis,
                    linkedAccountId = checkingId,
                    cancelBeforeRenewal = true,
                    status = CommitmentStatus.ACTIVE
                )
            )

            // 3) Paid-this-month fixed commitment
            val paidSubId = repoCommitment.saveCommitment(
                RecurringCommitment(
                    name = "Paid Streaming",
                    type = RecurringType.SUBSCRIPTION,
                    cycle = RecurringCycle.MONTHLY,
                    amountMode = AmountMode.FIXED,
                    amount = 49_900L,
                    nextDueDate = todayMillis,
                    linkedAccountId = checkingId,
                    status = CommitmentStatus.ACTIVE
                )
            )
            repoCommitment.recordPayment(
                commitmentId = paidSubId,
                amount = 49_900L,
                paidDateMillis = todayMillis,
                createTransaction = false,
                accountId = checkingId,
                zoneId = zone
            ).getOrThrow()
        }

        val state = awaitState(viewModel.upcomingState) { s ->
            s.overdue.isNotEmpty() && s.dueThisMonth.isNotEmpty() && s.paidThisMonth.isNotEmpty()
        }

        assertThat(state.isCurrentMonth).isTrue()
        assertThat(state.overdue.map { it.title }).containsExactly("Overdue Utility")
        assertThat(state.dueThisMonth.map { it.title }).containsExactly("Variable Watchlist Sub")
        val dueVarRow = state.dueThisMonth.first() as UpcomingRow.RecurringRow
        assertThat(dueVarRow.amount).isEqualTo(0L)
        assertThat(dueVarRow.isEstimated).isFalse()

        assertThat(state.paidThisMonth.map { it.title }).containsExactly("Paid Streaming")
        assertThat(state.watchlist.map { it.name }).containsExactly("Variable Watchlist Sub")
        assertThat(state.summary.paidTotal).isEqualTo(49_900L)
        assertThat(state.summary.remainingFixedTotal).isEqualTo(25_000L)
        assertThat(state.summary.remainingEstimatedTotal).isEqualTo(0L)
        assertThat(state.summary.overdueCount).isEqualTo(1)
        assertThat(state.summary.dueCount).isEqualTo(1)
        assertThat(state.summary.paidCount).isEqualTo(1)

        // Month navigation
        viewModel.nextMonth()
        val nextMonthState = awaitState(viewModel.upcomingState) {
            it.month == currentMonth.plusMonths(1)
        }
        assertThat(nextMonthState.isCurrentMonth).isFalse()
        assertThat(nextMonthState.summary.remainingEstimatedTotal).isEqualTo(0L)

        viewModel.resetToCurrentMonth()
        val resetState = awaitState(viewModel.upcomingState) {
            it.month == currentMonth
        }
        assertThat(resetState.isCurrentMonth).isTrue()
    }

    private fun <T> awaitState(
        flow: StateFlow<T>,
        timeoutMillis: Long = 10_000L,
        predicate: (T) -> Boolean
    ): T {
        var latest: T = flow.value
        val job = CoroutineScope(Dispatchers.Main.immediate).launch {
            flow.collect { latest = it }
        }
        try {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (!predicate(latest) && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            if (!predicate(latest)) {
                throw AssertionError("Timed out waiting for StateFlow condition. Last value: $latest")
            }
            return latest
        } finally {
            job.cancel()
        }
    }
}
