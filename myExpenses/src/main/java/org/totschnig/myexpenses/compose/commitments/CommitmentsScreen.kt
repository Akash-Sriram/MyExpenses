package org.totschnig.myexpenses.compose.commitments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.Loan
import org.totschnig.myexpenses.viewmodel.LoanViewModel
import androidx.compose.ui.text.style.TextOverflow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitmentsScreen(
    viewModel: LoanViewModel,
    initialTab: Int = 0,
    onClose: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Pure read-only refresh on resume (e.g. returning from ExpenseEdit)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCommitments()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var selectedTabIndex by rememberSaveable {
        mutableIntStateOf(if (initialTab == 1) 1 else 0)
    }

    val upcomingState by viewModel.upcomingState.collectAsState()
    val suggestedMatches by viewModel.suggestedMatches.collectAsState()
    val allCommitments by viewModel.allCommitments.collectAsState()
    val activeLoansWithProgress by viewModel.activeLoansWithProgress.collectAsState()
    val allLoans by viewModel.allLoans.collectAsState()
    val allCreditCardDetails by viewModel.allCreditCardDetails.collectAsState()
    val allCreditCardStatements by viewModel.allCreditCardStatements.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val allAccounts by viewModel.allAccounts.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val payees by viewModel.payees.collectAsState()
    val selectedLoanWithInstallments by viewModel.selectedLoanWithInstallments.collectAsState()
    val selectedCommitmentPayments by viewModel.selectedCommitmentPayments.collectAsState()

    // Sheet & dialog state (saveable IDs/flags survive rotation)
    var showAddChooser by rememberSaveable { mutableStateOf(false) }
    var showAddLoanDialog by rememberSaveable { mutableStateOf(false) }
    var showAddCcStatementDialog by rememberSaveable { mutableStateOf(false) }
    var editingCommitmentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAddCommitmentDialog by rememberSaveable { mutableStateOf(false) }

    var activeCommitmentDetailId by rememberSaveable { mutableStateOf<Long?>(null) }
    var activeCcStatementId by rememberSaveable { mutableStateOf<Long?>(null) }
    var payingCommitmentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var payingCcStatementId by rememberSaveable { mutableStateOf<Long?>(null) }
    var linkingCommitmentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var linkingCcStatementId by rememberSaveable { mutableStateOf<Long?>(null) }

    var payingLoanInstallment by remember { mutableStateOf<Pair<Loan, EmiInstallment>?>(null) }
    var linkingLoanInstallment by remember { mutableStateOf<Pair<Loan, EmiInstallment>?>(null) }

    val activeDetailCommitment = activeCommitmentDetailId?.let { id ->
        allCommitments.find { it.id == id }
    }
    val editingCommitment = editingCommitmentId?.let { id ->
        allCommitments.find { it.id == id }
    }
    val payingCommitment = payingCommitmentId?.let { id ->
        allCommitments.find { it.id == id }
    }
    val linkingCommitment = linkingCommitmentId?.let { id ->
        allCommitments.find { it.id == id }
    }
    val activeCcStatement = activeCcStatementId?.let { id ->
        allCreditCardStatements.find { it.id == id }
    }
    val payingCcStatement = payingCcStatementId?.let { id ->
        allCreditCardStatements.find { it.id == id }
    }
    val linkingCcStatement = linkingCcStatementId?.let { id ->
        allCreditCardStatements.find { it.id == id }
    }

    val pendingCount = upcomingState.summary.overdueCount + upcomingState.summary.dueCount

    fun showMessage(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Commitments", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddChooser = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add commitment")
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Upcoming")
                            if (pendingCount > 0) {
                                Badge(
                                    containerColor = if (upcomingState.summary.overdueCount > 0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                ) {
                                    Text("$pendingCount")
                                }
                            }
                        }
                    }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text("All") }
                )
            }

            if (selectedTabIndex == 0) {
                CommitmentsUpcomingTab(
                    state = upcomingState,
                    suggestedMatches = suggestedMatches,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onResetMonth = viewModel::resetToCurrentMonth,
                    onPayRecurring = { payingCommitmentId = it.id },
                    onOpenCommitment = {
                        activeCommitmentDetailId = it.id
                        viewModel.selectCommitmentForHistory(it.id)
                    },
                    onPayLoanEmi = { loan, inst -> payingLoanInstallment = loan to inst },
                    onOpenLoan = { viewModel.selectLoan(it.id) },
                    onPayCreditCardBill = { stmt -> payingCcStatementId = stmt.id },
                    onOpenCreditCardStatement = { stmt -> activeCcStatementId = stmt.id },
                    onConfirmSuggestion = { match ->
                        viewModel.linkTransactionToCommitment(
                            commitmentId = match.commitmentId,
                            transactionId = match.transactionId,
                            amount = match.transactionAmount,
                            paidDateMillis = match.transactionDateMillis,
                            advanceNextDue = true
                        ) { ok ->
                            if (ok) showMessage("Linked payment to ${match.commitmentName}")
                        }
                    },
                    onDismissSuggestion = { match ->
                        viewModel.dismissSuggestion(match.commitmentId, match.transactionId)
                    }
                )
            } else {
                CommitmentsAllTab(
                    commitments = allCommitments,
                    activeLoansWithProgress = activeLoansWithProgress,
                    allLoans = allLoans,
                    onOpenCommitment = {
                        activeCommitmentDetailId = it.id
                        viewModel.selectCommitmentForHistory(it.id)
                    },
                    onOpenLoan = { viewModel.selectLoan(it.id) },
                    onPayLoanEmi = { loan, inst -> payingLoanInstallment = loan to inst },
                    onAddCommitment = { showAddChooser = true },
                    creditCardStatements = allCreditCardStatements,
                    onOpenCreditCardStatement = { stmt -> activeCcStatementId = stmt.id },
                    onPayCreditCardBill = { stmt -> payingCcStatementId = stmt.id }
                )
            }
        }
    }

    // ==================== ADD CHOOSER DIALOG ====================
    if (showAddChooser) {
        AlertDialog(
            onDismissRequest = { showAddChooser = false },
            title = { Text("Add New") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAddChooser = false
                                editingCommitmentId = null
                                showAddCommitmentDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Recurring Commitment", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Bills, subscriptions, insurance, prepaid plans",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAddChooser = false
                                showAddLoanDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Loan / EMI", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Fixed tenure with principal & interest schedule",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAddChooser = false
                                showAddCcStatementDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Credit Card Statement", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Scan PDF or log card due date, pay as Bank -> Card transfer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddChooser = false }) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        )
    }

    // ==================== ADD / EDIT RECURRING COMMITMENT ====================
    if (showAddCommitmentDialog) {
        AddEditCommitmentDialog(
            initial = editingCommitment,
            accounts = accounts,
            categories = categories,
            payees = payees,
            onDismiss = {
                showAddCommitmentDialog = false
                editingCommitmentId = null
            },
            onSave = { saved ->
                val wasEdit = editingCommitmentId != null
                viewModel.saveCommitment(saved) {
                    showAddCommitmentDialog = false
                    editingCommitmentId = null
                    showMessage(if (wasEdit) "Commitment updated" else "Commitment added")
                }
            }
        )
    }

    // ==================== ADD LOAN ====================
    if (showAddLoanDialog) {
        AddLoanDialog(
            accounts = accounts,
            onDismiss = { showAddLoanDialog = false },
            onConfirm = { label, lender, type, principal, rate, tenure, startDate, dueDay, accId, autoDebit ->
                viewModel.createLoan(
                    label = label,
                    lenderName = lender,
                    loanType = type,
                    principalAmount = principal,
                    interestRatePercent = rate,
                    tenureMonths = tenure,
                    startDate = startDate,
                    dueDayOfMonth = dueDay,
                    linkedAccountId = accId,
                    autoDebit = autoDebit
                ) {
                    showAddLoanDialog = false
                    showMessage("Loan added")
                }
            }
        )
    }

    // ==================== COMMITMENT DETAIL SHEET ====================
    activeDetailCommitment?.let { commitment ->
        CommitmentDetailSheet(
            commitment = commitment,
            payments = selectedCommitmentPayments,
            onDismiss = {
                activeCommitmentDetailId = null
                viewModel.selectCommitmentForHistory(null)
            },
            onPay = { payingCommitmentId = commitment.id },
            onLinkTransaction = { linkingCommitmentId = commitment.id },
            onSkipCycle = {
                viewModel.skipCommitmentCycle(commitment.id) { ok ->
                    if (ok) showMessage("Skipped current cycle")
                }
            },
            onEdit = {
                editingCommitmentId = commitment.id
                showAddCommitmentDialog = true
            },
            onUpdateStatus = { newStatus ->
                viewModel.updateCommitmentStatus(commitment.id, newStatus) {
                    showMessage("Marked as ${newStatus.label.lowercase()}")
                }
            },
            onDelete = {
                viewModel.deleteCommitment(commitment.id) {
                    activeCommitmentDetailId = null
                    viewModel.selectCommitmentForHistory(null)
                    showMessage("Commitment deleted")
                }
            },
            onUndoPayment = { payment ->
                viewModel.undoCommitmentPayment(payment.id) { ok ->
                    if (ok) showMessage("Payment removed from log")
                }
            }
        )
    }

    // ==================== LOAN DETAIL SHEET ====================
    selectedLoanWithInstallments?.let { (loan, installments) ->
        LoanDetailSheet(
            loan = loan,
            installments = installments,
            onDismiss = { viewModel.selectLoan(null) },
            onPayInstallment = { inst -> payingLoanInstallment = loan to inst },
            onLinkInstallment = { inst -> linkingLoanInstallment = loan to inst },
            onUnlinkInstallment = { inst ->
                viewModel.unlinkTransactionFromInstallment(inst.id) { ok ->
                    if (ok) showMessage("EMI #${inst.installmentNumber} marked unpaid")
                }
            },
            onCloseLoan = {
                viewModel.closeLoan(loan.id) {
                    viewModel.selectLoan(null)
                    showMessage("Loan closed")
                }
            },
            onDeleteLoan = {
                viewModel.deleteLoan(loan.id) {
                    showMessage("Loan deleted")
                }
            }
        )
    }

    // ==================== PAY RECURRING COMMITMENT ====================
    payingCommitment?.let { commitment ->
        PayCommitmentDialog(
            title = commitment.name,
            initialAmountPaise = commitment.displayAmount,
            defaultAccountId = commitment.linkedAccountId,
            accounts = accounts,
            allowEditAmount = true,
            onDismiss = { payingCommitmentId = null },
            onConfirm = { amountPaise, paidDate, createTx, accId, notes ->
                viewModel.recordCommitmentPayment(
                    commitmentId = commitment.id,
                    amount = amountPaise,
                    paidDateMillis = paidDate,
                    createTransaction = createTx,
                    accountId = accId,
                    notes = notes
                ) { res ->
                    payingCommitmentId = null
                    if (res.isSuccess) showMessage("Payment recorded for ${commitment.name}")
                }
            }
        )
    }

    // ==================== PAY LOAN EMI ====================
    payingLoanInstallment?.let { (loan, inst) ->
        PayCommitmentDialog(
            title = "${loan.label} • EMI #${inst.installmentNumber}",
            initialAmountPaise = inst.totalAmount,
            defaultAccountId = loan.linkedAccountId,
            accounts = accounts,
            allowEditAmount = false,
            onDismiss = { payingLoanInstallment = null },
            onConfirm = { _, paidDate, createTx, accId, _ ->
                viewModel.markInstallmentPaid(
                    installmentId = inst.id,
                    createTransaction = createTx,
                    paidDate = paidDate,
                    accountId = accId
                ) {
                    payingLoanInstallment = null
                    showMessage("EMI #${inst.installmentNumber} marked paid")
                }
            }
        )
    }

    // ==================== LINK EXISTING TXN (COMMITMENT) ====================
    linkingCommitment?.let { commitment ->
        LinkTransactionDialog(
            title = "Select an existing payment for ${commitment.name}",
            activeAccounts = accounts,
            allAccounts = allAccounts,
            loadCandidates = { query, accountId, includeArchived, includeLinked ->
                viewModel.getCandidateTransactionsForCommitment(
                    searchQuery = query,
                    accountId = accountId,
                    includeArchivedAccounts = includeArchived,
                    includeLinked = includeLinked
                )
            },
            onDismiss = { linkingCommitmentId = null },
            onSelect = { tx ->
                viewModel.linkTransactionToCommitment(
                    commitmentId = commitment.id,
                    transactionId = tx.id,
                    amount = tx.amount,
                    paidDateMillis = tx.dateMillis,
                    advanceNextDue = true
                ) { ok ->
                    linkingCommitmentId = null
                    if (ok) showMessage("Linked transaction to ${commitment.name}")
                }
            }
        )
    }

    // ==================== LINK EXISTING TXN (LOAN EMI) ====================
    linkingLoanInstallment?.let { (loan, inst) ->
        LinkTransactionDialog(
            title = "Link existing payment for ${loan.label} EMI #${inst.installmentNumber}",
            activeAccounts = accounts,
            allAccounts = allAccounts,
            loadCandidates = { query, accountId, includeArchived, includeLinked ->
                viewModel.getCandidateTransactionsForCommitment(
                    searchQuery = query,
                    accountId = accountId,
                    includeArchivedAccounts = includeArchived,
                    includeLinked = includeLinked
                )
            },
            onDismiss = { linkingLoanInstallment = null },
            onSelect = { tx ->
                viewModel.linkTransactionToInstallment(
                    installmentId = inst.id,
                    transactionId = tx.id,
                    paidDate = tx.dateMillis
                ) { ok ->
                    linkingLoanInstallment = null
                    if (ok) showMessage("Linked transaction to EMI #${inst.installmentNumber}")
                }
            }
        )
    }

    // ==================== ADD CREDIT CARD STATEMENT ====================
    if (showAddCcStatementDialog) {
        AddCreditCardStatementDialog(
            accounts = accounts,
            cardDetails = allCreditCardDetails,
            onDismiss = { showAddCcStatementDialog = false },
            onSave = { stmt ->
                viewModel.saveCreditCardStatement(stmt) {
                    showAddCcStatementDialog = false
                    showMessage("Credit card statement saved")
                }
            }
        )
    }

    // ==================== CREDIT CARD STATEMENT DETAIL ====================
    activeCcStatement?.let { stmt ->
        CreditCardStatementDetailSheet(
            statement = stmt,
            onDismiss = { activeCcStatementId = null },
            onPay = { payingCcStatementId = stmt.id },
            onLinkTransfer = { linkingCcStatementId = stmt.id },
            onUnmarkPaid = {
                viewModel.unmarkCreditCardStatementPaid(stmt.id) { ok ->
                    if (ok) showMessage("Statement marked unpaid")
                }
            },
            onDelete = {
                viewModel.deleteCreditCardStatement(stmt.id) {
                    activeCcStatementId = null
                    showMessage("Statement removed")
                }
            }
        )
    }

    // ==================== PAY CREDIT CARD STATEMENT (TRANSFER) ====================
    payingCcStatement?.let { stmt ->
        PayCreditCardBillDialog(
            statement = stmt,
            accounts = accounts,
            onDismiss = { payingCcStatementId = null },
            onLinkExisting = {
                payingCcStatementId = null
                linkingCcStatementId = stmt.id
            },
            onConfirm = { fromAccId, amountPaise, paidMillis, refNum, attachmentUri ->
                viewModel.payCreditCardStatement(
                    statementId = stmt.id,
                    fromAccountId = fromAccId,
                    amount = amountPaise,
                    paidDateMillis = paidMillis,
                    referenceNumber = refNum,
                    attachmentUri = attachmentUri
                ) { ok ->
                    payingCcStatementId = null
                    if (ok) showMessage("Card bill paid via transfer")
                }
            }
        )
    }

    // ==================== LINK TRANSFER TO CREDIT CARD STATEMENT ====================
    linkingCcStatement?.let { stmt ->
        LinkTransactionDialog(
            title = "Select existing payment transfer for ${stmt.accountLabel ?: "Credit Card"}",
            activeAccounts = accounts,
            allAccounts = allAccounts,
            loadCandidates = { query, _, _, _ ->
                viewModel.getCandidatePaymentTransactionsForCard(stmt.accountId, searchQuery = query)
            },
            onDismiss = { linkingCcStatementId = null },
            onSelect = { tx ->
                viewModel.linkTransferToCreditCardStatement(stmt.id, tx.id) { ok ->
                    linkingCcStatementId = null
                    if (ok) showMessage("Linked payment to statement")
                }
            }
        )
    }
}
