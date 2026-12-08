package org.totschnig.myexpenses.compose.commitments

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.activity.ExpenseEdit
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CandidateTransaction
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.PaymentRecordStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringPayment
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.loan.EmiCalculator
import org.totschnig.myexpenses.domain.loan.EmiInstallment
import org.totschnig.myexpenses.domain.loan.InstallmentStatus
import org.totschnig.myexpenses.domain.loan.Loan
import org.totschnig.myexpenses.domain.loan.LoanStatus
import org.totschnig.myexpenses.domain.loan.LoanType
import org.totschnig.myexpenses.model2.Party
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.viewmodel.CategoryDisplay
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToLong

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
    var confirmDelete by remember { mutableStateOf(false) }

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
            // Header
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

            // Metadata chips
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

            // Primary actions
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
                        Text("Pay")
                    }
                    FilledTonalButton(
                        onClick = onLinkTransaction,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Link Txn")
                    }
                } else {
                    Button(
                        onClick = { onUpdateStatus(CommitmentStatus.ACTIVE) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resume")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Secondary actions row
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
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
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
    var confirmClose by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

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
                                    Text("Pay", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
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
                Button(onClick = { confirmClose = false; onCloseLoan() }) { Text("Close Loan") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }) { Text("Cancel") }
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
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

// ==================== ADD / EDIT RECURRING COMMITMENT DIALOG ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCommitmentDialog(
    initial: RecurringCommitment?,
    accounts: List<AccountMinimal>,
    categories: List<CategoryDisplay>,
    payees: List<Party>,
    onDismiss: () -> Unit,
    onSave: (RecurringCommitment) -> Unit
) {
    val isEditing = initial != null
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: RecurringType.BILL) }
    var cycle by remember { mutableStateOf(initial?.cycle ?: RecurringCycle.MONTHLY) }
    var customDaysText by remember { mutableStateOf((initial?.customIntervalDays ?: 28).toString()) }
    var amountMode by remember { mutableStateOf(initial?.amountMode ?: AmountMode.FIXED) }
    var amountText by remember {
        mutableStateOf(
            if (initial != null && initial.amount > 0L) {
                if (initial.amount % 100L == 0L) (initial.amount / 100L).toString()
                else "%.2f".format(initial.amount / 100.0)
            } else ""
        )
    }
    var nextDueDateMillis by remember {
        mutableLongStateOf(
            initial?.nextDueDate ?: CommitmentSchedule.toStartOfDayMillis(LocalDate.now().plusDays(7))
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showMore by remember {
        mutableStateOf(
            initial != null && (
                !initial.referenceNumber.isNullOrBlank() ||
                    initial.linkedAccountId != null ||
                    initial.categoryId != null ||
                    initial.payeeId != null ||
                    initial.autoDebit ||
                    initial.cancelBeforeRenewal ||
                    !initial.notes.isNullOrBlank()
                )
        )
    }

    var referenceNumber by remember { mutableStateOf(initial?.referenceNumber ?: "") }
    var selectedAccountId by remember { mutableStateOf(initial?.linkedAccountId) }
    var selectedCategoryId by remember { mutableStateOf(initial?.categoryId) }
    var selectedPayeeId by remember { mutableStateOf(initial?.payeeId) }
    var autoDebit by remember { mutableStateOf(initial?.autoDebit ?: false) }
    var cancelBeforeRenewal by remember { mutableStateOf(initial?.cancelBeforeRenewal ?: false) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    var cycleDropdownExpanded by remember { mutableStateOf(false) }
    var accountDropdownExpanded by remember { mutableStateOf(false) }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var payeeDropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Commitment" else "Add Commitment") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g., Internet, Gym, Insurance") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Type selector chips
                Text("Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecurringType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Cycle dropdown
                ExposedDropdownMenuBox(
                    expanded = cycleDropdownExpanded,
                    onExpandedChange = { cycleDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = cycle.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Billing Cycle") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cycleDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = cycleDropdownExpanded,
                        onDismissRequest = { cycleDropdownExpanded = false }
                    ) {
                        RecurringCycle.entries.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c.label) },
                                onClick = {
                                    cycle = c
                                    cycleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                if (cycle == RecurringCycle.CUSTOM_DAYS) {
                    OutlinedTextField(
                        value = customDaysText,
                        onValueChange = { customDaysText = it.filter(Char::isDigit) },
                        label = { Text("Repeat every (days)") },
                        placeholder = { Text("e.g., 28, 56, 84, 365") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Amount Mode + Amount
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmountMode.entries.forEach { mode ->
                        FilterChip(
                            selected = amountMode == mode,
                            onClick = { amountMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = {
                        Text(if (amountMode == AmountMode.FIXED) "Amount (₹)" else "Rough Estimate (₹, optional)")
                    },
                    supportingText = if (amountMode == AmountMode.VARIABLE) {
                        {
                            val lastPaid = initial?.lastPaidAmount?.takeIf { it > 0L }
                            Text(
                                text = if (lastPaid != null) {
                                    "Last paid: ${formatCommitmentAmount(lastPaid)} • Leave blank for no estimate"
                                } else {
                                    "Leave blank to show 'Variable' with no estimate"
                                }
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Next Due Date (only when scheduled)
                if (cycle != RecurringCycle.ON_DEMAND) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Next Due: ${formatFullDate(nextDueDateMillis)}")
                    }
                }

                // Collapsible optional details
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMore = !showMore }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "More details (optional)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (showMore) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = showMore) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = referenceNumber,
                            onValueChange = { referenceNumber = it },
                            label = { Text("Reference / Policy / Consumer #") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Linked Account
                        ExposedDropdownMenuBox(
                            expanded = accountDropdownExpanded,
                            onExpandedChange = { accountDropdownExpanded = it }
                        ) {
                            val selectedAccLabel = accounts.find { it.id == selectedAccountId }?.label ?: "None"
                            OutlinedTextField(
                                value = selectedAccLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Default Account") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = accountDropdownExpanded,
                                onDismissRequest = { accountDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None") },
                                    onClick = { selectedAccountId = null; accountDropdownExpanded = false }
                                )
                                accounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text(acc.label) },
                                        onClick = { selectedAccountId = acc.id; accountDropdownExpanded = false }
                                    )
                                }
                            }
                        }

                        // Category (also powers 1-tap match suggestions)
                        ExposedDropdownMenuBox(
                            expanded = categoryDropdownExpanded,
                            onExpandedChange = { categoryDropdownExpanded = it }
                        ) {
                            val selectedCatLabel = categories.find { it.id == selectedCategoryId }?.fullPath ?: "None"
                            OutlinedTextField(
                                value = selectedCatLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Category (for Pay & Match)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = categoryDropdownExpanded,
                                onDismissRequest = { categoryDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None") },
                                    onClick = { selectedCategoryId = null; categoryDropdownExpanded = false }
                                )
                                categories.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text(cat.fullPath, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = { selectedCategoryId = cat.id; categoryDropdownExpanded = false }
                                    )
                                }
                            }
                        }

                        // Payee (also powers 1-tap match suggestions)
                        ExposedDropdownMenuBox(
                            expanded = payeeDropdownExpanded,
                            onExpandedChange = { payeeDropdownExpanded = it }
                        ) {
                            val selectedPayeeLabel = payees.find { it.id == selectedPayeeId }?.name ?: "None"
                            OutlinedTextField(
                                value = selectedPayeeLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Payee (for Pay & Match)") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = payeeDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = payeeDropdownExpanded,
                                onDismissRequest = { payeeDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None") },
                                    onClick = { selectedPayeeId = null; payeeDropdownExpanded = false }
                                )
                                payees.forEach { party ->
                                    DropdownMenuItem(
                                        text = { Text(party.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = { selectedPayeeId = party.id; payeeDropdownExpanded = false }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Auto-debit enabled", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = autoDebit, onCheckedChange = { autoDebit = it })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Remind to cancel before renewal", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = cancelBeforeRenewal, onCheckedChange = { cancelBeforeRenewal = it })
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val amountPaise = ((amountText.trim().toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    val customDays = if (cycle == RecurringCycle.CUSTOM_DAYS) {
                        (customDaysText.toIntOrNull() ?: 30).coerceAtLeast(1)
                    } else null
                    val saved = (initial ?: RecurringCommitment(name = name.trim())).copy(
                        name = name.trim(),
                        type = type,
                        cycle = cycle,
                        customIntervalDays = customDays,
                        amountMode = amountMode,
                        amount = amountPaise,
                        nextDueDate = if (cycle == RecurringCycle.ON_DEMAND) null else nextDueDateMillis,
                        referenceNumber = referenceNumber.trim().takeIf { it.isNotBlank() },
                        linkedAccountId = selectedAccountId,
                        categoryId = selectedCategoryId,
                        payeeId = selectedPayeeId,
                        autoDebit = autoDebit,
                        cancelBeforeRenewal = cancelBeforeRenewal,
                        notes = notes.trim().takeIf { it.isNotBlank() }
                    )
                    onSave(saved)
                }
            ) {
                Text(if (isEditing) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        CommitmentDatePickerDialog(
            initialMillis = nextDueDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                nextDueDateMillis = picked
                showDatePicker = false
            }
        )
    }
}

// ==================== ADD LOAN DIALOG ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLoanDialog(
    accounts: List<AccountMinimal>,
    onDismiss: () -> Unit,
    onConfirm: (
        label: String,
        lender: String,
        loanType: LoanType,
        principalPaise: Long,
        ratePercent: Double,
        tenureMonths: Int,
        startDateMillis: Long,
        dueDay: Int,
        accountId: Long?,
        autoDebit: Boolean
    ) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var lender by remember { mutableStateOf("") }
    var loanType by remember { mutableStateOf(LoanType.REDUCING_BALANCE) }
    var principalText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("10.5") }
    var tenureText by remember { mutableStateOf("24") }
    var dueDayText by remember { mutableStateOf("5") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var autoDebit by remember { mutableStateOf(false) }
    var startDateMillis by remember {
        mutableLongStateOf(CommitmentSchedule.toStartOfDayMillis(LocalDate.now()))
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var accountExpanded by remember { mutableStateOf(false) }

    val principalPaise = ((principalText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
    val rate = if (loanType == LoanType.NO_COST_EMI) 0.0 else (rateText.toDoubleOrNull() ?: 0.0)
    val tenure = (tenureText.toIntOrNull() ?: 0).coerceAtLeast(1)
    val previewEmi = if (principalPaise > 0L && tenure > 0) {
        EmiCalculator.calculateEmi(loanType, principalPaise, rate, tenure)
    } else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Loan / EMI") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Loan Name") },
                    placeholder = { Text("e.g., Personal Loan, Home Loan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lender,
                    onValueChange = { lender = it },
                    label = { Text("Lender / Bank") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoanType.entries.forEach { t ->
                        FilterChip(
                            selected = loanType == t,
                            onClick = { loanType = t },
                            label = {
                                Text(
                                    when (t) {
                                        LoanType.REDUCING_BALANCE -> "Reducing"
                                        LoanType.FLAT_RATE -> "Flat"
                                        LoanType.NO_COST_EMI -> "No-Cost EMI"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it },
                    label = { Text("Principal Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (loanType != LoanType.NO_COST_EMI) {
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("Rate % p.a.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = tenureText,
                        onValueChange = { tenureText = it.filter(Char::isDigit) },
                        label = { Text("Months") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it.filter(Char::isDigit) },
                        label = { Text("Due Day") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (previewEmi > 0L) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Estimated EMI: ${formatCommitmentAmount(previewEmi)} / month",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("First EMI Date: ${formatFullDate(startDateMillis)}")
                }

                ExposedDropdownMenuBox(
                    expanded = accountExpanded,
                    onExpandedChange = { accountExpanded = it }
                ) {
                    val accLabel = accounts.find { it.id == selectedAccountId }?.label ?: "None"
                    OutlinedTextField(
                        value = accLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Linked Account") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = accountExpanded,
                        onDismissRequest = { accountExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            onClick = { selectedAccountId = null; accountExpanded = false }
                        )
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.label) },
                                onClick = { selectedAccountId = acc.id; accountExpanded = false }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Auto-debit EMI", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoDebit, onCheckedChange = { autoDebit = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = label.isNotBlank() && principalPaise > 0L && (tenureText.toIntOrNull() ?: 0) > 0,
                onClick = {
                    onConfirm(
                        label.trim(),
                        lender.trim().ifBlank { "Bank" },
                        loanType,
                        principalPaise,
                        rate,
                        tenure,
                        startDateMillis,
                        (dueDayText.toIntOrNull() ?: 5).coerceIn(1, 31),
                        selectedAccountId,
                        autoDebit
                    )
                }
            ) {
                Text("Add Loan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        CommitmentDatePickerDialog(
            initialMillis = startDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                startDateMillis = picked
                showDatePicker = false
            }
        )
    }
}

// ==================== PAY COMMITMENT / EMI DIALOG ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayCommitmentDialog(
    title: String,
    initialAmountPaise: Long,
    defaultAccountId: Long?,
    accounts: List<AccountMinimal>,
    allowEditAmount: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (amountPaise: Long, paidDateMillis: Long, createTransaction: Boolean, accountId: Long?, notes: String?) -> Unit
) {
    var amountText by remember {
        mutableStateOf(
            if (initialAmountPaise > 0L) {
                if (initialAmountPaise % 100L == 0L) (initialAmountPaise / 100L).toString()
                else "%.2f".format(initialAmountPaise / 100.0)
            } else ""
        )
    }
    var paidDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var createTransaction by remember { mutableStateOf(true) }
    var selectedAccountId by remember {
        mutableStateOf(defaultAccountId ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }
    var accountExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedAmountPaise = ((amountText.trim().toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (allowEditAmount) amountText = it },
                    readOnly = !allowEditAmount,
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Paid Date: ${formatFullDate(paidDateMillis)}")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Create expense transaction", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Uncheck if already logged separately",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = createTransaction, onCheckedChange = { createTransaction = it })
                }

                if (createTransaction) {
                    ExposedDropdownMenuBox(
                        expanded = accountExpanded,
                        onExpandedChange = { accountExpanded = it }
                    ) {
                        val accLabel = accounts.find { it.id == selectedAccountId }?.label ?: "Select Account"
                        OutlinedTextField(
                            value = accLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("From Account") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = accountExpanded,
                            onDismissRequest = { accountExpanded = false }
                        ) {
                            accounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc.label) },
                                    onClick = { selectedAccountId = acc.id; accountExpanded = false }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parsedAmountPaise > 0L && (!createTransaction || selectedAccountId != null),
                onClick = {
                    onConfirm(
                        parsedAmountPaise,
                        paidDateMillis,
                        createTransaction,
                        if (createTransaction) selectedAccountId else null,
                        notes.trim().takeIf { it.isNotBlank() }
                    )
                }
            ) {
                Text("Confirm Paid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        CommitmentDatePickerDialog(
            initialMillis = paidDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                paidDateMillis = picked
                showDatePicker = false
            }
        )
    }
}

// ==================== LINK EXISTING TRANSACTION DIALOG ====================

@Composable
fun LinkTransactionDialog(
    title: String,
    activeAccounts: List<AccountMinimal>,
    allAccounts: List<AccountMinimal>,
    loadCandidates: suspend (query: String, accountId: Long?, includeArchivedAccounts: Boolean, includeLinked: Boolean) -> List<CandidateTransaction>,
    onDismiss: () -> Unit,
    onSelect: (CandidateTransaction) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var showArchivedAccounts by remember { mutableStateOf(false) }
    var showLinked by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<CandidateTransaction>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    val archivedCount = (allAccounts.size - activeAccounts.size).coerceAtLeast(0)
    val displayedAccounts = if (showArchivedAccounts) allAccounts else activeAccounts

    LaunchedEffect(query, selectedAccountId, showArchivedAccounts, showLinked) {
        isLoading = true
        candidates = loadCandidates(query, selectedAccountId, showArchivedAccounts, showLinked)
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link Transaction") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search payee, account, amount…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedAccountId == null,
                        onClick = { selectedAccountId = null },
                        label = {
                            Text(
                                text = if (showArchivedAccounts) "All" else "Active",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                    displayedAccounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = if (selectedAccountId == acc.id) null else acc.id },
                            label = { Text(acc.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                        )
                    }
                    if (archivedCount > 0) {
                        FilterChip(
                            selected = showArchivedAccounts,
                            onClick = {
                                val next = !showArchivedAccounts
                                showArchivedAccounts = next
                                if (!next && activeAccounts.none { it.id == selectedAccountId }) {
                                    selectedAccountId = null
                                }
                            },
                            label = {
                                Text(
                                    text = if (showArchivedAccounts) "Hide Archived" else "Archived ($archivedCount)",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                    FilterChip(
                        selected = showLinked,
                        onClick = { showLinked = !showLinked },
                        label = {
                            Text(
                                text = "Include Linked",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (isLoading) {
                    Text(
                        text = "Loading recent transactions…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else if (candidates.isEmpty()) {
                    Text(
                        text = if (showLinked) "No matching transactions found." else "No matching unlinked transactions. Tap 'Include Linked' or type to search all.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Text(
                        text = "${candidates.size} transactions • scroll to browse",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = candidates, key = { it.id }) { tx ->
                            val isAlreadyLinked = tx.linkedCommitmentName != null
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isAlreadyLinked) {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(tx) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.payeeName?.takeIf { it.isNotBlank() }
                                                ?: tx.categoryLabel?.takeIf { it.isNotBlank() }
                                                ?: tx.comment?.takeIf { it.isNotBlank() }
                                                ?: tx.accountLabel?.takeIf { it.isNotBlank() }
                                                ?: "Payment",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildList {
                                                add(formatFullDate(tx.dateMillis))
                                                tx.accountLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                                tx.categoryLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                                tx.comment?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            }.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isAlreadyLinked) {
                                            Text(
                                                text = "Linked to: ${tx.linkedCommitmentName} (tap to reassign)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formatCommitmentAmount(tx.amount),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

// ==================== SHARED DATE PICKER ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommitmentDatePickerDialog(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val localDate = CommitmentSchedule.toLocalDate(initialMillis)
    val utcStartMillis = localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = utcStartMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedUtc = state.selectedDateMillis
                    if (selectedUtc != null) {
                        val pickedDate = java.time.Instant.ofEpochMilli(selectedUtc)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onConfirm(CommitmentSchedule.toStartOfDayMillis(pickedDate))
                    } else {
                        onDismiss()
                    }
                }
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(state = state)
    }
}
