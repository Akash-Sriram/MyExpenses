package org.totschnig.myexpenses.compose.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

/**
 * Standard single-hand bottom-right primary action FAB for edit/create forms.
 */
@Composable
fun SaveFab(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector = Icons.Default.Check,
    containerColor: Color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
) {
    ExtendedFloatingActionButton(
        onClick = { if (enabled) onClick() },
        icon = { Icon(icon, contentDescription = null) },
        text = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier.semantics { if (!enabled) disabled() }
    )
}
