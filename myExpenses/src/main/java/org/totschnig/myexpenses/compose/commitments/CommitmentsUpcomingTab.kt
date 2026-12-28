package org.totschnig.myexpenses.compose.commitments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.SuggestedTransactionMatch
import org.totschnig.myexpenses.domain.commitment.UpcomingRow
import org.totschnig.myexpenses.domain.commitment.UpcomingStatus
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.Loan
import org.totschnig.myexpenses.viewmodel.UpcomingMonthUiState

@Composable
fun CommitmentsUpcomingTab(
    state: UpcomingMonthUiState,
    suggestedMatches: List<SuggestedTransactionMatch>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onPayRecurring: (RecurringCommitment) -> Unit,
    onOpenCommitment: (RecurringCommitment) -> Unit,
    onPayLoanEmi: (Loan, EmiInstallment) -> Unit,
    onOpenLoan: (Loan) -> Unit,
    onPayCreditCardBill: (CreditCardStatement) -> Unit = {},
    onOpenCreditCardStatement: (CreditCardStatement) -> Unit = {},
    onConfirmSuggestion: (SuggestedTransactionMatch) -> Unit,
    onDismissSuggestion: (SuggestedTransactionMatch) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = commitmentSemanticColors()
    val hasPending = state.overdue.isNotEmpty() || state.dueThisMonth.isNotEmpty()
    var paidExpanded by rememberSaveable(state.month.toString()) {
        mutableStateOf(!hasPending)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Month Selector + Runway Summary
        item(key = "runway_summary") {
            MonthlyRunwayCard(
                state = state,
                palette = palette,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onResetMonth = onResetMonth
            )
        }

        // 2. Non-mutating 1-Tap Suggested Matches
        if (suggestedMatches.isNotEmpty() && state.isCurrentMonth) {
            item(key = "suggestions_header") {
                SectionLabel(
                    title = "Suggested Matches",
                    count = suggestedMatches.size,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            items(
                items = suggestedMatches,
                key = { "sugg_${it.commitmentId}_${it.transactionId}" }
            ) { match ->
                SuggestedMatchBanner(
                    match = match,
                    onLink = { onConfirmSuggestion(match) },
                    onDismiss = { onDismissSuggestion(match) }
                )
            }
        }

        // 3. Watchlist (Cancel before renewal reminders)
        if (state.watchlist.isNotEmpty() && state.isCurrentMonth) {
            item(key = "watchlist_strip") {
                WatchlistCard(
                    items = state.watchlist,
                    palette = palette,
                    onOpen = onOpenCommitment
                )
            }
        }

        // 4. Overdue Section
        if (state.overdue.isNotEmpty()) {
            item(key = "header_overdue") {
                SectionLabel(
                    title = "Overdue",
                    count = state.overdue.size,
                    tint = MaterialTheme.colorScheme.error
                )
            }
            items(items = state.overdue, key = { it.stableKey }) { row ->
                UpcomingCommitmentRowCard(
                    row = row,
                    palette = palette,
                    onClick = {
                        when (row) {
                            is UpcomingRow.RecurringRow -> onOpenCommitment(row.commitment)
                            is UpcomingRow.LoanEmiRow -> onOpenLoan(row.loan)
                            is UpcomingRow.CreditCardBillRow -> onOpenCreditCardStatement(row.statement)
                        }
                    },
                    onQuickPay = {
                        when (row) {
                            is UpcomingRow.RecurringRow -> onPayRecurring(row.commitment)
                            is UpcomingRow.LoanEmiRow -> onPayLoanEmi(row.loan, row.installment)
                            is UpcomingRow.CreditCardBillRow -> onPayCreditCardBill(row.statement)
                        }
                    }
                )
            }
        }

        // 5. Due This Month Section
        if (state.dueThisMonth.isNotEmpty()) {
            item(key = "header_due") {
                SectionLabel(
                    title = if (state.isCurrentMonth) "Due This Month" else "Scheduled",
                    count = state.dueThisMonth.size,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            items(items = state.dueThisMonth, key = { it.stableKey }) { row ->
                UpcomingCommitmentRowCard(
                    row = row,
                    palette = palette,
                    onClick = {
                        when (row) {
                            is UpcomingRow.RecurringRow -> onOpenCommitment(row.commitment)
                            is UpcomingRow.LoanEmiRow -> onOpenLoan(row.loan)
                            is UpcomingRow.CreditCardBillRow -> onOpenCreditCardStatement(row.statement)
                        }
                    },
                    onQuickPay = {
                        when (row) {
                            is UpcomingRow.RecurringRow -> {
                                if (!row.isProjected) onPayRecurring(row.commitment)
                            }
                            is UpcomingRow.LoanEmiRow -> onPayLoanEmi(row.loan, row.installment)
                            is UpcomingRow.CreditCardBillRow -> onPayCreditCardBill(row.statement)
                        }
                    }
                )
            }
        }

        // 6. Paid This Month (Collapsible)
        if (state.paidThisMonth.isNotEmpty()) {
            item(key = "header_paid") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { paidExpanded = !paidExpanded }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = palette.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Paid (${state.paidThisMonth.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.success
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatCommitmentAmount(state.summary.paidTotal),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (paidExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (paidExpanded) "Collapse paid" else "Expand paid",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (paidExpanded) {
                items(items = state.paidThisMonth, key = { it.stableKey }) { row ->
                    UpcomingCommitmentRowCard(
                        row = row,
                        palette = palette,
                        onClick = {
                            when (row) {
                                is UpcomingRow.RecurringRow -> onOpenCommitment(row.commitment)
                                is UpcomingRow.LoanEmiRow -> onOpenLoan(row.loan)
                                is UpcomingRow.CreditCardBillRow -> onOpenCreditCardStatement(row.statement)
                            }
                        },
                        onQuickPay = null
                    )
                }
            }
        }

        // Empty state
        if (state.overdue.isEmpty() && state.dueThisMonth.isEmpty() && state.paidThisMonth.isEmpty()) {
            item(key = "empty_month") {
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
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = palette.success,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "All clear for ${formatMonthYear(state.month)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "No scheduled commitments in this month.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyRunwayCard(
    state: UpcomingMonthUiState,
    palette: CommitmentSemanticPalette,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit
) {
    val summary = state.summary
    val progress = if (summary.grandTotal > 0L) {
        (summary.paidTotal.toFloat() / summary.grandTotal.toFloat()).coerceIn(0f, 1f)
    } else if (summary.paidCount > 0) 1f else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Month switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPreviousMonth, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !state.isCurrentMonth, onClick = onResetMonth)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatMonthYear(state.month),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!state.isCurrentMonth) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
                }
            }

            Spacer(Modifier.height(10.dp))

            // 3 compact metrics
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RunwayMetric(
                    label = "Paid",
                    value = formatCommitmentAmount(summary.paidTotal),
                    color = palette.success,
                    alignment = Alignment.Start
                )
                RunwayMetric(
                    label = "Remaining",
                    value = formatCommitmentAmount(
                        summary.remainingTotal,
                        isEstimated = summary.remainingEstimatedTotal > 0L
                    ),
                    color = if (summary.overdueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    alignment = Alignment.CenterHorizontally
                )
                RunwayMetric(
                    label = "Month Total",
                    value = formatCommitmentAmount(
                        summary.grandTotal,
                        isEstimated = summary.remainingEstimatedTotal > 0L
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    alignment = Alignment.End
                )
            }

            if (summary.grandTotal > 0L) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = palette.success,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun RunwayMetric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    alignment: Alignment.Horizontal
) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun SuggestedMatchBanner(
    match: SuggestedTransactionMatch,
    onLink: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = match.commitmentName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = buildList {
                    add(formatCommitmentAmount(match.transactionAmount))
                    add(formatShortDate(match.transactionDateMillis))
                    match.payeeName?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" • ")
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onLink,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Link", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss suggestion",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WatchlistCard(
    items: List<RecurringCommitment>,
    palette: CommitmentSemanticPalette,
    onOpen: (RecurringCommitment) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = palette.warningContainer,
        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Cancel Before Renewal",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.warning
                )
            }
            Spacer(Modifier.height(6.dp))
            items.forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = palette.warning.copy(alpha = 0.15f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpen(item) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    item.nextDueDate?.let { due ->
                        Text(
                            text = "${formatShortDate(due)} (${formatRelativeDue(due)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    title: String,
    count: Int,
    tint: androidx.compose.ui.graphics.Color
) {
    Text(
        text = "$title ($count)",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = tint,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun UpcomingCommitmentRowCard(
    row: UpcomingRow,
    palette: CommitmentSemanticPalette,
    onClick: () -> Unit,
    onQuickPay: (() -> Unit)?
) {
    val accent = when (row) {
        is UpcomingRow.LoanEmiRow -> palette.loanAccent
        is UpcomingRow.CreditCardBillRow -> palette.loanAccent
        is UpcomingRow.RecurringRow -> palette.accentFor(row.commitment.type)
    }
    val icon = when (row) {
        is UpcomingRow.LoanEmiRow -> loanIcon()
        is UpcomingRow.CreditCardBillRow -> Icons.Default.CreditCard
        is UpcomingRow.RecurringRow -> row.commitment.type.icon()
    }
    val isPaid = row.status == UpcomingStatus.PAID
    val isOverdue = row.status == UpcomingStatus.OVERDUE
    val isProjected = (row as? UpcomingRow.RecurringRow)?.isProjected == true

    val subtitle = when (row) {
        is UpcomingRow.LoanEmiRow -> buildList {
            add("EMI #${row.installment.installmentNumber}")
            if (isPaid) add("Paid ${formatShortDate(row.dueDate)}")
            else add("${formatShortDate(row.dueDate)} • ${formatRelativeDue(row.dueDate)}")
        }.joinToString(" • ")

        is UpcomingRow.CreditCardBillRow -> buildList {
            row.statement.cardLast4?.let { add("••••$it") }
            if (isPaid) add("Paid")
            else add("${formatShortDate(row.dueDate)} • ${formatRelativeDue(row.dueDate)}")
            if (row.statement.statementPdfUri != null) add("PDF")
        }.joinToString(" • ")

        is UpcomingRow.RecurringRow -> buildList {
            add(row.commitment.type.label)
            if (isPaid) {
                add("Paid ${formatShortDate(row.dueDate)}")
            } else {
                add(formatShortDate(row.dueDate))
                if (!isProjected) add(formatRelativeDue(row.dueDate))
            }
            if (row.commitment.autoDebit && !isPaid) add("Auto")
        }.joinToString(" • ")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOverdue) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isOverdue) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
        } else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPaid) palette.successContainer
                        else accent.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPaid) Icons.Default.Check else icon,
                    contentDescription = null,
                    tint = if (isPaid) palette.success else accent,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (row.amount > 0L) {
                        formatCommitmentAmount(row.amount, isEstimated = row.isEstimated)
                    } else "Variable",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isPaid) palette.success else MaterialTheme.colorScheme.onSurface
                )
                if (!isPaid && !isProjected && onQuickPay != null) {
                    Spacer(Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = onQuickPay,
                        modifier = Modifier.height(28.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isOverdue) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (isOverdue) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    ) {
                        Text("Pay", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
