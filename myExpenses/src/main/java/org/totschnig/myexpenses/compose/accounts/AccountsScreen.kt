package org.totschnig.myexpenses.compose.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsetsSides.Companion
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.BalanceSheetOptions
import org.totschnig.myexpenses.activity.BalanceSheetViewInner
import org.totschnig.myexpenses.compose.TEST_TAG_FAB_ACCOUNTS
import org.totschnig.myexpenses.compose.main.AppEvent
import org.totschnig.myexpenses.compose.main.AppEventHandler
import org.totschnig.myexpenses.compose.main.FloatingActionButtonMenu
import org.totschnig.myexpenses.model.AccountFlag
import org.totschnig.myexpenses.model.AccountGrouping
import org.totschnig.myexpenses.model.AccountGroupingKey
import org.totschnig.myexpenses.model.ContribFeature
import org.totschnig.myexpenses.viewmodel.AccountsScreenTab
import org.totschnig.myexpenses.viewmodel.MyExpensesV2ViewModel
import org.totschnig.myexpenses.viewmodel.data.FullAccount
import timber.log.Timber
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    containerColor: Color = MaterialTheme.colorScheme.background,
    navigationIcon: @Composable (() -> Unit) = {},
    accounts: List<FullAccount>,
    accountGrouping: AccountGrouping<*>,
    selectedAccountId: Long,
    viewModel: MyExpensesV2ViewModel,
    bottomBar: @Composable (() -> Unit) = {},
    onEvent: AppEventHandler,
    flags: List<AccountFlag> = emptyList(),
    onAccountEvent: AccountEventHandler,
    bankIcon: (@Composable (Modifier, Long) -> Unit)? = null,
    windowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    isFullScreen: Boolean,
    onToggleFullScreen: (() -> Unit)? = null,
    onNavigateToTransactions: () -> Unit,
) {

    val selectedTab = viewModel.currentAccountsTab.collectAsState()

    val showHiddenState = viewModel.balanceSheetShowHidden.asState()
    val showZeroState = viewModel.balanceSheetShowZero.asState()
    val showChartState = viewModel.balanceSheetShowChart.asState()
    val highlight = remember { mutableStateOf<Triple<Boolean, Int, Long?>?>(null) }

    val canCreatePortfolio by viewModel.canCreatePortfolio.collectAsState()
    val premiumNudgeDismissed by viewModel.premiumNudgeDismissed.asState()

    fun navigateToAccount(id: Long) {

        viewModel.selectAccount(id)
        onNavigateToTransactions()
    }

    fun navigateToGroup(id: AccountGroupingKey?) {
        viewModel.navigateToGroup(id)
        onNavigateToTransactions()
    }

    LaunchedEffect(Unit) {
        viewModel.setLastVisited(selectedTab.value)
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = containerColor,
        contentWindowInsets = windowInsets,
        topBar = {
            TopAppBar(
                windowInsets = windowInsets.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                ),
                navigationIcon = navigationIcon,
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = "${stringResource(R.string.accounts)} & ${stringResource(R.string.balance_sheet_net_worth)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    when (selectedTab.value) {
                        AccountsScreenTab.LIST -> {

                            ViewOptionsMenu(
                                activeGrouping = accountGrouping,
                                onGroupingChange = { onEvent(AppEvent.SetAccountGrouping(it)) },
                                onSort = { onEvent(AppEvent.Sort) },
                                isFullScreen = isFullScreen,
                                onToggleFullScreen = onToggleFullScreen
                            )

                            ManageEntitiesMenu(onEvent)
                        }

                        AccountsScreenTab.BALANCE_SHEET -> {
                            val accounts =
                                viewModel.accountsForBalanceSheet.collectAsState(LocalDate.now() to emptyList()).value.second
                            BalanceSheetOptions(
                                showHiddenState.takeIf { accounts.any { !it.isVisible } },
                                showZeroState.takeIf { accounts.any { it.currentBalance == 0L } },
                                showChartState,
                                highlight,
                                onPrint = { onEvent(AppEvent.PrintBalanceSheet) },
                                isFullScreen = isFullScreen,
                                onToggleFullScreen = onToggleFullScreen
                            )
                        }
                    }
                }
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            FloatingActionButtonMenu(
                modifier = Modifier.testTag(TEST_TAG_FAB_ACCOUNTS),
                primaryAction = Action.AddAccount,
                actions = listOf(Action.AddAccount, Action.AddPortfolio),
                onAction = { action ->
                    when (action) {
                        Action.AddAccount -> onEvent(AppEvent.CreateAccount)
                        Action.AddPortfolio -> {
                            if (canCreatePortfolio) {
                                onEvent(AppEvent.CreatePortfolio)
                            } else {
                                onEvent(AppEvent.ShowUpgrade(ContribFeature.PORTFOLIO))
                            }
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        val layoutDirection = LocalLayoutDirection.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = paddingValues.calculateTopPadding(),
                    start = paddingValues.calculateStartPadding(layoutDirection),
                    end = paddingValues.calculateEndPadding(layoutDirection)
                )
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                AccountsScreenTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = selectedTab.value == tab,
                        onClick = { viewModel.setAccountsTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = AccountsScreenTab.entries.size
                        ),
                        icon = {
                            SegmentedButtonDefaults.Icon(active = selectedTab.value == tab) {
                                Icon(
                                    imageVector = if (tab == AccountsScreenTab.LIST)
                                        Icons.Default.AccountBalanceWallet
                                    else
                                        Icons.AutoMirrored.Filled.ShowChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                )
                            }
                        },
                        label = {
                            Text(
                                text = stringResource(tab.resourceId),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selectedTab.value == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            val remainingPadding = PaddingValues(
                bottom = paddingValues.calculateBottomPadding()
            )

            if (selectedTab.value == AccountsScreenTab.BALANCE_SHEET) {
                val data =
                    viewModel.accountsForBalanceSheet.collectAsState(LocalDate.now() to emptyList()).value
                BalanceSheetViewInner(
                    accounts = data.second,
                    debtSum = viewModel.debtSum.collectAsState(0).value,
                    date = data.first,
                    onNavigate = {
                        if (it.isVisible) {
                            if (accountGrouping != AccountGrouping.NONE) {
                                viewModel.maybeResetFilter(accountGrouping.getGroupKey(it))
                            }
                        } else {
                            //by setting the transaction screen to filter by the invisible flag,
                            //we make sure that account is displayed
                            viewModel.setGrouping(AccountGrouping.FLAG)
                            viewModel.setFilter(it.flag)
                        }
                        navigateToAccount(it.id)
                    },
                    onSetDate = {
                        viewModel.setBalanceDate(it)
                    },
                    showChart = showChartState.value,
                    onToggleChart = { showChartState.value = !showChartState.value },
                    highlight = highlight,
                    showHidden = showHiddenState.value,
                    showZero = showZeroState.value,
                    bottomPadding = dimensionResource(R.dimen.fab_related_bottom_padding) + remainingPadding.calculateBottomPadding()
                )
            } else {
                val ccDetailsMap = viewModel.getAllCreditCardDetails()
                    .collectAsState(initial = emptyList()).value.associateBy { it.accountId }
                val unpaidCcStatementsMap = viewModel.unpaidCcStatements
                    .collectAsState(initial = emptyList()).value
                    .groupBy { it.accountId }
                    .mapValues { (_, list) -> list.minByOrNull { it.dueDate }!! }
                AccountListV2(
                    accountData = accounts,
                    scaffoldPadding = remainingPadding,
                    grouping = accountGrouping,
                    selectedAccount = selectedAccountId,
                    listState = viewModel.listState,
                    expansionHandlerGroups = viewModel.expansionHandler("collapsedHeadersDrawer_${accountGrouping}"),
                    expansionHandlerAccounts = viewModel.expansionHandler("expandedAccounts_${accountGrouping}"),
                    onSelected = {
                        if (accountGrouping != AccountGrouping.NONE) {
                            viewModel.maybeResetFilter(accountGrouping.getGroupKey(it))
                        }
                        navigateToAccount(it.id)
                    },
                    onGroupSelected = ::navigateToGroup,
                    onEvent = onAccountEvent,
                    flags = flags,
                    bankIcon = bankIcon,
                    showPremiumNudge = !canCreatePortfolio && !premiumNudgeDismissed,
                    onUpgrade = { onEvent(AppEvent.ShowUpgrade(ContribFeature.PORTFOLIO)) },
                    onDismissPremiumNudge = viewModel::dismissPremiumNudge,
                    creditCardDetails = ccDetailsMap,
                    unpaidCcStatements = unpaidCcStatementsMap
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Title(
    selectedTab: AccountsScreenTab,
    setSelectedTab: (AccountsScreenTab) -> Unit = {},
) {
    var isDropdownExpanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = isDropdownExpanded,
        onExpandedChange = { isDropdownExpanded = !isDropdownExpanded }
    ) {

        val textMeasurer = rememberTextMeasurer()
        val style = LocalTextStyle.current
        val options = AccountsScreenTab.entries.map { stringResource(it.resourceId) }
        val maxTextWidth = remember {
            // Get the string for all possible options
            // Measure each one and find the maximum width
            options.maxOf { text ->
                textMeasurer.measure(text, style).size.width
            }.also {
                Timber.d("Max text width: $it")
            }
        }

        TextField(
            state = TextFieldState(stringResource(selectedTab.resourceId)),
            readOnly = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            // The dropdown arrow
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = isDropdownExpanded)
            },
            contentPadding = PaddingValues(
                start = 0.dp,
                end = 0.dp,
                top = 16.dp,
                bottom = 16.dp
            ),
            modifier = Modifier
                //48.dp is space for the drop-down
                .width(with(LocalDensity.current) { maxTextWidth.toDp() + 48.dp })
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )

        // This is the actual dropdown menu that appears.
        ExposedDropdownMenu(
            expanded = isDropdownExpanded,
            onDismissRequest = { isDropdownExpanded = false }
        ) {
            AccountsScreenTab.entries.forEach { tab ->
                DropdownMenuItem(
                    text = { Text(stringResource(tab.resourceId)) },
                    onClick = {
                        setSelectedTab(tab)
                        isDropdownExpanded = false
                    }
                )
            }
        }
    }
}

@Preview
@Composable
fun TitlePreview() {
    Title(AccountsScreenTab.LIST)
}

