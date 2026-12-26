package org.totschnig.myexpenses.compose.accounts

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import org.totschnig.myexpenses.activity.getAccountTypeIcon
import org.totschnig.myexpenses.compose.commitments.formatCommitmentAmount
import org.totschnig.myexpenses.compose.commitments.formatShortDate
import org.totschnig.myexpenses.domain.loan.CreditCardDetail
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.model.PREDEFINED_NAME_CCARD
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.compose.AmountText
import org.totschnig.myexpenses.compose.CheckableMenuEntry
import org.totschnig.myexpenses.compose.ColorCircle
import org.totschnig.myexpenses.compose.DonutInABox
import org.totschnig.myexpenses.compose.ExpansionHandle
import org.totschnig.myexpenses.compose.ExpansionHandler
import org.totschnig.myexpenses.compose.HierarchicalMenu
import org.totschnig.myexpenses.compose.LocalColors
import org.totschnig.myexpenses.compose.LocalCurrencyContext
import org.totschnig.myexpenses.compose.LocalCurrencyFormatter
import org.totschnig.myexpenses.compose.LocalDateFormatter
import org.totschnig.myexpenses.compose.MenuEntry.Companion.delete
import org.totschnig.myexpenses.compose.MenuEntry.Companion.edit
import org.totschnig.myexpenses.compose.MenuEntry.Companion.toggle
import org.totschnig.myexpenses.compose.OverFlowMenu
import org.totschnig.myexpenses.compose.SubMenuEntry
import org.totschnig.myexpenses.compose.TEST_TAG_ACCOUNTS
import org.totschnig.myexpenses.compose.TEST_TAG_DELETE_ACCOUNT
import org.totschnig.myexpenses.compose.TEST_TAG_EDIT_ACCOUNT
import org.totschnig.myexpenses.compose.UiText
import org.totschnig.myexpenses.compose.conditional
import org.totschnig.myexpenses.compose.main.deltaLabel
import org.totschnig.myexpenses.compose.main.validatedBalanceType
import org.totschnig.myexpenses.compose.optional
import org.totschnig.myexpenses.compose.scrollbar.LazyColumnWithScrollbar
import org.totschnig.myexpenses.compose.scrollbar.LazyColumnWithScrollbarAndBottomPadding
import org.totschnig.myexpenses.dialog.Percent
import org.totschnig.myexpenses.model.AccountFlag
import org.totschnig.myexpenses.model.AccountGrouping
import org.totschnig.myexpenses.model.AccountGroupingKey
import org.totschnig.myexpenses.model.AccountType
import org.totschnig.myexpenses.model.BalanceType
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.model.DEFAULT_FLAG_ID
import org.totschnig.myexpenses.provider.DataBaseAccount.Companion.AGGREGATE_HOME_CURRENCY_CODE
import org.totschnig.myexpenses.provider.DataBaseAccount.Companion.HOME_AGGREGATE_ID
import org.totschnig.myexpenses.provider.PORTFOLIO_CONTAINER
import org.totschnig.myexpenses.util.calculateRealExchangeRate
import org.totschnig.myexpenses.util.convAmount
import org.totschnig.myexpenses.util.isolateText
import org.totschnig.myexpenses.viewmodel.data.AggregateAccount
import org.totschnig.myexpenses.viewmodel.data.BalancePeriod
import org.totschnig.myexpenses.viewmodel.data.BaseAccount
import org.totschnig.myexpenses.viewmodel.data.Currency
import org.totschnig.myexpenses.viewmodel.data.FullAccount
import org.totschnig.myexpenses.viewmodel.data.PeriodBalanceSummary
import java.text.DecimalFormat
import kotlin.math.absoluteValue
import kotlin.math.roundToLong

const val SIGMA = "Σ"

sealed class AccountEvent {
    data object Edit : AccountEvent()
    data object Delete : AccountEvent()
    data class SetFlag(val flagId: Long) : AccountEvent()
    data object ToggleSealed : AccountEvent()
    data object ToggleExcludeFromTotals : AccountEvent()
    data object ToggleDynamicExchangeRate : AccountEvent()
    data class ViewPriceHistory(val commodity: String) : AccountEvent()
}

fun interface AccountEventHandler {
    operator fun invoke(event: AccountEvent, account: FullAccount)
}

@Composable
fun AccountList(
    modifier: Modifier = Modifier,
    accountData: List<FullAccount>,
    grouping: AccountGrouping<*>,
    selectedAccount: Long,
    listState: LazyListState,
    showEquivalentWorth: Boolean = false,
    onSelected: (Long) -> Unit = {},
    onEdit: (FullAccount) -> Unit = {},
    onDelete: (FullAccount) -> Unit = {},
    onSetFlag: (Long, Long) -> Unit = { _, _ -> },
    onToggleSealed: (FullAccount) -> Unit = {},
    onToggleExcludeFromTotals: (FullAccount) -> Unit = {},
    onToggleDynamicExchangeRate: ((FullAccount) -> Unit)? = null,
    flags: List<AccountFlag> = emptyList(),
    expansionHandlerGroups: ExpansionHandler,
    expansionHandlerAccounts: ExpansionHandler,
    bankIcon: (@Composable (Modifier, Long) -> Unit)? = null,
) {
    val context = LocalContext.current
    val collapsedGroupIds = expansionHandlerGroups.state.collectAsState(initial = null).value
    val expandedAccountIds =
        expansionHandlerAccounts.state.collectAsState(initial = null).value

    if (collapsedGroupIds != null && expandedAccountIds != null) {
        val grouped: Map<String, List<FullAccount>> =
            accountData.groupBy { getHeaderId(grouping, it) }
        LazyColumnWithScrollbarAndBottomPadding(
            modifier = modifier.background(MaterialTheme.colorScheme.background),
            state = listState,
            itemsAvailable = accountData.size + grouped.size,
            withFab = false,
            testTag = TEST_TAG_ACCOUNTS,
        ) {
            grouped.forEach { group ->
                val headerId = group.key
                val isGroupHidden = collapsedGroupIds.contains(headerId)
                item {
                    Header(
                        header = getHeaderTitle(
                            context = context,
                            grouping = grouping,
                            account = group.value.first()
                        ),
                        isExpanded = !isGroupHidden,
                        onToggleExpand = { expansionHandlerGroups.toggle(headerId) }
                    )
                }
                if (!isGroupHidden) {
                    group.value.forEachIndexed { index, account ->
                        item(key = account.id) {
                            //TODO add collectionItemInfo
                            AccountCard(
                                account = account,
                                isCollapsed = !expandedAccountIds.contains(account.id.toString()),
                                isSelected = account.id == selectedAccount,
                                onSelected = { onSelected(account.id) },
                                onEdit = onEdit,
                                onDelete = onDelete,
                                onSetFlag = onSetFlag,
                                onToggleSealed = onToggleSealed,
                                onToggleExcludeFromTotals = onToggleExcludeFromTotals,
                                onToggleDynamicExchangeRate = onToggleDynamicExchangeRate,
                                toggleExpansion = { expansionHandlerAccounts.toggle(account.id.toString()) },
                                bankIcon = bankIcon,
                                showEquivalentWorth = showEquivalentWorth,
                                flags = flags
                            )
                            if (index != group.value.lastIndex) {
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountListV2(
    scaffoldPadding: PaddingValues = PaddingValues(0.dp),
    accountData: List<FullAccount>,
    grouping: AccountGrouping<*>,
    selectedAccount: Long,
    listState: LazyListState,
    expansionHandlerGroups: ExpansionHandler,
    expansionHandlerAccounts: ExpansionHandler,
    onSelected: (FullAccount) -> Unit = {},
    onGroupSelected: (AccountGroupingKey?) -> Unit = {},
    onEvent: AccountEventHandler,
    bankIcon: (@Composable (Modifier, Long) -> Unit)? = null,
    flags: List<AccountFlag> = emptyList(),
    showPremiumNudge: Boolean = false,
    onUpgrade: () -> Unit = {},
    onDismissPremiumNudge: () -> Unit = {},
    creditCardDetails: Map<Long, CreditCardDetail> = emptyMap(),
    unpaidCcStatements: Map<Long, CreditCardStatement> = emptyMap(),
) {

    val context = LocalContext.current
    val homeCurrency = LocalCurrencyContext.current.homeCurrencyUnit
    val currencyFormatter = LocalCurrencyFormatter.current
    val collapsedGroupIds =
        expansionHandlerGroups.state.collectAsState(initial = null).value ?: return
    val expandedAccountIds =
        expansionHandlerAccounts.state.collectAsState(initial = null).value ?: return

    val activeAccounts = remember(accountData) { accountData.filter { !it.sealed } }
    val sealedAccounts = remember(accountData) { accountData.filter { it.sealed } }
    var showSealedAccounts by rememberSaveable { mutableStateOf(false) }

    val grouped: Map<AccountGroupingKey, List<FullAccount>> =
        activeAccounts.groupBy { grouping.getGroupKey(it) }

    val sortedGroupKeys = remember(activeAccounts, grouping) {
        grouping.sortedGroupKeys(activeAccounts)
    }

    val payLaterAccounts = remember(activeAccounts) {
        activeAccounts.filter {
            !it.excludeFromTotals && (
                it.type.name.contains("PAYLATER", ignoreCase = true) ||
                    it.label.contains("paylater", ignoreCase = true) ||
                    it.label.contains("pay later", ignoreCase = true)
                )
        }
    }
    val payLaterIds = remember(payLaterAccounts) { payLaterAccounts.map { it.id }.toSet() }
    val walletAccounts = remember(activeAccounts, payLaterIds) {
        activeAccounts.filter {
            !it.excludeFromTotals && !it.isPortfolio && it.id !in payLaterIds && (
                it.type.name.contains("WALLET", ignoreCase = true) ||
                    it.label.contains("wallet", ignoreCase = true) ||
                    it.label.contains("pay balance", ignoreCase = true) ||
                    it.label.contains("upi lite", ignoreCase = true)
                )
        }
    }
    val walletIds = remember(walletAccounts) { walletAccounts.map { it.id }.toSet() }

    val bankCashPaise = remember(activeAccounts, payLaterIds, walletIds) {
        activeAccounts
            .filter {
                !it.excludeFromTotals && !it.isPortfolio &&
                    it.type.name != PREDEFINED_NAME_CCARD &&
                    it.id !in payLaterIds && it.id !in walletIds
            }
            .sumOf { it.equivalentEffectiveBalance }
    }
    val walletPaise = remember(walletAccounts) {
        walletAccounts.sumOf { it.equivalentEffectiveBalance }
    }
    val ccDuesPaise = remember(activeAccounts, payLaterIds) {
        activeAccounts
            .filter {
                !it.excludeFromTotals && it.type.name == PREDEFINED_NAME_CCARD &&
                    it.id !in payLaterIds && it.equivalentEffectiveBalance < 0L
            }
            .sumOf { -it.equivalentEffectiveBalance }
    }
    val payLaterDuesPaise = remember(payLaterAccounts) {
        payLaterAccounts
            .filter { it.equivalentEffectiveBalance < 0L }
            .sumOf { -it.equivalentEffectiveBalance }
    }

    val layoutDirection = LocalLayoutDirection.current
    LazyColumnWithScrollbar(
        modifier = Modifier.padding(
            start = scaffoldPadding.calculateStartPadding(layoutDirection),
            end = scaffoldPadding.calculateEndPadding(layoutDirection)
        ),
        state = listState,
        itemsAvailable = activeAccounts.size + grouped.size + 1 + if (showSealedAccounts) sealedAccounts.size else 0,
        testTag = TEST_TAG_ACCOUNTS,
        contentPadding = PaddingValues(
            top = scaffoldPadding.calculateTopPadding(),
            bottom = scaffoldPadding.calculateBottomPadding() + dimensionResource(R.dimen.fab_related_bottom_padding)
        )
    ) {
        if (activeAccounts.isNotEmpty()) {
            item(key = "cash_vs_card_strip") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (walletAccounts.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Bank & Cash",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currencyFormatter.convAmount(bankCashPaise, homeCurrency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2E7D32)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = if (payLaterAccounts.isNotEmpty()) Alignment.CenterHorizontally else Alignment.End
                                ) {
                                    Text(
                                        text = "Credit Card Due",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currencyFormatter.convAmount(ccDuesPaise, homeCurrency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ccDuesPaise > 0L) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (payLaterAccounts.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(
                                            text = "PayLater Due",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = currencyFormatter.convAmount(payLaterDuesPaise, homeCurrency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (payLaterDuesPaise > 0L) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Bank & Cash",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currencyFormatter.convAmount(bankCashPaise, homeCurrency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2E7D32)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "Wallet Balance",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currencyFormatter.convAmount(walletPaise, homeCurrency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF1565C0)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Credit Card Due",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currencyFormatter.convAmount(ccDuesPaise, homeCurrency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ccDuesPaise > 0L) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (payLaterAccounts.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(
                                            text = "PayLater Due",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = currencyFormatter.convAmount(payLaterDuesPaise, homeCurrency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (payLaterDuesPaise > 0L) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showPremiumNudge) {
            item(key = "premium_nudge") {
                PremiumNudgeCard(onUpgrade = onUpgrade, onDismiss = onDismissPremiumNudge)
            }
        }
        sortedGroupKeys.forEachIndexed { index, groupKey ->
            val group = grouped.getValue(groupKey)
            val headerId = groupKey.id.toString()
            val isGroupHidden = collapsedGroupIds.contains(headerId)
            if (grouping != AccountGrouping.NONE) {
                stickyHeader(key = "header_$headerId") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 1.dp
                    ) {
                        HeaderV2(
                            header = groupKey.title(context),
                            currency = groupKey as? CurrencyUnit
                                ?: LocalCurrencyContext.current.homeCurrencyUnit,
                            total = group.filter { !it.excludeFromTotals }.sumOf {
                                if (grouping == AccountGrouping.CURRENCY) it.effectiveBalance else it.equivalentEffectiveBalance
                            },
                            onToggleExpand = { expansionHandlerGroups.toggle(headerId) },
                            onNavigate = if (group.size < 2) null else {
                                { onGroupSelected(groupKey) }
                            },
                            isGrandTotal = false,
                            itemCount = group.size,
                            isExpanded = !isGroupHidden
                        )
                    }
                }
            }
            if (!isGroupHidden || grouping == AccountGrouping.NONE) {
                //if we group by flag we also show the members of a group that is configured as invisible
                (if (grouping == AccountGrouping.FLAG) group else group.filter { it.visible }).forEach { account ->
                    item(key = account.id) {
                        AccountCardV2(
                            account,
                            isSelected = account.id == selectedAccount,
                            isExpanded = expandedAccountIds.contains(account.id.toString()),
                            onSelected = { onSelected(account) },
                            onToggleExpand = { expansionHandlerAccounts.toggle(account.id.toString()) },
                            onEvent = onEvent,
                            flags = flags,
                            bankIcon = bankIcon,
                            creditCardDetail = creditCardDetails[account.id],
                            unpaidStatement = unpaidCcStatements[account.id]
                        )
                    }
                }
            }
        }
        if (grouped.size > 1) {
            val bankCashAccounts = activeAccounts.filter {
                !it.excludeFromTotals && !it.isPortfolio &&
                    it.type.name != PREDEFINED_NAME_CCARD &&
                    it.id !in payLaterIds && it.id !in walletIds
            }
            item {
                HeaderV2(
                    header = "Bank & Cash Total",
                    currency = LocalCurrencyContext.current.homeCurrencyUnit,
                    total = bankCashPaise,
                    onToggleExpand = null,
                    onNavigate = { onGroupSelected(null) },
                    isGrandTotal = true,
                    itemCount = bankCashAccounts.size
                )
            }
        }
        if (sealedAccounts.isNotEmpty()) {
            item(key = "archived_accounts_toggle") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clickable { showSealedAccounts = !showSealedAccounts },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Archived / Closed (${sealedAccounts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showSealedAccounts) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (showSealedAccounts) {
                sealedAccounts.forEach { account ->
                    item(key = "sealed_${account.id}") {
                        AccountCardV2(
                            account,
                            isSelected = account.id == selectedAccount,
                            isExpanded = expandedAccountIds.contains(account.id.toString()),
                            onSelected = { onSelected(account) },
                            onToggleExpand = { expansionHandlerAccounts.toggle(account.id.toString()) },
                            onEvent = onEvent,
                            flags = flags,
                            bankIcon = bankIcon,
                            creditCardDetail = creditCardDetails[account.id],
                            unpaidStatement = unpaidCcStatements[account.id]
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun Header(
    header: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onNavigate: (() -> Unit)? = null,
) {
    HorizontalDivider(
        color = colorResource(id = androidx.appcompat.R.color.material_grey_300),
        thickness = 2.dp
    )
    Row(
        modifier = Modifier
            .clickable(onClick = onNavigate ?: onToggleExpand)
            .semantics(mergeDescendants = true) {}
            .padding(start = dimensionResource(id = R.dimen.drawer_padding)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = header,
            style = MaterialTheme.typography.titleMedium,
            color = colorResource(id = R.color.material_grey)
        )
        val rotationAngle by animateFloatAsState(
            targetValue = if (isExpanded) 0F else 180F
        )
        Icon(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .conditional(onNavigate != null) {
                    clickable(onClick = onToggleExpand)
                }
                .rotate(rotationAngle),
            imageVector = Icons.Default.ExpandLess,
            contentDescription = stringResource(
                id = if (isExpanded) R.string.collapse
                else R.string.expand
            )
        )
    }
}

@Composable
private fun HeaderV2(
    header: String,
    onToggleExpand: (() -> Unit)?,
    onNavigate: (() -> Unit)?,
    total: Long,
    currency: CurrencyUnit,
    isGrandTotal: Boolean,
    itemCount: Int? = null,
    isExpanded: Boolean = true,
) {
    val format = LocalCurrencyFormatter.current

    if (isGrandTotal) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .clickable { onNavigate?.invoke() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = header,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (itemCount != null) "$itemCount accounts combined" else "Total Combined Balance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = format.convAmount(total, currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (onNavigate != null) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = "VIEW ALL",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .clickable {
                    if (onToggleExpand != null) onToggleExpand() else onNavigate?.invoke()
                }
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .semantics(mergeDescendants = true) {}
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = header,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (itemCount != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        text = "$itemCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = format.convAmount(total, currency),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onToggleExpand != null) {
                val rotationAngle by animateFloatAsState(
                    targetValue = if (isExpanded) 0F else 180F
                )
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        Icons.Default.ExpandLess,
                        contentDescription = stringResource(if (isExpanded) R.string.collapse else R.string.expand),
                        modifier = Modifier.rotate(rotationAngle)
                    )
                }
            } else if (onNavigate != null) {
                IconButton(onClick = onNavigate) {
                    Icon(
                        Icons.Filled.ChevronRight,
                        "VIEW ALL"
                    )
                }
            } else {
                Spacer(Modifier.width(16.dp))
            }
        }
    }
}

private fun getHeaderId(
    grouping: AccountGrouping<*>,
    account: FullAccount,
) = when (grouping) {
    AccountGrouping.NONE -> if (account.id > 0) "0" else "1"

    AccountGrouping.TYPE -> account.type.name

    AccountGrouping.CURRENCY ->
        if (account.id == HOME_AGGREGATE_ID) AGGREGATE_HOME_CURRENCY_CODE else account.currency

    AccountGrouping.FLAG -> account.flag.label
}

private fun getHeaderTitle(
    context: Context,
    grouping: AccountGrouping<*>,
    account: FullAccount,
) = when (grouping) {
    AccountGrouping.NONE -> context.getString(
        if (account.id > 0) R.string.pref_manage_accounts_title else R.string.menu_aggregates
    )

    AccountGrouping.TYPE ->
        if (account.isAggregate) context.getString(R.string.menu_aggregates) else
            account.type.title(context)

    AccountGrouping.CURRENCY -> if (account.id == HOME_AGGREGATE_ID)
        context.getString(R.string.menu_aggregates)
    else
        Currency.create(account.currency, context).toString()

    AccountGrouping.FLAG -> account.flag.title(context)
}

@Composable
fun AccountCardV2(
    account: FullAccount,
    isSelected: Boolean = false,
    isExpanded: Boolean = false,
    onSelected: () -> Unit = {},
    onToggleExpand: () -> Unit = {},
    onEvent: AccountEventHandler,
    flags: List<AccountFlag> = emptyList(),
    bankIcon: @Composable ((Modifier, Long) -> Unit)? = null,
    creditCardDetail: CreditCardDetail? = null,
    unpaidStatement: CreditCardStatement? = null,
) {
    val format = LocalCurrencyFormatter.current
    val activatedBackgroundColor = MaterialTheme.colorScheme.secondaryContainer
    val context = LocalContext.current

    // 1. Define IDs for our inline icons
    val lockedId = "locked"
    val excludedId = "excluded"
    val dynamicId = "dynamic"
    val flagId = "flag"

    // 2. Build the AnnotatedString with placeholders
    val annotatedLabel = buildAnnotatedString {
        append(account.label)
        // Add a small space before icons
        if (account.sealed || account.excludeFromTotals || account.dynamic || account.flag.icon != null) {
            append(" ")
        }
        if (account.sealed) appendInlineContent(lockedId, "[locked]")
        if (account.excludeFromTotals) appendInlineContent(excludedId, "[excluded]")
        if (account.dynamic) appendInlineContent(dynamicId, "[dynamic]")
        if (account.flag.icon != null) appendInlineContent(flagId, "[flag]")
    }

    // 3. Map IDs to actual Composable icons
    val inlineContent = mapOf(
        lockedId to InlineTextContent(
            Placeholder(
                16.sp, 16.sp,
                PlaceholderVerticalAlign.Center
            )
        ) {
            Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        excludedId to InlineTextContent(
            Placeholder(
                16.sp, 16.sp,
                PlaceholderVerticalAlign.Center
            )
        ) {
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            Icon(
                imageVector = Icons.Filled.Functions,
                contentDescription = null,
                tint = color,
                modifier = Modifier.drawBehind {
                    drawLine(
                        color,
                        Offset(size.width * 0.2f, size.height / 2),
                        Offset(size.width * 0.8f, size.height / 2),
                        3f
                    )
                }
            )
        },
        dynamicId to InlineTextContent(
            Placeholder(
                16.sp, 16.sp,
                PlaceholderVerticalAlign.Center
            )
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ShowChart,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        flagId to InlineTextContent(
            Placeholder(
                16.sp, 16.sp,
                PlaceholderVerticalAlign.Center
            )
        ) {
            account.flag.icon?.let { icon ->
                org.totschnig.myexpenses.compose.Icon(
                    icon = icon,
                    size = 12.sp,
                    modifier = Modifier.semantics {
                        contentDescription = account.flag.title(context)
                    }
                )
            }
        }
    )

    val homeCurrency = LocalCurrencyContext.current.homeCurrencyUnit
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                isExpanded -> MaterialTheme.colorScheme.surfaceContainerHigh
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(end = 4.dp, start = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountIndicator(account = account, bankIcon = bankIcon)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp)
                ) {
                    // 4. Use the inlineContent property of the Text composable
                    Text(
                        text = annotatedLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        inlineContent = inlineContent
                    )

                    if (!account.description.isNullOrBlank()) {
                        Text(
                            text = account.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val isCcard = account.type.name == PREDEFINED_NAME_CCARD
                    if (isCcard) {
                        val limit = creditCardDetail?.creditLimit ?: 0L
                        val usedPaise = (-account.effectiveBalance).coerceAtLeast(0L)
                        if (unpaidStatement != null) {
                            Text(
                                text = "Bill Due ${formatShortDate(unpaidStatement.dueDate)} • ${formatCommitmentAmount(unpaidStatement.totalDueAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFC62828)
                            )
                        }
                        if (limit > 0L) {
                            val pct = ((usedPaise.toDouble() / limit.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (usedPaise.toFloat() / limit.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .padding(end = 12.dp),
                                color = if (pct >= 75) Color(0xFFC62828) else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "$pct% of ${format.convAmount(limit, account.currencyUnit)} limit",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if ((account.criterion ?: 0L) > 0L) {
                        val goal = account.criterion!!
                        val saved = account.effectiveBalance.coerceAtLeast(0L)
                        val pct = ((saved.toDouble() / goal.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (saved.toFloat() / goal.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .padding(end = 12.dp),
                            color = Color(0xFF2E7D32)
                        )
                        Text(
                            text = "Goal: ${format.convAmount(saved, account.currencyUnit)} / ${format.convAmount(goal, account.currencyUnit)} ($pct%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val isFx = account.currency != homeCurrency.code

                if (isFx) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = format.convAmount(
                                account.equivalentEffectiveBalance,
                                homeCurrency
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = format.convAmount(
                                account.effectiveBalance,
                                account.currencyUnit
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = format.convAmount(account.effectiveBalance, account.currencyUnit),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                OverFlowMenu(
                    menu = accountMenu(
                        context = context,
                        homeCurrency = homeCurrency,
                        account = account,
                        onEvent = onEvent,
                        flags = flags
                    )
                )

                IconButton(onClick = onSelected) {
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = stringResource(R.string.import_select_transactions)
                    )
                }
            }
            AnimatedVisibility(visible = isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val x = 27.dp.toPx() // Align with center of AccountIndicator
                            drawLine(
                                color = outlineColor,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height - 12.dp.toPx()),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                        .padding(start = 44.dp, end = 4.dp, bottom = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (account.isPortfolio) {
                            PortfolioInventory(account, onAccountEvent = onEvent)
                        } else {
                            AccountSummaryV2(account = account, onDisplayBalanceTypeChange = null)
                        }
                    }

                    OverFlowMenu(
                        menu = accountMenu(
                            context = context,
                            homeCurrency = homeCurrency,
                            account = account,
                            onEvent = onEvent,
                            flags = flags
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun PortfolioInventory(
    portfolio: FullAccount,
    onAccountEvent: AccountEventHandler,
) {
    val fXFormat = remember { DecimalFormat("#.############") }
    val sortedChildren = remember(portfolio.children) {
        portfolio.children.sortedWith(
            compareBy<FullAccount> { it.isPortfolioCash }.thenBy { it.label }
        )
    }
    sortedChildren.forEach { asset ->
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = asset.label,
                modifier = Modifier.weight(1f)
            )

            val isAsset = asset.currencyUnit != portfolio.currencyUnit
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .conditional(isAsset) {
                        clickable {
                            onAccountEvent(
                                AccountEvent.ViewPriceHistory(
                                    asset.currencyUnit.code
                                ),
                                portfolio
                            )
                        }
                    }
            ) {
                // Corrected Valuation in Portfolio Currency
                AmountText(
                    amount = asset.equivalentCurrentBalance,
                    currency = portfolio.currencyUnit,
                )
                // Quantity in Asset Units
                if (isAsset) {

                    asset.latestExchangeRate?.let { (_, rate) ->
                        val realRate = calculateRealExchangeRate(
                            rate,
                            asset.currencyUnit,
                            portfolio.currencyUnit
                        )
                        val priceFormatted = fXFormat.format(realRate)
                        val quantityFormatted = LocalCurrencyFormatter.current.convAmount(
                            asset.currentBalance,
                            asset.currencyUnit
                        ) {
                            it.decimalFormatSymbols = it.decimalFormatSymbols.apply {
                                currencySymbol = ""
                            }
                        }

                        val priceMarker = "[[PRICE]]"
                        val localizedLayout = stringResource(
                            R.string.asset_quantity_at_price,
                            quantityFormatted,
                            priceMarker
                        )

                        val annotatedString = buildAnnotatedString {
                            val priceIndex = localizedLayout.indexOf(priceMarker)
                            if (priceIndex != -1) {
                                append(localizedLayout.substring(0, priceIndex))
                                withStyle(
                                    style = SpanStyle(
                                        textDecoration = TextDecoration.Underline,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    append(priceFormatted)
                                }
                                append(localizedLayout.substring(priceIndex + priceMarker.length))
                            } else {
                                append(localizedLayout)
                            }
                        }

                        Text(
                            text = annotatedString,
                            style = MaterialTheme.typography.labelSmall
                        )

                    }
                }
            }
        }
    }

    SumRowV2(
        label = R.string.total_value,
        amount = portfolio.effectiveBalance,
        currency = portfolio.currencyUnit,
        highlight = true,
        modifier = Modifier.drawSumLine()
    )
}

@Composable
fun AccountIndicator(
    account: FullAccount,
    bankIcon: @Composable ((Modifier, Long) -> Unit)? = null,
    reducedSizeIfPossible: Boolean = false,
) {
    val size = if (reducedSizeIfPossible) 28.dp else 36.dp
    val color = Color(account.color(resources = LocalResources.current))

    val modifier = Modifier
        .padding(end = 8.dp)
        .size(size)

    account.progress?.let { (sign, progress) ->
        DonutInABox(
            modifier = modifier,
            progress = progress,
            fontSize = 10.sp,
            color = color,
            excessColor = LocalColors.current.amountColor(
                sign
            )
        )
    } ?: run {
        if (account.bankId == null || bankIcon == null) {
            Box(
                modifier = modifier
                    .background(color.copy(alpha = 0.15f), shape = CircleShape)
                    .border(1.dp, color.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (account.isAggregate) {
                    Text(
                        fontSize = if (reducedSizeIfPossible) 11.sp else 14.sp,
                        text = SIGMA,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = getAccountTypeIcon(account.type.name, account.type.isAsset),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(if (reducedSizeIfPossible) 16.dp else 20.dp)
                    )
                }
            }
        } else bankIcon.invoke(modifier, account.bankId)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountCard(
    account: FullAccount,
    isCollapsed: Boolean = false,
    isSelected: Boolean = false,
    showEquivalentWorth: Boolean = false,
    onSelected: () -> Unit = {},
    onEdit: (FullAccount) -> Unit = {},
    onDelete: (FullAccount) -> Unit = {},
    onSetFlag: (Long, Long) -> Unit = { _, _ -> },
    onToggleSealed: (FullAccount) -> Unit = {},
    onToggleExcludeFromTotals: (FullAccount) -> Unit = {},
    onToggleDynamicExchangeRate: ((FullAccount) -> Unit)? = null,
    flags: List<AccountFlag> = emptyList(),
    toggleExpansion: () -> Unit = { },
    bankIcon: @Composable ((Modifier, Long) -> Unit)? = null,
) {
    val format = LocalCurrencyFormatter.current
    val showMenu = rememberSaveable { mutableStateOf(false) }
    val activatedBackgroundColor = MaterialTheme.colorScheme.secondaryContainer
    val homeCurrency = LocalCurrencyContext.current.homeCurrencyUnit
    val showEquivalent = (showEquivalentWorth) || account.isHomeAggregate
    val currency = if (showEquivalent) homeCurrency else account.currencyUnit
    val currentBalance = format.convAmount(
        if (showEquivalent) account.equivalentCurrentBalance else account.currentBalance,
        currency
    )

    Column(
        modifier = Modifier
            .conditional(isSelected) {
                background(activatedBackgroundColor)
            }
            .combinedClickable(
                onClick = { onSelected() },
                onLongClick = { showMenu.value = true }
            )
            .padding(start = dimensionResource(id = R.dimen.drawer_padding))

    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccountIndicator(
                account = account,
                bankIcon = bankIcon
            )

            if (account.sealed) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    modifier = Modifier.padding(end = 4.dp),
                    contentDescription = stringResource(
                        id = R.string.content_description_closed
                    )
                )
            }
            if (account.excludeFromTotals) {
                val contentColor = LocalContentColor.current
                Icon(
                    modifier = Modifier.drawBehind {
                        drawLine(
                            contentColor,
                            Offset(size.width / 5, size.height / 2),
                            Offset(size.width / 5 * 4, size.height / 2),
                            5f
                        )
                    },
                    imageVector = Icons.Filled.Functions,
                    contentDescription = stringResource(
                        id = R.string.menu_exclude_from_totals
                    )
                )
            }
            if (onToggleDynamicExchangeRate != null && account.dynamic) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                    contentDescription = stringResource(
                        id = R.string.menu_exclude_from_totals
                    )
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = account.label,
                        maxLines = if (isCollapsed) 1 else Int.MAX_VALUE,
                        overflow = if (isCollapsed) TextOverflow.Ellipsis else TextOverflow.Clip
                    )
                    if (account.flag.icon != null) {
                        val contentDescription = account.flag.title(LocalContext.current)
                        org.totschnig.myexpenses.compose.Icon(
                            icon = account.flag.icon,
                            size = 12.sp,
                            modifier = Modifier.semantics {
                                this.contentDescription = contentDescription
                            }
                        )
                    }
                }
                AnimatedVisibility(visible = isCollapsed) {
                    Text(text = currentBalance)
                }
            }

            ExpansionHandle(
                isExpanded = !isCollapsed,
                contentDescription = account.label,
                toggle = toggleExpansion
            )

            HierarchicalMenu(
                showMenu, accountMenu(
                    context = LocalContext.current,
                    homeCurrency = homeCurrency,
                    account = account,
                    onEvent = object : AccountEventHandler {
                        override fun invoke(event: AccountEvent, account: FullAccount) {
                            when (event) {
                                is AccountEvent.Delete -> onDelete(account)

                                is AccountEvent.Edit -> onEdit(account)

                                is AccountEvent.SetFlag -> onSetFlag(account.id, event.flagId)

                                is AccountEvent.ToggleDynamicExchangeRate ->
                                    onToggleDynamicExchangeRate?.invoke(account)

                                is AccountEvent.ToggleExcludeFromTotals ->
                                    onToggleExcludeFromTotals(account)

                                is AccountEvent.ToggleSealed -> onToggleSealed(account)

                                is AccountEvent.ViewPriceHistory -> {}
                            }
                        }
                    },
                    flags = flags
                )
            )
        }

        val visibleState = remember { MutableTransitionState(!isCollapsed) }
        visibleState.targetState = !isCollapsed

        val accountCurrencyIsolated = isolateText(account.currencyUnit.symbol)
        val homeCurrencyIsolated = isolateText(homeCurrency.symbol)

        AnimatedVisibility(visibleState) {
            Column(modifier = Modifier.padding(end = 16.dp)) {

                account.description?.let { Text(it) }
                val isFx = account.currency != homeCurrency.code

                val fXFormat = remember { DecimalFormat("#.############") }
                SumRow(
                    if (showEquivalent) R.string.initial_value else R.string.opening_balance,
                    format.convAmount(
                        if (showEquivalent) account.equivalentOpeningBalance else account.openingBalance,
                        currency
                    )
                )
                if (showEquivalent && isFx && account.equivalentOpeningBalance != 0L && account.initialExchangeRate != null) {
                    val realRate = calculateRealExchangeRate(
                        account.initialExchangeRate,
                        account.currencyUnit,
                        homeCurrency
                    )
                    Text("1 $accountCurrencyIsolated = ${fXFormat.format(realRate)} $homeCurrencyIsolated")
                }
                val displayIncome =
                    if (showEquivalent) account.equivalentSumIncome else account.sumIncome
                if (displayIncome != 0L) {
                    SumRow(
                        R.string.sum_income,
                        format.convAmount(displayIncome, currency)
                    )
                }
                val displayExpense =
                    if (showEquivalent) account.equivalentSumExpense else account.sumExpense
                if (displayExpense != 0L) {
                    SumRow(
                        R.string.sum_expenses,
                        format.convAmount(displayExpense, currency)
                    )
                }

                val displayTransfer =
                    if (showEquivalent) account.equivalentSumTransfer else account.sumTransfer

                if (displayTransfer != 0L) {
                    SumRow(
                        R.string.sum_transfer,
                        format.convAmount(displayTransfer, currency)
                    )
                }

                (if (showEquivalent) account.equivalentTotal else account.total)?.let {
                    SumRow(
                        if (showEquivalent) R.string.total_value else R.string.menu_aggregates,
                        format.convAmount(it, currency),
                        Modifier.drawSumLine()
                    )
                }

                SumRow(
                    if (showEquivalent) R.string.current_value else R.string.current_balance,
                    currentBalance,
                    Modifier.conditional(account.total == null) {
                        drawSumLine()
                    }
                )

                if (showEquivalent && (account.equivalentTotal != 0L || account.equivalentCurrentBalance != 0L)) {

                    account.latestExchangeRate?.let { (date, rate) ->
                        val dateFormatted =
                            LocalDateFormatter.current.format(
                                date
                            )
                        val realRate =
                            calculateRealExchangeRate(rate, account.currencyUnit, homeCurrency)
                        Text(
                            "1 $accountCurrencyIsolated = ${fXFormat.format(realRate)} $homeCurrencyIsolated ($dateFormatted)"
                        )
                    }
                }

                account.criterion?.takeIf { !showEquivalent }?.let {
                    SumRow(
                        if (it > 0) R.string.saving_goal else R.string.credit_limit,
                        format.convAmount(it, account.currencyUnit)
                    )
                }

                // Cleared and reconciled totals suppressed (Western check reconciliation hold concept not used in Indian banking)
            }
        }
    }
}


@Composable
fun PeriodFilterChips(
    selectedPeriod: BalancePeriod,
    onPeriodSelected: (BalancePeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BalancePeriod.values().forEach { period ->
            val isSelected = period == selectedPeriod
            FilterChip(
                selected = isSelected,
                onClick = { onPeriodSelected(period) },
                label = {
                    Text(
                        text = stringResource(period.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    }
}

@Composable
fun AccountSummaryV2(
    account: BaseAccount,
    onDisplayBalanceTypeChange: ((BalanceType) -> Unit)? = null,
    onAccountEvent: AccountEventHandler? = null,
    periodSummary: PeriodBalanceSummary? = null,
    selectedPeriod: BalancePeriod = BalancePeriod.THIS_MONTH,
    onPeriodSelected: ((BalancePeriod) -> Unit)? = null,
) {
    when (account) {
        is FullAccount -> if (account.isPortfolio)
            PortfolioInventory(account, onAccountEvent ?: AccountEventHandler { _, _ -> })
        else
            AccountSummaryV2(
                account = account,
                onDisplayBalanceTypeChange = onDisplayBalanceTypeChange,
                periodSummary = periodSummary,
                selectedPeriod = selectedPeriod,
                onPeriodSelected = onPeriodSelected
            )

        is AggregateAccount -> AccountSummaryV2(
            account = account,
            onDisplayBalanceTypeChange = onDisplayBalanceTypeChange,
            periodSummary = periodSummary,
            selectedPeriod = selectedPeriod,
            onPeriodSelected = onPeriodSelected
        )
    }
}


@Composable
fun AccountSummaryV2(
    account: FullAccount,
    onDisplayBalanceTypeChange: ((BalanceType) -> Unit)? = null,
    periodSummary: PeriodBalanceSummary? = null,
    selectedPeriod: BalancePeriod = BalancePeriod.THIS_MONTH,
    onPeriodSelected: ((BalancePeriod) -> Unit)? = null,
) {
    val homeCurrency = LocalCurrencyContext.current.homeCurrencyUnit
    val isFx = account.currency != homeCurrency.code
    val showEquivalentValues = isFx && (account.dynamic || account.hasInitialExchangeRate)
    val balanceType = account.validatedBalanceType
    val hasMultipleBalanceTypeOptions =
        account.total != null || account.criterion != null

    if (onPeriodSelected != null) {
        PeriodFilterChips(
            selectedPeriod = selectedPeriod,
            onPeriodSelected = onPeriodSelected,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }

    if (periodSummary != null) {
        SumRowV2(
            label = periodSummary.startLabel,
            amount = periodSummary.openingBalance,
            currency = account.currencyUnit,
            formattedEquivalentAmount = if (showEquivalentValues && periodSummary.openingBalance != 0L) {
                (periodSummary.openingBalance * (account.latestExchangeRate?.second ?: 1.0)).roundToLong()
            } else null
        )

        if (periodSummary.sumIncome != 0L) {
            SumRowV2(
                label = stringResource(R.string.sum_income),
                amount = periodSummary.sumIncome,
                currency = account.currencyUnit,
                formattedEquivalentAmount = if (showEquivalentValues) {
                    (periodSummary.sumIncome * (account.latestExchangeRate?.second ?: 1.0)).roundToLong()
                } else null
            )
        }

        if (periodSummary.sumExpense != 0L) {
            SumRowV2(
                label = stringResource(R.string.sum_expenses),
                amount = periodSummary.sumExpense,
                currency = account.currencyUnit,
                formattedEquivalentAmount = if (showEquivalentValues) {
                    (periodSummary.sumExpense * (account.latestExchangeRate?.second ?: 1.0)).roundToLong()
                } else null
            )
        }

        if (periodSummary.sumTransfer != 0L) {
            SumRowV2(
                label = stringResource(R.string.sum_transfer),
                amount = periodSummary.sumTransfer,
                currency = account.currencyUnit,
                formattedEquivalentAmount = if (showEquivalentValues) {
                    (periodSummary.sumTransfer * (account.latestExchangeRate?.second ?: 1.0)).roundToLong()
                } else null
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        SumRowV2(
            label = periodSummary.endLabel,
            amount = periodSummary.closingBalance,
            currency = account.currencyUnit,
            formattedEquivalentAmount = if (showEquivalentValues) {
                (periodSummary.closingBalance * (account.latestExchangeRate?.second ?: 1.0)).roundToLong()
            } else null,
            highlight = balanceType == BalanceType.CURRENT || !hasMultipleBalanceTypeOptions,
            onClick = if (hasMultipleBalanceTypeOptions) {
                onDisplayBalanceTypeChange?.let { { it(BalanceType.CURRENT) } }
            } else null
        )
    } else {
        if (account.openingBalance != 0L) {
            SumRowV2(
                label = R.string.opening_balance,
                amount = account.openingBalance,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentOpeningBalance.takeIf {
                    isFx && account.hasInitialExchangeRate
                }
            )
        }

        if (account.sumIncome != 0L) {
            SumRowV2(
                label = R.string.sum_income,
                amount = account.sumIncome,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentSumIncome
                    .takeIf { showEquivalentValues }
            )
        }

        if (account.sumExpense != 0L) {
            SumRowV2(
                label = R.string.sum_expenses,
                amount = account.sumExpense,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentSumExpense
                    .takeIf { showEquivalentValues }
            )
        }

        if (account.sumTransfer != 0L) {
            SumRowV2(
                label = R.string.sum_transfer,
                amount = account.sumTransfer,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentSumTransfer
                    .takeIf { showEquivalentValues }
            )
        }

        if (account.total != null) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            SumRowV2(
                label = R.string.menu_aggregates,
                amount = account.total,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentTotal
                    .takeIf { showEquivalentValues },
                highlight = balanceType == BalanceType.TOTAL,
                onClick = onDisplayBalanceTypeChange?.let { { it(BalanceType.TOTAL) } }
            )
        } else {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        SumRowV2(
            label = R.string.current_balance,
            amount = account.currentBalance,
            currency = account.currencyUnit,
            formattedEquivalentAmount = account.equivalentCurrentBalance
                .takeIf { showEquivalentValues },
            highlight = balanceType == BalanceType.CURRENT || !hasMultipleBalanceTypeOptions,
            onClick = if (hasMultipleBalanceTypeOptions) {
                onDisplayBalanceTypeChange?.let { { it(BalanceType.CURRENT) } }
            } else null
        )
    }

    account.total?.takeIf { periodSummary != null }?.let {
        SumRowV2(
            label = R.string.menu_aggregates,
            amount = it,
            currency = account.currencyUnit,
            formattedEquivalentAmount = account.equivalentTotal
                .takeIf { showEquivalentValues },
            highlight = balanceType == BalanceType.TOTAL,
            onClick = onDisplayBalanceTypeChange?.let { { it(BalanceType.TOTAL) } }
        )
    }

    account.criterion?.let { criterion ->
        val delta = account.currentBalance - criterion
        val deltaPercent = delta.toFloat() / criterion

        SumRowV2(
            label = account.deltaLabel,
            amount = delta,
            currency = account.currencyUnit,
            percent = deltaPercent.absoluteValue,
            highlight = balanceType == BalanceType.DELTA,
            onClick = onDisplayBalanceTypeChange?.let { { it(BalanceType.DELTA) } }
        )
        SumRowV2(
            label = if (account.criterion > 0) R.string.saving_goal else R.string.credit_limit,
            amount = account.criterion,
            currency = account.currencyUnit,
        )
    }

    // Cleared and reconciled totals suppressed for Indian banking flow
}

@Composable
fun AccountSummaryV2(
    account: AggregateAccount,
    onDisplayBalanceTypeChange: ((BalanceType) -> Unit)? = null,
    periodSummary: PeriodBalanceSummary? = null,
    selectedPeriod: BalancePeriod = BalancePeriod.THIS_MONTH,
    onPeriodSelected: ((BalancePeriod) -> Unit)? = null,
) {
    val homeCurrency = LocalCurrencyContext.current.homeCurrencyUnit
    val isFx = account.currency != homeCurrency.code
    val balanceType = account.validatedBalanceType

    if (onPeriodSelected != null) {
        PeriodFilterChips(
            selectedPeriod = selectedPeriod,
            onPeriodSelected = onPeriodSelected,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }

    if (periodSummary != null) {
        SumRowV2(
            label = periodSummary.startLabel,
            amount = periodSummary.openingBalance,
            currency = account.currencyUnit,
            formattedEquivalentAmount = periodSummary.openingBalance.takeIf { isFx }
        )

        if (periodSummary.sumIncome != 0L) {
            SumRowV2(
                label = stringResource(R.string.sum_income),
                amount = periodSummary.sumIncome,
                currency = account.currencyUnit,
                formattedEquivalentAmount = periodSummary.sumIncome.takeIf { isFx }
            )
        }

        if (periodSummary.sumExpense != 0L) {
            SumRowV2(
                label = stringResource(R.string.sum_expenses),
                amount = periodSummary.sumExpense,
                currency = account.currencyUnit,
                formattedEquivalentAmount = periodSummary.sumExpense.takeIf { isFx }
            )
        }

        if (periodSummary.sumTransfer != 0L) {
            SumRowV2(
                label = stringResource(R.string.sum_transfer),
                amount = periodSummary.sumTransfer,
                currency = account.currencyUnit,
                formattedEquivalentAmount = periodSummary.sumTransfer.takeIf { isFx }
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        SumRowV2(
            label = periodSummary.endLabel,
            amount = periodSummary.closingBalance,
            currency = account.currencyUnit,
            formattedEquivalentAmount = periodSummary.closingBalance.takeIf { isFx },
            highlight = balanceType == BalanceType.CURRENT,
            onClick = onDisplayBalanceTypeChange?.let { { it(BalanceType.CURRENT) } }
        )
    } else {
        SumRowV2(
            label = R.string.opening_balance,
            amount = account.openingBalance ?: account.equivalentOpeningBalance,
            currency = account.currencyUnit,
            formattedEquivalentAmount = account.equivalentOpeningBalance.takeIf { isFx }
        )

        (account.sumIncome ?: account.equivalentSumIncome).takeIf { it != 0L }?.let {
            SumRowV2(
                label = R.string.sum_income,
                amount = it,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentSumIncome.takeIf { isFx }
            )
        }

        (account.sumExpense ?: account.equivalentSumExpense).takeIf { it != 0L }?.let {
            SumRowV2(
                label = R.string.sum_expenses,
                amount = it,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentSumExpense.takeIf { isFx }
            )
        }

        (account.sumTransfer ?: account.equivalentSumTransfer).takeIf { it != 0L }?.let {
            SumRowV2(
                label = R.string.sum_transfer,
                amount = it,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentSumTransfer.takeIf { isFx }
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        (account.currentBalance ?: account.equivalentCurrentBalance).let {
            SumRowV2(
                label = R.string.current_balance,
                amount = it,
                currency = account.currencyUnit,
                formattedEquivalentAmount = account.equivalentCurrentBalance.takeIf { isFx },
                highlight = balanceType == BalanceType.CURRENT,
                onClick = onDisplayBalanceTypeChange?.let { { it(BalanceType.CURRENT) } }
            )
        }
    }

    if (account.liquidAssets != 0L) {
        SumRowV2(
            label = R.string.liquid_assets,
            amount = account.liquidAssets,
            currency = account.currencyUnit,
            formattedEquivalentAmount = account.liquidAssets.takeIf { isFx }
        )
    }

    if (account.creditLiabilities != 0L) {
        SumRowV2(
            label = R.string.credit_liabilities,
            amount = account.creditLiabilities,
            currency = account.currencyUnit,
            formattedEquivalentAmount = account.creditLiabilities.takeIf { isFx }
        )
    }

    val displayTotal = account.total ?: account.equivalentTotal.takeIf { it != 0L }

    val hasMultipleBalanceTypeOptions = displayTotal != null

    displayTotal?.let {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        SumRowV2(
            label = R.string.menu_aggregates,
            amount = it,
            currency = account.currencyUnit,
            formattedEquivalentAmount = account.equivalentTotal.takeIf { isFx },
            highlight = balanceType == BalanceType.TOTAL,
            onClick = onDisplayBalanceTypeChange?.let { { it(BalanceType.TOTAL) } }
        )
    }

    if (displayTotal == null && periodSummary == null) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}



private fun accountMenu(
    context: Context,
    homeCurrency: CurrencyUnit,
    account: FullAccount,
    onEvent: AccountEventHandler,
    flags: List<AccountFlag>,
) = buildList {
    if (account.id > 0) {
        if (!account.sealed) {
            add(edit(TEST_TAG_EDIT_ACCOUNT) { onEvent(AccountEvent.Edit, account) })
        }
        add(delete(TEST_TAG_DELETE_ACCOUNT) { onEvent(AccountEvent.Delete, account) })
        add(
            SubMenuEntry(
                label = R.string.menu_flag,
                subMenu = flags.filter { it.id != DEFAULT_FLAG_ID }.map {
                    val isChecked = account.flag.id == it.id
                    CheckableMenuEntry(
                        label = UiText.StringValue(
                            it.title(context)
                        ),
                        isChecked = isChecked,
                        command = "SET_FLAG",
                        isRadio = true
                    ) {
                        onEvent(
                            AccountEvent.SetFlag(if (isChecked) DEFAULT_FLAG_ID else it.id),
                            account
                        )
                    }
                },
                icon = Icons.Filled.Flag
            )
        )
        add(
            toggle("ACCOUNT", account.sealed) {
                onEvent(AccountEvent.ToggleSealed, account)
            }
        )
        add(
            CheckableMenuEntry(
                label = R.string.menu_exclude_from_totals,
                isChecked = account.excludeFromTotals,
                command = "EXCLUDE_FROM_TOTALS_COMMAND"
            ) {
                onEvent(AccountEvent.ToggleExcludeFromTotals, account)
            })
        if (account.currency != homeCurrency.code) {
            add(
                CheckableMenuEntry(
                    label = R.string.dynamic_exchange_rate,
                    isChecked = account.dynamic,
                    command = "DYNAMIC_EXCHANGE_RATE"
                ) {
                    onEvent(AccountEvent.ToggleDynamicExchangeRate, account)
                })
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SumRow(label: Int, formattedAmount: String, modifier: Modifier = Modifier) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            stringResource(label),
            Modifier
                .weight(1f)
                .basicMarquee(iterations = 1),
            maxLines = 1
        )
        Text(formattedAmount, modifier)
    }
}

@Composable
fun SumRowV2(
    label: String,
    amount: Long,
    currency: CurrencyUnit,
    modifier: Modifier = Modifier,
    formattedEquivalentAmount: Long? = null,
    percent: Float? = null,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal
    val auxiliaryTextStyle = MaterialTheme.typography.labelSmall
    val contentColor = if (highlight) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .optional(onClick) { clickable(onClick = it) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onClick != null) {
            RadioButton(
                modifier = Modifier.padding(end = 6.dp),
                selected = highlight,
                onClick = null // handled by Surface
            )
        }
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            fontWeight = fontWeight,
            color = contentColor,
        )
        Column(modifier, horizontalAlignment = Alignment.End) {
            AmountText(
                amount,
                currency,
                fontWeight = fontWeight,
                color = contentColor
            )
            formattedEquivalentAmount?.let {
                AmountText(
                    it,
                    LocalCurrencyContext.current.homeCurrencyUnit,
                    fontSize = auxiliaryTextStyle.fontSize,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            percent?.let { Percent(it, style = auxiliaryTextStyle) }
        }
    }
}

@Composable
fun SumRowV2(
    label: Int,
    amount: Long,
    currency: CurrencyUnit,
    modifier: Modifier = Modifier,
    formattedEquivalentAmount: Long? = null,
    percent: Float? = null,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
) = SumRowV2(
    label = stringResource(label),
    amount = amount,
    currency = currency,
    modifier = modifier,
    formattedEquivalentAmount = formattedEquivalentAmount,
    percent = percent,
    highlight = highlight,
    onClick = onClick
)

@Composable
fun Modifier.drawSumLine(): Modifier {
    val borderColor = MaterialTheme.colorScheme.onSurface
    return drawBehind {
        val strokeWidth = 2 * density
        drawLine(
            borderColor,
            Offset(0f, 0f),
            Offset(size.width, 0f),
            strokeWidth
        )
    }
}

@Preview
@Composable
private fun AccountPreview() {
    AccountCard(
        account = FullAccount(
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
        ),
    )
}

@Preview
@Composable
private fun AccountPreview2() {
    AccountCardV2(
        isExpanded = true,
        account = FullAccount(
            id = 1,
            label = "Account witht long name and description",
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
        ),
        onEvent = object : AccountEventHandler {
            override fun invoke(
                event: AccountEvent,
                account: FullAccount,
            ) {
            }
        }
    )
}

@Preview
@Composable
private fun PortfolioPreview() {
    AccountCardV2(
        isExpanded = true,
        account = FullAccount(
            portfolioRole = PORTFOLIO_CONTAINER,
            id = 1,
            label = "My Portfolio",
            currencyUnit = CurrencyUnit.DebugInstance,
            color = android.graphics.Color.RED,
            openingBalance = 0,
            currentBalance = 1000,
            sumIncome = 2000,
            sumExpense = 1000,
            type = AccountType.CASH,
            criterion = 5000,
            children = listOf(
                FullAccount(
                    id = 2,
                    label = "AAPL",
                    currentBalance = 100000000,
                    equivalentCurrentBalance = 4490,
                    currencyUnit = CurrencyUnit(
                        code = "AAPL", symbol = "AAPL", 8, "Apple"
                    ),
                    type = AccountType.INVESTMENT
                ),
                FullAccount(
                    id = 3,
                    label = "XLJ",
                    currentBalance = 100000000,
                    equivalentCurrentBalance = 4490,
                    currencyUnit = CurrencyUnit(
                        code = "XLJ", symbol = "XLJ", 8, "Apple"
                    ),
                    type = AccountType.INVESTMENT
                )
            )
        ),
        onEvent = object : AccountEventHandler {
            override fun invoke(
                event: AccountEvent,
                account: FullAccount,
            ) {
            }
        }
    )
}

@Preview
@Composable
fun MixedText() {
    val symbol = '﷼'
    Text("1 $symbol = 345 $")
}

@Preview(fontScale = 2f)
@Composable
fun AccountIndicatorPreview() {
    AccountIndicator(
        account = FullAccount(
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
        )
    )
}