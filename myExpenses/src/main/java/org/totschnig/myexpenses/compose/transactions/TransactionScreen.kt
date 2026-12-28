package org.totschnig.myexpenses.compose.transactions

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.StartScreen
import org.totschnig.myexpenses.provider.filter.UniversalSearchCriterion
import org.totschnig.myexpenses.compose.ColoredAmountText
import org.totschnig.myexpenses.compose.LocalCurrencyFormatter
import org.totschnig.myexpenses.compose.OverFlowMenu
import org.totschnig.myexpenses.compose.TEST_TAG_ACCOUNT_LABEL
import org.totschnig.myexpenses.compose.TEST_TAG_BALANCE_AMOUNT
import org.totschnig.myexpenses.compose.TEST_TAG_BALANCE_HEADER
import org.totschnig.myexpenses.compose.TEST_TAG_CAB
import org.totschnig.myexpenses.compose.TEST_TAG_FAB_TRANSACTIONS
import org.totschnig.myexpenses.compose.TEST_TAG_PAGER
import org.totschnig.myexpenses.compose.TooltipIconButton
import org.totschnig.myexpenses.compose.accounts.AccountEvent
import org.totschnig.myexpenses.compose.accounts.AccountEventHandler
import org.totschnig.myexpenses.compose.accounts.AccountIndicator
import org.totschnig.myexpenses.compose.accounts.AccountSummaryV2
import org.totschnig.myexpenses.compose.conditional
import org.totschnig.myexpenses.compose.main.AppEvent
import org.totschnig.myexpenses.compose.main.AppEventHandler
import org.totschnig.myexpenses.compose.main.FloatingActionButtonMenu
import org.totschnig.myexpenses.compose.main.balanceForType
import org.totschnig.myexpenses.compose.main.getBalanceContentDescription
import org.totschnig.myexpenses.compose.main.icon
import org.totschnig.myexpenses.compose.main.parseMenu
import org.totschnig.myexpenses.compose.main.rememberCollapsingTabRowState
import org.totschnig.myexpenses.compose.main.validatedBalanceType
import org.totschnig.myexpenses.compose.optional
import org.totschnig.myexpenses.dialog.MenuItem
import org.totschnig.myexpenses.model.AccountGroupingKey
import org.totschnig.myexpenses.model.AccountType
import org.totschnig.myexpenses.model.BalanceType
import org.totschnig.myexpenses.model.CommodityType
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.preference.PreferenceState
import org.totschnig.myexpenses.util.convAmount
import org.totschnig.myexpenses.util.enumValueOrDefault
import org.totschnig.myexpenses.viewmodel.MyExpensesV2ViewModel
import org.totschnig.myexpenses.viewmodel.data.AggregateAccount
import org.totschnig.myexpenses.viewmodel.data.BalancePeriod
import org.totschnig.myexpenses.viewmodel.data.BaseAccount
import org.totschnig.myexpenses.viewmodel.data.FullAccount
import org.totschnig.myexpenses.viewmodel.data.PageAccount
import org.totschnig.myexpenses.viewmodel.data.PeriodBalanceSummary
import timber.log.Timber
import java.math.RoundingMode
import kotlin.math.absoluteValue
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material3.OutlinedButton
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.compose.accounts.CreditCardCycleCard
import org.totschnig.myexpenses.compose.commitments.AddCreditCardStatementDialog
import org.totschnig.myexpenses.compose.commitments.PayCreditCardBillDialog
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.model.PREDEFINED_NAME_BANK
import org.totschnig.myexpenses.model.PREDEFINED_NAME_CCARD
import org.totschnig.myexpenses.viewmodel.data.AccountMinimal
import org.totschnig.myexpenses.viewmodel.data.Transaction2

enum class FabStyle {
    Standard, Compact
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionScreen(
    containerColor: Color = MaterialTheme.colorScheme.background,
    availableFilters: List<AccountGroupingKey>,
    selectedAccountId: Long,
    accounts: List<FullAccount>,
    viewModel: MyExpensesV2ViewModel,
    bottomBar: @Composable () -> Unit = {},
    visibleActionItems: Int,
    onEvent: AppEventHandler,
    onPrepareContextMenuItem: (Int) -> Boolean,
    onPrepareMenuItem: (Int) -> Boolean,
    bankIcon: (@Composable (Modifier, Long) -> Unit)? = null,
    pageContent: @Composable (PageAccount, Boolean) -> Unit,
    windowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    isFramed: Boolean,
    navigationIcon: @Composable () -> Unit = {},
    allCurrencies: List<CurrencyUnit>,
    isCurrencyUsed: suspend (String) -> Boolean = { false },
    onCreateAsset: suspend (code: String, symbol: String, fractionDigits: Int, label: String?, commodityType: CommodityType) -> CurrencyUnit? = { _, _, _, _, _ -> null },
    onAccountEvent: AccountEventHandler,
) {
    LaunchedEffect(Unit) {
        viewModel.setLastVisited(StartScreen.Transactions)
    }

    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val hideBalances by viewModel.hideBalances.collectAsStateWithLifecycle(initialValue = false)
    val coroutineScope = rememberCoroutineScope()
    val tabRowState = rememberCollapsingTabRowState()
    var ccStatementAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var payCcAccountId by rememberSaveable { mutableStateOf<Long?>(null) }

    val accountList = viewModel.accountList.collectAsState(emptyList()).value.takeIf {
        it.isNotEmpty()
    } ?: return

    val initialIndex = remember(accountList, selectedAccountId) {
        accountList.indexOfFirst { it.id == selectedAccountId }
            .takeIf { it != -1 } ?: 0
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { accountList.size }
    )

    LaunchedEffect(accountList.size) {
        if (pagerState.currentPage >= accountList.size) {
            pagerState.scrollToPage(accountList.lastIndex)
        }
    }

    val currentAccount by remember(accountList) {
        derivedStateOf {
            if (accountList.size > 1) {
                accountList[pagerState.settledPage.coerceIn(0, accountList.lastIndex)]
            } else {
                accountList.first()
            }
        }
    }

    val accountColor = Color(currentAccount.color(LocalResources.current))
    var showTradeScreen by rememberSaveable { mutableStateOf<Action?>(null) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypeFilter by rememberSaveable { mutableStateOf<String?>(null) }

    if (isSearchOpen) {
        BackHandler {
            isSearchOpen = false
            searchQuery = ""
            selectedTypeFilter = null
            coroutineScope.launch {
                viewModel.filterPersistence.getValue(currentAccount.id).persist(null)
            }
        }
    }

    LaunchedEffect(searchQuery, selectedTypeFilter, isSearchOpen, currentAccount.id) {
        if (isSearchOpen) {
            delay(200)
            val trimmed = searchQuery.trim()
            if (trimmed.isEmpty() && selectedTypeFilter == null) {
                viewModel.filterPersistence.getValue(currentAccount.id).persist(null)
            } else {
                viewModel.filterPersistence.getValue(currentAccount.id).persist(
                    UniversalSearchCriterion(trimmed, selectedTypeFilter)
                )
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            contentWindowInsets = windowInsets,
            containerColor = containerColor,
        topBar = {
            val isInSelectionMode = viewModel.selectionState.value.isNotEmpty()
            val height = 52.dp + 30.dp * (LocalDensity.current.fontScale - 1)
            Crossfade(
                targetState = isInSelectionMode,
                label = "TopBarTransition"
            ) { selectionMode ->
                if (selectionMode) {
                    BackHandler {
                        viewModel.clearSelection()
                    }
                    val context = LocalContext.current
                    TopAppBar(
                        windowInsets = windowInsets,
                        scrollBehavior = scrollBehavior,
                        modifier = Modifier.height(height),
                        navigationIcon = {
                            TooltipIconButton(
                                tooltip = stringResource(R.string.menu_close),
                                imageVector = Icons.AutoMirrored.Default.ArrowBack
                            ) { viewModel.clearSelection() }
                        },
                        title = {
                            ColoredAmountText(
                                modifier = Modifier.testTag(TEST_TAG_CAB),
                                prefix = "${viewModel.selectionState.value.size}  (Σ: ",
                                amount = viewModel.selectedTransactionSum,
                                currency = currentAccount.currencyUnit,
                                postfix = ")",
                                colorFix = false
                            )
                        },
                        actions = {
                            OverFlowMenu(
                                menu = remember(viewModel.selectionState.value.size) {
                                    parseMenu(
                                        context = context,
                                        menuRes = R.menu.transactionlist_context,
                                        onPrepareMenuItem = onPrepareContextMenuItem
                                    ) {
                                        onEvent(AppEvent.ContextMenuItemClicked(it))
                                    }
                                }
                            )
                        }
                    )
                } else {
                    Crossfade(
                        targetState = isSearchOpen,
                        label = "SearchTransition"
                    ) { searchOpen ->
                        if (searchOpen) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(
                                            windowInsets.only(
                                                WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                                            )
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(56.dp)
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = {
                                            isSearchOpen = false
                                            searchQuery = ""
                                            selectedTypeFilter = null
                                            coroutineScope.launch {
                                                viewModel.filterPersistence.getValue(currentAccount.id).persist(null)
                                            }
                                        }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Default.ArrowBack,
                                                contentDescription = stringResource(R.string.menu_close)
                                            )
                                        }

                                        val focusRequester = remember { FocusRequester() }
                                        LaunchedEffect(Unit) {
                                            try {
                                                focusRequester.requestFocus()
                                            } catch (_: Exception) {}
                                        }

                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 8.dp)
                                                .focusRequester(focusRequester),
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            decorationBox = { innerTextField ->
                                                Box(contentAlignment = Alignment.CenterStart) {
                                                    if (searchQuery.isEmpty()) {
                                                        Text(
                                                            text = "Search payees, notes, amounts...",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            }
                                        )

                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Clear search"
                                                )
                                            }
                                        }

                                        IconButton(onClick = {
                                            onEvent(AppEvent.MenuItemClicked(R.id.SEARCH_COMMAND))
                                        }) {
                                            Icon(
                                                imageVector = Icons.Default.Tune,
                                                contentDescription = "Advanced Filter",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    // Quick Filter Chips Row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val typeChips = listOf(
                                            Triple("INCOME", "Income", Icons.Default.ArrowDownward to Color(0xFF2E7D32)),
                                            Triple("EXPENSE", "Expense", Icons.Default.ArrowUpward to Color(0xFFC62828)),
                                            Triple("TRANSFER", "Transfer", Icons.Default.SwapHoriz to Color(0xFF1565C0))
                                        )
                                        typeChips.forEach { (typeKey, label, iconAndColor) ->
                                            val (chipIcon, chipColor) = iconAndColor
                                            val isSelected = selectedTypeFilter == typeKey
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedTypeFilter = if (isSelected) null else typeKey
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = chipIcon,
                                                        contentDescription = null,
                                                        tint = chipColor,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = chipColor.copy(alpha = 0.15f),
                                                    selectedLabelColor = chipColor
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            @Composable
                            fun isChecked(menuItem: MenuItem): Boolean = when (menuItem) {
                                MenuItem.Search -> viewModel.filterPersistence.getValue(currentAccount.id)
                                    .whereFilter
                                    .collectAsState(null).value != null

                                MenuItem.ShowStatusHandle -> viewModel.showStatusHandle.flow.collectAsState(
                                    initial = false
                                ).value

                                else -> false
                            }

                            val isPortfolio = (currentAccount as? FullAccount)?.isPortfolio == true

                            TopAppBar(
                                windowInsets = windowInsets.only(
                                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                                ),
                                scrollBehavior = scrollBehavior,
                                modifier = Modifier.height(height),
                                navigationIcon = navigationIcon,
                                title = {
                                    BalanceHeader(
                                        modifier = Modifier.conditional(isFramed) {
                                            padding(start = 4.dp, top = 4.dp)
                                        },
                                        currentAccount = currentAccount,
                                        onDisplayBalanceTypeChange = if (isPortfolio) null else { newType ->
                                            viewModel.persistBalanceType(newType)
                                        },
                                        onCopyBalance = {
                                            onEvent(AppEvent.CopyToClipBoard(it))
                                        },
                                        onSetNewBalance = if (isPortfolio) null else {
                                            { onEvent(AppEvent.MenuItemClicked(R.id.NEW_BALANCE_COMMAND)) }
                                        },
                                        bankIcon = bankIcon,
                                        onAccountEvent = onAccountEvent,
                                        onLoadPeriodSummary = { acc, period -> viewModel.getPeriodSummary(acc, period) },
                                        hideBalances = hideBalances,
                                        viewModel = viewModel,
                                        onOpenReconcile = { account -> viewModel.startReconcile(account) },
                                        onUpdateCreditCardStatement = { ccStatementAccountId = currentAccount.id },
                                        onPayCreditCardBill = { payCcAccountId = currentAccount.id }
                                    )
                                },
                                actions = {
                                    val menuConfig = viewModel.transactionMenuAccessor.statefulFlow
                                        .collectAsState(PreferenceState.Loading).value

                                    if (menuConfig is PreferenceState.Loaded) {

                                        val filteredItems = menuConfig.value.filter {
                                            onPrepareMenuItem(it.id) && it != MenuItem.Archive
                                        }

                                        // Show Search and Sort/Group directly; only use overflow for extra actions
                                        val quickItems = filteredItems.filter {
                                            it == MenuItem.Search || it == MenuItem.Tune
                                        }
                                        val overflowItems = filteredItems - quickItems.toSet()

                                        quickItems.forEach { menuItem ->
                                            if (menuItem == MenuItem.Tune) {
                                                ViewOptionsMenu(
                                                    currentAccount = currentAccount,
                                                    onEvent = onEvent
                                                )
                                            } else {
                                                val isChecked =
                                                    if (menuItem.isCheckable) isChecked(menuItem) else null
                                                TooltipIconButton(menuItem, isChecked == true) {
                                                    if (menuItem == MenuItem.Search) {
                                                        isSearchOpen = true
                                                    } else {
                                                        onEvent(
                                                            AppEvent.MenuItemClicked(
                                                                menuItem.id,
                                                                isChecked?.not()
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        ActionMenu(
                                            currentAccount = currentAccount,
                                            items = overflowItems,
                                            onEvent = object : AppEventHandler {
                                                override fun invoke(event: AppEvent) {
                                                    if (event is AppEvent.MenuItemClicked && event.itemId == R.id.SEARCH_COMMAND) {
                                                        isSearchOpen = true
                                                    } else {
                                                        onEvent(event)
                                                    }
                                                }
                                            },
                                            isChecked = ::isChecked
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            val scope = rememberCoroutineScope()

            if ((currentAccount as? FullAccount)?.sealed == true) {
                FloatingActionButton(
                    onClick = { },
                    modifier = Modifier
                        .testTag(TEST_TAG_FAB_TRANSACTIONS)
                        .semantics { disabled() },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp
                    )
                ) {
                    Icon(Icons.Default.Lock, stringResource(R.string.account_closed))
                }
            } else {
                val isPortfolio = (currentAccount as? FullAccount)?.isPortfolio == true
                val staticAction = if (isPortfolio) null else
                    viewModel.defaultAction.collectAsState("LastVisited").value
                        .takeIf { it != "LastVisited" }
                        ?.let {
                            enumValueOrDefault(it, Action.Expense)
                        }
                val lastAction =
                    if (isPortfolio) viewModel.lastActionPortfolio else viewModel.lastAction
                FloatingActionButtonMenu(
                    modifier = Modifier.testTag(TEST_TAG_FAB_TRANSACTIONS),
                    primaryAction = staticAction
                        ?: lastAction.flow.collectAsState(Action.Expense).value,
                    isStandard = viewModel.fabStyle.collectAsState(FabStyle.Standard).value == FabStyle.Standard,
                    containerColor = accountColor,
                    actions = if (isPortfolio) Action.PORTFOLIO_ACTIONS else Action.STANDARD_ACTIONS
                ) { action ->

                    if (staticAction == null) {
                        scope.launch {
                            lastAction.set(action)
                        }
                    }

                    if (action in Action.PORTFOLIO_ACTIONS) {
                        showTradeScreen = action
                    } else if (action == Action.Expense || action == Action.Income || action == Action.Transfer) {
                        val fullAccount = currentAccount as? FullAccount ?: accounts.firstOrNull { !it.isPortfolio && !it.sealed }
                        if (fullAccount != null) {
                            val target = accounts.firstOrNull { !it.isPortfolio && !it.sealed && it.id != fullAccount.id }
                            viewModel.createTransaction(action, fullAccount, target)
                        } else {
                            onEvent(
                                AppEvent.CreateTransaction(
                                    action = action,
                                    transferEnabled = accountList.size > 1
                                )
                            )
                        }
                    } else {
                        onEvent(
                            AppEvent.CreateTransaction(
                                action = action,
                                transferEnabled = accountList.size > 1
                            )
                        )
                    }

                }
            }
        }
    ) { paddingValues ->

        if (accountList.size > 1) {
            LaunchedEffect(selectedAccountId) {
                val currentPage =
                    accountList.indexOfFirst { it.id == selectedAccountId }
                if (currentPage > -1 && pagerState.currentPage != currentPage) {
                    pagerState.scrollToPage(currentPage)
                }
            }

            LaunchedEffect(pagerState.settledPage) {
                accountList.getOrNull(pagerState.settledPage)?.id?.let { selected ->
                    if (selected != selectedAccountId) {
                        viewModel.selectAccount(selected)
                        viewModel.scrollToAccountIfNeeded(
                            pagerState.currentPage,
                            selected,
                            true
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .nestedScroll(tabRowState.nestedScrollConnection)
        ) {
            if (availableFilters.size > 1 || accountList.size > 1) {
                AccountSwitcherCarousel(
                    accountList = accountList,
                    selectedTabIndex = pagerState.currentPage.coerceAtMost(accountList.lastIndex),
                    availableFilters = availableFilters,
                    activeFilter = activeFilter,
                    onFilterChange = viewModel::setFilter,
                    onSelectAccount = { index ->
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                    onCreateAccount = { onEvent(AppEvent.CreateAccount) },
                    onManageAccounts = { onEvent(AppEvent.ManageAccounts) },
                    hideBalances = hideBalances,
                    modifier = Modifier
                        .optional(tabRowState.heightPx) {
                            height(with(LocalDensity.current) { it.toDp() })
                        }
                        .onSizeChanged { size ->
                            if (size.height > (tabRowState.maxHeightPx ?: 0f)) {
                                tabRowState.maxHeightPx = size.height.toFloat()
                            }
                        }
                )
            }
            val pendingRefunds by viewModel.pendingRefunds.collectAsState(emptyList())
            val recentIncomes by viewModel.recentIncomeTransactions.collectAsState()
            if (pendingRefunds.isNotEmpty()) {
                PendingRefundsCard(
                    claims = pendingRefunds,
                    onRecordRefund = { claim ->
                        viewModel.startCreateRefundTransaction(claim)
                    },
                    onLinkExisting = { claim, creditTxId ->
                        viewModel.settleRefund(claim.id, creditTxId)
                    },
                    onSettleDirectly = { claim ->
                        viewModel.settleRefund(claim.id, 0L)
                    },
                    onCancelTracking = { claim ->
                        viewModel.cancelRefundTracking(claim.id)
                    },
                    recentIncomeTransactions = recentIncomes
                )
            }
            if (accountList.size > 1) {
                HorizontalPager(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(TEST_TAG_PAGER)
                        .semantics {
                            collectionInfo = CollectionInfo(1, accountList.size)
                        },
                    state = pagerState,
                    pageSpacing = 10.dp,
                    key = { pageIndex ->
                        accountList.getOrNull(pageIndex)?.id ?: pageIndex
                    },
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    val isCurrentPage = pagerState.currentPage == page
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val pageOffset =
                                    (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                // Apply a slight shadow or dimming to non-focused pages
                                alpha = (1f - pageOffset.absoluteValue).coerceIn(0f, 1f)
                            }
                    ) {
                        TransactionListPage(accountList[page], isCurrentPage, pageContent)
                    }
                }
            } else {
                TransactionListPage(accountList.first(), true, pageContent)
            }
        }
    }

    showTradeScreen?.let { tradeAction ->
        TradeScreen(
            onDismiss = { showTradeScreen = null },
            onSave = { intent, stayOpen ->
                onEvent(AppEvent.SaveTrade(intent))
                if (!stayOpen) showTradeScreen = null
            },
            portfolio = currentAccount as FullAccount,
            roundingMode = viewModel.getRoundingMode(currentAccount.id)
                .collectAsState(RoundingMode.HALF_UP).value,
            onRoundingModeChange = { viewModel.setRoundingMode(currentAccount.id, it) },
            reportingCurrency = currentAccount.currencyUnit,
            assets = allCurrencies,
            fundingAccounts = accounts
                .filter {
                    !it.isPortfolio && !it.sealed &&
                            it.currencyUnit.code == currentAccount.currencyUnit.code &&
                            it.id != currentAccount.id
                }
                .map {
                    it.id to it.labelV2(LocalContext.current)
                },
            targetPortfolios = accounts
                .filter { it.isPortfolio && it.id != currentAccount.id }
                .map { it.id to it.labelV2(LocalContext.current) },
            initialAction = tradeAction,
            onCreateAsset = onCreateAsset,
            isCurrencyUsed = isCurrencyUsed,
            onLookupMatchingTransactions = { accountId, total, date, isBuy ->
                viewModel.findMatchingTransactions(
                    accountId,
                    total,
                    date,
                    currentAccount.currencyUnit,
                    isBuy
                )
            }
        )
    }
    if (ccStatementAccountId != null || payCcAccountId != null) {
        val minimalAccounts = remember(accounts) {
            accounts.filter { it.id > 0 }.map {
                AccountMinimal(
                    id = it.id,
                    label = it.label,
                    currency = it.currencyUnit.code,
                    type = it.type,
                    flag = null
                )
            }
        }

        ccStatementAccountId?.let { targetAccId ->
            val ccDetails by viewModel.getAllCreditCardDetails().collectAsState(initial = emptyList())
            AddCreditCardStatementDialog(
                accounts = minimalAccounts,
                cardDetails = ccDetails,
                initialAccountId = targetAccId,
                onDismiss = { ccStatementAccountId = null },
                onSave = { stmt ->
                    coroutineScope.launch {
                        viewModel.saveCreditCardStatement(stmt)
                        ccStatementAccountId = null
                    }
                }
            )
        }

        payCcAccountId?.let { targetAccId ->
            val targetAcc = accounts.firstOrNull { it.id == targetAccId }
            if (targetAcc != null) {
                val ccStatements by viewModel.observeAllCreditCardStatements().collectAsState(initial = emptyList())
                val unpaidStmt = ccStatements.firstOrNull { it.accountId == targetAccId && !it.isPaid }
                    ?: CreditCardStatement(
                        id = 0L,
                        accountId = targetAcc.id,
                        accountLabel = targetAcc.label,
                        statementDate = System.currentTimeMillis(),
                        dueDate = System.currentTimeMillis(),
                        totalDueAmount = targetAcc.currentBalance.absoluteValue
                    )
                PayCreditCardBillDialog(
                    statement = unpaidStmt,
                    accounts = minimalAccounts,
                    onDismiss = { payCcAccountId = null },
                    onConfirm = { fromAccountId, amountPaise, paidDateMillis, refNum, attachmentUri ->
                        coroutineScope.launch {
                            if (unpaidStmt.id > 0L) {
                                viewModel.payCreditCardStatement(unpaidStmt.id, fromAccountId, amountPaise, paidDateMillis, refNum, attachmentUri)
                            } else {
                                viewModel.settleCreditCardDue(targetAcc.id, fromAccountId, amountPaise, paidDateMillis, refNum, attachmentUri)
                            }
                            payCcAccountId = null
                        }
                    }
                )
            } else {
                payCcAccountId = null
            }
        }
    }
    }
}

@Composable
private fun TransactionListPage(
    account: BaseAccount,
    isCurrent: Boolean,
    pageContent: @Composable (PageAccount, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val pageAccount = remember(account) { account.toPageAccount(context = context) }
    pageContent(pageAccount, isCurrent)
}

@Composable
private fun BalanceHeader(
    currentAccount: BaseAccount,
    modifier: Modifier = Modifier,
    bankIcon: (@Composable (Modifier, Long) -> Unit)? = null,
    onDisplayBalanceTypeChange: ((BalanceType) -> Unit)? = null,
    onCopyBalance: (String) -> Unit = {},
    onSetNewBalance: (() -> Unit)? = null,
    onAccountEvent: AccountEventHandler,
    onLoadPeriodSummary: (suspend (BaseAccount, BalancePeriod) -> PeriodBalanceSummary)? = null,
    hideBalances: Boolean = false,
    viewModel: MyExpensesV2ViewModel? = null,
    onOpenReconcile: ((FullAccount) -> Unit)? = null,
    onUpdateCreditCardStatement: (() -> Unit)? = null,
    onPayCreditCardBill: (() -> Unit)? = null
) {
    var isSummaryPopupVisible by rememberSaveable { mutableStateOf(false) }
    var selectedPeriod by rememberSaveable { mutableStateOf(BalancePeriod.SALARY_CYCLE) }
    var periodSummary by remember { mutableStateOf<PeriodBalanceSummary?>(null) }

    LaunchedEffect(currentAccount, selectedPeriod, isSummaryPopupVisible) {
        if (!hideBalances && isSummaryPopupVisible && onLoadPeriodSummary != null) {
            periodSummary = onLoadPeriodSummary(currentAccount, selectedPeriod)
        }
    }

    val rotationAngle by animateFloatAsState(
        targetValue = if (isSummaryPopupVisible) 0F else 180F
    )

    val isPortfolio = (currentAccount as? FullAccount)?.isPortfolio == true
    val displayBalance = if (isPortfolio) {
        currentAccount.effectiveBalance
    } else {
        currentAccount.balanceForType
    }

    Row(
        modifier = modifier
            .testTag(TEST_TAG_BALANCE_HEADER)
            .conditional(!hideBalances) {
                semantics {
                    role = Role.Button
                }
                .clickable(onClickLabel = stringResource(R.string.content_description_show_balance_details)) {
                    isSummaryPopupVisible = !isSummaryPopupVisible
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        (currentAccount as? FullAccount)?.let {
            AccountIndicator(currentAccount, bankIcon, true)
        }
        BoxWithConstraints(
            Modifier
                .weight(1f, fill = false)
                .padding(end = 8.dp)
        ) {

            val isWideLayout = maxWidth > 300.dp
            // Adaptive Content: Switch between Column and Row
            if (isWideLayout) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccountLabel(currentAccount, Modifier.weight(1f, fill = false))
                    if (!hideBalances) {
                        BalanceSection(displayBalance, currentAccount)
                    }
                }
            } else {
                Column {
                    AccountLabel(currentAccount)
                    if (!hideBalances) {
                        BalanceSection(displayBalance, currentAccount)
                    }
                }
            }
        }

        if (!hideBalances) {
            Icon(
                modifier = Modifier.rotate(rotationAngle),
                imageVector = Icons.Default.ExpandLess,
                contentDescription = null
            )
        }

        // The Popup that shows the full summary
        if (!hideBalances && isSummaryPopupVisible) {

            val currencyFormatter = LocalCurrencyFormatter.current

            Popup(
                onDismissRequest = { isSummaryPopupVisible = false },
                properties = PopupProperties(focusable = true),
                popupPositionProvider = object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset {
                        return anchorBounds.bottomLeft
                    }
                }
            ) {
                //overwrite TitleTypography
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Card(
                            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp)
                            ) {
                                AccountSummaryV2(
                                    account = currentAccount,
                                    onDisplayBalanceTypeChange = onDisplayBalanceTypeChange,
                                    onAccountEvent = onAccountEvent,
                                    periodSummary = periodSummary,
                                    selectedPeriod = selectedPeriod,
                                    onPeriodSelected = { selectedPeriod = it }
                                )

                                if (currentAccount is FullAccount) {
                                    val isCcard = currentAccount.type.name == PREDEFINED_NAME_CCARD

                                    if (isCcard && viewModel != null) {
                                        val ccDetail by viewModel.getCreditCardDetail(currentAccount.id)
                                            .collectAsState(initial = null)
                                        Spacer(Modifier.height(12.dp))
                                        CreditCardCycleCard(
                                            accountLabel = currentAccount.label,
                                            currentBalancePaise = currentAccount.currentBalance,
                                            currencyUnit = currentAccount.currencyUnit,
                                            detail = ccDetail,
                                            onUpdateStatement = onUpdateCreditCardStatement,
                                            onRecordPayment = onPayCreditCardBill
                                        )
                                    }

                                    if (!currentAccount.isPortfolio && onOpenReconcile != null) {
                                        Spacer(Modifier.height(12.dp))
                                        OutlinedButton(
                                            onClick = {
                                                isSummaryPopupVisible = false
                                                onOpenReconcile(currentAccount)
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.FindInPage,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "Verify Balance & Reconcile Statement",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountLabel(
    account: BaseAccount,
    modifier: Modifier = Modifier,
) {
    Text(
        modifier = modifier.testTag(TEST_TAG_ACCOUNT_LABEL),
        text = account.labelV2(LocalContext.current),
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun BalanceSection(
    balance: Long,
    account: BaseAccount,
) {
    val type = account.validatedBalanceType
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.graphicsLayer(clip = false)
    ) {
        val iconTint = when (type) {
            BalanceType.CLEARED -> colorResource(id = R.color.CLEARED)
            BalanceType.RECONCILED -> colorResource(id = R.color.RECONCILED)
            else -> colorResource(id = R.color.UNRECONCILED)
        }
        Icon(
            imageVector = type.icon,
            contentDescription = stringResource(account.getBalanceContentDescription(type)),
            modifier = Modifier
                .padding(end = 4.dp)
                .size(12.dp),
            tint = iconTint
        )
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
        ) {
            ColoredAmountText(
                modifier = Modifier.testTag(TEST_TAG_BALANCE_AMOUNT),
                amount = balance,
                currency = account.currencyUnit,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                overflow = TextOverflow.Visible,
                softWrap = false
            )
        }
    }
}

@Preview(fontScale = 1f, widthDp = 400)
@Composable
fun HeaderPreview() {
    BalanceHeader(
        currentAccount = FullAccount(
            id = 1,
            label = "Account",
            description = "Description",
            currencyUnit = CurrencyUnit.DebugInstance,
            color = android.graphics.Color.RED,
            openingBalance = 0,
            currentBalance = 1000,
            sumIncome = 2000,
            sumExpense = 1000,
            sealed = true,
            type = AccountType.CASH,
            criterion = 5000,
            excludeFromTotals = true
        ), onAccountEvent = object : AccountEventHandler {
            override fun invoke(event: AccountEvent, account: FullAccount) {}
        }
    )
}

@Composable
private fun AccountSwitcherCarousel(
    accountList: List<BaseAccount>,
    selectedTabIndex: Int,
    availableFilters: List<AccountGroupingKey>,
    activeFilter: AccountGroupingKey?,
    onFilterChange: (AccountGroupingKey?) -> Unit,
    onSelectAccount: (Int) -> Unit,
    onCreateAccount: () -> Unit,
    onManageAccounts: () -> Unit,
    modifier: Modifier = Modifier,
    hideBalances: Boolean = false,
) {
    val lazyListState = rememberLazyListState()
    val resources = LocalResources.current
    val context = LocalContext.current
    val currencyFormatter = LocalCurrencyFormatter.current

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex in accountList.indices) {
            lazyListState.animateScrollToItem(selectedTabIndex)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (availableFilters.size > 1) {
            AccountFilterMenu(
                activeFilter = activeFilter,
                availableFilters = availableFilters,
                onFilterChange = onFilterChange,
            )
        }

        LazyRow(
            state = lazyListState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = accountList,
                key = { _, account -> account.id }
            ) { index, account ->
                val isSelected = index == selectedTabIndex
                val color = Color(account.color(resources))
                val balanceAmount = if (account is AggregateAccount) {
                    account.currentBalance ?: account.equivalentCurrentBalance
                } else {
                    account.balanceForType
                }

                Surface(
                    onClick = { onSelectAccount(index) },
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    tonalElevation = if (isSelected) 2.dp else 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (account.isAggregate) {
                            Icon(
                                imageVector = Icons.Default.AllInclusive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(color, CircleShape)
                            )
                        }

                        Text(
                            text = account.labelV2(context),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!hideBalances) {
                            Text(
                                text = currencyFormatter.convAmount(balanceAmount, account.currencyUnit),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (balanceAmount < 0) {
                                    MaterialTheme.colorScheme.error
                                } else if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            item(key = "add_account_action") {
                Surface(
                    onClick = onCreateAccount,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.create_account),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.create_account),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item(key = "manage_accounts_action") {
                Surface(
                    onClick = onManageAccounts,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.manage_accounts),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.manage_accounts),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
