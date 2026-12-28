package org.totschnig.myexpenses.compose.commitments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.Loan
import org.totschnig.myexpenses.domain.loan.LoanProgress
import org.totschnig.myexpenses.domain.loan.LoanStatus

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    LOANS("Loans"),
    CREDIT_CARDS("Credit Cards"),
    BILL("Bills"),
    SUBSCRIPTION("Subscriptions"),
    INSURANCE("Insurance"),
    PREPAID("Prepaid"),
    OTHER("Other")
}

@Composable
fun CommitmentsAllTab(
    commitments: List<RecurringCommitment>,
    activeLoansWithProgress: List<Pair<Loan, LoanProgress>>,
    allLoans: List<Loan>,
    onOpenCommitment: (RecurringCommitment) -> Unit,
    onOpenLoan: (Loan) -> Unit,
    onPayLoanEmi: (Loan, EmiInstallment) -> Unit,
    onAddCommitment: () -> Unit,
    modifier: Modifier = Modifier,
    creditCardStatements: List<CreditCardStatement> = emptyList(),
    onOpenCreditCardStatement: (CreditCardStatement) -> Unit = {},
    onPayCreditCardBill: (CreditCardStatement) -> Unit = {}
) {
    val palette = commitmentSemanticColors()
    var selectedFilterName by rememberSaveable { mutableStateOf(LibraryFilter.ALL.name) }
    var showArchived by rememberSaveable { mutableStateOf(false) }

    val selectedFilter = runCatching { LibraryFilter.valueOf(selectedFilterName) }.getOrDefault(LibraryFilter.ALL)

    val activeCommitments = commitments.filter { it.status == CommitmentStatus.ACTIVE }
    val archivedCommitments = commitments.filter { it.status != CommitmentStatus.ACTIVE }
    val closedLoans = allLoans.filter { it.status != LoanStatus.ACTIVE }
    val unpaidCcStatements = creditCardStatements.filter { !it.isPaid }
    val paidCcStatements = creditCardStatements.filter { it.isPaid }
    val hasArchived = archivedCommitments.isNotEmpty() || closedLoans.isNotEmpty() || paidCcStatements.isNotEmpty()

    val visibleCommitments = (if (showArchived) commitments else activeCommitments).filter { c ->
        when (selectedFilter) {
            LibraryFilter.ALL -> true
            LibraryFilter.LOANS, LibraryFilter.CREDIT_CARDS -> false
            LibraryFilter.BILL -> c.type == RecurringType.BILL
            LibraryFilter.SUBSCRIPTION -> c.type == RecurringType.SUBSCRIPTION
            LibraryFilter.INSURANCE -> c.type == RecurringType.INSURANCE
            LibraryFilter.PREPAID -> c.type == RecurringType.PREPAID
            LibraryFilter.OTHER -> c.type == RecurringType.OTHER
        }
    }

    val showLoans = selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.LOANS
    val showCreditCards = selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.CREDIT_CARDS
    val visibleActiveLoans = if (showLoans) activeLoansWithProgress else emptyList()
    val visibleClosedLoans = if (showLoans && showArchived) closedLoans else emptyList()
    val visibleCreditCardStatements = if (showCreditCards) {
        if (showArchived) creditCardStatements else unpaidCcStatements
    } else {
        emptyList()
    }

    // Only display filter chips that actually have items (plus All)
    val sourceForChips = if (showArchived) commitments else activeCommitments
    val availableFilters = buildList {
        add(LibraryFilter.ALL)
        if (activeLoansWithProgress.isNotEmpty() || (showArchived && closedLoans.isNotEmpty())) {
            add(LibraryFilter.LOANS)
        }
        if (unpaidCcStatements.isNotEmpty() || (showArchived && paidCcStatements.isNotEmpty())) {
            add(LibraryFilter.CREDIT_CARDS)
        }
        RecurringType.entries.forEach { type ->
            if (sourceForChips.any { it.type == type }) {
                add(
                    when (type) {
                        RecurringType.BILL -> LibraryFilter.BILL
                        RecurringType.SUBSCRIPTION -> LibraryFilter.SUBSCRIPTION
                        RecurringType.INSURANCE -> LibraryFilter.INSURANCE
                        RecurringType.PREPAID -> LibraryFilter.PREPAID
                        RecurringType.OTHER -> LibraryFilter.OTHER
                    }
                )
            }
        }
    }

    // Reset filter if current chip disappeared (e.g., last item in type deleted/archived)
    if (selectedFilter !in availableFilters) {
        selectedFilterName = LibraryFilter.ALL.name
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Filter Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            availableFilters.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilterName = filter.name },
                    label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) }
                )
            }
            if (hasArchived) {
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = !showArchived },
                    label = {
                        val archivedCount = archivedCommitments.size + closedLoans.size
                        Text(
                            text = if (showArchived) "Showing Archived ($archivedCount)" else "Archived ($archivedCount)",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Active Loans Section
            if (visibleActiveLoans.isNotEmpty()) {
                if (selectedFilter == LibraryFilter.ALL) {
                    item(key = "sec_loans") {
                        Text(
                            text = "Loans & EMIs (${visibleActiveLoans.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                items(items = visibleActiveLoans, key = { "loan_${it.first.id}" }) { (loan, progress) ->
                    LoanSummaryCard(
                        loan = loan,
                        progress = progress,
                        palette = palette,
                        onOpen = { onOpenLoan(loan) },
                        onPayNextEmi = progress.nextDueInstallment?.let { next ->
                            { onPayLoanEmi(loan, next) }
                        }
                    )
                }
            }

            // Credit Card Statements Section
            if (visibleCreditCardStatements.isNotEmpty()) {
                if (selectedFilter == LibraryFilter.ALL) {
                    item(key = "sec_cc_statements") {
                        Text(
                            text = "Credit Card Bills (${visibleCreditCardStatements.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
                items(items = visibleCreditCardStatements, key = { "cc_${it.id}" }) { stmt ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (stmt.isPaid) 0.72f else 1f)
                            .clickable { onOpenCreditCardStatement(stmt) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.loanAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CreditCard,
                                    contentDescription = null,
                                    tint = palette.loanAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stmt.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card Bill",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Due ${formatFullDate(stmt.dueDate)} • ${if (stmt.isPaid) "Paid" else "Unpaid"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (stmt.isPaid) palette.success else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatCommitmentAmount(stmt.totalDueAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!stmt.isPaid) {
                                    Spacer(Modifier.height(4.dp))
                                    FilledTonalButton(
                                        onClick = { onPayCreditCardBill(stmt) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Pay", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recurring Commitments Section
            if (visibleCommitments.isNotEmpty()) {
                if (selectedFilter == LibraryFilter.ALL && visibleActiveLoans.isNotEmpty()) {
                    item(key = "sec_recurring") {
                        Text(
                            text = "Recurring (${visibleCommitments.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
                items(items = visibleCommitments, key = { "rec_${it.id}" }) { item ->
                    RecurringCommitmentCard(
                        commitment = item,
                        palette = palette,
                        onClick = { onOpenCommitment(item) }
                    )
                }
            }

            // Closed Loans (only when Archived is toggled on)
            if (visibleClosedLoans.isNotEmpty()) {
                item(key = "sec_closed_loans") {
                    Text(
                        text = "Closed Loans (${visibleClosedLoans.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(items = visibleClosedLoans, key = { "closed_loan_${it.id}" }) { loan ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(0.7f)
                            .clickable { onOpenLoan(loan) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = loanIcon(),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loan.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${loan.lenderName} • Closed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatCommitmentAmount(loan.principalAmount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Empty State
            if (visibleActiveLoans.isEmpty() && visibleCommitments.isEmpty() && visibleClosedLoans.isEmpty() && visibleCreditCardStatements.isEmpty()) {
                item(key = "empty_all") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No commitments yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Track bills, subscriptions, insurance, prepaid plans, or loans cleanly in one place.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onAddCommitment) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Commitment", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanSummaryCard(
    loan: Loan,
    progress: LoanProgress,
    palette: CommitmentSemanticPalette,
    onOpen: () -> Unit,
    onPayNextEmi: (() -> Unit)?
) {
    val ratio = if (progress.totalInstallmentsCount > 0) {
        (progress.paidInstallmentsCount.toFloat() / progress.totalInstallmentsCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, palette.loanAccent.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.loanAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = loanIcon(),
                        contentDescription = null,
                        tint = palette.loanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = loan.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${loan.lenderName} • ${loan.interestRatePercent}% p.a.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCommitmentAmount(loan.monthlyEmiAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "/month",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = palette.loanAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "${progress.paidInstallmentsCount}/${progress.totalInstallmentsCount} EMIs paid • ${formatCommitmentAmount(progress.remainingPrincipal)} principal left",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    progress.nextDueInstallment?.let { next ->
                        Text(
                            text = "Next EMI #${next.installmentNumber} on ${formatShortDate(next.dueDate)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (onPayNextEmi != null) {
                    FilledTonalButton(
                        onClick = onPayNextEmi,
                        modifier = Modifier.height(30.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text("Pay EMI", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringCommitmentCard(
    commitment: RecurringCommitment,
    palette: CommitmentSemanticPalette,
    onClick: () -> Unit
) {
    val accent = palette.accentFor(commitment.type)
    val isInactive = commitment.status != CommitmentStatus.ACTIVE

    val subtitleParts = buildList {
        add(commitment.cycleLabel)
        when {
            isInactive -> add(commitment.status.label)
            commitment.cycle == RecurringCycle.ON_DEMAND -> {
                commitment.lastPaidDate?.let { add(formatDaysSincePaid(it)) } ?: add("Not paid yet")
            }
            commitment.nextDueDate != null -> {
                add("Due ${formatShortDate(commitment.nextDueDate)}")
            }
        }
        commitment.referenceNumber?.takeIf { it.isNotBlank() }?.let { add("#$it") }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isInactive) 0.65f else 1f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = commitment.type.icon(),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = commitment.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (commitment.cancelBeforeRenewal && !isInactive) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Cancel before renewal",
                            tint = palette.warning,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (commitment.autoDebit && !isInactive) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "Auto",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitleParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (commitment.displayAmount > 0L) {
                        formatCommitmentAmount(commitment.displayAmount, isEstimated = commitment.isEstimatedAmount)
                    } else "Variable",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = commitment.type.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }

            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
