package org.totschnig.myexpenses.compose.commitments

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import org.totschnig.myexpenses.domain.commitment.CommitmentSchedule
import org.totschnig.myexpenses.domain.commitment.RecurringType
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val inrFormatterWhole: NumberFormat
    get() = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }

private val inrFormatterDecimal: NumberFormat
    get() = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 2
    }

private val shortDateFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault())
private val fullDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())
private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

fun formatCommitmentAmount(minorUnits: Long, isEstimated: Boolean = false): String {
    val absUnits = abs(minorUnits)
    val prefix = if (isEstimated) "~₹" else "₹"
    return if (absUnits % 100L == 0L) {
        prefix + inrFormatterWhole.format(absUnits / 100L)
    } else {
        prefix + inrFormatterDecimal.format(absUnits / 100.0)
    }
}

fun minorUnitsToInputString(minorUnits: Long): String = when {
    minorUnits <= 0L -> ""
    minorUnits % 100L == 0L -> (minorUnits / 100L).toString()
    else -> "%.2f".format(minorUnits / 100.0)
}

fun parseInputToMinorUnits(text: String): Long =
    ((text.trim().toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()

fun formatShortDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val date = Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    val currentYear = LocalDate.now(zoneId).year
    return if (date.year == currentYear) {
        date.format(shortDateFormatter)
    } else {
        date.format(fullDateFormatter)
    }
}

fun formatFullDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate().format(fullDateFormatter)

fun formatMonthYear(month: YearMonth): String = month.format(monthYearFormatter)

fun formatRelativeDue(dueMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val todayMillis = CommitmentSchedule.toStartOfDayMillis(LocalDate.now(zoneId), zoneId)
    val diff = CommitmentSchedule.daysBetween(todayMillis, dueMillis, zoneId)
    return when {
        diff < -1L -> "${abs(diff)}d overdue"
        diff == -1L -> "1d overdue"
        diff == 0L -> "Due today"
        diff == 1L -> "Tomorrow"
        diff <= 30L -> "In ${diff}d"
        else -> formatShortDate(dueMillis, zoneId)
    }
}

fun formatDaysSincePaid(lastPaidMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val todayMillis = CommitmentSchedule.toStartOfDayMillis(LocalDate.now(zoneId), zoneId)
    val diff = CommitmentSchedule.daysBetween(lastPaidMillis, todayMillis, zoneId)
    return when {
        diff <= 0L -> "Paid today"
        diff == 1L -> "Paid yesterday"
        diff < 60L -> "Paid ${diff}d ago"
        else -> "Last paid ${formatShortDate(lastPaidMillis, zoneId)}"
    }
}

fun RecurringType.icon(): ImageVector = when (this) {
    RecurringType.BILL -> Icons.Default.ReceiptLong
    RecurringType.SUBSCRIPTION -> Icons.Default.Repeat
    RecurringType.INSURANCE -> Icons.Default.Shield
    RecurringType.PREPAID -> Icons.Default.PhoneAndroid
    RecurringType.OTHER -> Icons.Default.Category
}

fun loanIcon(): ImageVector = Icons.Default.AccountBalance

@Composable
fun commitmentSemanticColors(): CommitmentSemanticPalette {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) {
        CommitmentSemanticPalette(
            success = Color(0xFF81C784),
            successContainer = Color(0xFF1B3A24),
            warning = Color(0xFFFFB74D),
            warningContainer = Color(0xFF3E2A12),
            billAccent = Color(0xFF64B5F6),
            subscriptionAccent = Color(0xFFBA68C8),
            insuranceAccent = Color(0xFF4DB6AC),
            prepaidAccent = Color(0xFFFFB74D),
            loanAccent = Color(0xFF90CAF9)
        )
    } else {
        CommitmentSemanticPalette(
            success = Color(0xFF2E7D32),
            successContainer = Color(0xFFE8F5E9),
            warning = Color(0xFFE65100),
            warningContainer = Color(0xFFFFF3E0),
            billAccent = Color(0xFF1565C0),
            subscriptionAccent = Color(0xFF7B1FA2),
            insuranceAccent = Color(0xFF00695C),
            prepaidAccent = Color(0xFFEF6C00),
            loanAccent = Color(0xFF1976D2)
        )
    }
}

data class CommitmentSemanticPalette(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val billAccent: Color,
    val subscriptionAccent: Color,
    val insuranceAccent: Color,
    val prepaidAccent: Color,
    val loanAccent: Color
) {
    fun accentFor(type: RecurringType): Color = when (type) {
        RecurringType.BILL -> billAccent
        RecurringType.SUBSCRIPTION -> subscriptionAccent
        RecurringType.INSURANCE -> insuranceAccent
        RecurringType.PREPAID -> prepaidAccent
        RecurringType.OTHER -> loanAccent
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> LabeledDropdownField(
    label: String,
    selectedLabel: String,
    items: List<T>,
    itemLabel: (T) -> String,
    onSelect: (T?) -> Unit,
    includeNone: Boolean = false,
    noneLabel: String = "None",
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (includeNone) {
                DropdownMenuItem(
                    text = { Text(noneLabel) },
                    onClick = {
                        onSelect(null)
                        expanded = false
                    }
                )
            }
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(itemLabel(item), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onSelect(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitmentDatePickerDialog(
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
                        val pickedDate = Instant.ofEpochMilli(selectedUtc)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onConfirm(CommitmentSchedule.toStartOfDayMillis(pickedDate))
                    } else {
                        onDismiss()
                    }
                }
            ) { Text("OK", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    ) {
        DatePicker(state = state)
    }
}
