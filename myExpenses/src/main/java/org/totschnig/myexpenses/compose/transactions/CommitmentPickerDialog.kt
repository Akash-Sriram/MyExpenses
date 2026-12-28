package org.totschnig.myexpenses.compose.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.compose.commitments.formatCommitmentAmount
import org.totschnig.myexpenses.compose.commitments.formatShortDate
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.loan.CreditCardStatement

@Composable
fun CommitmentPickerDialog(
    commitments: List<RecurringCommitment>,
    selectedCommitmentId: Long?,
    onSelect: (RecurringCommitment) -> Unit,
    onDismiss: () -> Unit,
    ccStatements: List<CreditCardStatement> = emptyList(),
    selectedCcStatementId: Long? = null,
    onSelectCcStatement: (CreditCardStatement) -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val filteredCommitments = commitments.filter { c ->
        q.isEmpty() ||
            c.name.contains(q, ignoreCase = true) ||
            c.type.label.contains(q, ignoreCase = true) ||
            (c.referenceNumber?.contains(q, ignoreCase = true) == true)
    }
    val filteredCcStatements = ccStatements.filter { stmt ->
        q.isEmpty() ||
            (stmt.accountLabel?.contains(q, ignoreCase = true) == true) ||
            (stmt.cardLast4?.contains(q, ignoreCase = true) == true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link to Commitment", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (commitments.isEmpty() && ccStatements.isEmpty()) {
                    Text(
                        text = "No active commitments found. Add one from the Commitments tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                "Search bill, sub, meter #…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (filteredCcStatements.isNotEmpty()) {
                            Text(
                                text = "Unpaid Credit Card Bills",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            filteredCcStatements.forEach { stmt ->
                                val isSelected = stmt.id == selectedCcStatementId
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectCcStatement(stmt) },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stmt.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card Bill",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Due ${formatShortDate(stmt.dueDate)} • ${formatCommitmentAmount(stmt.totalDueAmount)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        filteredCommitments.forEach { commitment ->
                            val isSelected = commitment.id == selectedCommitmentId
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(commitment) },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = commitment.name,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildList {
                                            add(commitment.type.label)
                                            add(commitment.cycleLabel)
                                            commitment.referenceNumber?.takeIf { it.isNotBlank() }?.let { add("#$it") }
                                        }.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}
