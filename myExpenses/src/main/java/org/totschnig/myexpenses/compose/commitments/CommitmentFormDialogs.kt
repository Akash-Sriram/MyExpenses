package org.totschnig.myexpenses.compose.commitments

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.totschnig.myexpenses.compose.reconcile.PdfPasswordDialog
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.loan.EmiCalculator
import org.totschnig.myexpenses.domain.loan.LoanType
import org.totschnig.myexpenses.model2.Party
import org.totschnig.myexpenses.reconcile.BillPdfHelper
import org.totschnig.myexpenses.reconcile.BillPdfResult
import org.totschnig.myexpenses.viewmodel.CategoryDisplay
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import java.time.LocalDate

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
    val key = initial?.id ?: 0L
    var name by rememberSaveable(key) { mutableStateOf(initial?.name ?: "") }
    var type by rememberSaveable(key) { mutableStateOf(initial?.type ?: RecurringType.BILL) }
    var cycle by rememberSaveable(key) { mutableStateOf(initial?.cycle ?: RecurringCycle.MONTHLY) }
    var customDaysText by rememberSaveable(key) { mutableStateOf((initial?.customIntervalDays ?: 28).toString()) }
    var amountMode by rememberSaveable(key) { mutableStateOf(initial?.amountMode ?: AmountMode.FIXED) }
    var amountText by rememberSaveable(key) {
        mutableStateOf(minorUnitsToInputString(initial?.amount ?: 0L))
    }
    var nextDueDateMillis by rememberSaveable(key) {
        mutableLongStateOf(
            initial?.nextDueDate ?: CommitmentSchedule.toStartOfDayMillis(LocalDate.now().plusDays(7))
        )
    }
    var showDatePicker by rememberSaveable(key) { mutableStateOf(false) }
    var showMore by rememberSaveable(key) {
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

    var referenceNumber by rememberSaveable(key) { mutableStateOf(initial?.referenceNumber ?: "") }
    var selectedAccountId by rememberSaveable(key) { mutableStateOf(initial?.linkedAccountId) }
    var selectedCategoryId by rememberSaveable(key) { mutableStateOf(initial?.categoryId) }
    var selectedPayeeId by rememberSaveable(key) { mutableStateOf(initial?.payeeId) }
    var autoDebit by rememberSaveable(key) { mutableStateOf(initial?.autoDebit ?: false) }
    var cancelBeforeRenewal by rememberSaveable(key) { mutableStateOf(initial?.cancelBeforeRenewal ?: false) }
    var notes by rememberSaveable(key) { mutableStateOf(initial?.notes ?: "") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanStatusMessage by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var lockedPdfUri by rememberSaveable(key) { mutableStateOf<Uri?>(null) }
    var lockedPdfName by rememberSaveable(key) { mutableStateOf("") }
    var lockedPdfError by rememberSaveable(key) { mutableStateOf<String?>(null) }

    val scanBillPdf: (Uri, String?) -> Unit = { uri, pwd ->
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                BillPdfHelper.inspectAndUnlockPdf(context, uri, password = pwd, saveUnlockedCopy = false)
            }
            when (res) {
                is BillPdfResult.Success -> {
                    lockedPdfUri = null
                    lockedPdfError = null
                    val s = res.summary
                    if (s.dueDateMillis != null) {
                        nextDueDateMillis = s.dueDateMillis
                    }
                    if (s.totalAmountDuePaise != null && s.totalAmountDuePaise > 0L) {
                        amountMode = AmountMode.FIXED
                        amountText = minorUnitsToInputString(s.totalAmountDuePaise)
                    }
                    if (name.isBlank()) {
                        name = res.fileName.substringBeforeLast('.').replace('_', ' ').take(40)
                    }
                    scanStatusMessage = when {
                        s.dueDateMillis != null && s.totalAmountDuePaise != null ->
                            "Captured Due: ${formatFullDate(s.dueDateMillis)} • ${formatCommitmentAmount(s.totalAmountDuePaise)}"
                        s.dueDateMillis != null ->
                            "Captured Due Date: ${formatFullDate(s.dueDateMillis)}"
                        s.totalAmountDuePaise != null ->
                            "Captured Amount: ${formatCommitmentAmount(s.totalAmountDuePaise)}"
                        else -> "PDF unlocked, but no Due Date / Amount Due label found."
                    }
                }
                is BillPdfResult.PasswordRequired -> {
                    lockedPdfUri = res.uri
                    lockedPdfName = res.fileName
                    lockedPdfError = res.errorMessage
                }
                is BillPdfResult.Error -> {
                    lockedPdfUri = null
                    scanStatusMessage = res.message
                }
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) scanBillPdf(uri, null)
    }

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

                LabeledDropdownField(
                    label = "Billing Cycle",
                    selectedLabel = cycle.label,
                    items = RecurringCycle.entries,
                    itemLabel = { it.label },
                    onSelect = { it?.let { cycle = it } }
                )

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

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AmountMode.entries.forEach { mode ->
                        FilterChip(
                            selected = amountMode == mode,
                            onClick = { amountMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                if (amountMode == AmountMode.FIXED) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    initial?.lastPaidAmount?.takeIf { it > 0L }?.let { lastPaid ->
                        Text(
                            text = "Variable bill • Last paid: ${formatCommitmentAmount(lastPaid)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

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

                OutlinedButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan Statement / Bill PDF")
                }

                scanStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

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

                        LabeledDropdownField(
                            label = "Default Account",
                            selectedLabel = accounts.find { it.id == selectedAccountId }?.label ?: "None",
                            items = accounts,
                            itemLabel = { it.label },
                            onSelect = { selectedAccountId = it?.id },
                            includeNone = true
                        )

                        LabeledDropdownField(
                            label = "Category (for Pay & Match)",
                            selectedLabel = categories.find { it.id == selectedCategoryId }?.fullPath ?: "None",
                            items = categories,
                            itemLabel = { it.fullPath },
                            onSelect = { selectedCategoryId = it?.id },
                            includeNone = true
                        )

                        LabeledDropdownField(
                            label = "Payee (for Pay & Match)",
                            selectedLabel = payees.find { it.id == selectedPayeeId }?.name ?: "None",
                            items = payees,
                            itemLabel = { it.name },
                            onSelect = { selectedPayeeId = it?.id },
                            includeNone = true
                        )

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
                    val amountPaise = if (amountMode == AmountMode.FIXED) parseInputToMinorUnits(amountText) else 0L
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

    if (lockedPdfUri != null) {
        PdfPasswordDialog(
            fileName = lockedPdfName.ifBlank { "statement.pdf" },
            errorMessage = lockedPdfError,
            onUnlock = { pwd -> lockedPdfUri?.let { scanBillPdf(it, pwd) } },
            onDismiss = {
                lockedPdfUri = null
                lockedPdfError = null
            }
        )
    }
}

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
    var label by rememberSaveable { mutableStateOf("") }
    var lender by rememberSaveable { mutableStateOf("") }
    var loanType by rememberSaveable { mutableStateOf(LoanType.REDUCING_BALANCE) }
    var principalText by rememberSaveable { mutableStateOf("") }
    var rateText by rememberSaveable { mutableStateOf("10.5") }
    var tenureText by rememberSaveable { mutableStateOf("24") }
    var dueDayText by rememberSaveable { mutableStateOf("5") }
    var selectedAccountId by rememberSaveable { mutableStateOf(accounts.firstOrNull()?.id) }
    var autoDebit by rememberSaveable { mutableStateOf(false) }
    var startDateMillis by rememberSaveable {
        mutableLongStateOf(CommitmentSchedule.toStartOfDayMillis(LocalDate.now()))
    }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    val principalPaise = parseInputToMinorUnits(principalText)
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

                LabeledDropdownField(
                    label = "Linked Account",
                    selectedLabel = accounts.find { it.id == selectedAccountId }?.label ?: "None",
                    items = accounts,
                    itemLabel = { it.label },
                    onSelect = { selectedAccountId = it?.id },
                    includeNone = true
                )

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
