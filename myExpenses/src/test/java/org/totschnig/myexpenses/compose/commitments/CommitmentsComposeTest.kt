package org.totschnig.myexpenses.compose.commitments

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CandidateTransaction
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.MonthlyRunwaySummary
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.commitment.SuggestedTransactionMatch
import org.totschnig.myexpenses.domain.commitment.UpcomingRow
import org.totschnig.myexpenses.domain.commitment.UpcomingStatus
import org.totschnig.myexpenses.viewmodel.UpcomingMonthUiState
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@org.robolectric.annotation.Config(qualifiers = "w411dp-h891dp")
class CommitmentsComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val bankAccount = AccountMinimal(1L, "Bank A", "INR", null, null)
    private val walletAccount = AccountMinimal(2L, "Wallet B", "INR", null, null)
    private val archivedAccount = AccountMinimal(3L, "Old Card", "INR", null, null)

    @Test
    fun addEditDialog_variableHidesAmountInput_andFixedSavesParsedAmount() {
        var savedCommitment: RecurringCommitment? = null

        composeRule.setContent {
            MaterialTheme {
                AddEditCommitmentDialog(
                    initial = null,
                    accounts = listOf(bankAccount),
                    categories = emptyList(),
                    payees = emptyList(),
                    onDismiss = {},
                    onSave = { savedCommitment = it }
                )
            }
        }

        // Fixed mode shows Amount input by default, and Add does not save until Name is entered
        composeRule.onNodeWithText("Amount (₹)").assertExists()
        composeRule.onNodeWithText("Add").performClick()
        assertThat(savedCommitment).isNull()

        // Switching to Variable removes the estimated amount input
        composeRule.onNodeWithText("Variable").performScrollTo().performClick()
        composeRule.onNodeWithText("Amount (₹)").assertDoesNotExist()

        // Switching back to Fixed allows entering Name + Amount and saving
        composeRule.onNodeWithText("Fixed").performScrollTo().performClick()
        composeRule.onNodeWithText("Amount (₹)").assertExists()
        composeRule.onNodeWithText("Name").performScrollTo().performTextInput("Fiber Net")
        composeRule.onNodeWithText("Amount (₹)").performScrollTo().performTextInput("799")
        composeRule.onNodeWithText("Add").assertIsEnabled().performClick()

        assertThat(savedCommitment).isNotNull()
        assertThat(savedCommitment!!.name).isEqualTo("Fiber Net")
        assertThat(savedCommitment!!.amountMode).isEqualTo(AmountMode.FIXED)
        assertThat(savedCommitment!!.amount).isEqualTo(79_900L)
    }

    @Test
    fun payCommitmentDialog_requiresPositiveAmountAndConfirms() {
        var confirmedAmount: Long? = null

        composeRule.setContent {
            MaterialTheme {
                PayCommitmentDialog(
                    title = "Utility Bill",
                    initialAmountPaise = 0L,
                    defaultAccountId = bankAccount.id,
                    accounts = listOf(bankAccount, walletAccount),
                    onDismiss = {},
                    onConfirm = { amountPaise, _, _, _, _ -> confirmedAmount = amountPaise }
                )
            }
        }

        composeRule.onNodeWithText("Confirm Paid").assertIsNotEnabled()
        composeRule.onNodeWithText("Amount (₹)").performTextInput("451")
        composeRule.onNodeWithText("Confirm Paid").assertIsEnabled().performClick()

        assertThat(confirmedAmount).isEqualTo(45_100L)
    }

    @Test
    fun linkTransactionDialog_togglesArchivedAndLinked_andSelectsCandidate() {
        val nowMillis = System.currentTimeMillis()
        val unlinked = CandidateTransaction(101L, nowMillis, 49_800L, "Wallet B", "Vendor One", comment = "Power bill")
        val archivedTx = CandidateTransaction(102L, nowMillis, 12_000L, "Old Card", "Vendor Two", comment = "Archived bill")
        val linkedTx = CandidateTransaction(103L, nowMillis, 99_900L, "Bank A", "Vendor Three", linkedCommitmentName = "Existing Plan")

        var selected: CandidateTransaction? = null

        composeRule.setContent {
            MaterialTheme {
                LinkTransactionDialog(
                    title = "Power Utility",
                    activeAccounts = listOf(bankAccount, walletAccount),
                    allAccounts = listOf(bankAccount, walletAccount, archivedAccount),
                    loadCandidates = { _, _, includeArchived, includeLinked ->
                        buildList {
                            add(unlinked)
                            if (includeArchived) add(archivedTx)
                            if (includeLinked) add(linkedTx)
                        }
                    },
                    onDismiss = {},
                    onSelect = { selected = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bank A").assertExists()
        composeRule.onNodeWithText("Wallet B").assertExists()
        composeRule.onNodeWithText("Old Card").assertDoesNotExist()
        composeRule.onNodeWithText("Vendor One").assertExists()
        composeRule.onNodeWithText("Vendor Two").assertDoesNotExist()
        composeRule.onNodeWithText("Vendor Three").assertDoesNotExist()

        // Toggle Archived (1) chip (scroll horizontally inside AlertDialog chip row first)
        composeRule.onNodeWithText("Archived (1)").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Hide Archived").assertExists()
        composeRule.onNodeWithText("Old Card").performScrollTo().assertExists()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText("2 transactions", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Vendor Two"))
        composeRule.onNodeWithText("Vendor Two").assertExists()

        // Toggle Include Linked chip and select already-linked row
        composeRule.onNodeWithText("Include Linked").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText("3 transactions", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Vendor Three"))
        composeRule.onNodeWithText("Vendor Three").assertExists().performClick()

        assertThat(selected?.id).isEqualTo(linkedTx.id)
    }

    @Test
    fun upcomingTab_rendersSuggestionsAndVariableWithoutEstimate_andTriggersActions() {
        val nowMillis = System.currentTimeMillis()
        val overdueCommitment = RecurringCommitment(
            id = 1L,
            name = "Overdue Fixed",
            type = RecurringType.SUBSCRIPTION,
            cycle = RecurringCycle.MONTHLY,
            amountMode = AmountMode.FIXED,
            amount = 50_000L,
            nextDueDate = nowMillis - 86_400_000L
        )
        val variableCommitment = RecurringCommitment(
            id = 2L,
            name = "Variable Bill",
            type = RecurringType.BILL,
            cycle = RecurringCycle.MONTHLY,
            amountMode = AmountMode.VARIABLE,
            amount = 0L,
            nextDueDate = nowMillis
        )
        val suggestion = SuggestedTransactionMatch(
            commitmentId = 2L,
            commitmentName = "Variable Bill",
            commitmentType = RecurringType.BILL,
            transactionId = 501L,
            transactionDateMillis = nowMillis,
            transactionAmount = 31_200L,
            payeeName = "Utility Co"
        )

        var linkedMatch: SuggestedTransactionMatch? = null
        var dismissedMatch: SuggestedTransactionMatch? = null
        var paidTarget: RecurringCommitment? = null

        val uiState = UpcomingMonthUiState(
            month = YearMonth.now(),
            isCurrentMonth = true,
            summary = MonthlyRunwaySummary(
                paidTotal = 0L,
                remainingFixedTotal = 50_000L,
                overdueCount = 1,
                dueCount = 1,
                paidCount = 0
            ),
            overdue = listOf(
                UpcomingRow.RecurringRow(
                    commitment = overdueCommitment,
                    dueDate = nowMillis - 86_400_000L,
                    amount = 50_000L,
                    isEstimated = false,
                    status = UpcomingStatus.OVERDUE
                )
            ),
            dueThisMonth = listOf(
                UpcomingRow.RecurringRow(
                    commitment = variableCommitment,
                    dueDate = nowMillis,
                    amount = 0L,
                    isEstimated = false,
                    status = UpcomingStatus.DUE
                )
            )
        )

        composeRule.setContent {
            MaterialTheme {
                CommitmentsUpcomingTab(
                    state = uiState,
                    suggestedMatches = listOf(suggestion),
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onResetMonth = {},
                    onPayRecurring = { paidTarget = it },
                    onOpenCommitment = {},
                    onPayLoanEmi = { _, _ -> },
                    onOpenLoan = {},
                    onConfirmSuggestion = { linkedMatch = it },
                    onDismissSuggestion = { dismissedMatch = it }
                )
            }
        }

        composeRule.onNodeWithText("Suggested Matches (1)").assertExists()
        composeRule.onNodeWithText("Overdue (1)").assertExists()
        composeRule.onNodeWithText("Overdue Fixed").assertExists()

        composeRule.onNodeWithText("Link").performClick()
        assertThat(linkedMatch?.transactionId).isEqualTo(501L)

        composeRule.onNodeWithContentDescription("Dismiss suggestion").performClick()
        assertThat(dismissedMatch?.transactionId).isEqualTo(501L)

        // Tap Pay on the overdue row (first Pay button visible above fold)
        composeRule.onAllNodes(hasText("Pay"))[0].performClick()
        assertThat(paidTarget?.id).isEqualTo(overdueCommitment.id)

        // Scroll LazyColumn down to Due This Month section and verify Variable label (no "~₹")
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Due This Month (1)"))
        composeRule.onNodeWithText("Due This Month (1)").assertExists()
        composeRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText("Variable"))
        composeRule.onNodeWithText("Variable").assertExists()
    }

    @Test
    fun allTab_filtersByChipAndTogglesArchived() {
        val activeBill = RecurringCommitment(
            id = 1L,
            name = "Active Bill",
            type = RecurringType.BILL,
            status = CommitmentStatus.ACTIVE,
            amountMode = AmountMode.VARIABLE
        )
        val activeSub = RecurringCommitment(
            id = 2L,
            name = "Active Streaming",
            type = RecurringType.SUBSCRIPTION,
            status = CommitmentStatus.ACTIVE,
            amountMode = AmountMode.FIXED,
            amount = 29_900L
        )
        val cancelledIns = RecurringCommitment(
            id = 3L,
            name = "Cancelled Policy",
            type = RecurringType.INSURANCE,
            status = CommitmentStatus.CANCELLED,
            amountMode = AmountMode.FIXED,
            amount = 100_000L
        )

        composeRule.setContent {
            MaterialTheme {
                CommitmentsAllTab(
                    commitments = listOf(activeBill, activeSub, cancelledIns),
                    activeLoansWithProgress = emptyList(),
                    allLoans = emptyList(),
                    onOpenCommitment = {},
                    onOpenLoan = {},
                    onPayLoanEmi = { _, _ -> },
                    onAddCommitment = {}
                )
            }
        }

        // Default shows active items, hides cancelled until Archived chip toggled
        composeRule.onNodeWithText("Active Bill").assertExists()
        composeRule.onNodeWithText("Active Streaming").assertExists()
        composeRule.onNodeWithText("Cancelled Policy").assertDoesNotExist()
        composeRule.onNodeWithText("Insurance").assertDoesNotExist()

        // Filter by Subscriptions
        composeRule.onNodeWithText("Subscriptions").performClick()
        composeRule.onNodeWithText("Active Streaming").assertExists()
        composeRule.onNodeWithText("Active Bill").assertDoesNotExist()

        // Reset to All and toggle Archived (1)
        composeRule.onNodeWithText("All").performClick()
        composeRule.onNodeWithText("Archived (1)").performClick()
        composeRule.onNodeWithText("Showing Archived (1)").assertExists()
        // "Insurance" appears in both the filter chip and the card's type badge
        composeRule.onAllNodes(hasText("Insurance")).onFirst().assertExists()
        composeRule.onNodeWithText("Cancelled Policy").assertExists()
    }
}
