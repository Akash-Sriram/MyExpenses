package org.totschnig.myexpenses.db2

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.totschnig.myexpenses.BaseTestWithRepository
import org.totschnig.myexpenses.domain.loan.CreditCardDetail
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.model.PREDEFINED_NAME_BANK
import org.totschnig.myexpenses.model.PREDEFINED_NAME_CCARD
import org.totschnig.myexpenses.provider.TransactionProvider

@RunWith(RobolectricTestRunner::class)
class RepositoryCreditCardStatementTest : BaseTestWithRepository() {

    private lateinit var provider: TransactionProvider
    private lateinit var repositoryCreditCard: RepositoryCreditCard
    private var bankAccountId: Long = 0L
    private var cardAccountId: Long = 0L

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(TransactionProvider::class.java).create().get()
        repositoryCreditCard = application.appComponent.repositoryCreditCard()
        bankAccountId = insertAccount(
            label = "Primary Bank",
            openingBalance = 500_000L,
            accountType = PREDEFINED_NAME_BANK
        )
        cardAccountId = insertAccount(
            label = "Retail Card",
            openingBalance = -48_900L,
            accountType = PREDEFINED_NAME_CCARD
        )
    }

    @Test
    fun saveCreditCardDetail_persistsCardLast4() = runBlocking {
        repositoryCreditCard.saveCreditCardDetail(
            CreditCardDetail(
                accountId = cardAccountId,
                statementDayOfMonth = 12,
                dueDayOfMonth = 30,
                creditLimit = 10_000_000L,
                cardLast4 = "9001"
            )
        )

        val loaded = repositoryCreditCard.getCreditCardDetails(cardAccountId).first()
        assertThat(loaded).isNotNull()
        assertThat(loaded!!.cardLast4).isEqualTo("9001")
    }

    @Test
    fun saveAndPayStatement_createsTransferAndMarksPaid_thenUnmarkAndDelete() = runBlocking {
        val stmtDate = 1_797_033_600_000L // Dec 12, 2026
        val dueDate = 1_798_588_800_000L  // Dec 30, 2026
        val stmtId = repositoryCreditCard.saveStatement(
            CreditCardStatement(
                accountId = cardAccountId,
                statementDate = stmtDate,
                dueDate = dueDate,
                totalDueAmount = 48_900L,
                minDueAmount = 10_000L
            )
        )
        assertThat(stmtId).isGreaterThan(0L)

        val payResult = repositoryCreditCard.payStatement(
            statementId = stmtId,
            fromAccountId = bankAccountId,
            amount = 48_900L,
            paidDateMillis = dueDate
        )
        assertThat(payResult.isSuccess).isTrue()
        val txId = payResult.getOrThrow()
        assertThat(txId).isGreaterThan(0L)

        val paidStmt = repositoryCreditCard.observeAllStatements().first().first { it.id == stmtId }
        assertThat(paidStmt.isPaid).isTrue()
        assertThat(paidStmt.paymentTransactionId).isEqualTo(txId)

        // Candidate payment transactions should include the Bank -> CC transfer
        val candidates = repositoryCreditCard.getCandidatePaymentTransactions(cardAccountId)
        assertThat(candidates.any { it.id == txId }).isTrue()

        // Unmark and link manually
        assertThat(repositoryCreditCard.unmarkStatementPaid(stmtId).isSuccess).isTrue()
        val unmarked = repositoryCreditCard.observeAllStatements().first().first { it.id == stmtId }
        assertThat(unmarked.isPaid).isFalse()
        assertThat(unmarked.paymentTransactionId).isNull()

        assertThat(
            repositoryCreditCard.linkTransferToStatement(
                statementId = stmtId,
                transactionId = txId
            ).isSuccess
        ).isTrue()
        val relinked = repositoryCreditCard.observeAllStatements().first().first { it.id == stmtId }
        assertThat(relinked.isPaid).isTrue()
        assertThat(relinked.paymentTransactionId).isEqualTo(txId)
        assertThat(repositoryCreditCard.getLinkedStatementForTransaction(txId)?.first).isEqualTo(stmtId)

        repositoryCreditCard.unlinkTransactionFromAllStatements(txId)
        assertThat(repositoryCreditCard.getLinkedStatementForTransaction(txId)).isNull()

        // Delete statement
        assertThat(repositoryCreditCard.deleteStatement(stmtId).isSuccess).isTrue()
        assertThat(repositoryCreditCard.observeAllStatements().first().none { it.id == stmtId }).isTrue()
    }
}
