package org.totschnig.myexpenses.compose

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.BaseActivity
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.model.Money
import org.totschnig.myexpenses.model.sort.Sort
import org.totschnig.myexpenses.provider.filter.SimpleCriterion
import org.totschnig.myexpenses.viewmodel.data.Budget
import org.totschnig.myexpenses.viewmodel.data.Category
import kotlin.math.roundToInt

val breakPoint = 600.dp

@Composable
fun Budget(
    modifier: Modifier = Modifier,
    category: Category,
    expansionMode: ExpansionMode,
    currency: CurrencyUnit,
    startPadding: Dp = 0.dp,
    parent: Category? = null,
    onBudgetEdit: (category: Category, parent: Category?) -> Unit,
    onShowTransactions: (category: Category) -> Unit,
    hasRolloverNext: Boolean,
    editRollOver: SnapshotStateMap<Long, Long>?,
    narrowScreen: Boolean,
    showChart: Boolean = false,
    currentSort: Sort? = null,
    onChangeSort: ((Sort) -> Unit)? = null,
    allocatedOnly: Boolean = true,
    onToggleAllocatedOnly: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    if (category.level == 0) {
        val doEdit = { onBudgetEdit(category, parent) }
        val doShow = { onShowTransactions(category) }

        LazyColumn(
            modifier = modifier
                .fillMaxWidth()
                .testTag(TEST_TAG_LIST),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (category.children.size != 1) {
                item(key = "summary_card") {
                    BudgetSummaryCard(
                        category = category,
                        currency = currency,
                        onBudgetEdit = doEdit,
                        onShowTransactions = doShow,
                        hasRolloverNext = hasRolloverNext,
                        editRollOver = editRollOver
                    )
                }
            }

            if (currentSort != null && onChangeSort != null) {
                item(key = "sort_bar") {
                    BudgetSortBar(
                        currentSort = currentSort,
                        onChangeSort = onChangeSort,
                        allocatedOnly = allocatedOnly,
                        onToggleAllocatedOnly = onToggleAllocatedOnly
                    )
                }
            }

            items(
                items = category.children,
                key = { it.id }
            ) { model ->
                val effectiveModel = if (
                    category.children.size == 1 &&
                    model.budget.budget == 0L &&
                    model.budget.rollOverPrevious == 0L &&
                    category.budget.totalAllocated > 0L
                ) {
                    model.copy(budget = category.budget)
                } else model
                val editTarget = if (effectiveModel !== model) category else model
                val editParent = if (effectiveModel !== model) null else category
                BudgetCategoryCard(
                    modifier = Modifier.testTag(TEST_TAG_ROW),
                    category = effectiveModel,
                    parent = editParent,
                    expansionMode = expansionMode,
                    currency = currency,
                    onBudgetEdit = { _, _ -> onBudgetEdit(editTarget, editParent) },
                    onShowTransactions = onShowTransactions,
                    hasRolloverNext = hasRolloverNext,
                    editRollOver = editRollOver
                )
            }
        }
    }
}

@Composable
private fun BudgetSortBar(
    currentSort: Sort,
    onChangeSort: (Sort) -> Unit,
    allocatedOnly: Boolean = true,
    onToggleAllocatedOnly: (() -> Unit)? = null,
) {
    val sortOptions = listOf(
        Sort.LABEL to R.string.label,
        Sort.ALLOCATED to R.string.budget_table_header_allocated,
        Sort.SPENT to R.string.budget_table_header_spent,
        Sort.AVAILABLE to R.string.available
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onToggleAllocatedOnly != null) {
            FilterChip(
                selected = allocatedOnly,
                onClick = onToggleAllocatedOnly,
                label = { Text("Active only") }
            )
        }
        sortOptions.forEach { (sortOption, labelRes) ->
            val selected = currentSort == sortOption
            FilterChip(
                selected = selected,
                onClick = { onChangeSort(sortOption) },
                label = { Text(stringResource(labelRes)) },
                trailingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = if (sortOption.isDescending) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else null
            )
        }
    }
}

@Composable
private fun BudgetSummaryCard(
    category: Category,
    currency: CurrencyUnit,
    onBudgetEdit: () -> Unit,
    onShowTransactions: () -> Unit,
    hasRolloverNext: Boolean,
    editRollOver: SnapshotStateMap<Long, Long>?,
) {
    val rollOverFromChildren = category.aggregateRollOverPrevious()
    val totalBudget = category.budget.budget + category.budget.rollOverPrevious + rollOverFromChildren
    val aggregateSum = category.aggregateSum
    val remainder = totalBudget + aggregateSum
    val spentPositive = -aggregateSum
    val ratio = if (totalBudget > 0L) spentPositive.toFloat() / totalBudget.toFloat() else if (spentPositive > 0L) 1f else 0f
    val clampedProgress = ratio.coerceIn(0f, 1f)
    val isOverBudget = totalBudget > 0L && spentPositive > totalBudget
    val progressColor = when {
        isOverBudget -> MaterialTheme.colorScheme.error
        ratio >= 0.75f -> Color(0xFFED6C02)
        else -> Color(0xFF2E7D32)
    }
    val pct = (ratio * 100f).roundToInt()

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TEST_TAG_HEADER),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(id = R.string.menu_aggregates),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onShowTransactions,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = stringResource(R.string.budget_table_header_spent),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onBudgetEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.menu_edit),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { clampedProgress },
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = progressColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Text(
                    text = if (isOverBudget) "${pct}% Over" else "${pct}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = progressColor
                )
            }

            BudgetThreeStatsRow(
                budgeted = totalBudget,
                spent = aggregateSum,
                remainder = remainder,
                currency = currency,
                onBudgetEdit = onBudgetEdit,
                onShowTransactions = onShowTransactions
            )

            val allocation = if (category.children.isEmpty()) totalBudget else category.children.sumOf { it.budget.budget }
            if (allocation != category.budget.totalAllocated && allocation != 0L) {
                val isError = allocation > category.budget.totalAllocated
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.budget_table_header_allocated),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        modifier = Modifier.testTag(TEST_TAG_BUDGET_ALLOCATION),
                        amount = allocation,
                        currency = currency,
                        color = if (isError) colorResource(id = R.color.colorErrorDialog) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (category.budget.rollOverPrevious != 0L || rollOverFromChildren != 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.budget_table_header_rollover),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ColoredAmountText(
                        amount = category.budget.rollOverPrevious + rollOverFromChildren,
                        currency = currency,
                        prefix = if (category.budget.rollOverPrevious > 0) "+" else ""
                    )
                }
            }

            if (hasRolloverNext || editRollOver != null) {
                RolloverSection(
                    category = category,
                    currency = currency,
                    remainder = remainder,
                    editRollOver = editRollOver
                )
            }
        }
    }
}

@Composable
private fun BudgetCategoryCard(
    modifier: Modifier = Modifier,
    category: Category,
    parent: Category?,
    expansionMode: ExpansionMode,
    currency: CurrencyUnit,
    onBudgetEdit: (category: Category, parent: Category?) -> Unit,
    onShowTransactions: (category: Category) -> Unit,
    hasRolloverNext: Boolean,
    editRollOver: SnapshotStateMap<Long, Long>?,
) {
    val doEdit = { onBudgetEdit(category, parent) }
    val doShow = { onShowTransactions(category) }
    val rollOverFromChildren = category.aggregateRollOverPrevious()
    val totalBudget = category.budget.budget + category.budget.rollOverPrevious + rollOverFromChildren
    val aggregateSum = category.aggregateSum
    val remainder = totalBudget + aggregateSum
    val spentPositive = -aggregateSum
    val ratio = if (totalBudget > 0L) spentPositive.toFloat() / totalBudget.toFloat() else if (spentPositive > 0L) 1f else 0f
    val clampedProgress = ratio.coerceIn(0f, 1f)
    val isOverBudget = totalBudget > 0L && spentPositive > totalBudget
    val progressColor = when {
        isOverBudget -> MaterialTheme.colorScheme.error
        ratio >= 0.75f -> Color(0xFFED6C02)
        else -> Color(0xFF2E7D32)
    }
    val pct = (ratio * 100f).roundToInt()
    val isExpanded = expansionMode.isExpanded(category.id)

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .conditional(category.children.isNotEmpty()) {
                            clickable { expansionMode.toggle(category = category) }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (category.children.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = stringResource(
                                id = if (isExpanded) R.string.collapse else R.string.expand
                            ),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = doShow,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = stringResource(R.string.budget_table_header_spent),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = doEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.menu_edit),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (totalBudget > 0L || spentPositive > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { clampedProgress },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = progressColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = if (isOverBudget) "${pct}% Over" else "${pct}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = progressColor
                    )
                }
            }

            BudgetThreeStatsRow(
                budgeted = totalBudget,
                spent = aggregateSum,
                remainder = remainder,
                currency = currency,
                onBudgetEdit = doEdit,
                onShowTransactions = doShow
            )

            if (hasRolloverNext || editRollOver != null) {
                RolloverSection(
                    category = category,
                    currency = currency,
                    remainder = remainder,
                    editRollOver = editRollOver
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    category.children.forEach { child ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        SubCategoryRow(
                            category = child,
                            parent = category,
                            expansionMode = expansionMode,
                            currency = currency,
                            indentLevel = 1,
                            onBudgetEdit = onBudgetEdit,
                            onShowTransactions = onShowTransactions,
                            hasRolloverNext = hasRolloverNext,
                            editRollOver = editRollOver
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubCategoryRow(
    category: Category,
    parent: Category?,
    expansionMode: ExpansionMode,
    currency: CurrencyUnit,
    indentLevel: Int,
    onBudgetEdit: (category: Category, parent: Category?) -> Unit,
    onShowTransactions: (category: Category) -> Unit,
    hasRolloverNext: Boolean,
    editRollOver: SnapshotStateMap<Long, Long>?,
) {
    val doEdit = { onBudgetEdit(category, parent) }
    val doShow = { onShowTransactions(category) }
    val rollOverFromChildren = category.aggregateRollOverPrevious()
    val totalBudget = category.budget.budget + category.budget.rollOverPrevious + rollOverFromChildren
    val aggregateSum = category.aggregateSum
    val remainder = totalBudget + aggregateSum
    val spentPositive = -aggregateSum
    val hasSubBudget = totalBudget > 0L
    val parentSpentPositive = (-(parent?.aggregateSum ?: 0L)).coerceAtLeast(1L)
    val ratio = if (hasSubBudget) {
        spentPositive.toFloat() / totalBudget.toFloat()
    } else {
        spentPositive.toFloat() / parentSpentPositive.toFloat()
    }
    val animatedProgress by animateFloatAsState(targetValue = ratio.coerceIn(0f, 1f), label = "subCatProgress")
    val isOverBudget = hasSubBudget && spentPositive > totalBudget
    val progressColor = when {
        !hasSubBudget -> MaterialTheme.colorScheme.primary
        isOverBudget -> MaterialTheme.colorScheme.error
        ratio >= 0.75f -> Color(0xFFED6C02)
        else -> Color(0xFF2E7D32)
    }
    val pct = (ratio * 100f).roundToInt()
    val isExpanded = expansionMode.isExpanded(category.id)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (category.children.isNotEmpty()) {
                    expansionMode.toggle(category = category)
                } else {
                    doShow()
                }
            }
            .padding(start = (indentLevel * 8).dp, top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (category.children.isNotEmpty()) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AmountText(
                    amount = aggregateSum,
                    currency = currency,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = doShow)
                )
                if (hasSubBudget) {
                    Text(
                        text = "/",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amount = totalBudget,
                        currency = currency,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = doEdit)
                    )
                } else if (spentPositive > 0L) {
                    Text(
                        text = "(${pct}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = doEdit,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.menu_edit),
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (hasSubBudget || spentPositive > 0L) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = progressColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
        }

        if (hasRolloverNext || editRollOver != null) {
            RolloverSection(
                category = category,
                currency = currency,
                remainder = remainder,
                editRollOver = editRollOver
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                category.children.forEach { grandChild ->
                    SubCategoryRow(
                        category = grandChild,
                        parent = category,
                        expansionMode = expansionMode,
                        currency = currency,
                        indentLevel = indentLevel + 1,
                        onBudgetEdit = onBudgetEdit,
                        onShowTransactions = onShowTransactions,
                        hasRolloverNext = hasRolloverNext,
                        editRollOver = editRollOver
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetThreeStatsRow(
    budgeted: Long,
    spent: Long,
    remainder: Long,
    currency: CurrencyUnit,
    onBudgetEdit: () -> Unit,
    onShowTransactions: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onBudgetEdit)
        ) {
            Text(
                text = stringResource(R.string.budget_table_header_budgeted),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AmountText(
                modifier = Modifier.testTag(TEST_TAG_BUDGET_BUDGET),
                amount = budgeted,
                currency = currency,
                fontWeight = FontWeight.Medium
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onShowTransactions),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.budget_table_header_spent),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AmountText(
                modifier = Modifier.testTag(TEST_TAG_BUDGET_SPENT),
                amount = spent,
                currency = currency,
                fontWeight = FontWeight.Medium
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = if (remainder >= 0L) stringResource(R.string.available) else "Over",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AmountText(
                amount = remainder,
                currency = currency,
                fontWeight = FontWeight.SemiBold,
                color = if (remainder >= 0L) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun RolloverSection(
    category: Category,
    currency: CurrencyUnit,
    remainder: Long,
    editRollOver: SnapshotStateMap<Long, Long>?,
) {
    val rollOverFromChildren = category.aggregateRollOverNext(editRollOver)
    val rollOver =
        editRollOver?.getOrDefault(category.id, category.budget.rollOverNext)
            ?: category.budget.rollOverNext
    if (editRollOver == null && category.budget.rollOverNext == 0L && rollOverFromChildren == 0L) return

    val rollOverTotal = rollOver + rollOverFromChildren
    val isError = rollOverTotal > remainder && rollOver > 0L
    val isOverFlow = remember { mutableStateOf(false) }
    val errorMessage = when {
        isOverFlow.value -> R.string.number_too_large
        isError -> R.string.rollover_edit_invalid
        else -> null
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.budget_table_header_rollover),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            errorMessage?.let {
                val context = LocalActivity.current as BaseActivity
                val message = stringResource(it)
                Icon(
                    modifier = Modifier.clickable { context.showSnackBar(message) },
                    imageVector = Icons.Default.ErrorOutline,
                    tint = colorResource(id = R.color.colorErrorDialog),
                    contentDescription = null
                )
            }
            if (editRollOver != null) {
                AmountEdit(
                    value = Money(currency, rollOver).amountMajor,
                    onValueChange = { amountValue ->
                        Money.buildWithMajor(currency, amountValue)
                            .onSuccess {
                                editRollOver[category.id] = it.amountMinor
                                isOverFlow.value = false
                            }.onFailure {
                                isOverFlow.value = true
                            }
                    },
                    fractionDigits = currency.fractionDigits,
                    isError = isError
                )
            } else if (category.budget.rollOverNext != 0L) {
                ColoredAmountText(
                    amount = category.budget.rollOverNext,
                    currency = currency,
                    textAlign = TextAlign.End
                )
            }
            if (rollOverFromChildren != 0L) {
                ColoredAmountText(
                    amount = rollOverFromChildren,
                    currency = currency,
                    textAlign = TextAlign.End,
                    prefix = "(",
                    postfix = ")"
                )
            }
        }
    }
}

fun Category.aggregateRollOverPrevious(): Long {
    return children.sumOf {
        it.budget.rollOverPrevious + it.aggregateRollOverPrevious()
    }
}

fun Category.aggregateRollOverNext(rollOverMap: Map<Long, Long>?): Long {
    return children.sumOf {
        (rollOverMap?.getOrDefault(it.id, it.budget.rollOverNext) ?: it.budget.rollOverNext) +
                it.aggregateRollOverNext(rollOverMap)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipGroup(
    modifier: Modifier = Modifier,
    budget: Budget?,
    criteria: List<SimpleCriterion<*>>,
) {
    val context = LocalContext.current
    FlowRow(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ((budget?.let { listOf(stringResource(R.string.account) to it.label(context)) } ?: emptyList()) +
                criteria.map { stringResource(it.displayInfo.title) to it.prettyPrint(context) })
            .forEach { FilterItem(it.first, it.second) }
    }
}

/**
 * Simulate SuggestionChip without clickable
 */
@Composable
fun FilterItem(title: String?, filter: String) {
    Text(
        text = filter,
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "$title: $filter"
            }
            .border(
                SuggestionChipDefaults.suggestionChipBorder(true),
                SuggestionChipDefaults.shape
            )
            .defaultMinSize(minHeight = 32.dp)
            .padding(horizontal = 8.dp)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}
