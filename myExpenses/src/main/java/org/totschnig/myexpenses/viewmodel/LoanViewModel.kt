package org.totschnig.myexpenses.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.cash.copper.flow.mapToList
import app.cash.copper.flow.observeQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.db2.PastTransactionInfo
import org.totschnig.myexpenses.domain.commitment.CandidateTransaction
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.MonthlyRunwaySummary
import org.totschnig.myexpenses.domain.commitment.PaymentRecordStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringPayment
import org.totschnig.myexpenses.domain.commitment.SuggestedTransactionMatch
import org.totschnig.myexpenses.domain.commitment.UpcomingRow
import org.totschnig.myexpenses.domain.commitment.UpcomingStatus
import org.totschnig.myexpenses.domain.loan.EmiCalculator
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.InstallmentStatus
import org.totschnig.myexpenses.domain.loan.Loan
import org.totschnig.myexpenses.domain.loan.LoanProgress
import org.totschnig.myexpenses.domain.loan.LoanStatus
import org.totschnig.myexpenses.domain.loan.LoanType
import org.totschnig.myexpenses.injector
import org.totschnig.myexpenses.model2.Party
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_PARENTID
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_SEALED
import org.totschnig.myexpenses.provider.TransactionProvider
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

@Immutable
data class CategoryDisplay(
    val id: Long,
    val label: String,
    val fullPath: String
)

@Immutable
data class UpcomingMonthUiState(
    val month: YearMonth = YearMonth.now(),
    val isCurrentMonth: Boolean = true,
    val summary: MonthlyRunwaySummary = MonthlyRunwaySummary(),
    val watchlist: List<RecurringCommitment> = emptyList(),
    val overdue: List<UpcomingRow> = emptyList(),
    val dueThisMonth: List<UpcomingRow> = emptyList(),
    val paidThisMonth: List<UpcomingRow> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class LoanViewModel(application: Application) : ContentResolvingAndroidViewModel(application) {

    init {
        application.injector.inject(this)
    }

    // ==================== REFERENCE DATA ====================

    /** All accounts (used for resolving labels of older linked accounts and optional archived filtering). */
    val allAccounts: StateFlow<List<AccountMinimal>> by lazy {
        accountsMinimal(withAggregates = false)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    /** Active & visible accounts only (excludes sealed and inactive/hidden accounts). */
    val accounts: StateFlow<List<AccountMinimal>> by lazy {
        accountsMinimal(withAggregates = false, query = "$KEY_SEALED = 0")
            .map { list -> list.filter { it.flag?.isVisible != false } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    val payees: StateFlow<List<Party>> by lazy {
        contentResolver.observeQuery(
            TransactionProvider.PAYEES_URI,
            arrayOf(KEY_ROWID, KEY_PAYEE_NAME),
            "$KEY_PARENTID IS NULL",
            null,
            "$KEY_PAYEE_NAME COLLATE LOCALIZED ASC"
        ).mapToList { Party(id = it.getLong(0), name = it.getString(1)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    val categories: StateFlow<List<CategoryDisplay>> by lazy {
        contentResolver.observeQuery(
            TransactionProvider.CATEGORIES_URI,
            arrayOf(KEY_ROWID, KEY_LABEL, KEY_PARENTID),
            null,
            null,
            "$KEY_LABEL COLLATE LOCALIZED ASC"
        ).mapToList {
            Triple(it.getLong(0), it.getString(1), if (it.isNull(2)) null else it.getLong(2))
        }.map { rawList ->
            val labelMap = rawList.associate { it.first to it.second }
            rawList.map { (id, label, parentId) ->
                val fullPath = if (parentId != null && labelMap.containsKey(parentId)) {
                    "${labelMap[parentId]} > $label"
                } else {
                    label
                }
                CategoryDisplay(id = id, label = label, fullPath = fullPath)
            }.sortedBy { it.fullPath.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    // ==================== MONTH NAVIGATION ====================

    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

    fun previousMonth() {
        _selectedMonth.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        _selectedMonth.update { it.plusMonths(1) }
    }

    fun resetToCurrentMonth() {
        _selectedMonth.value = YearMonth.now()
    }

    // ==================== LOANS & COMMITMENTS STREAMS ====================

    val allLoans: StateFlow<List<Loan>> by lazy {
        repositoryLoan.getAllLoans()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    val activeLoansWithProgress: StateFlow<List<Pair<Loan, LoanProgress>>> by lazy {
        repositoryLoan.getAllActiveLoansWithProgress()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    private val allLoansWithInstallments by lazy {
        repositoryLoan.getAllLoansWithInstallments()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    val allCommitments: StateFlow<List<RecurringCommitment>> by lazy {
        repositoryCommitment.observeAllCommitments()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    val suggestedMatches: StateFlow<List<SuggestedTransactionMatch>> by lazy {
        repositoryCommitment.observeSuggestedMatches()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    private val monthPayments by lazy {
        _selectedMonth.flatMapLatest { ym ->
            val zone = ZoneId.systemDefault()
            val startMillis = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val endMillis = ym.atEndOfMonth().atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()
            repositoryCommitment.observePaymentsInRange(startMillis, endMillis)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    /**
     * Unified monthly runway state powering the `Upcoming` tab.
     */
    val upcomingState: StateFlow<UpcomingMonthUiState> by lazy {
        combine(
            _selectedMonth,
            allCommitments,
            monthPayments,
            allLoansWithInstallments,
            allAccounts
        ) { month, commitments, paymentsInMonth, loansWithInsts, accountList ->
            buildUpcomingMonthState(month, commitments, paymentsInMonth, loansWithInsts, accountList)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, UpcomingMonthUiState())
    }

    // ==================== DETAIL SELECTION ====================

    private val _selectedLoanId = MutableStateFlow<Long?>(null)

    val selectedLoanWithInstallments: StateFlow<Pair<Loan, List<EmiInstallment>>?> by lazy {
        _selectedLoanId.flatMapLatest { id ->
            if (id == null) flowOf(null)
            else repositoryLoan.getLoanWithInstallments(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, null)
    }

    fun selectLoan(id: Long?) {
        _selectedLoanId.value = id
    }

    private val _selectedCommitmentId = MutableStateFlow<Long?>(null)

    val selectedCommitmentPayments: StateFlow<List<RecurringPayment>> by lazy {
        _selectedCommitmentId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repositoryCommitment.observePaymentsForCommitment(id)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    fun selectCommitmentForHistory(id: Long?) {
        _selectedCommitmentId.value = id
    }

    private fun notifyTransactionsChanged() {
        contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null, 0)
    }

    // ==================== RECURRING COMMITMENT ACTIONS ====================

    fun saveCommitment(
        commitment: RecurringCommitment,
        onComplete: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val id = repositoryCommitment.saveCommitment(commitment)
            notifyTransactionsChanged()
            onComplete(id)
        }
    }

    fun updateCommitmentStatus(
        commitmentId: Long,
        status: CommitmentStatus,
        nextDueDate: Long? = null,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repositoryCommitment.updateStatus(commitmentId, status, nextDueDate)
            onComplete()
        }
    }

    fun deleteCommitment(
        commitmentId: Long,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repositoryCommitment.deleteCommitment(commitmentId)
            notifyTransactionsChanged()
            onComplete()
        }
    }

    fun recordCommitmentPayment(
        commitmentId: Long,
        amount: Long,
        paidDateMillis: Long = System.currentTimeMillis(),
        createTransaction: Boolean = true,
        accountId: Long? = null,
        notes: String? = null,
        onComplete: (Result<Long?>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repositoryCommitment.recordPayment(
                commitmentId = commitmentId,
                amount = amount,
                paidDateMillis = paidDateMillis,
                createTransaction = createTransaction,
                accountId = accountId,
                notes = notes
            )
            notifyTransactionsChanged()
            onComplete(result)
        }
    }

    fun linkTransactionToCommitment(
        commitmentId: Long,
        transactionId: Long,
        amount: Long,
        paidDateMillis: Long,
        advanceNextDue: Boolean = true,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repositoryCommitment.linkExistingTransaction(
                commitmentId = commitmentId,
                transactionId = transactionId,
                amount = amount,
                paidDateMillis = paidDateMillis,
                advanceNextDue = advanceNextDue
            )
            notifyTransactionsChanged()
            onComplete(result.isSuccess)
        }
    }

    fun skipCommitmentCycle(
        commitmentId: Long,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repositoryCommitment.skipCurrentCycle(commitmentId)
            onComplete(result.isSuccess)
        }
    }

    fun undoCommitmentPayment(
        paymentId: Long,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repositoryCommitment.undoPayment(paymentId)
            notifyTransactionsChanged()
            onComplete(result.isSuccess)
        }
    }

    fun dismissSuggestion(commitmentId: Long, transactionId: Long) {
        viewModelScope.launch {
            repositoryCommitment.dismissSuggestion(commitmentId, transactionId)
        }
    }

    suspend fun getCandidateTransactionsForCommitment(
        searchQuery: String = "",
        accountId: Long? = null,
        includeArchivedAccounts: Boolean = false,
        includeLinked: Boolean = false,
        limit: Int = 120
    ): List<CandidateTransaction> = repositoryCommitment.getCandidateTransactions(
        searchQuery = searchQuery,
        accountId = accountId,
        includeArchivedAccounts = includeArchivedAccounts,
        includeLinked = includeLinked,
        limit = limit
    )

    fun refreshCommitments() {
        repositoryCommitment.refresh()
    }

    // ==================== LOAN / EMI ACTIONS ====================

    fun createLoan(
        label: String,
        lenderName: String,
        loanType: LoanType,
        principalAmount: Long,
        interestRatePercent: Double,
        tenureMonths: Int,
        startDate: Long,
        dueDayOfMonth: Int,
        linkedAccountId: Long?,
        actualEmiAmount: Long? = null,
        emisAlreadyPaid: Int = 0,
        autoDebit: Boolean = false,
        onSuccess: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val emi = actualEmiAmount ?: EmiCalculator.calculateEmi(loanType, principalAmount, interestRatePercent, tenureMonths)
            val loan = Loan(
                label = label.trim(),
                lenderName = lenderName.trim(),
                loanType = loanType,
                principalAmount = principalAmount,
                interestRatePercent = if (loanType == LoanType.NO_COST_EMI) 0.0 else interestRatePercent,
                tenureMonths = tenureMonths,
                monthlyEmiAmount = emi,
                startDate = startDate,
                disbursalDate = startDate,
                actualEmiAmount = actualEmiAmount,
                dueDayOfMonth = dueDayOfMonth.coerceIn(1, 31),
                linkedAccountId = linkedAccountId?.takeIf { it > 0 },
                status = LoanStatus.ACTIVE,
                autoDebit = autoDebit
            )
            val loanId = repositoryLoan.createLoanWithSchedule(
                loan = loan,
                customEmi = actualEmiAmount,
                emisAlreadyPaid = emisAlreadyPaid
            )
            onSuccess(loanId)
        }
    }

    fun markInstallmentPaid(
        installmentId: Long,
        createTransaction: Boolean,
        paidDate: Long = System.currentTimeMillis(),
        attachmentUri: Uri? = null,
        accountId: Long? = null,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repositoryLoan.markInstallmentPaid(
                installmentId = installmentId,
                paidDate = paidDate,
                createTransaction = createTransaction,
                attachmentUri = attachmentUri,
                accountId = accountId
            )
            notifyTransactionsChanged()
            onComplete()
        }
    }

    fun linkTransactionToInstallment(
        installmentId: Long,
        transactionId: Long,
        paidDate: Long,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repositoryLoan.linkTransactionToInstallment(installmentId, transactionId, paidDate)
            notifyTransactionsChanged()
            onComplete(res.isSuccess)
        }
    }

    fun unlinkTransactionFromInstallment(
        installmentId: Long,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repositoryLoan.unlinkTransactionFromInstallment(installmentId)
            notifyTransactionsChanged()
            onComplete(res.isSuccess)
        }
    }

    fun closeLoan(loanId: Long, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repositoryLoan.closeLoan(loanId)
            onComplete()
        }
    }

    fun deleteLoan(loanId: Long, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repositoryLoan.deleteLoan(loanId)
            if (_selectedLoanId.value == loanId) {
                _selectedLoanId.value = null
            }
            onComplete()
        }
    }

    suspend fun getCandidateTransactionsForLoan(
        accountId: Long,
        limit: Int = 80
    ): List<PastTransactionInfo> = repositoryLoan.getCandidateTransactions(accountId, limit)

    // ==================== UPCOMING RUNWAY COMPUTATION ====================

    private fun buildUpcomingMonthState(
        month: YearMonth,
        commitments: List<RecurringCommitment>,
        paymentsInMonth: List<RecurringPayment>,
        loansWithInsts: List<Pair<Loan, List<EmiInstallment>>>,
        accountList: List<AccountMinimal>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): UpcomingMonthUiState {
        val today = LocalDate.now(zoneId)
        val currentMonth = YearMonth.from(today)
        val startOfTodayMillis = CommitmentSchedule.toStartOfDayMillis(today, zoneId)
        val monthStartMillis = month.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val monthEndMillis = month.atEndOfMonth().atTime(LocalTime.MAX).atZone(zoneId).toInstant().toEpochMilli()

        val accountLabels = accountList.associate { it.id to it.label }
        val commitmentById = commitments.associateBy { it.id }

        val overdue = mutableListOf<UpcomingRow>()
        val due = mutableListOf<UpcomingRow>()
        val paid = mutableListOf<UpcomingRow>()

        // 1. Recurring commitment paid records in selected month
        for (p in paymentsInMonth) {
            if (p.status != PaymentRecordStatus.PAID) continue
            val c = commitmentById[p.commitmentId] ?: continue
            paid.add(
                UpcomingRow.RecurringRow(
                    commitment = c,
                    dueDate = p.paidDate,
                    amount = p.amount,
                    isEstimated = false,
                    status = UpcomingStatus.PAID,
                    payment = p
                )
            )
        }

        // 2. Active recurring commitments (Overdue + Due/Projected in selected month)
        val activeScheduled = commitments.filter {
            it.status == CommitmentStatus.ACTIVE &&
                it.cycle != RecurringCycle.ON_DEMAND &&
                it.nextDueDate != null
        }

        for (c in activeScheduled) {
            val nextDue = c.nextDueDate!!
            if (month == currentMonth) {
                if (nextDue < startOfTodayMillis) {
                    overdue.add(
                        UpcomingRow.RecurringRow(
                            commitment = c,
                            dueDate = nextDue,
                            amount = c.displayAmount,
                            isEstimated = c.isEstimatedAmount,
                            status = UpcomingStatus.OVERDUE
                        )
                    )
                } else if (nextDue in startOfTodayMillis..monthEndMillis) {
                    due.add(
                        UpcomingRow.RecurringRow(
                            commitment = c,
                            dueDate = nextDue,
                            amount = c.displayAmount,
                            isEstimated = c.isEstimatedAmount,
                            status = UpcomingStatus.DUE
                        )
                    )
                }
            } else if (month.isAfter(currentMonth)) {
                val projected = CommitmentSchedule.projectDueDatesInMonth(
                    nextDueMillis = nextDue,
                    cycle = c.cycle,
                    customIntervalDays = c.customIntervalDays,
                    targetMonth = month,
                    zoneId = zoneId
                )
                for (dueMillis in projected) {
                    due.add(
                        UpcomingRow.RecurringRow(
                            commitment = c,
                            dueDate = dueMillis,
                            amount = c.displayAmount,
                            isEstimated = c.isEstimatedAmount,
                            status = UpcomingStatus.DUE,
                            isProjected = dueMillis != nextDue
                        )
                    )
                }
            } else {
                // Past month: only show unlinked overdue items whose due date actually fell in that past month
                if (nextDue in monthStartMillis..monthEndMillis) {
                    overdue.add(
                        UpcomingRow.RecurringRow(
                            commitment = c,
                            dueDate = nextDue,
                            amount = c.displayAmount,
                            isEstimated = c.isEstimatedAmount,
                            status = UpcomingStatus.OVERDUE
                        )
                    )
                }
            }
        }

        // 3. Loan EMI installments
        for ((loan, installments) in loansWithInsts) {
            val accLabel = loan.linkedAccountId?.let { accountLabels[it] }
            for (inst in installments) {
                if (inst.status == InstallmentStatus.PAID) {
                    val effectiveDate = inst.paidDate ?: inst.dueDate
                    if (effectiveDate in monthStartMillis..monthEndMillis) {
                        paid.add(
                            UpcomingRow.LoanEmiRow(
                                loan = loan,
                                installment = inst,
                                dueDate = effectiveDate,
                                amount = inst.totalAmount,
                                status = UpcomingStatus.PAID,
                                accountLabel = accLabel
                            )
                        )
                    }
                } else if (loan.status == LoanStatus.ACTIVE) {
                    if (month == currentMonth && inst.dueDate < startOfTodayMillis) {
                        overdue.add(
                            UpcomingRow.LoanEmiRow(
                                loan = loan,
                                installment = inst,
                                dueDate = inst.dueDate,
                                amount = inst.totalAmount,
                                status = UpcomingStatus.OVERDUE,
                                accountLabel = accLabel
                            )
                        )
                    } else if (inst.dueDate in monthStartMillis..monthEndMillis) {
                        val isPastDue = inst.dueDate < startOfTodayMillis
                        val target = if (isPastDue) overdue else due
                        target.add(
                            UpcomingRow.LoanEmiRow(
                                loan = loan,
                                installment = inst,
                                dueDate = inst.dueDate,
                                amount = inst.totalAmount,
                                status = if (isPastDue) UpcomingStatus.OVERDUE else UpcomingStatus.DUE,
                                accountLabel = accLabel
                            )
                        )
                    }
                }
            }
        }

        // 4. Watchlist: active items flagged "Cancel before renewal"
        val watchlist = commitments.filter {
            it.status == CommitmentStatus.ACTIVE && it.cancelBeforeRenewal
        }.sortedBy { it.nextDueDate ?: Long.MAX_VALUE }

        overdue.sortBy { it.dueDate }
        due.sortBy { it.dueDate }
        paid.sortByDescending { it.dueDate }

        val remainingRows = overdue + due
        val summary = MonthlyRunwaySummary(
            paidTotal = paid.sumOf { it.amount },
            remainingFixedTotal = remainingRows.filter { !it.isEstimated }.sumOf { it.amount },
            remainingEstimatedTotal = remainingRows.filter { it.isEstimated }.sumOf { it.amount },
            overdueCount = overdue.size,
            dueCount = due.size,
            paidCount = paid.size
        )

        return UpcomingMonthUiState(
            month = month,
            isCurrentMonth = month == currentMonth,
            summary = summary,
            watchlist = watchlist,
            overdue = overdue,
            dueThisMonth = due,
            paidThisMonth = paid
        )
    }
}
