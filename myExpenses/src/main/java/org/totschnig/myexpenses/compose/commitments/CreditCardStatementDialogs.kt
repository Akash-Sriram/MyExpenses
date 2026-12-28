package org.totschnig.myexpenses.compose.commitments

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import org.totschnig.myexpenses.activity.ExpenseEdit
import org.totschnig.myexpenses.activity.SystemViewIntentProvider
import org.totschnig.myexpenses.compose.reconcile.PdfPasswordDialog
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.loan.CreditCardDetail
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.model.PREDEFINED_NAME_BANK
import org.totschnig.myexpenses.model.PREDEFINED_NAME_CCARD
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.reconcile.BillPdfHelper
import org.totschnig.myexpenses.reconcile.BillPdfResult
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import java.time.LocalDate
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun AddCreditCardStatementDialog(
    accounts: List<AccountMinimal>,
    cardDetails: List<CreditCardDetail>,
    initialAccountId: Long? = null,
    onDismiss: () -> Unit,
    onSave: (CreditCardStatement) -> Unit
) {
    val ccAccounts = accounts.filter { it.type?.name == PREDEFINED_NAME_CCARD }.ifEmpty { accounts }
    val detailByAccount = cardDetails.associateBy { it.accountId }

    var selectedAccountId by rememberSaveable(initialAccountId) {
        mutableStateOf(initialAccountId ?: ccAccounts.firstOrNull()?.id)
    }
    var statementDateMillis by rememberSaveable {
        mutableLongStateOf(CommitmentSchedule.toStartOfDayMillis(LocalDate.now()))
    }
    var dueDateMillis by rememberSaveable {
        mutableLongStateOf(CommitmentSchedule.toStartOfDayMillis(LocalDate.now().plusDays(18)))
    }
    var totalDueText by rememberSaveable { mutableStateOf("") }
    var minDueText by rememberSaveable { mutableStateOf("") }
    var pdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var scanStatusMessage by rememberSaveable { mutableStateOf<String?>(null) }

    var showStatementDatePicker by rememberSaveable { mutableStateOf(false) }
    var showDueDatePicker by rememberSaveable { mutableStateOf(false) }
    var lockedPdfUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var lockedPdfName by rememberSaveable { mutableStateOf("") }
    var lockedPdfError by rememberSaveable { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val scanStatementPdf: (Uri, String?) -> Unit = { uri, pwd ->
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                BillPdfHelper.inspectAndUnlockPdf(
                    context = context,
                    uri = uri,
                    password = pwd,
                    saveUnlockedCopy = true
                )
            }
            when (res) {
                is BillPdfResult.Success -> {
                    lockedPdfUri = null
                    lockedPdfError = null
                    pdfUriString = res.unlockedUri.toString()
                    val s = res.summary
                    if (s.statementDateMillis != null) statementDateMillis = s.statementDateMillis
                    if (s.dueDateMillis != null) dueDateMillis = s.dueDateMillis
                    if (s.totalAmountDuePaise != null && s.totalAmountDuePaise > 0L) {
                        totalDueText = minorUnitsToInputString(s.totalAmountDuePaise)
                    }
                    if (s.minimumAmountDuePaise != null && s.minimumAmountDuePaise > 0L) {
                        minDueText = minorUnitsToInputString(s.minimumAmountDuePaise)
                    }
                    val matchedAccId = s.cardLast4?.let { last4 ->
                        cardDetails.firstOrNull { it.cardLast4 == last4 }?.accountId
                            ?: ccAccounts.firstOrNull { it.label.contains(last4) }?.id
                    }
                    if (matchedAccId != null) {
                        selectedAccountId = matchedAccId
                    }
                    val matchedAccLabel = ccAccounts.firstOrNull { it.id == (matchedAccId ?: selectedAccountId) }?.label
                    scanStatusMessage = buildList {
                        s.cardLast4?.let { add("Card ••••$it${if (matchedAccLabel != null) " ($matchedAccLabel)" else ""}") }
                        s.dueDateMillis?.let { add("Due ${formatShortDate(it)}") }
                        s.totalAmountDuePaise?.let { add(formatCommitmentAmount(it)) }
                    }.joinToString(" • ").ifBlank {
                        "PDF attached (enter any missing fields below)"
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
        if (uri != null) scanStatementPdf(uri, null)
    }

    val totalDuePaise = parseInputToMinorUnits(totalDueText)
    val minDuePaise = parseInputToMinorUnits(minDueText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Credit Card Statement Due") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (pdfUriString != null) "Replace Statement PDF" else "Attach & Scan Statement PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                scanStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                LabeledDropdownField(
                    label = "Credit Card",
                    selectedLabel = ccAccounts.find { it.id == selectedAccountId }?.let { acc ->
                        val last4 = detailByAccount[acc.id]?.cardLast4
                        if (last4 != null) "${acc.label} (••••$last4)" else acc.label
                    } ?: "Select Card",
                    items = ccAccounts,
                    itemLabel = { acc ->
                        val last4 = detailByAccount[acc.id]?.cardLast4
                        if (last4 != null) "${acc.label} (••••$last4)" else acc.label
                    },
                    onSelect = { selectedAccountId = it?.id }
                )

                OutlinedTextField(
                    value = totalDueText,
                    onValueChange = { totalDueText = it },
                    label = { Text("Total Amount Due (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = minDueText,
                    onValueChange = { minDueText = it },
                    label = { Text("Minimum Due (optional, ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { showDueDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Due Date: ${formatFullDate(dueDateMillis)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = { showStatementDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Statement Date: ${formatFullDate(statementDateMillis)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedAccountId != null && totalDuePaise > 0L,
                onClick = {
                    val accId = selectedAccountId ?: return@Button
                    onSave(
                        CreditCardStatement(
                            accountId = accId,
                            statementDate = statementDateMillis,
                            dueDate = dueDateMillis,
                            totalDueAmount = totalDuePaise,
                            minDueAmount = minDuePaise,
                            statementPdfUri = pdfUriString
                        )
                    )
                }
            ) {
                Text("Save Due", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    )

    if (showDueDatePicker) {
        CommitmentDatePickerDialog(
            initialMillis = dueDateMillis,
            onDismiss = { showDueDatePicker = false },
            onConfirm = { dueDateMillis = it; showDueDatePicker = false }
        )
    }

    if (showStatementDatePicker) {
        CommitmentDatePickerDialog(
            initialMillis = statementDateMillis,
            onDismiss = { showStatementDatePicker = false },
            onConfirm = { statementDateMillis = it; showStatementDatePicker = false }
        )
    }

    if (lockedPdfUri != null) {
        PdfPasswordDialog(
            fileName = lockedPdfName.ifBlank { "statement.pdf" },
            errorMessage = lockedPdfError,
            onUnlock = { pwd -> lockedPdfUri?.let { scanStatementPdf(it, pwd) } },
            onDismiss = { lockedPdfUri = null; lockedPdfError = null }
        )
    }
}

@Composable
fun PayCreditCardBillDialog(
    statement: CreditCardStatement,
    accounts: List<AccountMinimal>,
    onDismiss: () -> Unit,
    onLinkExisting: (() -> Unit)? = null,
    onConfirm: (fromAccountId: Long, amountPaise: Long, paidDateMillis: Long, referenceNumber: String?, attachmentUri: Uri?) -> Unit
) {
    val paymentSources = accounts.filter { it.id != statement.accountId }

    var amountText by rememberSaveable(statement.id) {
        mutableStateOf(minorUnitsToInputString(statement.totalDueAmount))
    }
    var paidDateMillis by rememberSaveable(statement.id) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    var selectedFromAccountId by rememberSaveable(statement.id) {
        mutableStateOf(if (paymentSources.size == 1) paymentSources.first().id else null)
    }
    var refNumberText by rememberSaveable(statement.id) { mutableStateOf("") }
    var screenshotUri by rememberSaveable(statement.id) { mutableStateOf<Uri?>(null) }
    var screenshotStatus by rememberSaveable(statement.id) { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable(statement.id) { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val screenshotLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            screenshotUri = uri
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    BillPdfHelper.inspectPaymentScreenshot(context, uri)
                }
                if (parsed != null) {
                    parsed.amountPaise?.takeIf { it > 0L }?.let {
                        amountText = minorUnitsToInputString(it)
                    }
                    parsed.paidDateMillis?.let { paidDateMillis = it }
                    parsed.referenceNumber?.let { refNumberText = it }
                    parsed.fromAccountLast4?.let { accLast4 ->
                        paymentSources.firstOrNull { it.label.contains(accLast4) }?.let {
                            selectedFromAccountId = it.id
                        }
                    }
                    screenshotStatus = buildList {
                        parsed.amountPaise?.let { add(formatCommitmentAmount(it)) }
                        parsed.paidDateMillis?.let { add(formatShortDate(it)) }
                        parsed.referenceNumber?.let { add("Ref: $it") }
                    }.joinToString(" • ").ifBlank { "Screenshot scanned" }
                } else {
                    screenshotStatus = "Could not read screenshot"
                }
            }
        }
    }

    val parsedAmountPaise = parseInputToMinorUnits(amountText)
    val cardTitle = statement.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay Credit Card Bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "$cardTitle${statement.cardLast4?.let { " (••••$it)" } ?: ""}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                if (onLinkExisting != null) {
                    FilledTonalButton(
                        onClick = onLinkExisting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Link Existing Payment", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = { screenshotLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan Payment Screenshot", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                screenshotStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                LabeledDropdownField(
                    label = "Pay From Account",
                    selectedLabel = paymentSources.find { it.id == selectedFromAccountId }?.label ?: "Select Account",
                    items = paymentSources,
                    itemLabel = { it.label },
                    onSelect = { selectedFromAccountId = it?.id }
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = refNumberText,
                    onValueChange = { refNumberText = it },
                    label = { Text("Reference # (optional)") },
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
            }
        },
        confirmButton = {
            Button(
                enabled = selectedFromAccountId != null && parsedAmountPaise > 0L,
                onClick = {
                    selectedFromAccountId?.let { srcId ->
                        onConfirm(
                            srcId,
                            parsedAmountPaise,
                            paidDateMillis,
                            refNumberText.trim().takeIf { it.isNotBlank() },
                            screenshotUri
                        )
                    }
                }
            ) {
                Text("Pay & Mark Settled", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            onConfirm = { paidDateMillis = it; showDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreditCardStatementDetailSheet(
    statement: CreditCardStatement,
    onDismiss: () -> Unit,
    onPay: () -> Unit,
    onLinkTransfer: () -> Unit,
    onUnmarkPaid: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val palette = commitmentSemanticColors()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by rememberSaveable(statement.id) { mutableStateOf(false) }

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
                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = palette.loanAccent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statement.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card Bill",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildList {
                            statement.cardLast4?.let { add("••••$it") }
                            add(if (statement.isPaid) "Paid" else "Due ${formatFullDate(statement.dueDate)}")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatCommitmentAmount(statement.totalDueAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOfNotNull(
                    "Statement: ${formatFullDate(statement.statementDate)}",
                    "Due: ${formatFullDate(statement.dueDate)} (${formatRelativeDue(statement.dueDate)})",
                    statement.minDueAmount.takeIf { it > 0L }?.let { "Min Due: ${formatCommitmentAmount(it)}" }
                ).forEach { chip ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            if (!statement.isPaid) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPay,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pay Bill", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onLinkTransfer,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Link Txn", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                statement.statementPdfUri?.let { uriStr ->
                    AssistChip(
                        onClick = {
                            try {
                                val uri = Uri.parse(uriStr)
                                val intent = SystemViewIntentProvider().getViewIntent(context, uri, "application/pdf").apply {
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        },
                        label = { Text("View PDF") },
                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                if (statement.isPaid) {
                    statement.paymentTransactionId?.let { txId ->
                        AssistChip(
                            onClick = {
                                context.startActivity(
                                    Intent(context, ExpenseEdit::class.java).apply { putExtra(KEY_ROWID, txId) }
                                )
                            },
                            label = { Text("Open Txn") },
                            leadingIcon = { Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    AssistChip(
                        onClick = onUnmarkPaid,
                        label = { Text("Mark Unpaid") },
                        leadingIcon = { Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp)) }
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
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete statement due?") },
            text = { Text("Remove this statement record? Any recorded Bank -> Card transfer stays intact.") },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        )
    }
}
