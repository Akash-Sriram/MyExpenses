package org.totschnig.myexpenses.compose.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.compose.MenuEntry
import org.totschnig.myexpenses.compose.TooltipIconButton
import org.totschnig.myexpenses.compose.TooltipIconMenu
import org.totschnig.myexpenses.compose.UiText
import org.totschnig.myexpenses.compose.main.AppEvent
import org.totschnig.myexpenses.compose.main.AppEventHandler
import org.totschnig.myexpenses.model.AccountGrouping


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ViewOptionsMenu(
    activeGrouping: AccountGrouping<*>,
    onGroupingChange: (AccountGrouping<*>) -> Unit,
    onSort: () -> Unit,
    isFullScreen: Boolean,
    onToggleFullScreen: (() -> Unit)?,
) {
    val groupingOptions = remember { AccountGrouping.ALL_VALUES }
    var showSheet by rememberSaveable { mutableStateOf(false) }

    TooltipIconButton(
        tooltip = "Sort & Group",
        imageVector = Icons.Default.Tune
    ) { showSheet = true }

    if (showSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets.navigationBars }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Sort & Group",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.menu_grouping),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupingOptions.forEach { option ->
                            val selected = activeGrouping == option
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onGroupingChange(option)
                                    showSheet = false
                                },
                                label = { Text(stringResource(option.title)) },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                ListItem(
                    modifier = Modifier.clickable {
                        showSheet = false
                        onSort()
                    },
                    headlineContent = { Text(stringResource(R.string.display_options_sort_list_by)) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )

                if (onToggleFullScreen != null) {
                    ListItem(
                        modifier = Modifier.clickable {
                            showSheet = false
                            onToggleFullScreen()
                        },
                        headlineContent = { Text(stringResource(R.string.full_screen)) },
                        trailingContent = {
                            Switch(
                                checked = isFullScreen,
                                onCheckedChange = {
                                    showSheet = false
                                    onToggleFullScreen()
                                }
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun ManageEntitiesMenu(onEvent: AppEventHandler) {
    TooltipIconMenu(
        tooltip = stringResource(R.string.data),
        imageVector = Icons.Default.MoreVert,
        menu = listOf(
            MenuEntry(label = UiText.StringResource(R.string.menu_account_types)) {
                onEvent(AppEvent.MenuItemClicked(R.id.MANAGE_ACCOUNT_TYPES_COMMAND))
            },
            MenuEntry(label = UiText.StringResource(R.string.menu_account_flags)) {
                onEvent(AppEvent.MenuItemClicked(R.id.ACCOUNT_FLAGS_COMMAND))
            },
            MenuEntry(label = UiText.StringResource(R.string.asset_type_fiat_plural)) {
                onEvent(AppEvent.MenuItemClicked(R.id.CURRENCIES_COMMAND))
            }
            )
    )
}