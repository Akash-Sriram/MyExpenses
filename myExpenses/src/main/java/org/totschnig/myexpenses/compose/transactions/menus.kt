package org.totschnig.myexpenses.compose.transactions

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
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.compose.CheckableMenuEntry
import org.totschnig.myexpenses.compose.MenuEntry
import org.totschnig.myexpenses.compose.SubMenuEntry
import org.totschnig.myexpenses.compose.TEST_TAG_OVERFLOW_MENU
import org.totschnig.myexpenses.compose.TooltipIconButton
import org.totschnig.myexpenses.compose.TooltipIconMenu
import org.totschnig.myexpenses.compose.UiText
import org.totschnig.myexpenses.compose.main.AppEvent
import org.totschnig.myexpenses.compose.main.AppEventHandler
import org.totschnig.myexpenses.dialog.MenuItem
import org.totschnig.myexpenses.model.AccountGroupingKey
import org.totschnig.myexpenses.model.Grouping
import org.totschnig.myexpenses.model.sort.TransactionSort
import org.totschnig.myexpenses.provider.KEY_DATE
import org.totschnig.myexpenses.viewmodel.data.BaseAccount
import org.totschnig.myexpenses.viewmodel.data.FullAccount

@Composable
fun AccountFilterMenu(
    activeFilter: AccountGroupingKey?,
    availableFilters: List<AccountGroupingKey>,
    onFilterChange: (AccountGroupingKey?) -> Unit,
) {
    val context = LocalContext.current

    TooltipIconMenu(
        tooltip = stringResource(R.string.filter),
        imageVector = Icons.Default.FilterAlt,
        menu = listOf(
            CheckableMenuEntry(
                label = UiText.StringResource(R.string.show_all),
                isChecked = activeFilter == null,
                command = "RESET_FILTER",
                isRadio = true
            ) { onFilterChange(null) }
        ) + availableFilters.map { filter ->
            CheckableMenuEntry(
                label = UiText.StringValue(filter.title(context)),
                isChecked = activeFilter == filter,
                command = "CHANGE_FILTER",
                isRadio = true
            ) { onFilterChange(filter) }
        }
    )
}

@Composable
private fun viewOptions(currentAccount: BaseAccount, onEvent: AppEventHandler) =
    listOfNotNull(
        SubMenuEntry(
            label = R.string.display_options_sort_list_by,
            subMenu = TransactionSort.entries.map {
                CheckableMenuEntry(
                    label = UiText.StringValue(
                        "${stringResource(it.label)} / ${
                            stringResource(
                                it.sortDirection.label
                            )
                        }"
                    ),
                    isChecked = currentAccount.sortDirection == it.sortDirection && currentAccount.sortBy == it.column,
                    isRadio = true
                ) { onEvent(AppEvent.SetTransactionSort(it)) }
            },
            icon = Icons.Default.SwapVert
        ),
        if ((currentAccount as? FullAccount)?.isPortfolio != true && currentAccount.sortBy == KEY_DATE)
            SubMenuEntry(
                label = R.string.menu_grouping,
                subMenu = Grouping.entries.map { grouping ->
                    CheckableMenuEntry(
                        label = UiText.StringResource(grouping.label),
                        isChecked = grouping == currentAccount.grouping,
                        isRadio = true
                    ) { onEvent(AppEvent.SetTransactionGrouping(grouping)) }
                },
                icon = Icons.Default.Layers
            ) else null
    )

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ViewOptionsMenu(
    currentAccount: BaseAccount,
    onEvent: AppEventHandler,
) {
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

                // Sort section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.display_options_sort_list_by),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransactionSort.entries.forEach { sort ->
                            val selected = currentAccount.sortDirection == sort.sortDirection &&
                                currentAccount.sortBy == sort.column
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onEvent(AppEvent.SetTransactionSort(sort))
                                    showSheet = false
                                },
                                label = {
                                    Text("${stringResource(sort.label)} (${stringResource(sort.sortDirection.label)})")
                                },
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

                // Group section
                if ((currentAccount as? FullAccount)?.isPortfolio != true && currentAccount.sortBy == KEY_DATE) {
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
                            Grouping.entries.forEach { grouping ->
                                val selected = grouping == currentAccount.grouping
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onEvent(AppEvent.SetTransactionGrouping(grouping))
                                        showSheet = false
                                    },
                                    label = { Text(stringResource(grouping.label)) },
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
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun ActionMenu(
    currentAccount: BaseAccount,
    items: List<MenuItem>,
    onEvent: AppEventHandler,
    isChecked: @Composable (MenuItem) -> Boolean
) {
    if (items.isNotEmpty()) {
        TooltipIconMenu(
            modifier = Modifier.testTag(TEST_TAG_OVERFLOW_MENU),
            imageVector = Icons.Default.MoreVert,
            tooltip = stringResource(R.string.actions),
            menu = items
                .map {
                    when {
                        it == MenuItem.Tune -> SubMenuEntry(
                            label = UiText.StringValue(it.getLabel(LocalContext.current)),
                            icon = { it.painter },
                            subMenu = viewOptions(currentAccount, onEvent),
                            command = it.testTag
                        )
                        it.isCheckable -> {
                            val isChecked = isChecked(it)
                            CheckableMenuEntry(
                                label = UiText.StringValue(it.getLabel(LocalContext.current)),
                                isChecked = isChecked,
                                command = it.testTag
                            ) {
                                onEvent(AppEvent.MenuItemClicked(it.id, !isChecked))
                            }
                        }
                        else -> MenuEntry(
                            label = UiText.StringValue(it.getLabel(LocalContext.current)),
                            icon = { it.painter },
                            command = it.testTag
                        ) { onEvent(AppEvent.MenuItemClicked(it.id)) }
                    }
                }
        )
    }
}