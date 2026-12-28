package org.totschnig.myexpenses.compose.commitments

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.activity.ExpenseEdit
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.PaymentRecordStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringPayment
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.InstallmentStatus
import org.totschnig.myexpenses.domain.loan.Loan
import org.totschnig.myexpenses.domain.loan.LoanStatus
import org.totschnig.myexpenses.provider.KEY_ROWID

// ==================== COMMITMENT DETAIL BOTTOM SHEET ====================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CommitmentDetailSheet(
    commitment: RecurringCommitment,
    payments: List<RecurringPayment>,
    onDismiss: () -> Unit,
    onPay: () -> Unit,
    onLinkTransaction: () -> Unit,
    onSkipCycle: () -> Unit,
    onEdit: () -> Unit,
    onUpdateStatus: (CommitmentStatus) -> Unit,
    onDelete: () -> Unit,
    onUndoPayment: (RecurringPayment) -> Unit
) {
    val context = LocalContext.current
    val palette = commitmentSemanticColors()
    val accent = palette.accentFor(commitment.type)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by rememberSaveable(commitment.id) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = commitment.type.icon(),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = commitment.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildList {
                            add(commitment.type.label)
                            add(commitment.cycleLabel)
                            if (commitment.status != CommitmentStatus.ACTIVE) add(commitment.status.label)
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (commitment.displayAmount > 0L) {
                        formatCommitmentAmount(commitment.displayAmount, isEstimated = commitment.isEstimatedAmount)
                    } else "Variable",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            val metaChips = buildList {
                if (commitment.status == CommitmentStatus.ACTIVE && commitment.nextDueDate != null) {
                    add("Next due: ${formatFullDate(commitment.nextDueDate)} (${formatRelativeDue(commitment.nextDueDate)})")
                } else if (commitment.cycle == RecurringCycle.ON_DEMAND && commitment.lastPaidDate != null) {
                    add(formatDaysSincePaid(commitment.lastPaidDate))
                }
                commitment.referenceNumber?.takeIf { it.isNotBlank() }?.let { add("Ref: $it") }
                commitment.accountLabel?.let { add("Account: $it") }
                commitment.categoryLabel?.let { add(it) }
                commitment.payeeName?.let { add("Payee: $it") }
                if (commitment.autoDebit) add("Auto-debit")
                if (commitment.cancelBeforeRenewal) add("Cancel before renewal")
            }

            if (metaChips.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    metaChips.forEach { text ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            commitment.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (commitment.status == CommitmentStatus.ACTIVE) {
                    Button(
                        onClick = onPay,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pay", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onLinkTransaction,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Link Txn", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = { onUpdateStatus(CommitmentStatus.ACTIVE) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resume", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onEdit,
                    label = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                if (commitment.status == CommitmentStatus.ACTIVE && commitment.nextDueDate != null) {
                    AssistChip(
                        onClick = onSkipCycle,
                        label = { Text("Skip Cycle") },
                        leadingIcon = { Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                if (commitment.status == CommitmentStatus.ACTIVE) {
                    AssistChip(
                        onClick = { onUpdateStatus(CommitmentStatus.PAUSED) },
                        label = { Text("Pause") },
                        leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    AssistChip(
                        onClick = { onUpdateStatus(CommitmentStatus.CANCELLED) },
                        label = { Text("Cancel") }
                    )
                }
                AssistChip(
                    onClick = { confirmDelete = true },
                    label = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))

            Text(
                text = "Payment History (${payments.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(Modifier.height(8.dp))

            if (payments.isEmpty()) {
                Text(
                    text = "No payments recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(items = payments, key = { it.id }) { payment ->
                        val isSkipped = payment.status == PaymentRecordStatus.SKIPPED
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = payment.transactionId != null) {
                                        payment.transactionId?.let { txId ->
                                            context.startActivity(
                                                Intent(context, ExpenseEdit::class.java).apply {
                                                    putExtra(KEY_ROWID, txId)
                                                }
                                            )
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isSkipped) "Skipped" else formatCommitmentAmount(payment.amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSkipped) MaterialTheme.colorScheme.onSurfaceVariant else palette.success
                                    )
                                    Text(
                                        text = buildList {
                                            add(formatFullDate(payment.paidDate))
                                            if (payment.transactionId != null) add("Linked txn")
                                            payment.notes?.takeIf { it.isNotBlank() && it != "Skipped" }?.let { add(it) }
                                        }.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (payment.transactionId != null) {
                                    Icon(
                                        imageVector = Icons.Default.OpenInNew,
                                        contentDescription = "Open transaction",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                IconButton(
                                    onClick = { onUndoPayment(payment) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Undo,
                                        contentDescription = "Undo payment",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete commitment?") },
            text = { Text("Delete '${commitment.name}' and its payment log? Your actual expense transactions stay untouched.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        )
    }
}

// ==================== LOAN DETAIL & AMORTIZATION SHEET ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailSheet(
    loan: Loan,
    installments: List<EmiInstallment>,
    onDismiss: () -> Unit,
    onPayInstallment: (EmiInstallment) -> Unit,
    onLinkInstallment: (EmiInstallment) -> Unit,
    onUnlinkInstallment: (EmiInstallment) -> Unit,
    onCloseLoan: () -> Unit,
    onDeleteLoan: () -> Unit
) {
    val context = LocalContext.current
    val palette = commitmentSemanticColors()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmClose by rememberSaveable(loan.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(loan.id) { mutableStateOf(false) }

    val paidList = installments.filter { it.status == InstallmentStatus.PAID }
    val principalPaid = paidList.sumOf { it.principalPart }
    val remainingPrincipal = (loan.principalAmount - principalPaid).coerceAtLeast(0L)
    val ratio = if (installments.isNotEmpty()) {
        (paidList.size.toFloat() / installments.size.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.loanAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(loanIcon(), contentDescription = null, tint = palette.loanAccent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(loan.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${loan.lenderName} • ${loan.interestRatePercent}% • ${loan.tenureMonths}m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatCommitmentAmount(loan.monthlyEmiAmount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("EMI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = palette.loanAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${paidList.size}/${installments.size} paid",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Principal left: ${formatCommitmentAmount(remainingPrincipal)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loan.status == LoanStatus.ACTIVE) {
                    AssistChip(
                        onClick = { confirmClose = true },
                        label = { Text("Close Loan") }
                    )
                }
                AssistChip(
                    onClick = { confirmDelete = true },
                    label = { Text("Delete Loan", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))

            Text(
                text = "Amortization Schedule",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items = installments, key = { it.id }) { inst ->
                    val isPaid = inst.status == InstallmentStatus.PAID
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = inst.transactionId != null) {
                                    inst.transactionId?.let { txId ->
                                        context.startActivity(
                                            Intent(context, ExpenseEdit::class.java).apply {
                                                putExtra(KEY_ROWID, txId)
                                            }
                                        )
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isPaid) palette.successContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isPaid) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = palette.success, modifier = Modifier.size(15.dp))
                                } else {
                                    Text(
                                        text = "${inst.installmentNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "EMI #${inst.installmentNumber} • ${formatFullDate(inst.dueDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "P: ${formatCommitmentAmount(inst.principalPart)} • I: ${formatCommitmentAmount(inst.interestPart)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isPaid) {
                                if (inst.transactionId != null) {
                                    Icon(
                                        Icons.Default.OpenInNew,
                                        contentDescription = "Open txn",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onUnlinkInstallment(inst) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.LinkOff,
                                        contentDescription = "Mark unpaid",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else if (loan.status == LoanStatus.ACTIVE) {
                                IconButton(
                                    onClick = { onLinkInstallment(inst) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Link,
                                        contentDescription = "Link existing transaction",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                TextButton(
                                    onClick = { onPayInstallment(inst) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Pay", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Close Loan?") },
            text = { Text("Mark '${loan.label}' as closed? Future pending EMIs will stop appearing in Upcoming.") },
            confirmButton = {
                Button(onClick = { confirmClose = false; onCloseLoan() }) { Text("Close Loan", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete Loan?") },
            text = { Text("Delete '${loan.label}' and its EMI schedule? Existing expense transactions stay intact.") },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDeleteLoan() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        )
    }
}
