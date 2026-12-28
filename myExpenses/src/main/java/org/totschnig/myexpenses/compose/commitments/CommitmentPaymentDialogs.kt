package org.totschnig.myexpenses.compose.commitments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.domain.commitment.CandidateTransaction
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal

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
    var amountText by rememberSaveable(title) {
        mutableStateOf(minorUnitsToInputString(initialAmountPaise))
    }
    var paidDateMillis by rememberSaveable(title) { mutableLongStateOf(System.currentTimeMillis()) }
    var createTransaction by rememberSaveable(title) { mutableStateOf(true) }
    var selectedAccountId by rememberSaveable(title) {
        mutableStateOf(defaultAccountId ?: accounts.firstOrNull()?.id)
    }
    var notes by rememberSaveable(title) { mutableStateOf("") }
    var showDatePicker by rememberSaveable(title) { mutableStateOf(false) }

    val parsedAmountPaise = parseInputToMinorUnits(amountText)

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
                    Text("Paid Date: ${formatFullDate(paidDateMillis)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    LabeledDropdownField(
                        label = "From Account",
                        selectedLabel = accounts.find { it.id == selectedAccountId }?.label ?: "Select Account",
                        items = accounts,
                        itemLabel = { it.label },
                        onSelect = { selectedAccountId = it?.id }
                    )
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
                Text("Confirm Paid", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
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

@Composable
fun LinkTransactionDialog(
    title: String,
    activeAccounts: List<AccountMinimal>,
    allAccounts: List<AccountMinimal>,
    loadCandidates: suspend (query: String, accountId: Long?, includeArchivedAccounts: Boolean, includeLinked: Boolean) -> List<CandidateTransaction>,
    onDismiss: () -> Unit,
    onSelect: (CandidateTransaction) -> Unit
) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    var selectedAccountId by rememberSaveable(title) { mutableStateOf<Long?>(null) }
    var showArchivedAccounts by rememberSaveable(title) { mutableStateOf(false) }
    var showLinked by rememberSaveable(title) { mutableStateOf(false) }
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
            TextButton(onClick = onDismiss) { Text("Close", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    )
}
