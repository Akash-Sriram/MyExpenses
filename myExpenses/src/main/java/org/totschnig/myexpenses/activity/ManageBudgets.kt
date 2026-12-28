package org.totschnig.myexpenses.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.compose.AmountText
import org.totschnig.myexpenses.compose.AppTheme
import org.totschnig.myexpenses.compose.ChipGroup
import org.totschnig.myexpenses.injector
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.model.Grouping
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.filter.SimpleCriterion
import org.totschnig.myexpenses.sync.GenericAccountService
import org.totschnig.myexpenses.viewmodel.BudgetListViewModel
import org.totschnig.myexpenses.viewmodel.data.Budget
import org.totschnig.myexpenses.viewmodel.data.getLabelForBudgetType
import kotlin.math.roundToInt

class ManageBudgets : ProtectedFragmentActivity() {

    private val viewModel: BudgetListViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        injector.inject(viewModel)
        setContent {
            AppTheme {
                val (grouping, data) = viewModel.dataGrouped.collectAsStateWithLifecycle().value
                val importInfo = viewModel.importInfo.collectAsStateWithLifecycle().value?.second
                val scope = rememberCoroutineScope()
                val syncAccounts = remember { GenericAccountService.getAccountNames(this@ManageBudgets) }
                var showSyncMenu by remember { mutableStateOf(false) }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.menu_budget),
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.menu_back)
                                    )
                                }
                            },
                            actions = {
                                if (syncAccounts.isNotEmpty()) {
                                    Box {
                                        IconButton(onClick = { showSyncMenu = true }) {
                                            Icon(
                                                imageVector = Icons.Default.Sync,
                                                contentDescription = stringResource(R.string.menu_import)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showSyncMenu,
                                            onDismissRequest = { showSyncMenu = false }
                                        ) {
                                            syncAccounts.forEach { accountName ->
                                                DropdownMenuItem(
                                                    text = { Text(accountName) },
                                                    onClick = {
                                                        showSyncMenu = false
                                                        viewModel.importBudgets(accountName)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    },
                    floatingActionButton = {
                        FloatingActionButton(
                            onClick = {
                                startActivity(Intent(this@ManageBudgets, BudgetEdit::class.java))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.menu_create_budget)
                            )
                        }
                    }
                ) { innerPadding ->
                    if (importInfo != null) {
                        BudgetImportDialog(
                            remotes = importInfo,
                            onDismiss = { viewModel.importDialogDismissed() },
                            onImport = { selected -> viewModel.importBudgetsDo(selected) }
                        )
                    }

                    if (data.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .padding(horizontal = 32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PieChart,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.no_budgets),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Set monthly or category spending limits to track food, bills, and discretionary spend at a glance.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            FilledTonalButton(
                                onClick = {
                                    startActivity(Intent(this@ManageBudgets, BudgetEdit::class.java))
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.menu_create_budget), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 88.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "grouping_bar") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = grouping == BudgetListViewModel.Grouping.Account,
                                        onClick = {
                                            scope.launch {
                                                viewModel.setGrouping(BudgetListViewModel.Grouping.Account)
                                            }
                                        },
                                        label = { Text("By Account") }
                                    )
                                    FilterChip(
                                        selected = grouping == BudgetListViewModel.Grouping.Grouping,
                                        onClick = {
                                            scope.launch {
                                                viewModel.setGrouping(BudgetListViewModel.Grouping.Grouping)
                                            }
                                        },
                                        label = { Text("By Period") }
                                    )
                                }
                            }

                            data.forEach { (header, list) ->
                                item(key = "header_$header") {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                    )
                                }
                                items(
                                    items = list,
                                    key = { it.id }
                                ) { budget ->
                                    val currencyUnit = currencyContext[budget.currency]
                                    val allocated = remember { mutableLongStateOf(0) }
                                    val spent = remember { mutableLongStateOf(0) }
                                    val criteria = remember { mutableStateListOf<SimpleCriterion<*>>() }
                                    LaunchedEffect(budget.id) {
                                        viewModel.budgetAmounts(budget).collect { (s, a) ->
                                            allocated.longValue = a
                                            spent.longValue = s
                                        }
                                    }
                                    LaunchedEffect(budget.id) {
                                        viewModel.budgetCriteria(budget).collect {
                                            criteria.clear()
                                            criteria.addAll(it)
                                        }
                                    }
                                    ModernBudgetCard(
                                        grouping = grouping,
                                        budget = budget,
                                        criteria = criteria,
                                        currencyUnit = currencyUnit,
                                        allocated = allocated.longValue,
                                        spent = spent.longValue,
                                        onClick = {
                                            startActivity(
                                                Intent(
                                                    this@ManageBudgets,
                                                    BudgetActivity::class.java
                                                ).apply {
                                                    putExtra(KEY_ROWID, budget.id)
                                                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                                                }
                                            )
                                        }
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

@Composable
private fun BudgetImportDialog(
    remotes: List<BudgetListViewModel.ImportInfo>,
    onDismiss: () -> Unit,
    onImport: (List<String>) -> Unit,
) {
    val importableBudgets = remotes.filterIsInstance<BudgetListViewModel.Importable>()
    val notImportableBudgets = remotes.filterIsInstance<BudgetListViewModel.NotImportable>()
    val selectedBudgets = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = {
            selectedBudgets.clear()
            onDismiss()
        },
        confirmButton = {
            Button(onClick = {
                if (selectedBudgets.isNotEmpty()) {
                    onImport(selectedBudgets.toList())
                } else {
                    onDismiss()
                }
            }) {
                Text(stringResource(if (selectedBudgets.isNotEmpty()) R.string.menu_import else R.string.menu_close), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            if (selectedBudgets.isNotEmpty()) {
                TextButton(onClick = {
                    selectedBudgets.clear()
                    onDismiss()
                }) {
                    Text(stringResource(android.R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        text = {
            if (remotes.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (importableBudgets.isNotEmpty()) {
                        Text(stringResource(R.string.budget_import_can_be_imported))
                        importableBudgets.forEach { (uuid, budget) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (selectedBudgets.contains(uuid)) {
                                            selectedBudgets.remove(uuid)
                                        } else {
                                            selectedBudgets.add(uuid)
                                        }
                                    }
                            ) {
                                Checkbox(
                                    checked = selectedBudgets.contains(uuid),
                                    onCheckedChange = {
                                        if (it) selectedBudgets.add(uuid)
                                        else selectedBudgets.remove(uuid)
                                    }
                                )
                                Text(budget.title)
                            }
                        }
                    }
                    if (notImportableBudgets.isNotEmpty()) {
                        Text(stringResource(R.string.budget_import_cannot_be_imported))
                        notImportableBudgets.forEach { (uuid, title) ->
                            Text("$title ($uuid)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.budget_import_none_found))
            }
        }
    )
}

@Composable
fun ModernBudgetCard(
    grouping: BudgetListViewModel.Grouping,
    budget: Budget,
    criteria: List<SimpleCriterion<*>>,
    currencyUnit: CurrencyUnit,
    allocated: Long,
    spent: Long,
    onClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val available = allocated + spent
    val spentPositive = -spent
    val ratio = if (allocated > 0L) spentPositive.toFloat() / allocated.toFloat() else if (spentPositive > 0L) 1f else 0f
    val clampedProgress = ratio.coerceIn(0f, 1f)
    val isOverBudget = allocated > 0L && spentPositive > allocated
    val progressColor = when {
        isOverBudget -> MaterialTheme.colorScheme.error
        ratio >= 0.75f -> Color(0xFFED6C02)
        else -> Color(0xFF2E7D32)
    }
    val pct = (ratio * 100f).roundToInt()

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(budget.color))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (grouping == BudgetListViewModel.Grouping.Grouping && budget.grouping != Grouping.NONE)
                            budget.title else budget.titleComplete(context),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = stringResource(budget.grouping.getLabelForBudgetType()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (criteria.isNotEmpty() || grouping != BudgetListViewModel.Grouping.Account) {
                ChipGroup(
                    budget = budget.takeIf { grouping != BudgetListViewModel.Grouping.Account },
                    criteria = criteria
                )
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
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = progressColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Text(
                    text = if (isOverBudget) "${pct}% Over" else "${pct}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = progressColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.budget_table_header_budgeted),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amount = allocated,
                        currency = currencyUnit,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.budget_table_header_spent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amount = spent,
                        currency = currencyUnit,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (available >= 0) stringResource(R.string.available) else "Over",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amount = available,
                        currency = currencyUnit,
                        fontWeight = FontWeight.SemiBold,
                        color = if (available >= 0) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun ModernBudgetCardPreview() {
    AppTheme {
        ModernBudgetCard(
            grouping = BudgetListViewModel.Grouping.Account,
            budget = Budget(
                1, 1, "Monthly Living", "Food & Essentials", "INR", Grouping.MONTH, android.graphics.Color.CYAN,
                null as String?, null as String?, "ICICI Bank", false
            ),
            criteria = emptyList(),
            currencyUnit = CurrencyUnit.DebugInstance,
            allocated = 1500000,
            spent = -850000
        )
    }
}
