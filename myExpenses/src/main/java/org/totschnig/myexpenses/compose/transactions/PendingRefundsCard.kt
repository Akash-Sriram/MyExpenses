package org.totschnig.myexpenses.compose.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.totschnig.myexpenses.compose.LocalCurrencyFormatter
import org.totschnig.myexpenses.model.Money
import org.totschnig.myexpenses.util.formatMoney
import org.totschnig.myexpenses.viewmodel.data.RefundClaim
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun PendingRefundsCard(
    claims: List<RefundClaim>,
    onSettle: (RefundClaim) -> Unit,
    onCancelTracking: (RefundClaim) -> Unit,
    modifier: Modifier = Modifier
) {
    if (claims.isEmpty()) return

    val currencyFormatter = LocalCurrencyFormatter.current
    var isExpanded by remember { mutableStateOf(false) }
    var claimToSettle by remember { mutableStateOf<RefundClaim?>(null) }
    var claimToCancel by remember { mutableStateOf<RefundClaim?>(null) }

    val totalAmount = remember(claims) {
        claims.fold(Money(claims.first().expectedAmount.currencyUnit, 0L)) { acc, c ->
            try {
                acc + c.expectedAmount
            } catch (e: Exception) {
                acc
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFF8E1)
        ),
        border = BorderStroke(1.dp, Color(0xFFFFB74D)),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFFFF9800), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassTop,
                            contentDescription = "Pending Refunds",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Pending Refunds (${claims.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE65100)
                        )
                        Text(
                            text = "Total Expected: ${currencyFormatter.formatMoney(totalAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF5D4037)
                        )
                    }
                }

                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = Color(0xFFE65100)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = Color(0xFFFFCC80), thickness = 0.8.dp)
                    Spacer(modifier = Modifier.height(8.dp))

                    claims.forEach { claim ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = claim.payeeName ?: "Unknown Merchant",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF3E2723)
                                )
                                val dateStr = remember(claim.initiatedDate) {
                                    val dt = LocalDateTime.ofInstant(
                                        Instant.ofEpochSecond(claim.initiatedDate),
                                        ZoneId.systemDefault()
                                    )
                                    dt.format(DateTimeFormatter.ofPattern("MMM dd, h:mm a"))
                                }
                                Text(
                                    text = "Awaiting since $dateStr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF795548)
                                )
                                claim.referenceNumber?.takeIf { it.isNotBlank() }?.let { ref ->
                                    Text(
                                        text = "Ref: $ref",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF8D6E63)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = currencyFormatter.formatMoney(claim.expectedAmount),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color(0xFFD84315),
                                    modifier = Modifier.padding(end = 8.dp)
                                )

                                FilledTonalButton(
                                    onClick = { claimToSettle = claim },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFF2E7D32),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                        horizontal = 10.dp,
                                        vertical = 4.dp
                                    )
                                ) {
                                    Text("Settle", fontSize = 12.sp)
                                }

                                IconButton(
                                    onClick = { claimToCancel = claim },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel tracking",
                                        tint = Color(0xFF8D6E63),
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

    claimToSettle?.let { claim ->
        AlertDialog(
            onDismissRequest = { claimToSettle = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF2E7D32)
                )
            },
            title = {
                Text("Settle Refund Claim")
            },
            text = {
                Text(
                    "Mark refund of ${currencyFormatter.formatMoney(claim.expectedAmount)} from ${claim.payeeName ?: "Merchant"} as settled and received?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSettle(claim)
                        claimToSettle = null
                    }
                ) {
                    Text("Mark Settled", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { claimToSettle = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    claimToCancel?.let { claim ->
        AlertDialog(
            onDismissRequest = { claimToCancel = null },
            title = { Text("Stop Tracking Refund?") },
            text = {
                Text(
                    "Do you want to stop tracking the pending refund of ${currencyFormatter.formatMoney(claim.expectedAmount)} from ${claim.payeeName ?: "Merchant"}?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCancelTracking(claim)
                        claimToCancel = null
                    }
                ) {
                    Text("Stop Tracking", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { claimToCancel = null }) {
                    Text("Keep Tracking")
                }
            }
        )
    }
}
