package org.totschnig.myexpenses.compose.commitments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.domain.commitment.AmountMode
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.commitment.RecurringCycle
import org.totschnig.myexpenses.domain.commitment.RecurringType
import org.totschnig.myexpenses.domain.loan.EmiCalculator
import org.totschnig.myexpenses.domain.loan.LoanType
import org.totschnig.myexpenses.model2.Party
import org.totschnig.myexpenses.viewmodel.CategoryDisplay
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import java.time.LocalDate
import androidx.compose.ui.text.style.TextOverflow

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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        AddEditCommitmentContent(
            initial = initial,
            accounts = accounts,
            categories = categories,
            payees = payees,
            onDismiss = onDismiss,
            onSave = onSave
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddEditCommitmentContent(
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
    var isRecurring by rememberSaveable(key) {
        mutableStateOf(initial?.cycle != RecurringCycle.ONE_TIME)
    }
    var cycle by rememberSaveable(key) {
        mutableStateOf(
            if (initial?.cycle == RecurringCycle.ONE_TIME) RecurringCycle.YEARLY
            else (initial?.cycle ?: RecurringCycle.MONTHLY)
        )
    }
    var customDaysText by rememberSaveable(key) {
        mutableStateOf(
            if (initial?.cycle == RecurringCycle.CUSTOM_DAYS) (initial.customIntervalDays ?: 28).toString()
            else "28"
        )
    }
    var multiYearText by rememberSaveable(key) {
        mutableStateOf(
            if (initial?.cycle == RecurringCycle.MULTI_YEAR) (initial.customIntervalDays ?: 5).toString()
            else "5"
        )
    }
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

    var referenceNumber by rememberSaveable(key) { mutableStateOf(initial?.referenceNumber ?: "") }
    var selectedAccountId by rememberSaveable(key) { mutableStateOf(initial?.linkedAccountId) }
    var selectedCategoryId by rememberSaveable(key) { mutableStateOf(initial?.categoryId) }
    var selectedPayeeId by rememberSaveable(key) { mutableStateOf(initial?.payeeId) }
    var autoDebit by rememberSaveable(key) { mutableStateOf(initial?.autoDebit ?: false) }
    var cancelBeforeRenewal by rememberSaveable(key) { mutableStateOf(initial?.cancelBeforeRenewal ?: false) }
    var notes by rememberSaveable(key) { mutableStateOf(initial?.notes ?: "") }

    val recurringCycles = remember {
        RecurringCycle.entries.filter { it != RecurringCycle.ONE_TIME }
    }

    val saveCommitment = {
        val effectiveCycle = if (isRecurring) cycle else RecurringCycle.ONE_TIME
        val amountPaise = if (amountMode == AmountMode.FIXED) parseInputToMinorUnits(amountText) else 0L
        val customInterval = when (effectiveCycle) {
            RecurringCycle.CUSTOM_DAYS -> (customDaysText.toIntOrNull() ?: 30).coerceAtLeast(1)
            RecurringCycle.MULTI_YEAR -> (multiYearText.toIntOrNull() ?: 2).coerceAtLeast(1)
            else -> null
        }
        val saved = (initial ?: RecurringCommitment(name = name.trim())).copy(
            name = name.trim(),
            type = type,
            cycle = effectiveCycle,
            customIntervalDays = customInterval,
            amountMode = amountMode,
            amount = amountPaise,
            nextDueDate = if (effectiveCycle == RecurringCycle.ON_DEMAND) null else nextDueDateMillis,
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

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    TopAppBar(
                        title = { Text(if (isEditing) "Edit Commitment" else "Add Commitment") },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        }
                    )
                },
                bottomBar = {
                    val canSave = name.isNotBlank()
                    Surface(
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = saveCommitment,
                                enabled = canSave,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isEditing) "Save" else "Add", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Section 1: Details
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Details",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Name") },
                            placeholder = { Text("e.g., Bike Insurance, Internet, Netflix") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Type",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RecurringType.entries.forEach { t ->
                                FilterChip(
                                    selected = type == t,
                                    onClick = {
                                        type = t
                                        if (!isEditing && (t == RecurringType.INSURANCE || t == RecurringType.PREPAID)) {
                                            cycle = RecurringCycle.YEARLY
                                        }
                                    },
                                    label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // Section 2: Schedule & Renewal / Expiry
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            if (type == RecurringType.INSURANCE) "Policy Expiry & Schedule" else "Schedule",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Recurring", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    if (isRecurring) "Repeats automatically after payment"
                                    else "One-time / multi-year pack (expiry only)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                        }

                        if (isRecurring) {
                            LabeledDropdownField(
                                label = "Billing / Renewal Cycle",
                                selectedLabel = cycle.label,
                                items = recurringCycles,
                                itemLabel = { it.label },
                                onSelect = { it?.let { cycle = it } }
                            )

                            if (cycle == RecurringCycle.MULTI_YEAR) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(2, 3, 5).forEach { yrs ->
                                        FilterChip(
                                            selected = multiYearText == yrs.toString(),
                                            onClick = { multiYearText = yrs.toString() },
                                            label = { Text("$yrs Years", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = multiYearText,
                                    onValueChange = { multiYearText = it.filter(Char::isDigit) },
                                    label = { Text("Repeat every (years)") },
                                    placeholder = { Text("e.g., 2, 3, 5") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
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
                        }

                        if (!isRecurring || cycle != RecurringCycle.ON_DEMAND) {
                            val datePrefix = if (!isRecurring || type == RecurringType.INSURANCE) "Expiry Date" else "Next Due"
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("$datePrefix: ${formatFullDate(nextDueDateMillis)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Section 3: Amount
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Amount",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                                    text = "Variable amount • Last paid: ${formatCommitmentAmount(lastPaid)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Section 4: Linking, Reminders & Notes
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Linking & Notes (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = referenceNumber,
                            onValueChange = { referenceNumber = it },
                            label = { Text(if (type == RecurringType.INSURANCE) "Policy / Vehicle #" else "Reference / Policy / Consumer #") },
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
        }
    }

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
                    Text("First EMI Date: ${formatFullDate(startDateMillis)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                Text("Add Loan", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
