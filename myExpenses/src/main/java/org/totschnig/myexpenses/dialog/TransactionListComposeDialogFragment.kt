package org.totschnig.myexpenses.dialog

import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.ExpenseEdit
import org.totschnig.myexpenses.compose.LocalColors
import org.totschnig.myexpenses.injector
import org.totschnig.myexpenses.provider.KEY_ACCOUNTID
import org.totschnig.myexpenses.provider.KEY_COLOR
import org.totschnig.myexpenses.provider.KEY_CURRENCY
import org.totschnig.myexpenses.util.ICurrencyFormatter
import org.totschnig.myexpenses.util.convAmount
import org.totschnig.myexpenses.viewmodel.KEY_LOADING_INFO
import org.totschnig.myexpenses.viewmodel.TransactionListViewModel
import org.totschnig.myexpenses.viewmodel.data.IIconInfo
import org.totschnig.myexpenses.viewmodel.data.Transaction2
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

private data class PayeeBreakdownGroup(
    val payeeName: String,
    val totalMinor: Long,
    val transactions: List<Transaction2>,
)

class TransactionListComposeDialogFragment : ComposeBaseDialogFragment(),
    DialogInterface.OnClickListener {

    @Inject
    lateinit var currencyFormatter: ICurrencyFormatter

    val viewModel by viewModels<TransactionListViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        with(injector) {
            inject(this@TransactionListComposeDialogFragment)
            inject(viewModel)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val loadingInfo = viewModel.loadingInfo
                viewModel.sum.collect {
                    val title = "${loadingInfo.label}  •  ${currencyFormatter.convAmount(it, loadingInfo.currency)}"
                    dialog?.setTitle(title)
                }
            }
        }
    }

    override fun initBuilder(): AlertDialog.Builder {
        val loadingInfo = viewModel.loadingInfo
        return super.initBuilder().apply {
            setTitle(loadingInfo.label)
            setPositiveButton(
                if (loadingInfo.withNewButton) R.string.menu_create_transaction else android.R.string.ok,
                if (loadingInfo.withNewButton)
                    this@TransactionListComposeDialogFragment else null
            )
            loadingInfo.icon?.let {
                IIconInfo.resolveIcon(it)?.asDrawable(requireContext())
            }?.let { setIcon(it) }
        }
    }

    @Composable
    override fun BuildContent() {
        val data = viewModel.transactions.collectAsState(initial = emptyList()).value
        val loadingInfo = viewModel.loadingInfo
        val dateTimeFormatter = remember {
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.getDefault())
        }
        var selectedTab by rememberSaveable { mutableIntStateOf(0) }
        var expandedPayees by rememberSaveable(
            stateSaver = listSaver<Set<String>, String>(
                save = { it.toList() },
                restore = { it.toSet() }
            )
        ) {
            mutableStateOf(emptySet<String>())
        }

        if (data.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No transactions in this period",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        val payeeGroups = remember(data) {
            data.groupBy { tx ->
                tx.party?.name?.takeIf { it.isNotBlank() } ?: "No Payee"
            }.map { (name, list) ->
                PayeeBreakdownGroup(
                    payeeName = name,
                    totalMinor = list.sumOf { it.displayAmount.amountMinor },
                    transactions = list
                )
            }.sortedByDescending { abs(it.totalMinor) }
        }
        val totalAbs = remember(data) {
            data.sumOf { abs(it.displayAmount.amountMinor) }.coerceAtLeast(1L)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    label = { Text("By Payee (${payeeGroups.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    label = { Text("Transactions (${data.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    itemsIndexed(
                        items = payeeGroups,
                        key = { _, group -> group.payeeName }
                    ) { index, group ->
                        val isExpanded = group.payeeName in expandedPayees
                        val shareRatio = (abs(group.totalMinor).toFloat() / totalAbs.toFloat()).coerceIn(0f, 1f)
                        val sharePct = (shareRatio * 100f).roundToInt()
                        val amountColor = if (group.totalMinor < 0) {
                            LocalColors.current.expense
                        } else {
                            LocalColors.current.income
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedPayees = if (isExpanded) {
                                        expandedPayees - group.payeeName
                                    } else {
                                        expandedPayees + group.payeeName
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.payeeName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${group.transactions.size} ${if (group.transactions.size == 1) "txn" else "txns"}  •  ${sharePct}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = currencyFormatter.convAmount(group.totalMinor, loadingInfo.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = amountColor
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            LinearProgressIndicator(
                                progress = { shareRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    group.transactions.forEach { tx ->
                                        val note = tx.comment?.takeIf { it.isNotBlank() }
                                        val dateText = dateTimeFormatter.format(tx.date)
                                        val subText = if (note != null) "$dateText  •  $note" else dateText
                                        val txAmount = tx.displayAmount.amountMinor
                                        val txColor = if (txAmount < 0) LocalColors.current.expense else LocalColors.current.income
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showDetails(tx.parentId ?: tx.id) }
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Text(
                                                text = currencyFormatter.convAmount(txAmount, loadingInfo.currency),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = txColor
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (index < payeeGroups.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    itemsIndexed(
                        items = data,
                        key = { _, item -> item.id }
                    ) { index, transaction ->
                        val payeeName = transaction.party?.name?.takeIf { it.isNotBlank() }
                        val note = transaction.comment?.takeIf { it.isNotBlank() }
                        val primaryText = payeeName ?: note ?: loadingInfo.label
                        val dateTimeText = dateTimeFormatter.format(transaction.date)
                        val secondaryText = if (payeeName != null && note != null) {
                            "$dateTimeText  •  $note"
                        } else {
                            dateTimeText
                        }
                        val amountMinor = transaction.displayAmount.amountMinor
                        val amountColor = if (amountMinor < 0) {
                            LocalColors.current.expense
                        } else {
                            LocalColors.current.income
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDetails(transaction.parentId ?: transaction.id) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = primaryText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = secondaryText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = currencyFormatter.convAmount(amountMinor, loadingInfo.currency),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = amountColor
                            )
                        }
                        if (index < data.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onClick(dialog: DialogInterface?, which: Int) {
        with(viewModel.loadingInfo) {
            startActivity(
                Intent(requireContext(), ExpenseEdit::class.java).apply {
                    putExtra(KEY_ACCOUNTID, accountId)
                    putExtra(KEY_CURRENCY, currency)
                    putExtra(KEY_COLOR, color)
                }
            )
        }
    }

    companion object {
        @JvmStatic
        fun newInstance(
            loadingInfo: TransactionListViewModel.LoadingInfo
        ) = TransactionListComposeDialogFragment().apply {
            arguments = Bundle().apply {
                putParcelable(KEY_LOADING_INFO, loadingInfo)
            }
        }
    }
}
