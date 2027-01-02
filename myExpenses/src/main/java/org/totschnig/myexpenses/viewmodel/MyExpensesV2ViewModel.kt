package org.totschnig.myexpenses.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import java.math.RoundingMode
import org.totschnig.myexpenses.db2.addAttachments
import org.totschnig.myexpenses.db2.deleteAttachments
import org.totschnig.myexpenses.db2.loadAttachments
import org.totschnig.myexpenses.db2.getCategoryPath
import org.totschnig.myexpenses.provider.BaseTransactionProvider
import org.totschnig.myexpenses.provider.KEY_DESCRIPTION
import org.totschnig.myexpenses.provider.KEY_IBAN
import org.totschnig.myexpenses.ui.DisplayParty
import org.totschnig.myexpenses.viewmodel.data.Category
import org.totschnig.myexpenses.domain.loan.CreditCardDetail
import org.totschnig.myexpenses.reconcile.StatementTransaction
import androidx.annotation.OpenForTesting
import androidx.annotation.StringRes
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import app.cash.copper.flow.mapToList
import app.cash.copper.flow.observeQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.StartScreen
import org.totschnig.myexpenses.adapter.ClearingLastPagingSourceFactory
import org.totschnig.myexpenses.adapter.TradePagingSource
import org.totschnig.myexpenses.compose.transactions.Action
import org.totschnig.myexpenses.compose.transactions.FabStyle
import org.totschnig.myexpenses.db2.FLAG_EXPENSE
import org.totschnig.myexpenses.db2.FLAG_INCOME
import org.totschnig.myexpenses.db2.FLAG_NEUTRAL
import org.totschnig.myexpenses.db2.FLAG_TRANSFER
import org.totschnig.myexpenses.model.CrStatus
import org.totschnig.myexpenses.provider.DatabaseConstants.WHERE_NOT_ARCHIVED
import org.totschnig.myexpenses.provider.DatabaseConstants.WHERE_NOT_SPLIT
import org.totschnig.myexpenses.provider.STATUS_UNCOMMITTED
import org.totschnig.myexpenses.provider.KEY_AMOUNT
import org.totschnig.myexpenses.provider.KEY_CATID
import org.totschnig.myexpenses.provider.KEY_COMMENT
import org.totschnig.myexpenses.provider.KEY_CR_STATUS
import org.totschnig.myexpenses.provider.KEY_EXCLUDE_FROM_TOTALS
import org.totschnig.myexpenses.provider.KEY_PAYEEID
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_PATH
import org.totschnig.myexpenses.provider.KEY_REFERENCE_NUMBER
import org.totschnig.myexpenses.provider.KEY_IS_NUMBERED
import org.totschnig.myexpenses.provider.KEY_METHODID
import org.totschnig.myexpenses.provider.KEY_ACCOUNT_TYPE_LIST
import org.totschnig.myexpenses.provider.KEY_ACCOUNT_ID_LIST
import android.content.ContentUris
import org.totschnig.myexpenses.viewmodel.data.PaymentMethod
import org.totschnig.myexpenses.viewmodel.data.RefundClaim
import org.totschnig.myexpenses.viewmodel.data.TripEvent
import org.totschnig.myexpenses.domain.commitment.CommitmentStatus
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.provider.KEY_DEBIT_TX_ID
import org.totschnig.myexpenses.provider.KEY_CREDIT_TX_ID
import org.totschnig.myexpenses.provider.KEY_EXPECTED_AMOUNT
import org.totschnig.myexpenses.provider.KEY_INITIATED_DATE
import org.totschnig.myexpenses.provider.KEY_SETTLED_DATE
import org.totschnig.myexpenses.provider.KEY_EVENT_ID
import org.totschnig.myexpenses.provider.KEY_TRANSACTIONID
import org.totschnig.myexpenses.provider.KEY_START_DATE
import org.totschnig.myexpenses.provider.KEY_END_DATE
import org.totschnig.myexpenses.provider.KEY_PURPOSE
import org.totschnig.myexpenses.provider.KEY_STATUS
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_BUDGET
import org.totschnig.myexpenses.provider.KEY_COLOR
import org.totschnig.myexpenses.provider.TABLE_ACCOUNTS
import org.totschnig.myexpenses.provider.TABLE_CATEGORIES
import org.totschnig.myexpenses.provider.TABLE_PAYEES
import org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS
import org.totschnig.myexpenses.provider.TABLE_TRANSACTIONS_EVENTS
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_DATE
import org.totschnig.myexpenses.viewmodel.data.BalancePeriod
import org.totschnig.myexpenses.viewmodel.data.BaseAccount
import org.totschnig.myexpenses.viewmodel.data.PeriodBalanceSummary
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.totschnig.myexpenses.db2.createAccount
import org.totschnig.myexpenses.db2.createDualSplitTransaction
import org.totschnig.myexpenses.db2.createTransaction
import org.totschnig.myexpenses.db2.entities.Transaction
import org.totschnig.myexpenses.db2.findAccountType
import org.totschnig.myexpenses.db2.findSiblingParentId
import org.totschnig.myexpenses.db2.getRootPartyId
import org.totschnig.myexpenses.db2.loadAccount
import org.totschnig.myexpenses.db2.loadSubAccounts
import org.totschnig.myexpenses.db2.loadTrade
import org.totschnig.myexpenses.db2.loadTransaction
import org.totschnig.myexpenses.db2.requireBranchParty
import org.totschnig.myexpenses.db2.requireRootParty
import org.totschnig.myexpenses.db2.savePrice
import org.totschnig.myexpenses.db2.setBalanceType
import org.totschnig.myexpenses.db2.storeExchangeRate
import org.totschnig.myexpenses.db2.updateAccount
import org.totschnig.myexpenses.db2.updateDualSplitTransaction
import org.totschnig.myexpenses.db2.updateTransaction
import org.totschnig.myexpenses.db2.RepositoryTransaction
import org.totschnig.myexpenses.dialog.MenuItem
import org.totschnig.myexpenses.model.AccountFlag
import org.totschnig.myexpenses.model.AccountGrouping
import org.totschnig.myexpenses.model.AccountGroupingKey
import org.totschnig.myexpenses.model.AccountType
import org.totschnig.myexpenses.model.BalanceType
import org.totschnig.myexpenses.model.ContribFeature
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.model.Grouping
import org.totschnig.myexpenses.model.Money
import org.totschnig.myexpenses.model.generateUuid
import org.totschnig.myexpenses.model.sort.Sort
import org.totschnig.myexpenses.model.sort.TransactionSort
import org.totschnig.myexpenses.model2.Account
import org.totschnig.myexpenses.preference.EnumPreferenceAccessor
import org.totschnig.myexpenses.preference.PrefKey
import org.totschnig.myexpenses.preference.PreferenceAccessor
import org.totschnig.myexpenses.preference.PreferenceState
import org.totschnig.myexpenses.preference.enumValueOrDefault
import org.totschnig.myexpenses.provider.DataBaseAccount.Companion.GROUPING_AGGREGATE
import org.totschnig.myexpenses.provider.DataBaseAccount.Companion.HOME_AGGREGATE_ID
import org.totschnig.myexpenses.provider.DataBaseAccount.Companion.SORT_BY_AGGREGATE
import org.totschnig.myexpenses.provider.KEY_ACCOUNTID
import org.totschnig.myexpenses.provider.KEY_COLOR
import org.totschnig.myexpenses.provider.KEY_CURRENCY
import org.totschnig.myexpenses.provider.KEY_DATE
import org.totschnig.myexpenses.provider.KEY_DISPLAY_AMOUNT
import org.totschnig.myexpenses.provider.KEY_DYNAMIC
import org.totschnig.myexpenses.provider.KEY_ICON
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_LAST_USED
import org.totschnig.myexpenses.provider.KEY_PARENTID
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_TRANSFER_PEER
import org.totschnig.myexpenses.provider.KEY_TYPE
import org.totschnig.myexpenses.provider.KEY_USAGES
import org.totschnig.myexpenses.provider.KEY_UUID
import org.totschnig.myexpenses.provider.getIntOrNull
import org.totschnig.myexpenses.provider.getStringIfExists
import org.totschnig.myexpenses.provider.PORTFOLIO_ASSET
import org.totschnig.myexpenses.provider.PORTFOLIO_CASH
import org.totschnig.myexpenses.provider.PORTFOLIO_CONTAINER
import org.totschnig.myexpenses.provider.SPLIT_CATID
import org.totschnig.myexpenses.provider.TransactionProvider
import org.totschnig.myexpenses.provider.TransactionProvider.Companion.ACCOUNTS_URI
import org.totschnig.myexpenses.provider.TransactionProvider.Companion.QUERY_PARAMETER_SEARCH
import org.totschnig.myexpenses.provider.mapToListCatching
import org.totschnig.myexpenses.provider.triggerAccountListRefresh
import org.totschnig.myexpenses.retrofit.ExchangeRateSource
import org.totschnig.myexpenses.util.enumValueOrDefault
import org.totschnig.myexpenses.util.toEpoch
import org.totschnig.myexpenses.viewmodel.data.AggregateAccount
import org.totschnig.myexpenses.viewmodel.data.FullAccount
import org.totschnig.myexpenses.viewmodel.data.FullAccount.Companion.fromCursor
import org.totschnig.myexpenses.viewmodel.data.FullAccount.Companion.nest
import org.totschnig.myexpenses.viewmodel.data.FundingSource
import org.totschnig.myexpenses.viewmodel.data.PageAccount
import org.totschnig.myexpenses.viewmodel.data.Trade
import org.totschnig.myexpenses.viewmodel.data.TradeIntent
import org.totschnig.myexpenses.viewmodel.data.TradeType
import org.totschnig.myexpenses.viewmodel.data.Transaction2
import org.totschnig.myexpenses.viewmodel.data.Tag
import org.totschnig.myexpenses.viewmodel.data.TransactionEditData
import org.totschnig.myexpenses.viewmodel.data.TransferEditData
import org.totschnig.myexpenses.viewmodel.data.mapper.TransactionMapper
import org.totschnig.myexpenses.viewmodel.data.mapper.TransactionMapper.mapTransaction
import timber.log.Timber
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId

enum class AccountsScreenTab(@param:StringRes val resourceId: Int) {
    LIST(R.string.accounts),
    BALANCE_SHEET(R.string.balance_sheet)
}

@OpenForTesting
open class MyExpensesV2ViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : MyExpensesViewModel(application, savedStateHandle) {

    private val _intentEvents = MutableSharedFlow<Intent>(replay = 1)
    val intentEvents = _intentEvents.asSharedFlow()

    private val _tradeToEdit = MutableStateFlow<Trade?>(null)
    val tradeToEdit = _tradeToEdit.asStateFlow()

    private val _transactionToEdit = MutableStateFlow<TransactionEditData?>(null)
    val transactionToEdit = _transactionToEdit.asStateFlow()

    private val _isScanningOcr = MutableStateFlow(false)
    val isScanningOcr = _isScanningOcr.asStateFlow()

    fun handleIntent(intent: Intent) {
        viewModelScope.launch {
            intent.extras?.let { extras ->
                if (extras.containsKey(KEY_ROWID)) {
                    val accountId = extras.getLong(KEY_ROWID)
                    if (accountId >= 0) {
                        selectAccount(extras.getLong(KEY_ROWID))
                    } else {
                        //legacy handling from account widget
                        if (accountId == HOME_AGGREGATE_ID) {
                            setGrouping(AccountGrouping.NONE)
                        } else {
                            setGrouping(AccountGrouping.CURRENCY)
                            extras.getString(KEY_CURRENCY)?.let {
                                setFilter(currencyContext[it])
                            }
                        }
                        selectAccount(0)
                    }
                    _intentEvents.emit(intent)
                }
            }
        }
    }

    private val _activeFilter = MutableStateFlow<AccountGroupingKey?>(null)
    val activeFilter: StateFlow<AccountGroupingKey?> = _activeFilter.asStateFlow()

    private val _currentAccountsTab by lazy {
        MutableStateFlow(if (startScreen == StartScreen.BalanceSheet) AccountsScreenTab.BALANCE_SHEET else AccountsScreenTab.LIST)
    }

    val currentAccountsTab by lazy { _currentAccountsTab.asStateFlow() }

    val defaultAction by lazy {
        dataStore.data.map {
            it[prefHandler.getStringPreferencesKey(PrefKey.DEFAULT_ACTION)]
        }
    }

    val lastAction by lazy {
        EnumPreferenceAccessor(
            dataStore,
            stringPreferencesKey("lastAction"),
            Action.Expense
        )
    }

    val lastActionPortfolio by lazy {
        EnumPreferenceAccessor(
            dataStore,
            stringPreferencesKey("lastActionPortfolio"),
            Action.Buy
        )
    }

    val fabStyle by lazy {
        dataStore.data.map {
            enumValueOrDefault(
                it[prefHandler.getStringPreferencesKey(PrefKey.FAB_STYLE)],
                FabStyle.Standard
            )
        }
    }

    val aggregateAccountBalanceType by lazy {
        EnumPreferenceAccessor(
            dataStore,
            stringPreferencesKey("aggregateAccountBalanceType"),
            BalanceType.CURRENT
        )
    }

    fun setGrouping(grouping: AccountGrouping<*>) {
        setFilter(null)
        viewModelScope.launch {
            accountGrouping.set(grouping)
        }
    }

    fun maybeResetFilter(filter: AccountGroupingKey) {
        if (_activeFilter.value != filter) {
            setFilter(null)
        }
    }

    fun setFilter(filter: AccountGroupingKey?) {
        _activeFilter.value = filter
        if (filter != null) {
            prefHandler.putString(PrefKey.UI_SCREEN_LAST_ACCOUNT_GROUP_FILTER, filter.id.toString())
        } else {
            prefHandler.remove(PrefKey.UI_SCREEN_LAST_ACCOUNT_GROUP_FILTER)
        }
    }

    fun setStartFilter() {
        Timber.d("setStartFilter")
        startFilter?.let { start ->
            availableGroupFilters.value?.let { available ->
                available.firstOrNull { it.id.toString() == start }?.let {
                    setFilter(it)
                }
            }
        }
    }

    fun navigateToGroup(filter: AccountGroupingKey?) {
        setFilter(filter)
        selectAccount(0)
    }

    fun setSortOrderAccounts(sort: Sort, isFlagFirst: Boolean) {
        viewModelScope.launch {
            prefHandler.putString(
                PrefKey.SORT_ORDER_ACCOUNTS,
                sort.name
            )
            sortByFlagFirst.set(isFlagFirst)
            contentResolver.triggerAccountListRefresh()
        }
    }

    val accountDataV2: StateFlow<Result<List<FullAccount>>?> by lazy {
        combine(
            contentResolver.observeQuery(
                uri = ACCOUNTS_URI
                    .buildUpon()
                    .appendQueryParameter(
                        TransactionProvider.QUERY_PARAMETER_FULL_PROJECTION_WITH_SUMS,
                        "now"
                    )
                    .build(),
                notifyForDescendants = true
            )
                .mapToListCatching {
                    it.fromCursor(currencyContext)
                }
                .map { result ->
                    result.map { it.nest().withNaturalSort }
                }, getLatestPrices()
        ) { accounts, prices ->
            accounts.map { result ->
                result.map {
                    it.enrich(
                        prices,
                        currencyContext.homeCurrencyUnit
                    )
                }
            }
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, null)
    }

    private data class AccountsAggregateParams(
        val accounts: List<FullAccount>,
        val activeFilter: AccountGroupingKey?,
        val grouping: AccountGrouping<*>,
        val aggregateAccountBalanceType: BalanceType
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountList by lazy {
        combine(
            accountDataV2.mapNotNull { it?.getOrNull() },
            _activeFilter,
            accountGrouping.flow,
            aggregateAccountBalanceType.flow
        ) { accounts, activeFilter, accountGrouping, aggregateAccountBalanceType ->
            AccountsAggregateParams(accounts, activeFilter, accountGrouping, aggregateAccountBalanceType)
        }.flatMapLatest { (accounts, activeFilter, grouping, aggregateAccountBalanceType) ->

            combine(
                groupingMap.getValue(groupingAggregateKey(grouping, activeFilter)).flow,
                sortMap.getValue(sortAggregateKey(grouping, activeFilter)).flow
            ) { aggregateGrouping, aggregateSort ->

                val filteredByGroupFilter =
                    if (activeFilter == null || grouping == AccountGrouping.NONE)
                        accounts
                    else
                        accounts.filter { account -> grouping.getGroupKey(account) == activeFilter }

                val aggregateAccountGrouping =
                    if (activeFilter != null) grouping else AccountGrouping.NONE

                val filteredByVisibility =
                    if (grouping == AccountGrouping.FLAG && activeFilter != null)
                        filteredByGroupFilter
                    else
                        filteredByGroupFilter.filter { it.visible }

                val result = if (filteredByGroupFilter.size < 2) {
                    filteredByVisibility
                } else {
                    val filteredForTotals = filteredByGroupFilter.filter { !it.excludeFromTotals }
                    val aggregate = AggregateAccount(
                        currencyUnit = activeFilter as? CurrencyUnit
                            ?: currencyContext.homeCurrencyUnit,
                        type = activeFilter as? AccountType ?: AccountType.CASH,
                        flag = activeFilter as? AccountFlag ?: AccountFlag.DEFAULT,
                        isSingleCurrency = filteredByVisibility.distinctBy { it.currency }.size == 1,
                        grouping = if (aggregateSort.column == KEY_DATE) aggregateGrouping else Grouping.NONE,
                        accountGrouping = aggregateAccountGrouping,
                        sortBy = aggregateSort.column,
                        sortDirection = aggregateSort.sortDirection,
                        balanceType = aggregateAccountBalanceType,
                        equivalentOpeningBalance = filteredForTotals.sumOf { it.equivalentOpeningBalance },
                        equivalentCurrentBalance = filteredForTotals.sumOf { it.equivalentEffectiveBalance },
                        equivalentSumIncome = filteredForTotals.sumOf { it.equivalentSumIncome },
                        equivalentSumExpense = filteredForTotals.sumOf { it.equivalentSumExpense },
                        equivalentSumTransfer = filteredForTotals.sumOf { it.equivalentSumTransfer },
                        equivalentTotal = if (filteredForTotals.any { it.total != null })
                            filteredForTotals.sumOf {
                                it.equivalentTotal ?: it.equivalentCurrentBalance
                            }
                        else null,
                        liquidAssets = filteredForTotals.filter { it.type.isAsset }.sumOf { it.equivalentEffectiveBalance },
                        creditLiabilities = filteredForTotals.filter { !it.type.isAsset }.sumOf { it.equivalentEffectiveBalance },
                    ).let { aggregateAccount ->
                        if (aggregateAccountGrouping == AccountGrouping.CURRENCY) aggregateAccount.copy(
                            openingBalance = filteredForTotals.sumOf { it.openingBalance },
                            currentBalance = filteredForTotals.sumOf { it.effectiveBalance },
                            sumIncome = filteredForTotals.sumOf { it.sumIncome },
                            sumExpense = filteredForTotals.sumOf { it.sumExpense },
                            sumTransfer = filteredForTotals.sumOf { it.sumTransfer },
                            total = if (filteredForTotals.any { it.total != null }) filteredForTotals.sumOf {
                                it.total ?: it.currentBalance
                            } else null,
                            liquidAssets = filteredForTotals.filter { it.type.isAsset }.sumOf { it.effectiveBalance },
                            creditLiabilities = filteredForTotals.filter { !it.type.isAsset }.sumOf { it.effectiveBalance },
                        ) else aggregateAccount
                    }
                    listOf(aggregate) + filteredByVisibility
                }
                if (result.none { it.accountId == selectedAccountId.value }) {
                    result.firstOrNull()?.let {
                        selectAccount(it.id)
                    }
                }
                result
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, emptyList())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val availableGroupFilters: StateFlow<List<AccountGroupingKey>?> by lazy {
        accountGrouping.statefulFlow.flatMapLatest { preferenceState ->
            when (preferenceState) {
                is PreferenceState.Loading -> emptyFlow()
                is PreferenceState.Loaded -> {
                    accountDataV2.map { result ->
                        result?.getOrNull()?.let { accounts ->
                            preferenceState.value.sortedGroupKeys(accounts)
                        }
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, null)
    }

    val hasPortfolioAccounts: StateFlow<Boolean> by lazy {
        accountDataV2.map { it?.getOrNull()?.any { it.isPortfolio } == true }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, false)
    }

    val canCreatePortfolio: StateFlow<Boolean> by lazy {
        hasPortfolioAccounts.map { hasAny ->
            !hasAny || licenceHandler.hasAccessTo(ContribFeature.PORTFOLIO)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, true)
    }

    val groupingMap: Map<String, PreferenceAccessor<Grouping, String>> = lazyMap {
        EnumPreferenceAccessor(
            dataStore = dataStore,
            key = stringPreferencesKey(it),
            defaultValue = Grouping.NONE
        )
    }

    val sortMap: Map<String, PreferenceAccessor<TransactionSort, String>> = lazyMap {
        EnumPreferenceAccessor(
            dataStore = dataStore,
            key = stringPreferencesKey(it),
            defaultValue = TransactionSort.DATE_DESC
        )
    }

    fun groupingAggregateKey(grouping: AccountGrouping<*>, filter: AccountGroupingKey?) =
        aggregateKey(grouping, filter, "", GROUPING_AGGREGATE)

    fun sortAggregateKey(grouping: AccountGrouping<*>, filter: AccountGroupingKey?) =
        aggregateKey(grouping, filter, "sort_", SORT_BY_AGGREGATE)

    fun aggregateKey(
        grouping: AccountGrouping<*>,
        filter: AccountGroupingKey?,
        prefix: String,
        homeKey: String,
    ) =
        if (grouping == AccountGrouping.NONE || filter == null) {
            homeKey
        } else {
            "$prefix${grouping.name}_${filter.id}"
        }

    fun persistGroupingV2(grouping: Grouping) {
        viewModelScope.launch(context = coroutineContext()) {
            if (selectedAccountId.value == 0L) {
                groupingMap.getValue(
                    groupingAggregateKey(
                        accountGrouping.get(),
                        _activeFilter.value
                    )
                ).set(grouping)
            } else {
                performPersistGrouping(grouping)
            }
        }
    }

    fun persistSortV2(transactionSort: TransactionSort) {
        viewModelScope.launch(context = coroutineContext()) {
            if (selectedAccountId.value == 0L) {
                sortMap.getValue(
                    sortAggregateKey(
                        accountGrouping.get(),
                        _activeFilter.value
                    )
                ).set(transactionSort)
            } else {
                performPersistSort(transactionSort)
            }
        }
    }

    fun persistBalanceType(balanceType: BalanceType) {
        viewModelScope.launch(context = coroutineContext()) {
            if (selectedAccountId.value == 0L) {
                aggregateAccountBalanceType.set(balanceType)
            } else {
                repository.setBalanceType(selectedAccountId.value, balanceType)
            }
        }
    }

    fun createPortfolio(
        label: String,
        currency: String,
        color: Int,
        exchangeRate: Double,
        dynamicExchangeRates: Boolean,
        type: AccountType,
    ) {
        viewModelScope.launch(coroutineDispatcher) {
            val portfolio = Account(
                label = label,
                currency = currency,
                color = color,
                type = type,
                portfolioRole = PORTFOLIO_CONTAINER,
                dynamicExchangeRates = dynamicExchangeRates,
                exchangeRate = exchangeRate
            )
            val accountId = repository.createAccount(portfolio).id
            val homeCurrency = currencyContext.homeCurrencyUnit
            if (currency != homeCurrency.code) {
                repository.storeExchangeRate(accountId, exchangeRate, currency, homeCurrency.code)
            }
            selectAccount(accountId)
        }
    }

    fun updatePortfolio(
        id: Long,
        label: String,
        currency: String,
        color: Int,
        exchangeRate: Double,
        dynamicExchangeRates: Boolean,
        type: AccountType,
    ) {
        viewModelScope.launch(coroutineDispatcher) {
            repository.updateAccount(id) {
                put(KEY_LABEL, label)
                put(KEY_CURRENCY, currency)
                put(KEY_COLOR, color)
                put(KEY_DYNAMIC, dynamicExchangeRates)
                put(org.totschnig.myexpenses.provider.KEY_TYPE, type.id)
            }
            val homeCurrency = currencyContext.homeCurrencyUnit
            if (currency != homeCurrency.code && !dynamicExchangeRates) {
                repository.storeExchangeRate(id, exchangeRate, currency, homeCurrency.code)
            }
        }
    }

    private val _startScreen: StartScreen by lazy {
        prefHandler.enumValueOrDefault(PrefKey.UI_START_SCREEN, StartScreen.LastVisited)
    }

    val startScreen: StartScreen by lazy {
        if (savedStateHandle.contains(KEY_ROWID)) StartScreen.Transactions else {
            val preference = _startScreen
            if (preference == StartScreen.LastVisited)
                prefHandler.enumValueOrDefault(
                    PrefKey.UI_SCREEN_LAST_VISITED,
                    StartScreen.Transactions
                )
            else preference
        }
    }

    val startFilter by lazy {
        prefHandler.getString(PrefKey.UI_SCREEN_LAST_ACCOUNT_GROUP_FILTER)
    }

    fun setLastVisited(screen: StartScreen) {
        prefHandler.putString(PrefKey.UI_SCREEN_LAST_VISITED, screen.name)
    }

    fun setAccountsTab(tab: AccountsScreenTab) {
        _currentAccountsTab.value = tab
        // You already have setLastVisited, you can call it here too
        setLastVisited(tab)
    }

    fun getRoundingMode(accountId: Long): Flow<RoundingMode> = dataStore.data.map {
        enumValueOrDefault(
            it[stringPreferencesKey("rounding_mode_$accountId")],
            RoundingMode.HALF_UP
        )
    }

    fun setRoundingMode(accountId: Long, mode: RoundingMode) {
        viewModelScope.launch {
            dataStore.edit {
                it[stringPreferencesKey("rounding_mode_$accountId")] = mode.name
            }
        }
    }

    fun setLastVisited(accountsScreenTab: AccountsScreenTab) {
        setLastVisited(
            when (accountsScreenTab) {
                AccountsScreenTab.LIST -> StartScreen.Accounts
                AccountsScreenTab.BALANCE_SHEET -> StartScreen.BalanceSheet
            }
        )
    }

    val sortByFlagFirst by lazy {
        PreferenceAccessor(
            dataStore,
            prefHandler.getBooleanPreferencesKey(PrefKey.SORT_ACCOUNT_LIST_BY_FLAG_FIRST),
            defaultValue = true
        )
    }

    val premiumNudgeDismissed by lazy {
        PreferenceAccessor(
            dataStore,
            prefHandler.getBooleanPreferencesKey(PrefKey.PREMIUM_NUDGE_DISMISSED),
            defaultValue = false
        )
    }

    fun dismissPremiumNudge() {
        viewModelScope.launch {
            premiumNudgeDismissed.set(true)
        }
    }

    enum class AccountPanelState {
        EXPANDED, COLLAPSED, DEFAULT
    }

    val accountPanelState by lazy {
        EnumPreferenceAccessor(
            dataStore,
            stringPreferencesKey("accountPanelState"),
            AccountPanelState.DEFAULT
        )
    }

    val navigationMode by lazy {
        EnumPreferenceAccessor(
            dataStore,
            MenuItem.NavigationMode.PREFERENCE_KEY,
            MenuItem.NavigationMode.DEFAULT
        )
    }

    val mainMenuAccessor by lazy {
        menuAccessor(MenuItem.MenuContext.V2Navigation)
    }

    val transactionMenuAccessor by lazy {
        menuAccessor(MenuItem.MenuContext.V2Transactions)
    }

    private fun menuAccessor(menuContext: MenuItem.MenuContext.V2) =
        PreferenceAccessor(
            dataStore,
            menuContext.prefKey,
            MenuItem.getDefaultConfiguration(menuContext),
            MenuItem.mapper
        )

    fun findMatchingTransactions(
        accountId: Long,
        totalOutlay: BigDecimal,
        date: LocalDateTime,
        currencyUnit: CurrencyUnit,
        isBuy: Boolean,
    ): Flow<List<Transaction2>> {
        val targetAmount = if (isBuy) totalOutlay.negate() else totalOutlay
        val amountMinor =
            Money.buildWithMajor(currencyUnit, targetAmount).getOrNull()?.amountMinor ?: 0L

        val startOfDay = date.toLocalDate().atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
        val endOfDay =
            date.toLocalDate().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toEpochSecond() - 1

        return contentResolver.observeQuery(
            projection = Transaction2.projection(
                isAggregate = false,
                grouping = Grouping.NONE,
                prefHandler = prefHandler,
            ),
            uri = TransactionProvider.EXTENDED_URI.buildUpon()
                .appendQueryParameter(QUERY_PARAMETER_SEARCH, "1").build(),
            selection = "$KEY_ACCOUNTID = ? AND $KEY_DISPLAY_AMOUNT = ? AND $KEY_DATE BETWEEN ? AND ? " +
                    "AND $KEY_TRANSFER_PEER IS NULL AND $KEY_PARENTID IS NULL",
            selectionArgs = arrayOf(
                accountId.toString(),
                amountMinor.toString(),
                startOfDay.toString(),
                endOfDay.toString()
            )
        ).mapToList { cursor ->
            Transaction2.fromCursor(
                currencyContext = currencyContext,
                cursor = cursor,
                tags = tags.value,
                grouping = Grouping.NONE
            )
        }
    }

    fun saveTrade(currentAccount: FullAccount, intent: TradeIntent) {
        viewModelScope.launch(coroutineDispatcher) {
            saveTrades(currentAccount, listOf(intent))
            _tradeToEdit.value = null
        }
    }

    fun loadTrade(transactionId: Long) {
        viewModelScope.launch(coroutineDispatcher) {
            _tradeToEdit.value = repository.loadTrade(transactionId)
        }
    }

    fun editTrade(trade: Trade) {
        _tradeToEdit.value = trade
    }

    fun clearTradeToEdit() {
        _tradeToEdit.value = null
    }

    fun createTransaction(
        action: Action,
        defaultAccount: FullAccount,
        targetAccount: FullAccount? = null
    ) {
        val isTransfer = action == Action.Transfer
        val isIncome = action == Action.Income
        _transactionToEdit.value = TransactionEditData(
            uuid = generateUuid(),
            amount = Money(defaultAccount.currencyUnit, 0L),
            accountId = defaultAccount.id,
            date = LocalDateTime.now(),
            valueDate = LocalDate.now(),
            type = if (isIncome) FLAG_INCOME else if (isTransfer) FLAG_NEUTRAL else FLAG_EXPENSE,
            transferEditData = if (isTransfer) TransferEditData(
                transferAccountId = targetAccount?.id ?: 0L
            ) else null
        )
    }

    fun loadTransaction(transactionId: Long) {
        viewModelScope.launch(coroutineDispatcher) {
            try {
                val repoTx = repository.loadTransaction(
                    transactionId,
                    withTransfer = true,
                    withTags = true,
                    extended = true
                )
                val editData = TransactionMapper.map(repoTx, currencyContext)
                val attachments = repository.loadAttachments(transactionId).ifEmpty {
                    repoTx.transferPeer?.id?.let { repository.loadAttachments(it) } ?: emptyList()
                }
                val picUri = attachments.firstOrNull()

                // Query Trip / Event
                var eventId: Long? = null
                var eventName: String? = null
                contentResolver.query(
                    TransactionProvider.TRANSACTIONS_EVENTS_URI,
                    arrayOf(KEY_EVENT_ID),
                    "$KEY_TRANSACTIONID = ?",
                    arrayOf(transactionId.toString()),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        eventId = cursor.getLong(0)
                    }
                }
                if (eventId != null && eventId!! > 0) {
                    contentResolver.query(
                        TransactionProvider.EVENTS_URI,
                        arrayOf(KEY_LABEL),
                        "$KEY_ROWID = ?",
                        arrayOf(eventId.toString()),
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            eventName = cursor.getString(0)
                        }
                    }
                }

                // Query Refund Claim for this transaction
                var awaitingRefund = false
                var linkedRefundClaimId: Long? = null
                var refundStatus: String? = null
                var refundAmount: Long? = null
                var linkedClaimPayeeName: String? = null

                // 1. Is this a debit transaction tracked for refund?
                contentResolver.query(
                    TransactionProvider.REFUND_TRACKER_URI,
                    null,
                    "$KEY_DEBIT_TX_ID = ?",
                    arrayOf(transactionId.toString()),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        awaitingRefund = true
                        refundStatus = cursor.getString(cursor.getColumnIndexOrThrow(KEY_STATUS))
                        refundAmount = cursor.getLong(cursor.getColumnIndexOrThrow(KEY_EXPECTED_AMOUNT))
                        linkedRefundClaimId = cursor.getLong(cursor.getColumnIndexOrThrow(KEY_ROWID))
                    }
                }

                // 2. Is this a credit transaction linked as a refund?
                if (!awaitingRefund) {
                    contentResolver.query(
                        TransactionProvider.REFUND_TRACKER_URI,
                        null,
                        "$KEY_CREDIT_TX_ID = ?",
                        arrayOf(transactionId.toString()),
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            linkedRefundClaimId = cursor.getLong(cursor.getColumnIndexOrThrow(KEY_ROWID))
                            refundStatus = cursor.getString(cursor.getColumnIndexOrThrow(KEY_STATUS))
                            refundAmount = cursor.getLong(cursor.getColumnIndexOrThrow(KEY_EXPECTED_AMOUNT))
                            val payeeIdIdx = cursor.getColumnIndex(KEY_PAYEEID)
                            val payeeId = if (payeeIdIdx != -1 && !cursor.isNull(payeeIdIdx)) cursor.getLong(payeeIdIdx) else null
                            if (payeeId != null && payeeId > 0) {
                                contentResolver.query(
                                    TransactionProvider.PAYEES_URI,
                                    arrayOf(KEY_PAYEE_NAME),
                                    "$KEY_ROWID = ?",
                                    arrayOf(payeeId.toString()),
                                    null
                                )?.use { payeeCursor ->
                                    if (payeeCursor.moveToFirst()) {
                                        linkedClaimPayeeName = payeeCursor.getString(0)
                                    }
                                }
                            }
                        }
                    }
                }

                val linkedCommitment = repositoryCommitment.getLinkedCommitmentForTransaction(transactionId)
                val linkedCcStatement = repositoryCreditCard.getLinkedStatementForTransaction(transactionId)

                _transactionToEdit.value = editData.copy(
                    pictureUri = picUri,
                    attachments = attachments,
                    eventId = eventId,
                    eventName = eventName,
                    commitmentId = linkedCommitment?.first,
                    commitmentName = linkedCommitment?.second,
                    ccStatementId = linkedCcStatement?.first,
                    ccStatementName = linkedCcStatement?.second,
                    awaitingRefund = awaitingRefund,
                    linkedRefundClaimId = linkedRefundClaimId,
                    refundStatus = refundStatus,
                    refundAmount = refundAmount,
                    linkedClaimPayeeName = linkedClaimPayeeName
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to load transaction $transactionId for edit")
            }
        }
    }

    fun cloneTransaction(transactionId: Long) {
        viewModelScope.launch(coroutineDispatcher) {
            try {
                val repoTx = repository.loadTransaction(
                    transactionId,
                    withTransfer = true,
                    withTags = true,
                    extended = true
                )
                val editData = TransactionMapper.map(repoTx, currencyContext)
                val attachments = repository.loadAttachments(transactionId).ifEmpty {
                    repoTx.transferPeer?.id?.let { repository.loadAttachments(it) } ?: emptyList()
                }
                val picUri = attachments.firstOrNull()
                val isCurrentDate = prefHandler.getBoolean(PrefKey.CLONE_WITH_CURRENT_DATE, true)
                val date = if (isCurrentDate) LocalDateTime.now() else editData.date
                val valueDate = if (isCurrentDate) LocalDate.now() else editData.valueDate
                _transactionToEdit.value = editData.copy(
                    id = 0L,
                    uuid = generateUuid(),
                    date = date,
                    valueDate = valueDate,
                    pictureUri = picUri,
                    attachments = attachments
                )
            } catch (e: Exception) {
                Timber.e(e, "Failed to clone transaction $transactionId")
            }
        }
    }


    fun editTransaction(data: TransactionEditData) {
        _transactionToEdit.value = data
    }

    fun clearTransactionToEdit() {
        _transactionToEdit.value = null
    }

    fun getAllTags(): List<Tag> {
        return try {
            contentResolver.query(
                TransactionProvider.TAGS_URI,
                arrayOf(KEY_ROWID, KEY_LABEL, KEY_COLOR),
                null,
                null,
                "$KEY_LABEL COLLATE LOCALIZED"
            )?.use { cursor ->
                val list = mutableListOf<Tag>()
                while (cursor.moveToNext()) {
                    list.add(Tag.fromCursor(cursor))
                }
                list
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun createTag(label: String): Tag? {
        val trimmed = label.trim()
        if (trimmed.isBlank()) return null
        val uri = contentResolver.insert(
            TransactionProvider.TAGS_URI,
            android.content.ContentValues().apply { put(KEY_LABEL, trimmed) }
        )
        val id = uri?.lastPathSegment?.toLongOrNull() ?: return null
        return Tag(id, trimmed)
    }

    fun getAllPayees(): List<DisplayParty> {
        return try {
            contentResolver.query(
                TransactionProvider.PAYEES_URI,
                arrayOf(KEY_ROWID, KEY_PAYEE_NAME, KEY_IBAN),
                "$KEY_PARENTID IS NULL",
                null,
                "$KEY_PAYEE_NAME COLLATE LOCALIZED ASC"
            )?.use { cursor ->
                val list = mutableListOf<DisplayParty>()
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val name = cursor.getString(1)
                    val iban = if (!cursor.isNull(2)) cursor.getString(2) else null
                    if (!name.isNullOrBlank()) {
                        list.add(DisplayParty(id, name, iban = iban))
                    }
                }
                list
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getAllPaymentMethods(): List<PaymentMethod> {
        return try {
            contentResolver.query(
                TransactionProvider.METHODS_URI,
                arrayOf(KEY_ROWID, KEY_LABEL, KEY_IS_NUMBERED, KEY_TYPE, KEY_ICON, KEY_ACCOUNT_TYPE_LIST, KEY_ACCOUNT_ID_LIST),
                null,
                null,
                null
            )?.use { cursor ->
                val list = mutableListOf<PaymentMethod>()
                while (cursor.moveToNext()) {
                    list.add(PaymentMethod.from(cursor))
                }
                list
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    data class AutofillCategoryInfo(
        val catId: Long,
        val path: String?,
        val icon: String?
    )

    fun getAutofillCategoryForPayee(payeeId: Long): AutofillCategoryInfo? {
        return try {
            contentResolver.query(
                android.content.ContentUris.withAppendedId(TransactionProvider.AUTOFILL_URI, payeeId),
                arrayOf(KEY_CATID, KEY_PATH, KEY_ICON),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val catIdIdx = cursor.getColumnIndex(KEY_CATID)
                    val pathIdx = cursor.getColumnIndex(KEY_PATH)
                    val iconIdx = cursor.getColumnIndex(KEY_ICON)
                    val catId = if (catIdIdx != -1 && !cursor.isNull(catIdIdx)) cursor.getLong(catIdIdx) else 0L
                    if (catId != 0L) {
                        var path = if (pathIdx != -1 && !cursor.isNull(pathIdx)) cursor.getString(pathIdx) else null
                        var icon = if (iconIdx != -1 && !cursor.isNull(iconIdx)) cursor.getString(iconIdx) else null
                        if (path.isNullOrBlank()) {
                            contentResolver.query(
                                android.content.ContentUris.withAppendedId(TransactionProvider.CATEGORIES_URI, catId),
                                arrayOf(org.totschnig.myexpenses.provider.KEY_LABEL, KEY_ICON),
                                null, null, null
                            )?.use { catCursor ->
                                if (catCursor.moveToFirst()) {
                                    val lIdx = catCursor.getColumnIndex(org.totschnig.myexpenses.provider.KEY_LABEL)
                                    val iIdx = catCursor.getColumnIndex(KEY_ICON)
                                    if (lIdx != -1 && !catCursor.isNull(lIdx)) path = catCursor.getString(lIdx)
                                    if (iIdx != -1 && !catCursor.isNull(iIdx) && icon.isNullOrBlank()) icon = catCursor.getString(iIdx)
                                }
                            }
                        }
                        AutofillCategoryInfo(catId, path, icon)
                    } else null
                } else null
            }
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Error loading autofill category for payee %d", payeeId)
            null
        }
    }

    fun getAutofillForPayee(payeeId: Long): Long? {
        return getAutofillCategoryForPayee(payeeId)?.catId
    }


    fun saveTransaction(data: TransactionEditData) {
        viewModelScope.launch(coroutineDispatcher) {
            val resolvedParty = data.party?.let { party ->
                val trimmedName = party.name.trim()
                val hadExplicitId = party.id != null && party.id != 0L
                val rootId = party.id?.takeIf { it != 0L }?.let { id ->
                    repository.getRootPartyId(id) ?: id
                } ?: repository.requireRootParty(trimmedName, party.iban)

                if (rootId != null) {
                    val finalPartyId = if (!party.iban.isNullOrBlank()) {
                        repository.requireBranchParty(rootId, trimmedName, party.iban)
                    } else {
                        rootId
                    }
                    val dbName = getPayeeName(finalPartyId)
                    val shouldUpdateName = trimmedName.isNotEmpty() && (
                        dbName.isNullOrBlank() ||
                        (!hadExplicitId && !dbName.equals(trimmedName, ignoreCase = true)) ||
                        (trimmedName.length > dbName.length && trimmedName.startsWith(dbName, ignoreCase = true))
                    )
                    val finalName = if (shouldUpdateName) {
                        val updated = runCatching {
                            val values = android.content.ContentValues().apply {
                                put(KEY_PAYEE_NAME, trimmedName)
                                put(org.totschnig.myexpenses.provider.KEY_PAYEE_NAME_NORMALIZED, org.totschnig.myexpenses.util.Utils.normalize(trimmedName))
                            }
                            contentResolver.update(
                                android.content.ContentUris.withAppendedId(TransactionProvider.PAYEES_URI, finalPartyId),
                                values,
                                null,
                                null
                            ) > 0
                        }.getOrDefault(false)
                        if (updated) trimmedName else (dbName ?: trimmedName)
                    } else {
                        dbName ?: trimmedName
                    }
                    DisplayParty(finalPartyId, finalName, party.shortName, party.iban)
                } else {
                    party
                }
            }
            val effectiveData = data.copy(party = resolvedParty)
            val repoTx = mapTransaction(effectiveData)
            val effectiveAttachments = effectiveData.allAttachments
            val previousCommitmentId = if (data.id != 0L) {
                repositoryCommitment.getLinkedCommitmentForTransaction(data.id)?.first
            } else null
            val previousCcStatementId = if (data.id != 0L) {
                repositoryCreditCard.getLinkedStatementForTransaction(data.id)?.first
            } else null

            val txId = if (data.id != 0L) {
                repository.updateTransaction(repoTx)
                try {
                    val existing = repository.loadAttachments(data.id)
                    val toDelete = existing - effectiveAttachments.toSet()
                    val toAdd = effectiveAttachments - existing.toSet()
                    if (toDelete.isNotEmpty()) {
                        repository.deleteAttachments(data.id, toDelete)
                    }
                    if (toAdd.isNotEmpty()) {
                        repository.addAttachments(data.id, toAdd)
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Failed to sync attachments for transaction ${data.id}")
                }
                data.id
            } else {
                val createdTx = repository.createTransaction(repoTx)
                if (effectiveAttachments.isNotEmpty()) {
                    try {
                        repository.addAttachments(createdTx.id, effectiveAttachments)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to attach files to transaction ${createdTx.id}")
                    }
                }
                createdTx.id
            }

            if (effectiveData.eventId != null && effectiveData.eventId > 0) {
                contentResolver.delete(
                    TransactionProvider.TRANSACTIONS_EVENTS_URI,
                    "$KEY_TRANSACTIONID = ?",
                    arrayOf(txId.toString())
                )
                val eventCv = ContentValues().apply {
                    put(KEY_TRANSACTIONID, txId)
                    put(KEY_EVENT_ID, effectiveData.eventId)
                }
                contentResolver.insert(TransactionProvider.TRANSACTIONS_EVENTS_URI, eventCv)
            } else if (data.id != 0L) {
                contentResolver.delete(
                    TransactionProvider.TRANSACTIONS_EVENTS_URI,
                    "$KEY_TRANSACTIONID = ?",
                    arrayOf(txId.toString())
                )
            }

            if (effectiveData.awaitingRefund) {
                val refundCv = ContentValues().apply {
                    put(KEY_DEBIT_TX_ID, txId)
                    put(KEY_EXPECTED_AMOUNT, kotlin.math.abs(effectiveData.amount.amountMinor))
                    put(KEY_STATUS, effectiveData.refundStatus ?: "PENDING")
                    put(KEY_INITIATED_DATE, System.currentTimeMillis() / 1000)
                    if (resolvedParty?.id != null && resolvedParty.id > 0) put(KEY_PAYEEID, resolvedParty.id)
                    if (effectiveData.referenceNumber != null) put(KEY_REFERENCE_NUMBER, effectiveData.referenceNumber)
                    if (effectiveData.comment != null) put(KEY_COMMENT, effectiveData.comment)
                }
                try {
                    contentResolver.insert(TransactionProvider.REFUND_TRACKER_URI, refundCv)
                } catch (e: Exception) {
                    Timber.w(e, "Refund already tracked for tx $txId, updating")
                    val updateCv = ContentValues().apply {
                        put(KEY_EXPECTED_AMOUNT, kotlin.math.abs(effectiveData.amount.amountMinor))
                        if (resolvedParty?.id != null && resolvedParty.id > 0) put(KEY_PAYEEID, resolvedParty.id)
                        if (effectiveData.referenceNumber != null) put(KEY_REFERENCE_NUMBER, effectiveData.referenceNumber)
                        if (effectiveData.comment != null) put(KEY_COMMENT, effectiveData.comment)
                    }
                    contentResolver.update(
                        TransactionProvider.REFUND_TRACKER_URI,
                        updateCv,
                        "$KEY_DEBIT_TX_ID = ?",
                        arrayOf(txId.toString())
                    )
                }
            } else if (data.id != 0L) {
                contentResolver.delete(
                    TransactionProvider.REFUND_TRACKER_URI,
                    "$KEY_DEBIT_TX_ID = ?",
                    arrayOf(txId.toString())
                )
            }

            if (effectiveData.linkedRefundClaimId != null) {
                val settleCv = ContentValues().apply {
                    put(KEY_CREDIT_TX_ID, txId)
                    put(KEY_STATUS, "SETTLED")
                    put(KEY_SETTLED_DATE, System.currentTimeMillis() / 1000)
                }
                val claimUri = ContentUris.withAppendedId(TransactionProvider.REFUND_TRACKER_URI, effectiveData.linkedRefundClaimId!!)
                contentResolver.update(claimUri, settleCv, null, null)
            } else if (data.id != 0L) {
                val unlinkCv = ContentValues().apply {
                    putNull(KEY_CREDIT_TX_ID)
                    put(KEY_STATUS, "PENDING")
                    putNull(KEY_SETTLED_DATE)
                }
                contentResolver.update(
                    TransactionProvider.REFUND_TRACKER_URI,
                    unlinkCv,
                    "$KEY_CREDIT_TX_ID = ?",
                    arrayOf(txId.toString())
                )
            }

            if ((effectiveData.type == FLAG_EXPENSE || effectiveData.isTransfer) &&
                effectiveData.commitmentId != null && effectiveData.commitmentId > 0L
            ) {
                if (effectiveData.commitmentId != previousCommitmentId) {
                    val paidMillis = effectiveData.date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    repositoryCommitment.linkExistingTransaction(
                        commitmentId = effectiveData.commitmentId,
                        transactionId = txId,
                        amount = kotlin.math.abs(effectiveData.amount.amountMinor),
                        paidDateMillis = paidMillis,
                        advanceNextDue = true
                    )
                }
            } else if (data.id != 0L && previousCommitmentId != null) {
                repositoryCommitment.unlinkTransactionFromAllCommitments(txId)
            }

            if (effectiveData.isTransfer &&
                effectiveData.ccStatementId != null && effectiveData.ccStatementId > 0L
            ) {
                if (effectiveData.ccStatementId != previousCcStatementId) {
                    repositoryCreditCard.linkTransferToStatement(effectiveData.ccStatementId, txId)
                }
            } else if (data.id != 0L && previousCcStatementId != null) {
                repositoryCreditCard.unlinkTransactionFromAllStatements(txId)
            }

            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null, 0)
            contentResolver.notifyChange(TransactionProvider.ACCOUNTS_URI, null, 0)
            contentResolver.notifyChange(TransactionProvider.CATEGORIES_URI, null, 0)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null, 0)
            contentResolver.notifyChange(TransactionProvider.EVENTS_URI, null, 0)
        }
    }

    val pendingRefunds: StateFlow<List<RefundClaim>> by lazy {
        contentResolver.observeQuery(
            uri = TransactionProvider.REFUND_TRACKER_URI,
            selection = "$KEY_STATUS = ?",
            selectionArgs = arrayOf("PENDING"),
            sortOrder = "$KEY_INITIATED_DATE DESC",
            notifyForDescendants = true
        )
            .mapToList { cursor ->
                RefundClaim.fromCursor(cursor, currencyContext.homeCurrencyUnit)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    fun trackRefund(
        debitTxId: Long,
        expectedAmountMinor: Long,
        payeeId: Long? = null,
        ref: String? = null,
        notes: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put(KEY_DEBIT_TX_ID, debitTxId)
                put(KEY_EXPECTED_AMOUNT, expectedAmountMinor)
                put(KEY_STATUS, "PENDING")
                put(KEY_INITIATED_DATE, System.currentTimeMillis() / 1000)
                if (payeeId != null && payeeId > 0) put(KEY_PAYEEID, payeeId)
                if (ref != null) put(KEY_REFERENCE_NUMBER, ref)
                if (notes != null) put(KEY_COMMENT, notes)
            }
            contentResolver.insert(TransactionProvider.REFUND_TRACKER_URI, cv)
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    fun settleRefund(claimId: Long, creditTxId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put(KEY_CREDIT_TX_ID, creditTxId)
                put(KEY_STATUS, "SETTLED")
                put(KEY_SETTLED_DATE, System.currentTimeMillis() / 1000)
            }
            val uri = ContentUris.withAppendedId(TransactionProvider.REFUND_TRACKER_URI, claimId)
            contentResolver.update(uri, cv, null, null)
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    fun cancelRefundTracking(claimId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val uri = ContentUris.withAppendedId(TransactionProvider.REFUND_TRACKER_URI, claimId)
            contentResolver.delete(uri, null, null)
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    fun settleRefundForDebit(debitTxId: Long, creditTxId: Long = 0L) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                if (creditTxId > 0) put(KEY_CREDIT_TX_ID, creditTxId)
                put(KEY_STATUS, "SETTLED")
                put(KEY_SETTLED_DATE, System.currentTimeMillis() / 1000)
            }
            contentResolver.update(
                TransactionProvider.REFUND_TRACKER_URI,
                cv,
                "$KEY_DEBIT_TX_ID = ?",
                arrayOf(debitTxId.toString())
            )
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    fun cancelRefundTrackingForDebit(debitTxId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contentResolver.delete(
                TransactionProvider.REFUND_TRACKER_URI,
                "$KEY_DEBIT_TX_ID = ?",
                arrayOf(debitTxId.toString())
            )
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    val transactionToLinkRefund = MutableStateFlow<Transaction2?>(null)

    fun selectTransactionToLinkRefund(tx: Transaction2) {
        transactionToLinkRefund.value = tx
    }

    fun clearTransactionToLinkRefund() {
        transactionToLinkRefund.value = null
    }

    fun startCreateRefundTransaction(claim: RefundClaim) {
        viewModelScope.launch(Dispatchers.IO) {
            var accountId = 0L
            contentResolver.query(
                ContentUris.withAppendedId(TransactionProvider.TRANSACTIONS_URI, claim.debitTxId),
                arrayOf(KEY_ACCOUNTID),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    accountId = cursor.getLong(0)
                }
            }
            val allAccounts = accountDataV2.value?.getOrNull()?.filter { !it.isPortfolio && !it.sealed } ?: emptyList()
            if (accountId <= 0L) {
                accountId = allAccounts.firstOrNull()?.id ?: 0L
            }
            val currency = allAccounts.find { it.id == accountId }?.currencyUnit ?: currencyContext.homeCurrencyUnit

            _transactionToEdit.value = TransactionEditData(
                uuid = generateUuid(),
                amount = Money(currency, kotlin.math.abs(claim.expectedAmount.amountMinor)),
                accountId = accountId,
                type = FLAG_INCOME,
                party = claim.payeeName?.let { DisplayParty(id = claim.payeeId, name = it) },
                comment = if (!claim.payeeName.isNullOrBlank()) "Refund: ${claim.payeeName}" else "Refund",
                referenceNumber = claim.referenceNumber,
                linkedRefundClaimId = claim.id,
                linkedClaimPayeeName = claim.payeeName,
                refundAmount = claim.expectedAmount.amountMinor
            )
        }
    }

    fun startCreateRefundTransactionForDebit(debitTxId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contentResolver.query(
                TransactionProvider.REFUND_TRACKER_URI,
                null,
                "$KEY_DEBIT_TX_ID = ?",
                arrayOf(debitTxId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val claim = RefundClaim.fromCursor(cursor, currencyContext.homeCurrencyUnit)
                    startCreateRefundTransaction(claim)
                }
            }
        }
    }

    fun unlinkRefund(txId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                putNull(KEY_CREDIT_TX_ID)
                put(KEY_STATUS, "PENDING")
                putNull(KEY_SETTLED_DATE)
            }
            contentResolver.update(
                TransactionProvider.REFUND_TRACKER_URI,
                cv,
                "$KEY_CREDIT_TX_ID = ?",
                arrayOf(txId.toString())
            )
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    fun reopenRefundTracking(debitTxId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                putNull(KEY_CREDIT_TX_ID)
                put(KEY_STATUS, "PENDING")
                putNull(KEY_SETTLED_DATE)
            }
            contentResolver.update(
                TransactionProvider.REFUND_TRACKER_URI,
                cv,
                "$KEY_DEBIT_TX_ID = ?",
                arrayOf(debitTxId.toString())
            )
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
            contentResolver.notifyChange(TransactionProvider.REFUND_TRACKER_URI, null)
        }
    }

    val recentIncomeTransactions: StateFlow<List<Transaction2>> by lazy {
        getRecentIncomeTransactions(30).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    fun getRecentIncomeTransactions(limit: Int = 30): Flow<List<Transaction2>> {
        val uri = TransactionProvider.TRANSACTIONS_URI.buildUpon()
            .appendQueryParameter(ContentResolver.QUERY_ARG_LIMIT, limit.toString())
            .build()
        return contentResolver.observeQuery(
            uri = uri,
            projection = Transaction2.projection(isAggregate = false, grouping = Grouping.NONE, prefHandler = prefHandler),
            selection = "$KEY_AMOUNT > 0 AND $KEY_STATUS != $STATUS_UNCOMMITTED",
            selectionArgs = null,
            sortOrder = "$KEY_DATE DESC",
            notifyForDescendants = true
        ).mapToList { cursor ->
            Transaction2.fromCursor(
                currencyContext = currencyContext,
                cursor = cursor,
                grouping = Grouping.NONE,
                tags = emptyMap()
            )
        }.map { it.take(limit) }
    }

    val activeTrips: StateFlow<List<TripEvent>> by lazy {
        contentResolver.observeQuery(
            uri = TransactionProvider.EVENTS_URI,
            selection = "$KEY_STATUS = ?",
            selectionArgs = arrayOf("ACTIVE"),
            sortOrder = "$KEY_START_DATE DESC",
            notifyForDescendants = true
        )
            .mapToList { cursor ->
                TripEvent.fromCursor(cursor)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    val allTrips: StateFlow<List<TripEvent>> by lazy {
        contentResolver.observeQuery(
            uri = TransactionProvider.EVENTS_URI,
            sortOrder = "$KEY_START_DATE DESC",
            notifyForDescendants = true
        )
            .mapToList { cursor ->
                TripEvent.fromCursor(cursor)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    val activeCommitments: StateFlow<List<RecurringCommitment>> by lazy {
        repositoryCommitment.observeAllCommitments()
            .map { list -> list.filter { it.status == CommitmentStatus.ACTIVE } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    val unpaidCcStatements: StateFlow<List<org.totschnig.myexpenses.domain.loan.CreditCardStatement>> by lazy {
        repositoryCreditCard.observeAllStatements()
            .map { list -> list.filter { !it.isPaid } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )
    }

    fun createTripEvent(
        name: String,
        purpose: String? = null,
        startDate: Long,
        endDate: Long,
        budget: Double = 0.0,
        color: Int = 0
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put(KEY_LABEL, name)
                if (purpose != null) put(KEY_PURPOSE, purpose)
                put(KEY_START_DATE, startDate)
                put(KEY_END_DATE, endDate)
                put(KEY_STATUS, "ACTIVE")
                put(KEY_BUDGET, budget)
                put(KEY_COLOR, color)
            }
            contentResolver.insert(TransactionProvider.EVENTS_URI, cv)
            contentResolver.notifyChange(TransactionProvider.EVENTS_URI, null)
        }
    }

    fun updateTripEvent(
        id: Long,
        name: String,
        purpose: String? = null,
        startDate: Long,
        endDate: Long,
        status: String = "ACTIVE",
        budget: Double = 0.0,
        color: Int = 0
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put(KEY_LABEL, name)
                if (purpose != null) put(KEY_PURPOSE, purpose)
                put(KEY_START_DATE, startDate)
                put(KEY_END_DATE, endDate)
                put(KEY_STATUS, status)
                put(KEY_BUDGET, budget)
                put(KEY_COLOR, color)
            }
            val uri = ContentUris.withAppendedId(TransactionProvider.EVENTS_URI, id)
            contentResolver.update(uri, cv, null, null)
            contentResolver.notifyChange(TransactionProvider.EVENTS_URI, null)
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
        }
    }

    fun deleteTripEvent(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val uri = ContentUris.withAppendedId(TransactionProvider.EVENTS_URI, id)
            contentResolver.delete(uri, null, null)
            contentResolver.notifyChange(TransactionProvider.EVENTS_URI, null)
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
        }
    }

    fun linkTransactionToEvent(transactionId: Long, eventId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contentResolver.delete(
                TransactionProvider.TRANSACTIONS_EVENTS_URI,
                "$KEY_TRANSACTIONID = ?",
                arrayOf(transactionId.toString())
            )
            val eventCv = ContentValues().apply {
                put(KEY_TRANSACTIONID, transactionId)
                put(KEY_EVENT_ID, eventId)
            }
            contentResolver.insert(TransactionProvider.TRANSACTIONS_EVENTS_URI, eventCv)
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
        }
    }

    fun unlinkTransactionFromEvent(transactionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contentResolver.delete(
                TransactionProvider.TRANSACTIONS_EVENTS_URI,
                "$KEY_TRANSACTIONID = ?",
                arrayOf(transactionId.toString())
            )
            contentResolver.notifyChange(TransactionProvider.TRANSACTIONS_URI, null)
        }
    }

    fun getTransactionsForEvent(eventId: Long): Flow<List<Transaction2>> {
        val uri = TransactionProvider.TRANSACTIONS_URI.buildUpon()
            .appendQueryParameter(TransactionProvider.QUERY_PARAMETER_EXTENDED, "true")
            .build()
        val selection = "$KEY_ROWID IN (SELECT $KEY_TRANSACTIONID FROM $TABLE_TRANSACTIONS_EVENTS WHERE $KEY_EVENT_ID = ?)"
        val selectionArgs = arrayOf(eventId.toString())
        return contentResolver.observeQuery(
            uri = uri,
            projection = Transaction2.projection(false, Grouping.NONE, prefHandler, true),
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = "$KEY_DATE ASC, $KEY_ROWID ASC",
            notifyForDescendants = true
        ).mapToList { cursor ->
            Transaction2.fromCursor(
                currencyContext = currencyContext,
                cursor = cursor,
                tags = emptyMap(),
                grouping = Grouping.NONE
            )
        }
    }

    fun scanAndCreateFromReceipt(uri: Uri) {
        viewModelScope.launch {
            _isScanningOcr.value = true
            try {
                val scanResult = org.totschnig.myexpenses.util.upi.UpiOcrScanner.scanReceipt(getApplication(), uri)
                val allAccounts = accountDataV2.value?.getOrNull()?.filter { !it.isPortfolio && !it.sealed } ?: emptyList()
                val receipt = scanResult.getOrNull()

                val currentSelectedId = selectedAccountId.value
                val curAcc = allAccounts.find { it.id == currentSelectedId } ?: allAccounts.firstOrNull()

                val matchedAccountId = receipt?.accountOrBankHint?.let { findAccountIdForHint(it) }
                    ?: findDefaultBaseAccountId()
                    ?: curAcc?.id
                    ?: allAccounts.firstOrNull()?.id
                    ?: 0L

                val targetAccount = allAccounts.find { it.id == matchedAccountId }
                    ?: curAcc
                    ?: allAccounts.firstOrNull()

                val currency = targetAccount?.currencyUnit ?: currencyContext.homeCurrencyUnit

                if (receipt != null && receipt.isValid) {
                    val payeeName = receipt.payeeName ?: receipt.recipientName
                    val payeeId = (payeeName ?: "").let { resolvePayeeId(it, receipt.upiId) }
                    val party = payeeId?.let { id ->
                        val dbName = getPayeeName(id)
                        val name = if (!payeeName.isNullOrBlank() && (dbName.isNullOrBlank() || (payeeName.length > dbName.length && payeeName.startsWith(dbName, ignoreCase = true)))) {
                            payeeName
                        } else {
                            dbName ?: payeeName ?: ""
                        }
                        DisplayParty(id = id, name = name, iban = receipt.upiId)
                    } ?: payeeName?.let { DisplayParty(id = 0L, name = it, iban = receipt.upiId) }

                    val autoFillCategory = payeeId?.let { getAutofillCategoryForPayee(it) }

                    val hintedMethod = receipt.paymentMethodHint
                    val methodId = hintedMethod?.let { findMethodIdForLabel(it) }
                        ?: findMethodIdForLabel("UPI")
                        ?: findMethodIdForLabel("Electronic payment")
                    val methodLabel = if (methodId != null) (hintedMethod ?: "UPI") else null

                    val amountMinor = receipt.amount?.let {
                        it.movePointRight(currency.fractionDigits).toLong()
                    } ?: 0L

                    // Expenses have negative minor amount in MyExpenses data model, income is positive
                    val amount = Money(currency, if (receipt.isExpense) -amountMinor else amountMinor)

                    val transferTargetAccount = if (receipt.isTransfer && !receipt.targetAccountHint.isNullOrBlank()) {
                        val hint = receipt.targetAccountHint.trim()
                        val ccDetailMatch = repositoryCreditCard.getAllCreditCardDetails().first().find {
                            it.cardLast4?.equals(hint, ignoreCase = true) == true
                        }
                        allAccounts.find { it.id == ccDetailMatch?.accountId && it.id != targetAccount?.id }
                            ?: allAccounts.find { it.label.contains(hint, ignoreCase = true) && it.id != targetAccount?.id }
                    } else null
                    val isMatchedTransfer = receipt.isTransfer && transferTargetAccount != null

                    val date = receipt.dateTime ?: java.time.LocalDateTime.now()
                    val valueDate = date.toLocalDate()

                    _transactionToEdit.value = TransactionEditData(
                        uuid = generateUuid(),
                        amount = amount,
                        accountId = targetAccount?.id ?: 0L,
                        date = date,
                        valueDate = valueDate,
                        type = if (isMatchedTransfer) FLAG_NEUTRAL else if (receipt.isExpense) FLAG_EXPENSE else FLAG_INCOME,
                        party = if (isMatchedTransfer) null else party,
                        categoryId = if (isMatchedTransfer) null else autoFillCategory?.catId,
                        categoryPath = if (isMatchedTransfer) null else autoFillCategory?.path,
                        categoryIcon = if (isMatchedTransfer) null else autoFillCategory?.icon,
                        methodId = methodId,
                        methodLabel = methodLabel,
                        comment = receipt.comment,
                        referenceNumber = receipt.referenceNumber,
                        pictureUri = uri,
                        attachments = listOf(uri),
                        transferEditData = if (isMatchedTransfer) {
                            org.totschnig.myexpenses.viewmodel.data.TransferEditData(
                                transferAccountId = transferTargetAccount!!.id
                            )
                        } else null
                    )

                    withContext(Dispatchers.Main) {
                        val payeeDisplay = receipt.payeeName ?: receipt.recipientName ?: ""
                        val amountStr = receipt.amount?.toPlainString() ?: ""
                        val msg = if (amountStr.isNotBlank() && payeeDisplay.isNotBlank()) {
                            "Scanned: ₹$amountStr to $payeeDisplay"
                        } else {
                            "Receipt details detected"
                        }
                        android.widget.Toast.makeText(getApplication(), msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else {
                    _transactionToEdit.value = TransactionEditData(
                        uuid = generateUuid(),
                        amount = Money(currency, 0L),
                        accountId = targetAccount?.id ?: 0L,
                        date = java.time.LocalDateTime.now(),
                        valueDate = java.time.LocalDate.now(),
                        pictureUri = uri,
                        attachments = listOf(uri)
                    )
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(getApplication(), "Receipt attached. Please enter amount and details.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Error scanning receipt $uri")
                val allAccounts = accountDataV2.value?.getOrNull()?.filter { !it.isPortfolio && !it.sealed } ?: emptyList()
                val curAcc = allAccounts.find { it.id == selectedAccountId.value } ?: allAccounts.firstOrNull()
                val currency = curAcc?.currencyUnit ?: currencyContext.homeCurrencyUnit
                _transactionToEdit.value = TransactionEditData(
                    uuid = generateUuid(),
                    amount = Money(currency, 0L),
                    accountId = curAcc?.id ?: 0L,
                    date = java.time.LocalDateTime.now(),
                    valueDate = java.time.LocalDate.now(),
                    pictureUri = uri,
                    attachments = listOf(uri)
                )
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(getApplication(), "Receipt attached. Please enter details manually.", android.widget.Toast.LENGTH_LONG).show()
                }
            } finally {
                _isScanningOcr.value = false
            }
        }
    }

    suspend fun resolvePayeeId(name: String, upiId: String? = null): Long? = withContext(Dispatchers.IO) {
        val cleanName = org.totschnig.myexpenses.util.upi.UpiReceiptParser.cleanPayee(name)
        val cleanUpi = upiId?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName.isBlank() && cleanUpi == null) return@withContext null

        try {
            // 1. Exact UPI ID / IBAN match first (disambiguates payees with similar names like multiple "Divya"s)
            if (cleanUpi != null) {
                contentResolver.query(
                    TransactionProvider.PAYEES_URI,
                    arrayOf(KEY_ROWID),
                    "$KEY_IBAN = ? COLLATE NOCASE",
                    arrayOf(cleanUpi),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) return@withContext cursor.getLong(0)
                }
            }

            fun findCompatiblePayee(selection: String, selectionArgs: Array<String>, sortOrder: String? = null): Long? {
                contentResolver.query(
                    TransactionProvider.PAYEES_URI,
                    arrayOf(KEY_ROWID, KEY_IBAN),
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val existingIban = (if (cursor.isNull(1)) null else cursor.getString(1))?.trim()?.takeIf { it.isNotEmpty() }
                        if (cleanUpi == null || existingIban == null || existingIban.equals(cleanUpi, ignoreCase = true)) {
                            return cursor.getLong(0)
                        }
                    }
                }
                return null
            }

            if (cleanName.isNotBlank()) {
                // 2. Direct case-insensitive match on cleanName
                findCompatiblePayee(
                    "$KEY_PAYEE_NAME = ? COLLATE NOCASE",
                    arrayOf(cleanName)
                )?.let { return@withContext it }

                // 3. Space-normalized match (e.g. "Hunger Box" vs "Hungerbox")
                val noSpaces = cleanName.replace(" ", "")
                findCompatiblePayee(
                    "REPLACE($KEY_PAYEE_NAME, ' ', '') = ? COLLATE NOCASE",
                    arrayOf(noSpaces)
                )?.let { return@withContext it }

                // 4. Prefix match if cleanName could be a prefix of an existing payee
                val prefix = cleanName.replace(Regex("""(?i)\s+(?:and|&)\s*$"""), "").trim()
                if (prefix.length >= 4) {
                    findCompatiblePayee(
                        "$KEY_PAYEE_NAME LIKE ? COLLATE NOCASE",
                        arrayOf("$prefix%"),
                        "$KEY_ROWID DESC"
                    )?.let { return@withContext it }
                }
            }

            // 5. Fallback: find or create root party with cleanName and cleanUpi if available
            if (cleanName.isNotBlank()) {
                repository.requireRootParty(cleanName, cleanUpi)
            } else {
                null
            }
        } catch (e: Exception) {
            Timber.e(e, "Error resolving payee id for %s", name)
            if (cleanName.isNotBlank()) repository.requireRootParty(cleanName, cleanUpi) else null
        }
    }

    suspend fun getPayeeName(payeeId: Long): String? = withContext(Dispatchers.IO) {
        try {
            contentResolver.query(
                android.content.ContentUris.withAppendedId(TransactionProvider.PAYEES_URI, payeeId),
                arrayOf(KEY_PAYEE_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(KEY_PAYEE_NAME)
                    if (idx != -1 && !cursor.isNull(idx)) cursor.getString(idx) else cursor.getString(0)
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun findMethodIdForLabel(label: String): Long? = withContext(Dispatchers.IO) {
        try {
            contentResolver.query(
                TransactionProvider.METHODS_URI,
                arrayOf(KEY_ROWID),
                "$KEY_LABEL = ? COLLATE NOCASE",
                arrayOf(label),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun findAccountIdForHint(hint: String): Long? = withContext(Dispatchers.IO) {
        try {
            val cleanHint = hint.trim()
            if (cleanHint.length == 4 && cleanHint.all { it.isDigit() }) {
                repositoryCreditCard.getAllBankAccountDetails().first().find {
                    it.accountLast4?.equals(cleanHint, ignoreCase = true) == true
                }?.let { return@withContext it.accountId }
            }

            // 1. Direct match on label or description
            contentResolver.query(
                TransactionProvider.ACCOUNTS_URI,
                arrayOf(KEY_ROWID),
                "$KEY_LABEL LIKE ? OR $KEY_DESCRIPTION LIKE ?",
                arrayOf("%$hint%", "%$hint%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) return@withContext cursor.getLong(0)
            }

            // 2. Routing sponsors & Card aliases in India
            val normalizedHint = when {
                hint.contains("Samsung", ignoreCase = true) || hint.contains("Axis", ignoreCase = true) -> "ICICI"
                hint.contains("Coral", ignoreCase = true) || hint.contains("Visa", ignoreCase = true) -> "Coral"
                hint.contains("Amazon", ignoreCase = true) -> "Amazon"
                else -> hint
            }
            contentResolver.query(
                TransactionProvider.ACCOUNTS_URI,
                arrayOf(KEY_ROWID),
                "$KEY_LABEL LIKE ? OR $KEY_DESCRIPTION LIKE ?",
                arrayOf("%$normalizedHint%", "%$normalizedHint%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) return@withContext cursor.getLong(0)
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun findDefaultBaseAccountId(): Long? = withContext(Dispatchers.IO) {
        try {
            contentResolver.query(
                TransactionProvider.ACCOUNTS_URI,
                arrayOf(KEY_ROWID),
                "$KEY_LABEL LIKE ? OR $KEY_DESCRIPTION LIKE ?",
                arrayOf("%ICICI%", "%Salary%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) return@withContext cursor.getLong(0)
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    fun getAllCategories(type: Byte? = null): List<Category> {
        return try {
            val uri = BaseTransactionProvider.CATEGORY_TREE_URI.buildUpon().apply {
                if (type != null) {
                    appendQueryParameter(KEY_TYPE, type.toString())
                }
            }.build()
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    CategoryViewModel.ingest(
                        withColors = true,
                        cursor = cursor,
                        parentId = null,
                        level = 1
                    )
                } else emptyList()
            } ?: emptyList()
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Error loading category tree")
            emptyList()
        }
    }

    fun getQuickCategories(type: Byte = FLAG_EXPENSE): List<org.totschnig.myexpenses.compose.transactions.QuickCategory> {
        val list = try {
            contentResolver.query(
                TransactionProvider.CATEGORIES_URI,
                arrayOf(KEY_ROWID, KEY_LABEL, KEY_ICON, KEY_COLOR, KEY_TYPE, KEY_PARENTID),
                "$KEY_ROWID != $SPLIT_CATID AND ($KEY_TYPE = ? OR $KEY_TYPE = $FLAG_NEUTRAL)",
                arrayOf(type.toString()),
                "$KEY_USAGES DESC, $KEY_LAST_USED DESC, $KEY_LABEL ASC LIMIT 15"
            )?.use { cursor ->
                val result = mutableListOf<org.totschnig.myexpenses.compose.transactions.QuickCategory>()
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val label = cursor.getString(1)
                    val icon = if (cursor.isNull(2)) null else cursor.getString(2)
                    val color = if (cursor.isNull(3)) null else cursor.getInt(3)
                    val catType = cursor.getInt(4).toByte()
                    val parentId = if (cursor.isNull(5)) null else cursor.getLong(5)
                    val path = if (parentId != null) {
                        repository.getCategoryPath(id) ?: label
                    } else {
                        label
                    }
                    result.add(
                        org.totschnig.myexpenses.compose.transactions.QuickCategory(
                            id = id,
                            label = label,
                            path = path,
                            icon = icon,
                            color = color,
                            type = catType
                        )
                    )
                }
                result
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        return if (list.isNotEmpty()) list else listOf(
            org.totschnig.myexpenses.compose.transactions.QuickCategory(1, "Food & Dining", "Food & Dining"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(2, "Groceries", "Groceries"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(3, "Shopping", "Shopping"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(4, "Transport & Fuel", "Transport & Fuel"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(5, "Bills & Utilities", "Bills & Utilities"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(6, "Entertainment", "Entertainment"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(7, "Health & Medical", "Health & Medical"),
            org.totschnig.myexpenses.compose.transactions.QuickCategory(8, "Salary", "Salary", type = FLAG_INCOME)
        )
    }

    suspend fun saveTrades(
        currentAccount: FullAccount,
        intents: List<TradeIntent>,
        onProgress: (Int) -> Unit = {},
    ) {
        withContext(coroutineDispatcher) {
            repository.bulkStart()
            try {
                val knownSubaccounts = repository.loadSubAccounts(currentAccount.id).map {
                    FullAccount(
                        id = it.id,
                        label = it.label,
                        currencyUnit = currencyContext[it.currency],
                        type = it.type!!,
                        portfolioRole = it.portfolioRole,
                        parentId = it.parentId
                    )
                }.toMutableList()
                intents.forEachIndexed { index, intent ->
                    saveTradeInternal(currentAccount, intent, knownSubaccounts)
                    onProgress(index + 1)
                }
            } finally {
                repository.bulkEnd()
            }
        }
    }

    private fun saveTradeInternal(
        currentAccount: FullAccount,
        intent: TradeIntent,
        knownSubaccounts: MutableList<FullAccount>,
    ) {

        if (intent.type is TradeType.Transfer) {
            saveAssetTransfer(currentAccount, intent, knownSubaccounts)
            return
        }
        val isAssetTrade = intent.type is TradeType.AssetTrade
        val portfolioCurrency = currentAccount.currencyUnit
        val transferCategory = prefHandler.defaultTransferCategory

        val targetAccountId = if (isAssetTrade) {
            findOrCreateAssetAccount(
                currentAccount.id,
                intent.targetAsset,
                knownSubaccounts
            )
        } else {
            findOrCreateCashAccount(
                currentAccount.id,
                currentAccount.currency,
                currentAccount.color,
                knownSubaccounts
            )
        }

        val principalAmount = intent.principal
        val totalImpact = if (intent.type.isIncoming) {
            principalAmount + intent.fee
        } else {
            principalAmount - intent.fee
        }

        val parts = mutableListOf<TransactionEditData>()

        // Part A: Target Leg (Portfolio <-> Asset/Cash sub-account)
        val targetLegHubAmount = if (intent.type.isIncoming) {
            -principalAmount
        } else {
            principalAmount
        }
        val targetLegSubAmount = if (intent.type.isIncoming) {
            intent.quantity
        } else {
            -intent.quantity
        }

        parts.add(
            TransactionEditData(
                accountId = currentAccount.id,
                amount = targetLegHubAmount,
                transferEditData = TransferEditData(
                    transferAccountId = targetAccountId,
                    transferAmount = targetLegSubAmount
                ),
                isSplitPart = true,
                uuid = generateUuid(),
                categoryId = transferCategory
            )
        )

        // Part B: Funding/Source Leg (Portfolio <-> Cash Sub-account or External Account)
        val fundingLegHubAmount = if (intent.type.isIncoming) {
            totalImpact
        } else {
            -totalImpact
        }

        val fundingTransferAccountId =
            if (intent.linkedTransactionId != null) null else when (intent.fundingSource) {
                FundingSource.ACCOUNT -> intent.peerAccountId
                FundingSource.PORTFOLIO -> findOrCreateCashAccount(
                    currentAccount.id,
                    currentAccount.currency,
                    currentAccount.color,
                    knownSubaccounts
                )

                FundingSource.EXTERNAL -> null
            }

        val fundingLegUuid = generateUuid()
        parts.add(
            TransactionEditData(
                accountId = currentAccount.id,
                amount = fundingLegHubAmount,
                transferEditData = fundingTransferAccountId?.let {
                    TransferEditData(
                        transferAccountId = it
                    )
                },
                isSplitPart = true,
                uuid = fundingLegUuid,
                categoryId = if (intent.linkedTransactionId != null) null else transferCategory
            )
        )

        // Part C: Fee (Expense)
        if (intent.fee.amountMinor != 0L) {
            parts.add(
                TransactionEditData(
                    accountId = currentAccount.id,
                    amount = -intent.fee,
                    isSplitPart = true,
                    uuid = generateUuid()
                )
            )
        }

        // Parent transaction amount is the sum of all parts in Portfolio currency
        val totalPortfolioAmount = parts
            .fold(Money(portfolioCurrency, 0L)) { acc, part -> acc + part.amount }

        val parent = TransactionEditData(
            id = intent.tradeId ?: 0L,
            accountId = currentAccount.id,
            amount = totalPortfolioAmount,
            date = intent.date,
            comment = intent.comment,
            uuid = generateUuid(),
            categoryId = SPLIT_CATID,
            splitParts = parts
        )

        if (intent.tradeId != null) {
            repository.updateTransaction(mapTransaction(parent))
        } else {
            repository.createTransaction(mapTransaction(parent))
        }

        if (intent.linkedTransactionId != null) {
            val existingUuid = repository.getUuidForTransaction(intent.linkedTransactionId)
            if (existingUuid != null) {
                contentResolver.update(
                    TransactionProvider.TRANSACTIONS_URI.buildUpon()
                        .appendPath(TransactionProvider.URI_SEGMENT_LINK_TRANSFER)
                        .appendPath(fundingLegUuid)
                        .build(),
                    ContentValues(1).apply {
                        put(KEY_UUID, existingUuid)
                    }, null, null
                )
            }
        }

        // Also update the Price History table for valuation
        if (intent.price > BigDecimal.ZERO) {
            repository.savePrice(
                portfolioCurrency,
                intent.targetAsset,
                intent.date.toLocalDate(),
                ExchangeRateSource.User,
                intent.price
            )
        }
    }

    private data class TradePagerInfo(
        val factory: ClearingLastPagingSourceFactory<Int, Trade, *>,
        val flow: Flow<PagingData<Trade>>,
    )

    private val tradePagerCache = mutableMapOf<Long, TradePagerInfo>()

    fun getTrades(account: PageAccount): Flow<PagingData<Trade>> {
        val stableId = account.id
        val queryKey = account.queryKey

        val existingQueryKey = currentQueryKeys[stableId]
        if (existingQueryKey != queryKey) {
            // Sort order or grouping changed: Recreate Pager and clear old factory
            tradePagerCache[stableId]?.factory?.clear()
            val factory: ClearingLastPagingSourceFactory<Int, Trade, TradePagingSource> =
                ClearingLastPagingSourceFactory {
                    TradePagingSource(
                        getApplication(),
                        repository,
                        account,
                        filterPersistence.getValue(account.id).whereFilter,
                        pageSize,
                        viewModelScope
                    )
                }
            val flow = Pager(
                config = PagingConfig(
                    pageSize = pageSize,
                    enablePlaceholders = true
                ),
                pagingSourceFactory = factory
            ).flow.cachedIn(viewModelScope)
            tradePagerCache[stableId] = TradePagerInfo(factory, flow)
            currentQueryKeys[stableId] = queryKey
        }
        return tradePagerCache.getValue(stableId).flow
    }

    private fun findOrCreateAssetAccount(
        portfolioId: Long,
        asset: CurrencyUnit,
        knownSubaccounts: MutableList<FullAccount>,
    ): Long {
        return knownSubaccounts.find { it.currency == asset.code && it.parentId == portfolioId }?.id
            ?: run {
                val account = Account(
                    label = asset.description,
                    currency = asset.code,
                    parentId = portfolioId,
                    type = repository.findAccountType(AccountType.INVESTMENT.name)!!,
                    portfolioRole = PORTFOLIO_ASSET,
                    dynamicExchangeRates = true
                )
                val newAccount = repository.createAccount(account)
                val fullAccount = FullAccount(
                    id = newAccount.id,
                    label = newAccount.label,
                    currencyUnit = currencyContext[newAccount.currency],
                    type = AccountType.INVESTMENT,
                    portfolioRole = PORTFOLIO_ASSET,
                    parentId = portfolioId
                )
                knownSubaccounts.add(fullAccount)
                newAccount.id
            }
    }

    private fun findOrCreateCashAccount(
        portfolioId: Long,
        portfolioCurrency: String,
        portfolioColor: Int,
        knownSubaccounts: MutableList<FullAccount>,
    ): Long {
        return knownSubaccounts.find { it.type.isCashAccount && it.parentId == portfolioId }?.id
            ?: run {
                val cashAccount = Account(
                    label = localizedContext.getString(R.string.account_type_cash),
                    currency = portfolioCurrency,
                    parentId = portfolioId,
                    type = repository.findAccountType(AccountType.CASH.name)!!,
                    color = portfolioColor,
                    portfolioRole = PORTFOLIO_CASH,
                )
                val newAccount = repository.createAccount(cashAccount)
                val fullAccount = FullAccount(
                    id = newAccount.id,
                    label = newAccount.label,
                    currencyUnit = currencyContext[newAccount.currency],
                    type = AccountType.CASH,
                    portfolioRole = PORTFOLIO_CASH,
                    parentId = portfolioId
                )
                knownSubaccounts.add(fullAccount)
                newAccount.id
            }
    }

    private fun saveAssetTransfer(
        currentPortfolio: FullAccount,
        intent: TradeIntent,
        knownSubaccounts: MutableList<FullAccount>,
    ) {
        val otherPortfolioId = intent.peerAccountId ?: return
        val otherPortfolio = repository.loadAccount(otherPortfolioId) ?: return

        val isIncoming = intent.type.isIncoming
        val (sourcePortfolio, targetPortfolio) = if (isIncoming) {
            otherPortfolio to currentPortfolio
        } else {
            currentPortfolio to otherPortfolio
        }

        val sourceCurrency = currencyContext[sourcePortfolio.currency]
        val targetCurrency = currencyContext[targetPortfolio.currency]
        val valuation = intent.principal
        val quantity = intent.quantity
        val transferCategory = prefHandler.defaultTransferCategory
        val dateEpoch = intent.date.toEpoch()

        val peerKnownSubAccounts = repository.loadSubAccounts(otherPortfolioId).map {
            FullAccount(
                id = it.id,
                label = it.label,
                currencyUnit = currencyContext[it.currency],
                type = it.type!!,
                portfolioRole = it.portfolioRole,
                parentId = it.parentId
            )
        }
        val sourceKnownSubaccounts = if (isIncoming) peerKnownSubAccounts.toMutableList()
        else knownSubaccounts

        val targetKnownSubaccounts = if (isIncoming) knownSubaccounts
        else peerKnownSubAccounts.toMutableList()

        val sourceAssetAccountId = findOrCreateAssetAccount(
            sourcePortfolio.id,
            intent.targetAsset,
            sourceKnownSubaccounts
        )

        val targetAssetAccountId = findOrCreateAssetAccount(
            targetPortfolio.id,
            intent.targetAsset,
            targetKnownSubaccounts
        )

        val oldParent = intent.tradeId?.let { repository.loadTransaction(it) }
        val oldSiblingParent = intent.tradeId?.let { repository.findSiblingParentId(it) }?.let {
            repository.loadTransaction(it)
        }

        val oldRepoTrans1 = intent.tradeId?.let { if (isIncoming) oldSiblingParent else oldParent }
        val oldRepoTrans2 = intent.tradeId?.let { if (isIncoming) oldParent else oldSiblingParent }

        val hubToHubUuid =
            oldRepoTrans1?.splitParts?.find { it.data.transferAccountId == targetPortfolio.id }?.data?.uuid
                ?: generateUuid()

        // --- Source Portfolio Split ---
        val sourceParts = mutableListOf<Pair<Transaction, Transaction?>>()
        val oldParts1 = oldRepoTrans1?.splitParts ?: emptyList()

        // Leg A1: Internal Spoke (Asset -> Hub)
        val oldA1 = oldParts1.find { it.data.transferAccountId == sourceAssetAccountId }
        val legA1Source = Transaction(
            id = oldA1?.id ?: 0L,
            accountId = sourcePortfolio.id,
            amount = Money.convertBigDecimal(valuation.amountMajor, sourceCurrency.fractionDigits),
            transferAccountId = sourceAssetAccountId,
            uuid = oldA1?.data?.uuid ?: generateUuid(),
            categoryId = transferCategory,
            date = dateEpoch,
            valueDate = dateEpoch,
            transferPeerId = oldA1?.transferPeer?.id
        )
        val legA1Peer = Transaction(
            id = oldA1?.transferPeer?.id ?: 0L,
            accountId = sourceAssetAccountId,
            amount = Money.convertBigDecimal(
                quantity.amountMajor.negate(),
                intent.targetAsset.fractionDigits
            ),
            transferAccountId = sourcePortfolio.id,
            categoryId = transferCategory,
            date = dateEpoch,
            valueDate = dateEpoch,
            uuid = legA1Source.uuid,
            currency = intent.targetAsset.code,
            transferPeerId = legA1Source.id
        )
        sourceParts.add(legA1Source to legA1Peer)

        // Leg A2: External Link (Source Hub -> Target Hub)
        val oldA2 = oldParts1.find { it.data.transferAccountId == targetPortfolio.id }
        sourceParts.add(
            Transaction(
                id = oldA2?.id ?: 0L,
                accountId = sourcePortfolio.id,
                amount = Money.convertBigDecimal(
                    valuation.amountMajor.negate(),
                    sourceCurrency.fractionDigits
                ),
                transferAccountId = targetPortfolio.id,
                uuid = hubToHubUuid,
                categoryId = transferCategory,
                date = dateEpoch,
                valueDate = dateEpoch,
                transferPeerId = oldA2?.transferPeer?.id
            ) to null
        )

        val parentA = Transaction(
            id = oldRepoTrans1?.id ?: 0L,
            accountId = sourcePortfolio.id,
            amount = 0L,
            date = dateEpoch,
            valueDate = dateEpoch,
            comment = intent.comment,
            uuid = oldRepoTrans1?.data?.uuid ?: generateUuid(),
            categoryId = SPLIT_CATID,
            currency = sourceCurrency.code
        )

        // --- Target Portfolio Split ---
        val targetParts = mutableListOf<Pair<Transaction, Transaction?>>()
        val oldParts2 = oldRepoTrans2?.splitParts ?: emptyList()

        // Leg B1: External Link (Source Hub -> Target Hub)
        val oldB1 = oldParts2.find { it.data.transferAccountId == sourcePortfolio.id }
        targetParts.add(
            Transaction(
                id = oldB1?.id ?: 0L,
                accountId = targetPortfolio.id,
                amount = Money.convertBigDecimal(
                    valuation.amountMajor,
                    targetCurrency.fractionDigits
                ),
                transferAccountId = sourcePortfolio.id,
                uuid = hubToHubUuid,
                categoryId = transferCategory,
                date = dateEpoch,
                valueDate = dateEpoch,
                transferPeerId = oldB1?.transferPeer?.id
            ) to null
        )

        // Leg B2: Internal Spoke (Hub -> Asset)
        val oldB2 = oldParts2.find { it.data.transferAccountId == targetAssetAccountId }
        val legB2Source = Transaction(
            id = oldB2?.id ?: 0L,
            accountId = targetPortfolio.id,
            amount = Money.convertBigDecimal(
                valuation.amountMajor.negate(),
                targetCurrency.fractionDigits
            ),
            transferAccountId = targetAssetAccountId,
            uuid = oldB2?.data?.uuid ?: generateUuid(),
            categoryId = transferCategory,
            date = dateEpoch,
            valueDate = dateEpoch,
            transferPeerId = oldB2?.transferPeer?.id
        )
        val legB2Peer = Transaction(
            id = oldB2?.transferPeer?.id ?: 0L,
            accountId = targetAssetAccountId,
            amount = Money.convertBigDecimal(
                quantity.amountMajor,
                intent.targetAsset.fractionDigits
            ),
            transferAccountId = targetPortfolio.id,
            categoryId = transferCategory,
            date = dateEpoch,
            valueDate = dateEpoch,
            uuid = legB2Source.uuid,
            currency = intent.targetAsset.code,
            transferPeerId = legB2Source.id
        )
        targetParts.add(legB2Source to legB2Peer)

        val parentB = Transaction(
            id = oldRepoTrans2?.id ?: 0L,
            accountId = targetPortfolio.id,
            amount = 0L,
            date = dateEpoch,
            valueDate = dateEpoch,
            comment = intent.comment,
            uuid = oldRepoTrans2?.data?.uuid ?: generateUuid(),
            categoryId = SPLIT_CATID,
            currency = targetCurrency.code
        )

        if (intent.tradeId != null) {
            repository.updateDualSplitTransaction(
                RepositoryTransaction(
                    parentA,
                    splitParts = sourceParts.map { RepositoryTransaction(it.first, it.second) }),
                RepositoryTransaction(
                    parentB,
                    splitParts = targetParts.map { RepositoryTransaction(it.first, it.second) })
            )
        } else {
            repository.createDualSplitTransaction(parentA, sourceParts, parentB, targetParts)
        }
        if (intent.price > BigDecimal.ZERO) {
            repository.savePrice(
                currentPortfolio.currencyUnit,
                intent.targetAsset,
                intent.date.toLocalDate(),
                ExchangeRateSource.User,
                intent.price
            )
        }
    }

    suspend fun getPeriodSummary(
        account: BaseAccount,
        period: BalancePeriod
    ): PeriodBalanceSummary = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()
        val dateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

        if (period == BalancePeriod.ALL_TIME) {
            val opening = when (account) {
                is FullAccount -> account.openingBalance
                is AggregateAccount -> account.openingBalance ?: account.equivalentOpeningBalance
            }
            val income = when (account) {
                is FullAccount -> account.sumIncome
                is AggregateAccount -> account.sumIncome ?: account.equivalentSumIncome
            }
            val expense = when (account) {
                is FullAccount -> account.sumExpense
                is AggregateAccount -> account.sumExpense ?: account.equivalentSumExpense
            }
            val transfer = when (account) {
                is FullAccount -> account.sumTransfer
                is AggregateAccount -> account.sumTransfer ?: account.equivalentSumTransfer
            }
            val current = when (account) {
                is FullAccount -> account.currentBalance
                is AggregateAccount -> account.currentBalance ?: account.equivalentCurrentBalance
            }
            return@withContext PeriodBalanceSummary(
                period = period,
                openingBalance = opening,
                sumIncome = income,
                sumExpense = expense,
                sumTransfer = transfer,
                closingBalance = current,
                startLabel = getString(R.string.opening_balance),
                endLabel = getString(R.string.current_balance),
                total = account.total
            )
        }

        val firstOfMonth = today.withDayOfMonth(1)
        val prevMonth = today.minusMonths(1)
        val firstOfPrev = prevMonth.withDayOfMonth(1)
        val lastOfPrev = prevMonth.withDayOfMonth(prevMonth.lengthOfMonth())

        val db = openHelper.readableDatabase

        val (accClause, baseOpening) = when (account) {
            is FullAccount -> {
                "t.$KEY_ACCOUNTID = ${account.id}" to account.openingBalance
            }
            is AggregateAccount -> {
                val base = account.openingBalance ?: account.equivalentOpeningBalance
                "t.$KEY_ACCOUNTID IN (SELECT $KEY_ROWID FROM $TABLE_ACCOUNTS WHERE $KEY_EXCLUDE_FROM_TOTALS = 0)" to base
            }
        }

        val bounds = when (period) {
            BalancePeriod.SALARY_CYCLE -> {
                val salaryDate = getLatestSalaryDate(db, accClause)
                val startDay = salaryDate ?: firstOfMonth
                val start = startDay.atStartOfDay(zoneId).toEpochSecond()
                val end = today.atTime(23, 59, 59).atZone(zoneId).toEpochSecond()
                val sLabel = getString(R.string.opening_balance_with_date, startDay.format(dateFmt))
                val eLabel = getString(R.string.current_balance)
                PeriodBounds(start, end, sLabel, eLabel)
            }
            BalancePeriod.THIS_MONTH -> {
                val start = firstOfMonth.atStartOfDay(zoneId).toEpochSecond()
                val end = today.atTime(23, 59, 59).atZone(zoneId).toEpochSecond()
                val sLabel = getString(R.string.opening_balance_with_date, firstOfMonth.format(dateFmt))
                val eLabel = getString(R.string.current_balance)
                PeriodBounds(start, end, sLabel, eLabel)
            }
            BalancePeriod.LAST_MONTH -> {
                val start = firstOfPrev.atStartOfDay(zoneId).toEpochSecond()
                val end = lastOfPrev.atTime(23, 59, 59).atZone(zoneId).toEpochSecond()
                val sLabel = getString(R.string.opening_balance_with_date, firstOfPrev.format(dateFmt))
                val eLabel = getString(R.string.closing_balance_with_date, lastOfPrev.format(dateFmt))
                PeriodBounds(start, end, sLabel, eLabel)
            }
            BalancePeriod.ALL_TIME -> error("Handled above")
        }

        val query = """
            SELECT
                COALESCE(SUM(CASE WHEN t.$KEY_DATE < ? THEN t.$KEY_AMOUNT ELSE 0 END), 0) AS prior_amount,
                COALESCE(SUM(CASE 
                    WHEN t.$KEY_DATE >= ? AND t.$KEY_DATE <= ? AND (t.$KEY_TRANSFER_PEER IS NOT NULL OR c.$KEY_TYPE = $FLAG_TRANSFER) 
                    THEN t.$KEY_AMOUNT ELSE 0 END), 0) AS period_transfer,
                COALESCE(SUM(CASE 
                    WHEN t.$KEY_DATE >= ? AND t.$KEY_DATE <= ? AND (t.$KEY_TRANSFER_PEER IS NULL AND (c.$KEY_TYPE != $FLAG_TRANSFER OR c.$KEY_TYPE IS NULL)) AND (c.$KEY_TYPE = $FLAG_INCOME OR (c.$KEY_TYPE IS NULL AND t.$KEY_AMOUNT > 0) OR (c.$KEY_TYPE = $FLAG_NEUTRAL AND t.$KEY_AMOUNT > 0)) 
                    THEN t.$KEY_AMOUNT ELSE 0 END), 0) AS period_income,
                COALESCE(SUM(CASE 
                    WHEN t.$KEY_DATE >= ? AND t.$KEY_DATE <= ? AND (t.$KEY_TRANSFER_PEER IS NULL AND (c.$KEY_TYPE != $FLAG_TRANSFER OR c.$KEY_TYPE IS NULL)) AND (c.$KEY_TYPE = $FLAG_EXPENSE OR (c.$KEY_TYPE IS NULL AND t.$KEY_AMOUNT < 0) OR (c.$KEY_TYPE = $FLAG_NEUTRAL AND t.$KEY_AMOUNT < 0)) 
                    THEN t.$KEY_AMOUNT ELSE 0 END), 0) AS period_expense
            FROM $TABLE_TRANSACTIONS t
            LEFT JOIN $TABLE_CATEGORIES c ON t.$KEY_CATID = c.$KEY_ROWID
            WHERE $WHERE_NOT_SPLIT 
              AND $WHERE_NOT_ARCHIVED 
              AND t.$KEY_CR_STATUS != '${CrStatus.VOID.name}'
              AND $accClause
        """.trimIndent()

        val args = arrayOf(
            bounds.startSecs.toString(),
            bounds.startSecs.toString(), bounds.endSecs.toString(),
            bounds.startSecs.toString(), bounds.endSecs.toString(),
            bounds.startSecs.toString(), bounds.endSecs.toString()
        )

        var priorAmount = 0L
        var periodTransfer = 0L
        var periodIncome = 0L
        var periodExpense = 0L

        db.query(query, args).use { cursor ->
            if (cursor.moveToFirst()) {
                priorAmount = cursor.getLong(0)
                periodTransfer = cursor.getLong(1)
                periodIncome = cursor.getLong(2)
                periodExpense = cursor.getLong(3)
            }
        }

        val periodOpening = baseOpening + priorAmount
        val periodClosing = periodOpening + periodIncome + periodExpense + periodTransfer

        val finalClosing = if ((period == BalancePeriod.THIS_MONTH || period == BalancePeriod.SALARY_CYCLE) && account.currentBalance != null) {
            account.currentBalance!!
        } else {
            periodClosing
        }

        PeriodBalanceSummary(
            period = period,
            openingBalance = periodOpening,
            sumIncome = periodIncome,
            sumExpense = periodExpense,
            sumTransfer = periodTransfer,
            closingBalance = finalClosing,
            startLabel = bounds.startLabel,
            endLabel = bounds.endLabel,
            total = account.total
        )
    }

    private fun getLatestSalaryDate(db: SupportSQLiteDatabase, accClause: String): LocalDate? {
        val query = """
            SELECT t.$KEY_DATE FROM $TABLE_TRANSACTIONS t
            LEFT JOIN $TABLE_CATEGORIES c ON t.$KEY_CATID = c.$KEY_ROWID
            WHERE $accClause
              AND $WHERE_NOT_SPLIT
              AND $WHERE_NOT_ARCHIVED
              AND t.$KEY_CR_STATUS != '${CrStatus.VOID.name}'
              AND (c.$KEY_LABEL LIKE '%Salary%' OR t.$KEY_COMMENT LIKE '%Salary%')
              AND (c.$KEY_LABEL NOT LIKE '%Reimbursement%' OR c.$KEY_LABEL IS NULL)
              AND t.$KEY_AMOUNT > 0
            ORDER BY t.$KEY_DATE DESC
            LIMIT 1
        """.trimIndent()
        return try {
            db.query(query).use { cursor ->
                if (cursor.moveToFirst()) {
                    val epochSecs = cursor.getLong(0)
                    Instant.ofEpochSecond(epochSecs).atZone(ZoneId.systemDefault()).toLocalDate()
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private data class PeriodBounds(
        val startSecs: Long,
        val endSecs: Long,
        val startLabel: String,
        val endLabel: String
    )

    fun getCreditCardDetail(accountId: Long): kotlinx.coroutines.flow.Flow<CreditCardDetail?> {
        return repositoryCreditCard.getCreditCardDetails(accountId)
    }

    suspend fun updateCreditCardStatement(
        accountId: Long,
        totalDue: Long,
        minDue: Long,
        unbilled: Long = 0L,
        statementDate: Long? = null,
        dueDate: Long? = null
    ) = withContext(coroutineDispatcher) {
        repositoryCreditCard.updateCreditCardStatement(accountId, totalDue, minDue, unbilled, statementDate, dueDate)
    }

    suspend fun saveCreditCardDetail(detail: CreditCardDetail) = withContext(coroutineDispatcher) {
        repositoryCreditCard.saveCreditCardDetail(detail)
    }

    fun getAllCreditCardDetails(): kotlinx.coroutines.flow.Flow<List<CreditCardDetail>> =
        repositoryCreditCard.getAllCreditCardDetails()

    fun observeAllCreditCardStatements(): kotlinx.coroutines.flow.Flow<List<org.totschnig.myexpenses.domain.loan.CreditCardStatement>> =
        repositoryCreditCard.observeAllStatements()

    suspend fun saveCreditCardStatement(statement: org.totschnig.myexpenses.domain.loan.CreditCardStatement): Long =
        withContext(coroutineDispatcher) {
            repositoryCreditCard.saveStatement(statement)
        }

    override suspend fun onBeforeDeleteTransactions(ids: Set<Long>) {
        ids.forEach { id ->
            runCatching { repositoryCommitment.unlinkTransactionFromAllCommitments(id) }
            runCatching { repositoryCreditCard.unlinkTransactionFromAllStatements(id) }
        }
    }

    suspend fun payCreditCardStatement(
        statementId: Long,
        fromAccountId: Long,
        amount: Long,
        paidDateMillis: Long,
        referenceNumber: String? = null,
        attachmentUri: android.net.Uri? = null
    ): Result<Long> = withContext(coroutineDispatcher) {
        repositoryCreditCard.payStatement(statementId, fromAccountId, amount, paidDateMillis, referenceNumber, attachmentUri)
    }

    suspend fun settleCreditCardDue(
        creditCardAccountId: Long,
        fromAccountId: Long,
        amount: Long,
        date: Long,
        referenceNumber: String? = null,
        attachmentUri: android.net.Uri? = null
    ): Result<Long> = withContext(coroutineDispatcher) {
        repositoryCreditCard.settleCreditCardDue(creditCardAccountId, fromAccountId, amount, date, referenceNumber, attachmentUri)
    }

    suspend fun loadTransactionsForReconcile(accountId: Long): List<Transaction2> = withContext(coroutineDispatcher) {
        val proj = Transaction2.projection(
            isAggregate = (accountId <= 0),
            grouping = Grouping.NONE,
            prefHandler = prefHandler,
            extended = true
        )
        val selection = if (accountId > 0) "$KEY_ACCOUNTID = ?" else null
        val selectionArgs = if (accountId > 0) arrayOf(accountId.toString()) else null
        val sortOrder = "$KEY_DATE DESC"

        contentResolver.query(
            TransactionProvider.EXTENDED_URI.buildUpon()
                .appendQueryParameter(QUERY_PARAMETER_SEARCH, "1").build(),
            proj,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val list = mutableListOf<Transaction2>()
            while (cursor.moveToNext()) {
                list.add(
                    Transaction2.fromCursor(
                        currencyContext = currencyContext,
                        cursor = cursor,
                        tags = tags.value,
                        grouping = Grouping.NONE
                    )
                )
            }
            list
        } ?: emptyList()
    }

    private fun findRefundCategoryId(): Long? {
        return try {
            contentResolver.query(
                TransactionProvider.CATEGORIES_URI,
                arrayOf(KEY_ROWID),
                "$KEY_LABEL = ? COLLATE NOCASE OR $KEY_LABEL = ? COLLATE NOCASE",
                arrayOf("Refunding", "Refund"),
                "$KEY_ROWID ASC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun buildStatementTransactionData(statementTx: StatementTransaction, account: FullAccount): TransactionEditData = withContext(Dispatchers.IO) {
        val isDeposit = statementTx.deposit > BigDecimal.ZERO
        val amountMajor = if (isDeposit) statementTx.deposit else statementTx.withdrawal
        val amountMinor = Money.convertBigDecimal(amountMajor, account.currencyUnit.fractionDigits)
        val signedAmountMinor = if (isDeposit) amountMinor else -amountMinor
        val dateLocalDateTime = statementTx.date.atStartOfDay()

        // 1. Resolve Payee, Category, Method from existing transaction matching UTR if available
        var resolvedPartyId: Long? = null
        var resolvedPartyName = statementTx.payeeOrRemarks
        var matchedCategoryId: Long? = null
        var matchedMethodId: Long? = null

        // If UTR matches an existing transaction (e.g. earlier purchase that was refunded), inherit its payee, category, and method
        if (!statementTx.utr.isNullOrBlank()) {
            try {
                contentResolver.query(
                    TransactionProvider.TRANSACTIONS_URI,
                    arrayOf(KEY_PAYEEID, KEY_CATID, KEY_METHODID),
                    "$KEY_REFERENCE_NUMBER = ? AND $KEY_PAYEEID IS NOT NULL",
                    arrayOf(statementTx.utr),
                    "$KEY_ROWID DESC"
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        if (!cursor.isNull(0)) {
                            val originalPayeeId = cursor.getLong(0)
                            if (originalPayeeId > 0) {
                                val id = repository.getRootPartyId(originalPayeeId) ?: originalPayeeId
                                resolvedPartyId = id
                                resolvedPartyName = getPayeeName(id) ?: resolvedPartyName
                            }
                        }
                        if (!cursor.isNull(1)) {
                            val catId = cursor.getLong(1)
                            if (catId > 0) matchedCategoryId = catId
                        }
                        if (!cursor.isNull(2)) {
                            val mId = cursor.getLong(2)
                            if (mId > 0) matchedMethodId = mId
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        if (resolvedPartyId == null) {
            resolvedPartyId = repository.requireRootParty(resolvedPartyName)
        }
        val party = DisplayParty(resolvedPartyId, resolvedPartyName)

        // 2. Resolve Category: If refund, prefer original order's category (to offset expense). If none, fallback to Refunding category.
        var categoryId: Long? = null
        if (statementTx.isRefund || (isDeposit && (statementTx.rawText.contains("RFND", ignoreCase = true) || statementTx.rawText.contains("REFUND", ignoreCase = true)))) {
            categoryId = matchedCategoryId ?: findRefundCategoryId()
        }
        if (categoryId == null) {
            resolvedPartyId?.let { categoryId = getAutofillForPayee(it) }
        }

        // 3. Resolve Payment Method: Inherit from matching original order, or default to UPI if statement has UTR/UPI/RFND
        var methodId: Long? = matchedMethodId
        if (methodId == null && (statementTx.utr != null || statementTx.rawText.contains("UPI", ignoreCase = true) || statementTx.isRefund)) {
            methodId = findMethodIdForLabel("UPI")
        }

        val comment = statementTx.comment ?: statementTx.payeeOrRemarks

        TransactionEditData(
            uuid = org.totschnig.myexpenses.model.generateUuid(),
            accountId = account.id,
            amount = Money(account.currencyUnit, signedAmountMinor),
            date = dateLocalDateTime,
            valueDate = statementTx.date,
            party = party,
            categoryId = categoryId,
            comment = comment,
            referenceNumber = statementTx.utr ?: statementTx.ref,
            methodId = methodId
        )
    }

    fun saveStatementTransaction(statementTx: StatementTransaction, account: FullAccount) {
        viewModelScope.launch(coroutineDispatcher) {
            val txData = buildStatementTransactionData(statementTx, account)
            saveTransaction(txData)
        }
    }

    fun saveStatementTransactions(
        statementTxList: List<StatementTransaction>,
        account: FullAccount,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch(coroutineDispatcher) {
            statementTxList.forEach { statementTx ->
                val txData = buildStatementTransactionData(statementTx, account)
                saveTransaction(txData)
            }
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    private val _accountToReconcile = MutableStateFlow<FullAccount?>(null)
    val accountToReconcile: StateFlow<FullAccount?> = _accountToReconcile.asStateFlow()

    fun startReconcile(account: FullAccount) {
        _accountToReconcile.value = account
    }

    fun clearAccountToReconcile() {
        _accountToReconcile.value = null
    }
}

