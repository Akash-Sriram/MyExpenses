package org.totschnig.myexpenses.compose.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.window.DialogProperties
import org.totschnig.myexpenses.compose.TEST_TAG_DIALOG
import org.totschnig.myexpenses.compose.conditional

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Settings
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.MimeTypeMap
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import org.totschnig.myexpenses.MyApplication
import org.totschnig.myexpenses.activity.SystemViewIntentProvider
import org.totschnig.myexpenses.util.PictureDirHelper
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.HourglassTop
import org.totschnig.myexpenses.domain.commitment.RecurringCommitment
import org.totschnig.myexpenses.domain.loan.CreditCardStatement
import org.totschnig.myexpenses.viewmodel.data.TripEvent
import org.totschnig.myexpenses.viewmodel.data.RefundClaim
import org.totschnig.myexpenses.util.formatMoney
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.res.painterResource
import timber.log.Timber
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.compose.reconcile.PdfPasswordDialog
import org.totschnig.myexpenses.model.PREDEFINED_NAME_CCARD
import org.totschnig.myexpenses.reconcile.BillPdfHelper
import org.totschnig.myexpenses.reconcile.BillPdfResult
import org.totschnig.myexpenses.activity.Action as ManageAction
import org.totschnig.myexpenses.activity.ManageCategories
import org.totschnig.myexpenses.compose.LocalColors
import org.totschnig.myexpenses.compose.LocalCurrencyFormatter
import org.totschnig.myexpenses.compose.tags.TagsScreen
import org.totschnig.myexpenses.contract.TransactionsContract.Transactions.TYPE_SPLIT
import org.totschnig.myexpenses.contract.TransactionsContract.Transactions.TYPE_TRANSACTION
import org.totschnig.myexpenses.contract.TransactionsContract.Transactions.TYPE_TRANSFER
import org.totschnig.myexpenses.db2.FLAG_EXPENSE
import org.totschnig.myexpenses.db2.FLAG_INCOME
import org.totschnig.myexpenses.db2.FLAG_NEUTRAL
import org.totschnig.myexpenses.db2.FLAG_TRANSFER
import org.totschnig.myexpenses.model.CurrencyUnit
import org.totschnig.myexpenses.model.Money
import org.totschnig.myexpenses.model.generateUuid
import org.totschnig.myexpenses.provider.BaseTransactionProvider
import org.totschnig.myexpenses.provider.KEY_ICON
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.KEY_TYPE
import org.totschnig.myexpenses.provider.TransactionProvider
import org.totschnig.myexpenses.ui.DisplayParty
import org.totschnig.myexpenses.viewmodel.CategoryViewModel
import org.totschnig.myexpenses.viewmodel.data.Account
import org.totschnig.myexpenses.viewmodel.data.Category
import org.totschnig.myexpenses.viewmodel.data.PaymentMethod
import org.totschnig.myexpenses.viewmodel.data.Tag
import org.totschnig.myexpenses.viewmodel.data.TransactionEditData
import org.totschnig.myexpenses.viewmodel.data.TransferEditData
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class QuickCategory(
    val id: Long,
    val label: String,
    val path: String = label,
    val icon: String? = null,
    val color: Int? = null,
    val type: Byte = FLAG_NEUTRAL
)

enum class TransactionTypeOption {
    EXPENSE,
    INCOME,
    TRANSFER
}

private val BigDecimalSaver = Saver<BigDecimal, String>(
    save = { it.toPlainString() },
    restore = { it.toBigDecimalOrNull() ?: BigDecimal.ZERO }
)

private val LocalDateSaver = Saver<LocalDate, String>(
    save = { it.toString() },
    restore = { try { LocalDate.parse(it) } catch (_: Exception) { LocalDate.now() } }
)

private val LocalTimeSaver = Saver<LocalTime, String>(
    save = { it.toString() },
    restore = { try { LocalTime.parse(it) } catch (_: Exception) { LocalTime.now() } }
)

private val TagsListSaver = Saver<List<Tag>, List<String>>(
    save = { list -> list.map { "${it.id}|${it.label}" } },
    restore = { list ->
        list.mapNotNull { item ->
            val parts = item.split("|", limit = 2)
            val id = parts.getOrNull(0)?.toLongOrNull()
            val label = parts.getOrNull(1)
            if (id != null && label != null) Tag(id, label) else null
        }
    }
)

private val UriListSaver = Saver<List<Uri>, List<String>>(
    save = { list -> list.map { it.toString() } },
    restore = { list -> list.map { Uri.parse(it) } }
)

private val NullableUriSaver = Saver<Uri?, String>(
    save = { it?.toString() ?: "" },
    restore = { it.takeIf { s -> s.isNotEmpty() }?.let { s -> Uri.parse(s) } }
)

/**
 * Modern Material 3 Native Jetpack Compose Transaction Editor for Expenses.
 * Eliminates the legacy XML ExpenseEdit activity with inline calculator,
 * smart category carousel, and in-place tag selection.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditScreen(
    initialData: TransactionEditData?,
    accounts: List<Account>,
    availableMethods: List<PaymentMethod> = emptyList(),
    availableTrips: List<TripEvent> = emptyList(),
    availableCommitments: List<RecurringCommitment> = emptyList(),
    availableCcStatements: List<CreditCardStatement> = emptyList(),
    pendingRefunds: List<RefundClaim> = emptyList(),
    quickCategories: List<QuickCategory> = emptyList(),
    allCategories: List<Category> = emptyList(),
    allTags: List<Tag> = emptyList(),
    allPayees: List<DisplayParty> = emptyList(),
    onSave: (TransactionEditData) -> Unit,
    onClose: () -> Unit,
    onOpenCategoryPicker: () -> Unit = {},
    onAddTag: (String) -> Tag? = { null },
    onPayeeSelected: ((Long) -> Long?)? = null,
    modifier: Modifier = Modifier
) {
    val currencyFormatter = LocalCurrencyFormatter.current
    val colors = LocalColors.current
    val context = LocalContext.current

    // Transaction Type
    var selectedType by rememberSaveable(initialData?.uuid) {
        mutableStateOf(
            when {
                initialData?.isTransfer == true -> TransactionTypeOption.TRANSFER
                initialData?.type == FLAG_INCOME || initialData?.amount?.amountMajor?.signum() == 1 -> TransactionTypeOption.INCOME
                else -> TransactionTypeOption.EXPENSE
            }
        )
    }

    // Accounts
    var selectedAccountId by rememberSaveable {
        mutableLongStateOf(initialData?.accountId ?: accounts.firstOrNull()?.id ?: 0L)
    }
    var transferAccountId by rememberSaveable {
        mutableLongStateOf(initialData?.transferEditData?.transferAccountId ?: accounts.getOrNull(1)?.id ?: 0L)
    }

    val selectedAccount = accounts.find { it.id == selectedAccountId } ?: accounts.firstOrNull()
    val isCreditCardAccount = selectedAccount?.type?.name == PREDEFINED_NAME_CCARD
    val transferAccount = accounts.find { it.id == transferAccountId } ?: accounts.getOrNull(1)
    val currentCurrency = selectedAccount?.currency ?: CurrencyUnit("INR", "₹", 2)

    // Amount & Calculator
    val initialAmountMajor = initialData?.amount?.amountMajor?.abs() ?: BigDecimal.ZERO
    var amount by rememberSaveable(stateSaver = BigDecimalSaver) {
        mutableStateOf(initialAmountMajor)
    }
    var amountText by rememberSaveable {
        mutableStateOf(if (initialAmountMajor > BigDecimal.ZERO) {
            if (initialAmountMajor.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                initialAmountMajor.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
            } else {
                initialAmountMajor.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
            }
        } else "")
    }
    var showCalculator by rememberSaveable {
        mutableStateOf(false)
    }

    // Category
    var selectedCategoryId by rememberSaveable {
        mutableStateOf(initialData?.categoryId)
    }
    var selectedCategoryPath by rememberSaveable {
        mutableStateOf(initialData?.categoryPath)
    }
    var selectedCategoryIcon by rememberSaveable {
        mutableStateOf(initialData?.categoryIcon)
    }
    var showCategoryPicker by rememberSaveable {
        mutableStateOf(false)
    }

    var loadedCategories by remember { mutableStateOf(allCategories) }
    var categoryRefreshVersion by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                categoryRefreshVersion++
            }
        }
        context.contentResolver.registerContentObserver(
            TransactionProvider.CATEGORIES_URI,
            true,
            observer
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    LaunchedEffect(allCategories, categoryRefreshVersion) {
        if (categoryRefreshVersion == 0 && allCategories.isNotEmpty()) {
            loadedCategories = allCategories
        } else {
            withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.query(
                        BaseTransactionProvider.CATEGORY_TREE_URI,
                        null, null, null, null
                    )?.use { cursor ->
                        loadedCategories = if (cursor.moveToFirst()) {
                            CategoryViewModel.ingest(
                                withColors = true,
                                cursor = cursor,
                                parentId = null,
                                level = 1
                            )
                        } else emptyList()
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Failed to reload categories")
                }
            }
        }
    }

    val categoryManagerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        categoryRefreshVersion++
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            if (data != null) {
                val catId = data.getLongExtra(KEY_ROWID, 0L)
                val catLabel = data.getStringExtra(KEY_LABEL)
                val catIcon = data.getStringExtra(KEY_ICON)
                if (catId != 0L && !catLabel.isNullOrBlank()) {
                    selectedCategoryId = catId
                    selectedCategoryPath = catLabel
                    selectedCategoryIcon = catIcon
                    showCategoryPicker = false
                }
            }
        }
    }

    val openManageCategories = {
        val intent = Intent(context, ManageCategories::class.java).apply {
            action = ManageAction.SELECT_MAPPING.name
            putExtra(KEY_TYPE, if (selectedType == TransactionTypeOption.INCOME) FLAG_INCOME else FLAG_EXPENSE)
        }
        categoryManagerLauncher.launch(intent)
    }

    val openCategoryPicker = {
        if (onOpenCategoryPicker != {}) {
            onOpenCategoryPicker()
        }
        showCategoryPicker = true
    }

    // Payee & UPI ID
    var selectedPayeeId by rememberSaveable {
        mutableStateOf(initialData?.party?.id)
    }
    var payeeText by rememberSaveable {
        mutableStateOf(initialData?.party?.name ?: "")
    }
    var upiId by rememberSaveable {
        mutableStateOf(initialData?.party?.iban ?: "")
    }
    var payeeMenuExpanded by remember { mutableStateOf(false) }

    val filteredPayees = remember(payeeText, allPayees) {
        val query = payeeText.trim().lowercase()
        if (query.isEmpty()) {
            allPayees.take(6)
        } else {
            allPayees.filter { party ->
                party.name.lowercase().contains(query) ||
                        (party.iban?.lowercase()?.contains(query) == true)
            }.take(8)
        }
    }

    // Date & Time
    var date by rememberSaveable(stateSaver = LocalDateSaver) {
        mutableStateOf(initialData?.date?.toLocalDate() ?: LocalDate.now())
    }
    var time by rememberSaveable(stateSaver = LocalTimeSaver) {
        mutableStateOf(initialData?.date?.toLocalTime() ?: LocalTime.now())
    }

    // Tags
    var currentAllTags by remember(allTags) {
        mutableStateOf(allTags)
    }
    var selectedTags by rememberSaveable(stateSaver = TagsListSaver) {
        mutableStateOf(initialData?.tags ?: emptyList())
    }
    var showTagSheet by remember { mutableStateOf(false) }

    // Method
    var selectedMethodId by rememberSaveable {
        mutableStateOf(initialData?.methodId)
    }

    // Notes & Metadata
    var comment by rememberSaveable {
        mutableStateOf(initialData?.comment ?: "")
    }
    var referenceNumber by rememberSaveable {
        mutableStateOf(initialData?.referenceNumber ?: "")
    }
    var showManualReference by rememberSaveable {
        mutableStateOf(false)
    }
    var attachments by rememberSaveable(stateSaver = UriListSaver) {
        mutableStateOf(
            if (initialData?.allAttachments?.isNotEmpty() == true) {
                initialData.allAttachments
            } else if (initialData?.pictureUri != null) {
                listOf(initialData.pictureUri)
            } else emptyList()
        )
    }
    var pictureUri by rememberSaveable(stateSaver = NullableUriSaver) {
        mutableStateOf(initialData?.pictureUri ?: initialData?.allAttachments?.firstOrNull())
    }

    var selectedEventId by rememberSaveable {
        mutableStateOf(initialData?.eventId)
    }
    var selectedEventName by rememberSaveable {
        mutableStateOf(initialData?.eventName)
    }
    var selectedCommitmentId by rememberSaveable {
        mutableStateOf(initialData?.commitmentId)
    }
    var selectedCommitmentName by rememberSaveable {
        mutableStateOf(initialData?.commitmentName)
    }
    var selectedCcStatementId by rememberSaveable {
        mutableStateOf(initialData?.ccStatementId)
    }
    var selectedCcStatementName by rememberSaveable {
        mutableStateOf(initialData?.ccStatementName)
    }
    var awaitingRefund by rememberSaveable {
        mutableStateOf(initialData?.awaitingRefund ?: false)
    }
    var linkedRefundClaimId by rememberSaveable {
        mutableStateOf(initialData?.linkedRefundClaimId)
    }
    var refundStatus by rememberSaveable {
        mutableStateOf(initialData?.refundStatus)
    }
    var refundAmount by rememberSaveable {
        mutableStateOf(initialData?.refundAmount)
    }
    var linkedClaimPayeeName by rememberSaveable {
        mutableStateOf(initialData?.linkedClaimPayeeName)
    }
    var showTripDialog by rememberSaveable { mutableStateOf(false) }
    var showCommitmentDialog by rememberSaveable { mutableStateOf(false) }
    var showRefundLinkDialog by rememberSaveable { mutableStateOf(false) }
    var showAttachmentSourceDialog by rememberSaveable { mutableStateOf(false) }

    var tempCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingLockedPdfUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingLockedPdfName by rememberSaveable { mutableStateOf("") }
    var pendingLockedPdfError by rememberSaveable { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val attachPdfWithOptionalPassword: (Uri, String?) -> Unit = { sourceUri, password ->
        coroutineScope.launch {
            val res = withContext(Dispatchers.IO) {
                BillPdfHelper.inspectAndUnlockPdf(context, sourceUri, password = password, saveUnlockedCopy = true)
            }
            when (res) {
                is BillPdfResult.Success -> {
                    val finalUri = if (res.wasEncrypted) res.unlockedUri else copyUriToAppStorage(context, sourceUri)
                    attachments = attachments + finalUri
                    pictureUri = attachments.firstOrNull()
                    if (amount == BigDecimal.ZERO && res.summary.totalAmountDuePaise != null && res.summary.totalAmountDuePaise > 0L) {
                        val frac = selectedAccount?.currency?.fractionDigits ?: 2
                        val bd = BigDecimal.valueOf(res.summary.totalAmountDuePaise, frac)
                        amount = bd
                        amountText = bd.stripTrailingZeros().toPlainString()
                    }
                    pendingLockedPdfUri = null
                    pendingLockedPdfError = null
                }
                is BillPdfResult.PasswordRequired -> {
                    pendingLockedPdfUri = res.uri
                    pendingLockedPdfName = res.fileName
                    pendingLockedPdfError = res.errorMessage
                }
                is BillPdfResult.Error -> {
                    val copied = withContext(Dispatchers.IO) { copyUriToAppStorage(context, sourceUri) }
                    attachments = attachments + copied
                    pictureUri = attachments.firstOrNull()
                    pendingLockedPdfUri = null
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val copiedUris = uris.map { copyUriToAppStorage(context, it) }
            attachments = attachments + copiedUris
            pictureUri = attachments.firstOrNull()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && tempCameraUri != null) {
            attachments = attachments + tempCameraUri!!
            pictureUri = attachments.firstOrNull()
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { pickedUri ->
                val mime = context.contentResolver.getType(pickedUri) ?: ""
                val isPdf = mime.equals("application/pdf", ignoreCase = true) ||
                    (pickedUri.lastPathSegment?.endsWith(".pdf", ignoreCase = true) == true)
                if (isPdf) {
                    attachPdfWithOptionalPassword(pickedUri, null)
                } else {
                    val copied = copyUriToAppStorage(context, pickedUri)
                    attachments = attachments + copied
                    pictureUri = attachments.firstOrNull()
                }
            }
        }
    }

    val launchCamera = {
        try {
            val app = context.applicationContext as MyApplication
            val uniqueName = "receipt_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}"
            val uri = PictureDirHelper.getOutputMediaUri(false, app, fileName = uniqueName)
            tempCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch camera")
        }
    }

    val launchGallery = {
        try {
            galleryLauncher.launch("image/*")
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch gallery picker")
        }
    }

    val launchDocument = {
        try {
            documentLauncher.launch(arrayOf("*/*"))
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch document picker")
        }
    }

    // Update state when initialData changes (e.g. OCR completes asynchronously)
    LaunchedEffect(initialData) {
        if (initialData != null) {
            val newAmt = initialData.amount.amountMajor.abs()
            amount = newAmt
            if (newAmt > BigDecimal.ZERO) {
                amountText = if (newAmt.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
                    newAmt.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                } else {
                    newAmt.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
                }
            }
            selectedAccountId = initialData.accountId
            transferAccountId = initialData.transferEditData?.transferAccountId ?: accounts.getOrNull(1)?.id ?: 0L
            selectedCategoryId = initialData.categoryId
            selectedCategoryPath = initialData.categoryPath
            selectedCategoryIcon = initialData.categoryIcon
            selectedPayeeId = initialData.party?.id
            payeeText = initialData.party?.name ?: ""
            upiId = initialData.party?.iban ?: ""
            date = initialData.date.toLocalDate()
            time = initialData.date.toLocalTime()
            selectedTags = initialData.tags
            selectedMethodId = initialData.methodId
            comment = initialData.comment ?: ""
            referenceNumber = initialData.referenceNumber ?: ""
            attachments = initialData.allAttachments
            pictureUri = initialData.pictureUri ?: initialData.allAttachments.firstOrNull()
            selectedEventId = initialData.eventId
            selectedEventName = initialData.eventName
            selectedCommitmentId = initialData.commitmentId
            selectedCommitmentName = initialData.commitmentName
            selectedCcStatementId = initialData.ccStatementId
            selectedCcStatementName = initialData.ccStatementName
            awaitingRefund = initialData.awaitingRefund
            linkedRefundClaimId = initialData.linkedRefundClaimId
            refundStatus = initialData.refundStatus
            refundAmount = initialData.refundAmount
            linkedClaimPayeeName = initialData.linkedClaimPayeeName
            selectedType = when {
                initialData.isTransfer -> TransactionTypeOption.TRANSFER
                initialData.type == FLAG_INCOME || initialData.amount.amountMajor.signum() == 1 -> TransactionTypeOption.INCOME
                else -> TransactionTypeOption.EXPENSE
            }
        }
    }

    LaunchedEffect(availableTrips) {
        if (initialData == null && selectedEventId == null) {
            val activeTrip = availableTrips.firstOrNull { it.status == "ACTIVE" }
            if (activeTrip != null) {
                selectedEventId = activeTrip.id
                selectedEventName = activeTrip.name
            }
        }
    }

    // Dialog & Picker States
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showTransferAccountMenu by remember { mutableStateOf(false) }
    var showMethodMenu by remember { mutableStateOf(false) }

    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val isTransfer = selectedType == TransactionTypeOption.TRANSFER
    val isSelfTransfer = isTransfer && (selectedAccountId == transferAccountId)

    val isDirty = remember(
        amount, payeeText, comment, referenceNumber, upiId,
        selectedCategoryId, selectedTags, attachments, selectedType, selectedAccountId, transferAccountId,
        selectedEventId, selectedCommitmentId, selectedCcStatementId
    ) {
        val initialAmt = initialData?.amount?.amountMajor?.abs() ?: BigDecimal.ZERO
        val currentTagIds = selectedTags.map { it.id }.toSet()
        val initialTagIds = initialData?.tags?.map { it.id }?.toSet() ?: emptySet<Long>()
        val currentAttachmentUris = attachments.map { it.toString() }.toSet()
        val initialAttachmentUris = initialData?.allAttachments?.map { it.toString() }?.toSet() ?: emptySet<String>()

        (amount.compareTo(initialAmt) != 0) ||
        (payeeText != (initialData?.party?.name ?: "")) ||
        (upiId != (initialData?.party?.iban ?: "")) ||
        (comment != (initialData?.comment ?: "")) ||
        (referenceNumber != (initialData?.referenceNumber ?: "")) ||
        (selectedCategoryId != initialData?.categoryId) ||
        (currentTagIds != initialTagIds) ||
        (currentAttachmentUris != initialAttachmentUris) ||
        (selectedEventId != initialData?.eventId) ||
        (selectedCommitmentId != initialData?.commitmentId) ||
        (selectedCcStatementId != initialData?.ccStatementId) ||
        (initialData != null && selectedAccountId != initialData.accountId)
    }

    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    val attemptClose = {
        if (isDirty) {
            showDiscardDialog = true
        } else {
            onClose()
        }
    }

    BackHandler(enabled = isDirty) {
        showDiscardDialog = true
    }

    fun handleSave() {
        if (isSelfTransfer) return

        val currency = selectedAccount?.currency ?: CurrencyUnit("INR", "₹", 2)
        val sign = if (selectedType == TransactionTypeOption.INCOME) 1 else -1
        val finalAmountPaise = (amount * BigDecimal.TEN.pow(currency.fractionDigits)).toLong() * sign

        val fullDateTime = LocalDateTime.of(date, time)

        val resultData = (initialData ?: TransactionEditData(
            uuid = generateUuid(),
            amount = Money(currency, finalAmountPaise),
            accountId = selectedAccountId
        )).copy(
            amount = Money(currency, finalAmountPaise),
            accountId = selectedAccountId,
            date = fullDateTime,
            valueDate = date,
            type = if (selectedType == TransactionTypeOption.INCOME) FLAG_INCOME else if (isTransfer) FLAG_NEUTRAL else FLAG_EXPENSE,
            party = if (payeeText.isNotBlank()) {
                val trimmedPayee = payeeText.trim()
                val trimmedUpi = upiId.trim().takeIf { it.isNotEmpty() }
                val matchedExistingName = selectedPayeeId?.let { id ->
                    allPayees.find { it.id == id }?.name ?: initialData?.party?.name
                }?.trim()
                val resolvedId = if (matchedExistingName != null && trimmedPayee.equals(matchedExistingName, ignoreCase = true)) {
                    selectedPayeeId
                } else {
                    null
                }
                DisplayParty(
                    id = resolvedId,
                    name = trimmedPayee,
                    iban = trimmedUpi
                )
            } else null,
            categoryId = if (!isTransfer) selectedCategoryId else null,
            categoryPath = if (!isTransfer) selectedCategoryPath else null,
            categoryIcon = if (!isTransfer) selectedCategoryIcon else null,
            tags = selectedTags,
            methodId = selectedMethodId,
            methodLabel = availableMethods.find { it.id == selectedMethodId }?.label,
            comment = comment.takeIf { it.isNotBlank() },
            referenceNumber = referenceNumber.takeIf { it.isNotBlank() },
            pictureUri = attachments.firstOrNull(),
            attachments = attachments,
            eventId = selectedEventId,
            eventName = selectedEventName,
            commitmentId = if (selectedType == TransactionTypeOption.EXPENSE || selectedType == TransactionTypeOption.TRANSFER) selectedCommitmentId else null,
            commitmentName = if (selectedType == TransactionTypeOption.EXPENSE || selectedType == TransactionTypeOption.TRANSFER) selectedCommitmentName else null,
            ccStatementId = if (selectedType == TransactionTypeOption.TRANSFER) selectedCcStatementId else null,
            ccStatementName = if (selectedType == TransactionTypeOption.TRANSFER) selectedCcStatementName else null,
            awaitingRefund = awaitingRefund,
            linkedRefundClaimId = if (selectedType == TransactionTypeOption.INCOME) linkedRefundClaimId else null,
            refundStatus = refundStatus,
            refundAmount = refundAmount,
            linkedClaimPayeeName = linkedClaimPayeeName,
            transferEditData = if (isTransfer) {
                initialData?.transferEditData?.copy(transferAccountId = transferAccountId)
                    ?: TransferEditData(transferAccountId = transferAccountId)
            } else null
        )

        onSave(resultData)
    }

    if (pendingLockedPdfUri != null) {
        PdfPasswordDialog(
            fileName = pendingLockedPdfName.ifBlank { "statement.pdf" },
            errorMessage = pendingLockedPdfError,
            onUnlock = { pwd ->
                pendingLockedPdfUri?.let { uri -> attachPdfWithOptionalPassword(uri, pwd) }
            },
            onDismiss = {
                pendingLockedPdfUri = null
                pendingLockedPdfError = null
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = {
                Text(stringResource(R.string.dialog_confirm_discard_changes), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.confirmation_load_template_discard_data))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onClose()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.discard), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(android.R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    if (showTripDialog) {
        val activeTripsOnly = availableTrips.filter { it.status == "ACTIVE" }
        AlertDialog(
            onDismissRequest = { showTripDialog = false },
            title = { Text("Link to Trip / Event", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeTripsOnly.isEmpty()) {
                        Text(
                            text = "No active trips found. Create or reopen a trip from 'More Features & Tools -> Trips & Events'.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        activeTripsOnly.forEach { trip ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedEventId = trip.id
                                        selectedEventName = trip.name
                                        showTripDialog = false
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (trip.id == selectedEventId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(trip.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        if (!trip.purpose.isNullOrBlank()) {
                                            Text(trip.purpose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (trip.status == "ACTIVE") {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isDarkTheme) Color(0xFF1B3A24) else Color(0xFFE8F5E9)
                                        ) {
                                            Text(
                                                "ACTIVE",
                                                color = if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTripDialog = false }) {
                    Text("Close", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    if (showCommitmentDialog) {
        CommitmentPickerDialog(
            commitments = availableCommitments,
            selectedCommitmentId = selectedCommitmentId,
            onSelect = { commitment ->
                selectedCommitmentId = commitment.id
                selectedCommitmentName = commitment.name
                selectedCcStatementId = null
                selectedCcStatementName = null
                showCommitmentDialog = false
            },
            ccStatements = if (selectedType == TransactionTypeOption.TRANSFER) availableCcStatements else emptyList(),
            selectedCcStatementId = selectedCcStatementId,
            onSelectCcStatement = { stmt ->
                selectedCcStatementId = stmt.id
                selectedCcStatementName = stmt.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card Bill"
                selectedCommitmentId = null
                selectedCommitmentName = null
                showCommitmentDialog = false
            },
            onDismiss = { showCommitmentDialog = false }
        )
    }

    if (showRefundLinkDialog) {
        AlertDialog(
            onDismissRequest = { showRefundLinkDialog = false },
            title = { Text("Select Pending Refund Claim", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pendingRefunds.isEmpty()) {
                        Text(
                            text = "No pending refund claims found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        pendingRefunds.forEach { claim ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        linkedRefundClaimId = claim.id
                                        linkedClaimPayeeName = claim.payeeName
                                        refundAmount = claim.expectedAmount.amountMinor
                                        if (payeeText.isBlank()) {
                                            payeeText = claim.payeeName ?: ""
                                        }
                                        if (amount == BigDecimal.ZERO) {
                                            amount = claim.expectedAmount.amountMajor
                                            amountText = claim.expectedAmount.amountMajor.stripTrailingZeros().toPlainString()
                                        }
                                        if (comment.isBlank() && !claim.notes.isNullOrBlank()) {
                                            comment = "Refund: ${claim.notes}"
                                        }
                                        showRefundLinkDialog = false
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = claim.payeeName ?: "Merchant",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        claim.referenceNumber?.takeIf { it.isNotBlank() }?.let { ref ->
                                            Text(
                                                text = "Ref: $ref",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = currencyFormatter.formatMoney(claim.expectedAmount),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showRefundLinkDialog = false }) {
                    Text(stringResource(android.R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    val isLarge = booleanResource(R.bool.isLarge)
    Dialog(
        onDismissRequest = attemptClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = isLarge
        )
    ) {
        Surface(
            modifier = modifier
                .testTag(TEST_TAG_DIALOG)
                .conditional(
                    isLarge,
                    ifTrue = {
                        widthIn(max = 560.dp)
                            .heightIn(max = 800.dp)
                            .fillMaxHeight(0.95f)
                    }, ifFalse = { fillMaxSize() }
                ),
            shape = if (isLarge) MaterialTheme.shapes.extraLarge else RectangleShape
        ) {
            Scaffold(
                topBar = {

            TopAppBar(
                title = {
                    Text(
                        text = if (initialData != null && initialData.id > 0) {
                            stringResource(R.string.menu_edit_transaction)
                        } else when (selectedType) {
                            TransactionTypeOption.EXPENSE -> stringResource(R.string.menu_create_transaction)
                            TransactionTypeOption.INCOME -> stringResource(R.string.income)
                            TransactionTypeOption.TRANSFER -> stringResource(R.string.menu_create_transfer)
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = attemptClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.menu_close))
                    }
                },
                actions = {
                    Button(
                        onClick = ::handleSave,
                        enabled = amount > BigDecimal.ZERO && selectedAccount != null && (!isTransfer || !isSelfTransfer),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.menu_save), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // ==========================================
            // 1. HERO AMOUNT SECTION (Dynamic Semantic Card)
            // ==========================================
            val heroBgColor = when (selectedType) {
                TransactionTypeOption.INCOME -> if (isDarkTheme) Color(0xFF16291D) else Color(0xFFE8F5E9)
                TransactionTypeOption.EXPENSE -> if (isDarkTheme) Color(0xFF2C1B15) else Color(0xFFFFF3E0)
                TransactionTypeOption.TRANSFER -> if (isDarkTheme) Color(0xFF152436) else Color(0xFFE3F2FD)
            }
            val heroAccentColor = when (selectedType) {
                TransactionTypeOption.INCOME -> if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                TransactionTypeOption.EXPENSE -> if (isDarkTheme) Color(0xFFFFAB91) else Color(0xFFE65100)
                TransactionTypeOption.TRANSFER -> if (isDarkTheme) Color(0xFF90CAF9) else Color(0xFF1565C0)
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = heroBgColor,
                border = BorderStroke(1.dp, heroAccentColor.copy(alpha = if (isDarkTheme) 0.35f else 0.25f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Type Segmented Toggle inside Hero Card
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TransactionTypeOption.entries.forEachIndexed { index, option ->
                            val optionActiveBorder = when (option) {
                                TransactionTypeOption.EXPENSE -> if (isDarkTheme) Color(0xFFFFAB91) else Color(0xFFD84315)
                                TransactionTypeOption.INCOME -> if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                                TransactionTypeOption.TRANSFER -> if (isDarkTheme) Color(0xFF90CAF9) else Color(0xFF1565C0)
                            }.copy(alpha = if (isDarkTheme) 0.55f else 0.4f)
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = TransactionTypeOption.entries.size),
                                onClick = {
                                    if (selectedType != option) {
                                        selectedType = option
                                        if (selectedCategoryId != null && (option == TransactionTypeOption.EXPENSE || option == TransactionTypeOption.INCOME)) {
                                            val targetFlag = if (option == TransactionTypeOption.INCOME) FLAG_INCOME else FLAG_EXPENSE
                                            val currentCat = loadedCategories.flatMap { it.flatten() }.find { it.id == selectedCategoryId }
                                            if (currentCat != null && currentCat.typeFlags != targetFlag && currentCat.typeFlags != FLAG_NEUTRAL) {
                                                selectedCategoryId = null
                                                selectedCategoryPath = null
                                                selectedCategoryIcon = null
                                            }
                                        }
                                    }
                                },
                                selected = selectedType == option,
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = when (option) {
                                        TransactionTypeOption.EXPENSE -> if (isDarkTheme) Color(0xFF4A251B) else Color(0xFFFFCCBC)
                                        TransactionTypeOption.INCOME -> if (isDarkTheme) Color(0xFF1E3F29) else Color(0xFFC8E6C9)
                                        TransactionTypeOption.TRANSFER -> if (isDarkTheme) Color(0xFF1B3552) else Color(0xFFBBDEFB)
                                    },
                                    activeContentColor = when (option) {
                                        TransactionTypeOption.EXPENSE -> if (isDarkTheme) Color(0xFFFFAB91) else Color(0xFFD84315)
                                        TransactionTypeOption.INCOME -> if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                                        TransactionTypeOption.TRANSFER -> if (isDarkTheme) Color(0xFF90CAF9) else Color(0xFF1565C0)
                                    },
                                    inactiveContainerColor = Color.Transparent,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    activeBorderColor = optionActiveBorder,
                                    inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = when (option) {
                                        TransactionTypeOption.EXPENSE -> stringResource(R.string.expense)
                                        TransactionTypeOption.INCOME -> stringResource(R.string.income)
                                        TransactionTypeOption.TRANSFER -> stringResource(R.string.transfer)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selectedType == option) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Amount Display & Input Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedAccount?.currency?.symbol ?: "₹",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                color = heroAccentColor,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (amountText.isEmpty()) {
                                Text(
                                    text = "0.00",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        color = heroAccentColor.copy(alpha = 0.4f),
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            BasicTextField(
                                value = amountText,
                                onValueChange = { input ->
                                    val normalized = input.replace(',', '.')
                                    if (normalized.any { it in "+-×÷/*" }) {
                                        amountText = input
                                        val calculated = CalculatorEngine.calculate(normalized)
                                        if (calculated != null && calculated >= BigDecimal.ZERO) {
                                            amount = calculated
                                        }
                                    } else {
                                        val isValidNumberOrPrefix = normalized.isEmpty() ||
                                                normalized.matches(Regex("""^\d*\.?\d*$"""))
                                        if (isValidNumberOrPrefix) {
                                            amountText = input
                                            amount = normalized.toBigDecimalOrNull() ?: BigDecimal.ZERO
                                        }
                                    }
                                },
                                textStyle = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(heroAccentColor),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (amountText.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    amountText = ""
                                    amount = BigDecimal.ZERO
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "Clear amount",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        IconButton(
                            onClick = { showCalculator = !showCalculator },
                            modifier = Modifier
                                .size(32.dp)
                                .then(
                                    if (showCalculator) Modifier.background(
                                        heroAccentColor.copy(alpha = 0.2f),
                                        shape = CircleShape
                                    ) else Modifier
                                )
                        ) {
                            Icon(
                                Icons.Default.Calculate,
                                contentDescription = "Calculator",
                                modifier = Modifier.size(20.dp),
                                tint = if (showCalculator) heroAccentColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Calculator Keypad Drawer
                    AnimatedVisibility(
                        visible = showCalculator,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp), color = heroAccentColor.copy(alpha = 0.2f))
                            CalculatorKeypad(
                                initialAmount = amount,
                                onAmountChanged = { liveAmount ->
                                    amount = liveAmount
                                    amountText = if (liveAmount > BigDecimal.ZERO) liveAmount.stripTrailingZeros().toPlainString() else ""
                                },
                                onAmountCommitted = { newAmount ->
                                    amount = newAmount
                                    amountText = if (newAmount > BigDecimal.ZERO) newAmount.stripTrailingZeros().toPlainString() else ""
                                    showCalculator = false
                                },
                                onClose = {
                                    showCalculator = false
                                }
                            )
                        }
                    }
                }
            }

            // ==========================================
            // 2. CORE DETAILS INSET GROUP CARD
            // ==========================================
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    // Account Row
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showAccountMenu = true }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(selectedAccount?.color ?: android.graphics.Color.GRAY).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(selectedAccount?.color ?: android.graphics.Color.GRAY))
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedType == TransactionTypeOption.TRANSFER) stringResource(R.string.transfer_from_account) else stringResource(R.string.account),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = selectedAccount?.label ?: stringResource(R.string.account),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            accounts.forEach { account ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(account.color))
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(account.label)
                                        }
                                    },
                                    onClick = {
                                        selectedAccountId = account.id
                                        if (selectedType == TransactionTypeOption.TRANSFER && transferAccountId == account.id) {
                                            transferAccountId = accounts.firstOrNull { it.id != account.id }?.id ?: 0L
                                        }
                                        showAccountMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Target Account for Transfers
                    if (selectedType == TransactionTypeOption.TRANSFER) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showTransferAccountMenu = true }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(transferAccount?.color ?: android.graphics.Color.GRAY).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(transferAccount?.color ?: android.graphics.Color.GRAY))
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.transfer_to_account),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = transferAccount?.label ?: stringResource(R.string.account),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSelfTransfer) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showTransferAccountMenu,
                                onDismissRequest = { showTransferAccountMenu = false }
                            ) {
                                accounts.filter { it.id != selectedAccountId }.forEach { account ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(account.color))
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(account.label)
                                            }
                                        },
                                        onClick = {
                                            transferAccountId = account.id
                                            showTransferAccountMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        if (isSelfTransfer) {
                            Text(
                                text = "Transfer source and destination accounts must be different",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                            )
                        }
                    }

                    // Payee & Category Fields (Expense & Income)
                    if (selectedType != TransactionTypeOption.TRANSFER) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        // Payee Row with inline BasicTextField and non-focus-stealing Autocomplete Dropdown
                        val payeeSuggestionsExpanded = payeeMenuExpanded && filteredPayees.isNotEmpty()
                        ExposedDropdownMenuBox(
                            expanded = payeeSuggestionsExpanded,
                            onExpandedChange = { shouldExpand ->
                                if (shouldExpand) {
                                    payeeMenuExpanded = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                                ) {
                                    Text(
                                        text = when {
                                            selectedType == TransactionTypeOption.INCOME -> stringResource(R.string.payer)
                                            isCreditCardAccount -> "Merchant / Payee"
                                            else -> stringResource(R.string.payee)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (payeeText.isEmpty()) {
                                            Text(
                                                text = if (selectedType == TransactionTypeOption.INCOME) "Who paid you?" else "Who did you pay?",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                )
                                            )
                                        }
                                        BasicTextField(
                                            value = payeeText,
                                            onValueChange = {
                                                payeeText = it
                                                selectedPayeeId = null
                                                payeeMenuExpanded = it.isNotBlank()
                                            },
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                if (payeeText.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            payeeText = ""
                                            selectedPayeeId = null
                                            payeeMenuExpanded = false
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Clear payee",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Floating Autocomplete Dropdown (non-focus-stealing via PrimaryEditable anchor)
                            ExposedDropdownMenu(
                                expanded = payeeSuggestionsExpanded,
                                onDismissRequest = { payeeMenuExpanded = false },
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .heightIn(max = 240.dp)
                            ) {
                                filteredPayees.forEach { party ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = party.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                                if (!party.iban.isNullOrBlank()) {
                                                    Text(
                                                        text = party.iban,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.History,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {
                                            selectedPayeeId = party.id
                                            payeeText = party.name
                                            if (!party.iban.isNullOrBlank()) {
                                                upiId = party.iban
                                            }
                                            payeeMenuExpanded = false

                                            val isCardTransfer = party.name.contains("BIL*INFT*", ignoreCase = true) ||
                                                    party.name.contains("5007") ||
                                                    party.name.contains("Coral Credit Card", ignoreCase = true) ||
                                                    (party.name.contains("Credit Card", ignoreCase = true) && party.name.contains("Payment", ignoreCase = true))

                                            if (isCardTransfer) {
                                                selectedType = TransactionTypeOption.TRANSFER
                                                val targetAcc = accounts.find {
                                                    it.label.contains("Coral", ignoreCase = true) ||
                                                    it.label.contains("Credit Card", ignoreCase = true)
                                                }
                                                if (targetAcc != null) {
                                                    transferAccountId = targetAcc.id
                                                }
                                                val ccTag = allTags.find { it.label.equals("credit card", ignoreCase = true) }
                                                if (ccTag != null && ccTag !in selectedTags) {
                                                    selectedTags = selectedTags + ccTag
                                                }
                                            }

                                            party.id?.let { pid ->
                                                if (selectedCategoryId == null || selectedCategoryId == 0L) {
                                                    val suggestedCatId = onPayeeSelected?.invoke(pid)
                                                    if (suggestedCatId != null && suggestedCatId != 0L) {
                                                        val cat = loadedCategories.flatMap { it.flatten() }.find { it.id == suggestedCatId }
                                                        if (cat != null) {
                                                            selectedCategoryId = cat.id
                                                            selectedCategoryPath = cat.path
                                                            selectedCategoryIcon = cat.icon
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Category Row
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { openCategoryPicker() }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconBadge(
                                    icon = selectedCategoryIcon,
                                    color = null,
                                    type = if (selectedType == TransactionTypeOption.INCOME) FLAG_INCOME else FLAG_EXPENSE,
                                    size = 32.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.category),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = selectedCategoryPath?.replace(" : ", " > ") ?: "Select Category...",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (selectedCategoryId != null) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selectedCategoryId != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selectedCategoryId != null) {
                                    IconButton(
                                        onClick = {
                                            selectedCategoryId = null
                                            selectedCategoryPath = null
                                            selectedCategoryIcon = null
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Clear category",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = "Browse categories",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Quick Category Carousel (compact chips)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                quickCategories.forEach { cat ->
                                    val isSelected = selectedCategoryId == cat.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            if (isSelected) {
                                                selectedCategoryId = null
                                                selectedCategoryPath = null
                                                selectedCategoryIcon = null
                                            } else {
                                                selectedCategoryId = cat.id
                                                selectedCategoryPath = cat.path
                                                selectedCategoryIcon = cat.icon
                                            }
                                        },
                                        label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = {
                                            if (!cat.icon.isNullOrBlank()) {
                                                org.totschnig.myexpenses.compose.Icon(
                                                    icon = cat.icon,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else (cat.color?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant),
                                                    size = 12.sp,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.Category,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(28.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    )
                                }

                                InputChip(
                                    selected = false,
                                    onClick = { openCategoryPicker() },
                                    label = { Text("All...", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(12.dp))
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(28.dp)
                                )
                            }
                        }
                    }

                    // Timing: Date & Time in compact side-by-side capsule pills
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Date Capsule Pill
                            Surface(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showDatePicker = true },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            // Time Capsule Pill
                            Surface(
                                modifier = Modifier
                                    .weight(0.8f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showTimePicker = true },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ==========================================
            // 3. METADATA & TRACKING INSET GROUP CARD
            // ==========================================
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    // Payment Method Row (hidden on Credit Card accounts to keep card spend entry clean)
                    val filteredMethods = remember(availableMethods, selectedAccount, selectedType) {
                        availableMethods.filter { method ->
                            val matchesAccount = selectedAccount == null || (
                                if (method.accountIds.isNotEmpty()) {
                                    method.accountIds.contains(selectedAccount.id)
                                } else if (method.accountTypes.isNotEmpty()) {
                                    method.accountTypes.contains(selectedAccount.type.id)
                                } else {
                                    true
                                }
                            )
                            val matchesType = when (selectedType) {
                                TransactionTypeOption.EXPENSE -> method.type <= 0
                                TransactionTypeOption.INCOME -> method.type >= 0
                                TransactionTypeOption.TRANSFER -> true
                            }
                            matchesAccount && matchesType
                        }
                    }
                    val currentMethod = availableMethods.find { it.id == selectedMethodId }
                    val methodLabel = currentMethod?.label ?: stringResource(R.string.none)

                    if (!isCreditCardAccount) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showMethodMenu = true }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Payment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.method),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = methodLabel,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMethodMenu,
                            onDismissRequest = { showMethodMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.none)) },
                                onClick = {
                                    selectedMethodId = null
                                    showManualReference = false
                                    showMethodMenu = false
                                }
                            )
                            filteredMethods.forEach { method ->
                                DropdownMenuItem(
                                    text = { Text(method.label) },
                                    onClick = {
                                        selectedMethodId = method.id
                                        showManualReference = false
                                        showMethodMenu = false
                                    }
                                )
                            }
                            if (currentMethod != null && filteredMethods.none { it.id == currentMethod.id }) {
                                DropdownMenuItem(
                                    text = { Text("${currentMethod.label} (${stringResource(R.string.unmapped)})") },
                                    onClick = {
                                        selectedMethodId = currentMethod.id
                                        showManualReference = false
                                        showMethodMenu = false
                                    }
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                text = {
                                    Text(
                                        stringResource(R.string.pref_manage_methods_title),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                    )
                                },
                                onClick = {
                                    showMethodMenu = false
                                    context.startActivity(Intent(context, org.totschnig.myexpenses.activity.ManageMethods::class.java))
                                }
                            )
                        }
                    }
                    }

                    val isUpiMethod = currentMethod?.icon == "mobile" ||
                        currentMethod?.label?.contains("UPI", ignoreCase = true) == true
                    val isCashMethod = currentMethod?.icon == "money-bill" ||
                        currentMethod?.label?.equals("Cash", ignoreCase = true) == true
                    val isElectronicOrNumberedMethod = currentMethod != null && !isCashMethod && (
                        currentMethod.isNumbered ||
                            currentMethod.icon in setOf("mobile", "globe", "credit-card", "money-check", "up-long", "down-long", "rotate") ||
                            currentMethod.label.contains("UPI", ignoreCase = true) ||
                            currentMethod.label.contains("Card", ignoreCase = true) ||
                            currentMethod.label.contains("Bank", ignoreCase = true) ||
                            currentMethod.label.contains("Net", ignoreCase = true) ||
                            currentMethod.label.contains("Cheque", ignoreCase = true) ||
                            currentMethod.label.contains("Check", ignoreCase = true) ||
                            currentMethod.label.contains("Debit", ignoreCase = true) ||
                            currentMethod.label.contains("Deposit", ignoreCase = true)
                        )
                    val showUpiRow = !isCreditCardAccount &&
                        selectedType != TransactionTypeOption.TRANSFER &&
                        (isUpiMethod || upiId.isNotBlank())
                    val showReferenceRow = selectedType != TransactionTypeOption.TRANSFER &&
                        (referenceNumber.isNotBlank() || showManualReference || (!isCreditCardAccount && isElectronicOrNumberedMethod))

                    val upiBadgeTint = if (isDarkTheme) Color(0xFF4DB6AC) else Color(0xFF00796B)
                    val refBadgeTint = if (isDarkTheme) Color(0xFFBCAAA4) else Color(0xFF5D4037)

                    // UPI ID / VPA Dedicated Row
                    if (showUpiRow) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(upiBadgeTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_upi_rupee),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = upiBadgeTint
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "UPI ID / VPA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (upiId.isEmpty()) {
                                        Text(
                                            text = "e.g. username@okhdfcbank",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            )
                                        )
                                    }
                                    BasicTextField(
                                        value = upiId,
                                        onValueChange = { upiId = it },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            if (upiId.isNotEmpty()) {
                                IconButton(
                                    onClick = { upiId = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = "Clear UPI ID",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Reference Number / UTR Dedicated Row
                    if (showReferenceRow) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(refBadgeTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = refBadgeTint
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ref / UTR Number",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (referenceNumber.isEmpty()) {
                                        Text(
                                            text = "e.g. 432890123891",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            )
                                        )
                                    }
                                    BasicTextField(
                                        value = referenceNumber,
                                        onValueChange = { referenceNumber = it },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            if (referenceNumber.isNotEmpty()) {
                                IconButton(
                                    onClick = { referenceNumber = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = "Clear reference number",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Tracking & Tags Row
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Tracking & Tags",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Trip / Event Chip
                            val tripSelectedBg = if (isDarkTheme) Color(0xFF12324A) else Color(0xFFE1F5FE)
                            val tripSelectedFg = if (isDarkTheme) Color(0xFF81D4FA) else Color(0xFF0277BD)
                            if (selectedEventId != null) {
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        selectedEventId = null
                                        selectedEventName = null
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Place,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    },
                                    label = { Text(selectedEventName ?: "Trip", style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Unlink trip",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    },
                                    colors = InputChipDefaults.inputChipColors(
                                        selectedContainerColor = tripSelectedBg,
                                        selectedLabelColor = tripSelectedFg,
                                        selectedLeadingIconColor = tripSelectedFg,
                                        selectedTrailingIconColor = tripSelectedFg
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 28.dp)
                                )
                            } else {
                                InputChip(
                                    selected = false,
                                    onClick = { showTripDialog = true },
                                    label = { Text("Link Trip", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Place,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = if (isDarkTheme) Color(0xFF4FC3F7) else Color(0xFF0288D1)
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 28.dp)
                                )
                            }

                            // Commitment / CC Bill Link Chip (for expenses & transfers)
                            if (selectedType == TransactionTypeOption.EXPENSE || selectedType == TransactionTypeOption.TRANSFER) {
                                val commSelectedBg = if (isDarkTheme) Color(0xFF281D42) else Color(0xFFEDE7F6)
                                val commSelectedFg = if (isDarkTheme) Color(0xFFB39DDB) else Color(0xFF4527A0)
                                val activeLinkedName = when {
                                    selectedType == TransactionTypeOption.TRANSFER && selectedCcStatementId != null ->
                                        selectedCcStatementName ?: "CC Bill"
                                    selectedCommitmentId != null -> selectedCommitmentName ?: "Commitment"
                                    else -> null
                                }
                                if (activeLinkedName != null) {
                                    InputChip(
                                        selected = true,
                                        onClick = {
                                            selectedCommitmentId = null
                                            selectedCommitmentName = null
                                            selectedCcStatementId = null
                                            selectedCcStatementName = null
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Repeat,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = activeLinkedName,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Unlink commitment",
                                                modifier = Modifier.size(12.dp)
                                            )
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = commSelectedBg,
                                            selectedLabelColor = commSelectedFg,
                                            selectedLeadingIconColor = commSelectedFg,
                                            selectedTrailingIconColor = commSelectedFg
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 28.dp)
                                    )
                                } else {
                                    InputChip(
                                        selected = false,
                                        onClick = { showCommitmentDialog = true },
                                        label = { Text("Link Commitment", style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Repeat,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = commSelectedFg
                                            )
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 28.dp)
                                    )
                                }
                            }

                            // Optional on-demand Reference Number trigger for Cash / None
                            if (selectedType != TransactionTypeOption.TRANSFER && !showReferenceRow) {
                                FilterChip(
                                    selected = false,
                                    onClick = { showManualReference = true },
                                    leadingIcon = {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp))
                                    },
                                    label = { Text("Ref #", style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 28.dp)
                                )
                            }

                            // Refund Status Chip (for expenses)
                            if (selectedType == TransactionTypeOption.EXPENSE) {
                                val isSettled = refundStatus == "SETTLED"
                                val displayMinor = refundAmount?.takeIf { it > 0 }
                                    ?: amount.movePointRight(selectedAccount?.currency?.fractionDigits ?: 2).toLong()
                                val formattedRefundAmt = if (displayMinor > 0) {
                                    " (${currencyFormatter.formatMoney(Money(currentCurrency, displayMinor))})"
                                } else ""
                                val refundGreenBg = if (isDarkTheme) Color(0xFF1B3A24) else Color(0xFFE8F5E9)
                                val refundGreenFg = if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
                                val refundOrangeBg = if (isDarkTheme) Color(0xFF3E2415) else Color(0xFFFFF3E0)
                                val refundOrangeFg = if (isDarkTheme) Color(0xFFFFB74D) else Color(0xFFE65100)

                                if (awaitingRefund) {
                                    InputChip(
                                        selected = true,
                                        onClick = {
                                            awaitingRefund = false
                                            refundStatus = null
                                            refundAmount = null
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSettled) Icons.Default.Check else Icons.Default.HourglassTop,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (isSettled) "Refund Settled$formattedRefundAmt" else "Awaiting Refund$formattedRefundAmt",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Cancel refund tracking",
                                                modifier = Modifier.size(12.dp)
                                            )
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = if (isSettled) refundGreenBg else refundOrangeBg,
                                            selectedLabelColor = if (isSettled) refundGreenFg else refundOrangeFg,
                                            selectedLeadingIconColor = if (isSettled) refundGreenFg else refundOrangeFg,
                                            selectedTrailingIconColor = if (isSettled) refundGreenFg else refundOrangeFg
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 28.dp)
                                    )
                                } else {
                                    FilterChip(
                                        selected = false,
                                        onClick = { awaitingRefund = true },
                                        label = { Text("Track Refund", style = MaterialTheme.typography.labelSmall) },
                                        leadingIcon = {
                                            Icon(Icons.Default.HourglassTop, contentDescription = null, modifier = Modifier.size(12.dp), tint = refundOrangeFg)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            labelColor = refundOrangeFg
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 28.dp)
                                    )
                                }
                            }

                            // Refund Link Chip (for income)
                            if (selectedType == TransactionTypeOption.INCOME) {
                                val activeClaim = remember(linkedRefundClaimId, pendingRefunds) {
                                    pendingRefunds.firstOrNull { it.id == linkedRefundClaimId }
                                }
                                val payeeName = linkedClaimPayeeName ?: activeClaim?.payeeName ?: "Expense"
                                val displayMinor = refundAmount ?: activeClaim?.expectedAmount?.amountMinor
                                val formattedRefundAmt = if (displayMinor != null && displayMinor > 0) {
                                    " (${currencyFormatter.formatMoney(Money(currentCurrency, displayMinor))})"
                                } else ""
                                val linkGreenBg = if (isDarkTheme) Color(0xFF1B3A24) else Color(0xFFE8F5E9)
                                val linkGreenFg = if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)

                                if (linkedRefundClaimId != null) {
                                    InputChip(
                                        selected = true,
                                        onClick = { showRefundLinkDialog = true },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Undo,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = "Refund for: $payeeName$formattedRefundAmt",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Unlink refund",
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clickable {
                                                        linkedRefundClaimId = null
                                                        linkedClaimPayeeName = null
                                                        refundAmount = null
                                                    }
                                            )
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = linkGreenBg,
                                            selectedLabelColor = linkGreenFg,
                                            selectedLeadingIconColor = linkGreenFg,
                                            selectedTrailingIconColor = linkGreenFg
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 28.dp)
                                    )
                                } else if (pendingRefunds.isNotEmpty()) {
                                    FilterChip(
                                        selected = false,
                                        onClick = { showRefundLinkDialog = true },
                                        label = {
                                            Text(
                                                text = "Link to Refund (${pendingRefunds.size})",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Undo,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = linkGreenFg
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = if (isDarkTheme) Color(0xFF16291D) else Color(0xFFF1F8E9),
                                            labelColor = linkGreenFg
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 28.dp)
                                    )
                                }
                            }

                            // Tags Chips
                            selectedTags.forEach { tag ->
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        selectedTags = selectedTags.filter { it.id != tag.id }
                                    },
                                    label = { Text("#${tag.label}", style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove tag",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 28.dp)
                                )
                            }

                            InputChip(
                                selected = false,
                                onClick = { showTagSheet = true },
                                label = { Text("Tag", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp))
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.heightIn(min = 28.dp)
                            )
                        }
                    }

                    // Notes / Comment Row
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Notes,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.notes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                                if (comment.isEmpty()) {
                                    Text(
                                        text = "Add note or description...",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                    )
                                }
                                BasicTextField(
                                    value = comment,
                                    onValueChange = { comment = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    minLines = 1,
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (comment.isNotEmpty()) {
                            IconButton(
                                onClick = { comment = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "Clear notes",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Attachments Row (Square Strip)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Attachments",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AttachmentSquareStrip(
                            attachments = attachments,
                            onAddAttachment = { showAttachmentSourceDialog = true },
                            onRemove = { removedUri ->
                                attachments = attachments - removedUri
                                pictureUri = attachments.firstOrNull()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    // Attachment Source Modal Bottom Sheet
    if (showAttachmentSourceDialog) {
        ModalBottomSheet(
            onDismissRequest = { showAttachmentSourceDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add Attachment",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAttachmentSourceDialog = false
                            launchCamera()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_menu_camera),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Take Photo",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Use device camera to snap receipt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAttachmentSourceDialog = false
                            launchGallery()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Choose from Gallery",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Select photos from your gallery",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAttachmentSourceDialog = false
                            launchDocument()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = Color(0xFFD32F2F),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "PDF / Document",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Select PDF bills, statements or files",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }


    // DatePicker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) {
                    Text(stringResource(android.R.string.ok), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(android.R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // TimePicker Dialog
    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute
        )
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TimePicker(state = timePickerState)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showTimePicker = false }) {
                            Text(stringResource(android.R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = {
                            time = LocalTime.of(timePickerState.hour, timePickerState.minute)
                            showTimePicker = false
                        }) {
                            Text(stringResource(android.R.string.ok), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
        }
    }

    // Tags Selection Dialog
    if (showTagSheet) {
        Dialog(
            onDismissRequest = { showTagSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                TagsScreen(
                    action = ManageAction.SELECT_MAPPING,
                    tags = currentAllTags,
                    selectedTagIds = selectedTags.map { it.id }.toSet(),
                    onToggleSelectTag = { tagId ->
                        val tag = currentAllTags.find { it.id == tagId }
                        if (tag != null) {
                            selectedTags = if (selectedTags.any { it.id == tagId }) {
                                selectedTags.filter { it.id != tagId }
                            } else {
                                selectedTags + tag
                            }
                        }
                    },
                    onAddTag = { label ->
                        val newTag = onAddTag(label)
                        if (newTag != null) {
                            if (currentAllTags.none { it.id == newTag.id }) {
                                currentAllTags = currentAllTags + newTag
                            }
                            if (selectedTags.none { it.id == newTag.id }) {
                                selectedTags = selectedTags + newTag
                            }
                        }
                    },
                    onUpdateTag = { _, _, _ -> },
                    onDeleteTag = {},
                    onConfirm = { showTagSheet = false },
                    onClose = { showTagSheet = false }
                )
            }
        }
    }

    // Category Selection Dialog
    if (showCategoryPicker) {
        Dialog(
            onDismissRequest = { showCategoryPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                CategoryPickerDialog(
                    categories = loadedCategories,
                    selectedCategoryId = selectedCategoryId,
                    currentType = if (selectedType == TransactionTypeOption.INCOME) FLAG_INCOME else FLAG_EXPENSE,
                    onCategorySelected = { catId, catPath, catIcon ->
                        selectedCategoryId = catId
                        selectedCategoryPath = catPath
                        selectedCategoryIcon = catIcon
                        showCategoryPicker = false
                    },
                    onDismissRequest = { showCategoryPicker = false },
                    onOpenManageCategories = openManageCategories
                )
            }
        }
    }
}

@Composable
fun CategoryIconBadge(
    icon: String?,
    color: Int?,
    type: Byte = FLAG_EXPENSE,
    size: androidx.compose.ui.unit.Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val typeColor = when (type) {
        FLAG_EXPENSE -> LocalColors.current.expense
        FLAG_INCOME -> LocalColors.current.income
        FLAG_TRANSFER -> LocalColors.current.transfer
        else -> MaterialTheme.colorScheme.primary
    }
    val tintColor = color?.let { Color(it) } ?: typeColor

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tintColor.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        if (!icon.isNullOrBlank()) {
            org.totschnig.myexpenses.compose.Icon(
                icon = icon,
                color = tintColor,
                size = (size.value * 0.55f).sp,
                modifier = Modifier.size((size.value * 0.6f).dp)
            )
        } else {
            Icon(
                imageVector = Icons.Default.Category,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size((size.value * 0.55f).dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerDialog(
    categories: List<Category>,
    selectedCategoryId: Long?,
    currentType: Byte,
    onCategorySelected: (Long?, String?, String?) -> Unit,
    onDismissRequest: () -> Unit,
    onOpenManageCategories: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTypeFilter by rememberSaveable { mutableStateOf<Byte?>(currentType) }
    val expandedIds = remember { mutableStateListOf<Long>() }

    val allFlat = remember(categories) {
        categories.flatMap { it.flatten() }
    }

    val searchResults = remember(searchQuery, selectedTypeFilter, allFlat) {
        if (searchQuery.isBlank()) emptyList()
        else {
            val q = searchQuery.trim().lowercase()
            allFlat.filter { cat ->
                (selectedTypeFilter == null || cat.typeFlags == selectedTypeFilter || cat.typeFlags == FLAG_NEUTRAL) &&
                (cat.label.lowercase().contains(q) || cat.path.lowercase().contains(q))
            }
        }
    }

    val filteredRoots = remember(categories, selectedTypeFilter) {
        categories.filter { cat ->
            selectedTypeFilter == null || cat.typeFlags == selectedTypeFilter || cat.typeFlags == FLAG_NEUTRAL
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.select_category), fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onOpenManageCategories) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Manage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Search TextField
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search categories and subcategories...") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            // Type Filter Chips: All | Expense | Income
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedTypeFilter == null,
                    onClick = { selectedTypeFilter = null },
                    label = { Text("All") },
                    shape = RoundedCornerShape(10.dp)
                )
                FilterChip(
                    selected = selectedTypeFilter == FLAG_EXPENSE,
                    onClick = { selectedTypeFilter = FLAG_EXPENSE },
                    label = { Text(stringResource(R.string.expense)) },
                    shape = RoundedCornerShape(10.dp)
                )
                FilterChip(
                    selected = selectedTypeFilter == FLAG_INCOME,
                    onClick = { selectedTypeFilter = FLAG_INCOME },
                    label = { Text(stringResource(R.string.income)) },
                    shape = RoundedCornerShape(10.dp)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            // Category List / Tree
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                // Option to unmap / clear category
                item(key = "unmapped_root") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onCategorySelected(null, null, null)
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedCategoryId == null) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                            }
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.unmapped),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selectedCategoryId == null) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (searchQuery.isNotBlank()) {
                    // Search results mode (flat)
                    if (searchResults.isEmpty()) {
                        item(key = "empty_search") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No matching categories found",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(searchResults, key = { "search_${it.id}" }) { cat ->
                            CategorySearchResultRow(
                                category = cat,
                                isSelected = selectedCategoryId == cat.id,
                                onClick = {
                                    onCategorySelected(cat.id, cat.path, cat.icon)
                                }
                            )
                        }
                    }
                } else {
                    // Tree mode
                    if (filteredRoots.isEmpty()) {
                        item(key = "empty_tree") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No categories available",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        filteredRoots.forEach { rootCat ->
                            renderCategoryTreeItem(
                                category = rootCat,
                                level = 0,
                                selectedCategoryId = selectedCategoryId,
                                expandedIds = expandedIds,
                                onToggleExpand = { id ->
                                    if (expandedIds.contains(id)) {
                                        expandedIds.remove(id)
                                    } else {
                                        expandedIds.add(id)
                                    }
                                },
                                onSelect = { cat ->
                                    onCategorySelected(cat.id, cat.path, cat.icon)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySearchResultRow(
    category: Category,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            }
        ),
        shape = RoundedCornerShape(10.dp),
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(
                icon = category.icon,
                color = category.color,
                type = category.typeFlags,
                size = 32.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (category.path != category.label) {
                    Text(
                        text = category.path.replace(" : ", " > "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderCategoryTreeItem(
    category: Category,
    level: Int,
    selectedCategoryId: Long?,
    expandedIds: List<Long>,
    onToggleExpand: (Long) -> Unit,
    onSelect: (Category) -> Unit
) {
    val isExpanded = expandedIds.contains(category.id)
    val hasChildren = category.children.isNotEmpty()
    val isSelected = selectedCategoryId == category.id

    item(key = "tree_${category.id}") {
        CategoryTreeNodeRow(
            category = category,
            level = level,
            isSelected = isSelected,
            isExpanded = isExpanded,
            hasChildren = hasChildren,
            onToggleExpand = { onToggleExpand(category.id) },
            onSelect = { onSelect(category) }
        )
    }

    if (hasChildren && isExpanded) {
        category.children.forEach { child ->
            renderCategoryTreeItem(
                category = child,
                level = level + 1,
                selectedCategoryId = selectedCategoryId,
                expandedIds = expandedIds,
                onToggleExpand = onToggleExpand,
                onSelect = onSelect
            )
        }
    }
}

@Composable
private fun CategoryTreeNodeRow(
    category: Category,
    level: Int,
    isSelected: Boolean,
    isExpanded: Boolean,
    hasChildren: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit
) {
    val indent = (level * 20).dp

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent)
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                if (hasChildren) {
                    onToggleExpand()
                } else {
                    onSelect()
                }
            },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else if (level == 0) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
            }
        ),
        shape = RoundedCornerShape(10.dp),
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(
                icon = category.icon,
                color = category.color,
                type = category.typeFlags,
                size = 32.dp
            )

            Spacer(Modifier.width(10.dp))

            // Label & subcategory count
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (level == 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (hasChildren) {
                    Text(
                        text = "${category.children.size} subcategories",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // If has children, show direct Select button AND Expand/Collapse chevron
            if (hasChildren) {
                IconButton(
                    onClick = onSelect,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Select this category",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        if (isExpanded) Icons.Default.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun AttachmentSquareStrip(
    attachments: List<Uri>,
    onAddAttachment: () -> Unit,
    onRemove: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val pdfBgColor = if (isDarkTheme) Color(0xFF3A1A1E) else Color(0xFFFFEBEE)
    val pdfBorderColor = if (isDarkTheme) Color(0xFF7F333B) else Color(0xFFFFCDD2)
    val pdfAccentColor = if (isDarkTheme) Color(0xFFEF9A9A) else Color(0xFFD32F2F)
    var previewImageUri by remember { mutableStateOf<Uri?>(null) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        attachments.forEach { uri ->
            val normalizedUri = remember(uri) {
                try {
                    org.totschnig.myexpenses.util.AppDirHelper.ensureContentUri(uri, context)
                } catch (_: Exception) {
                    uri
                }
            }
            val mimeType = remember(normalizedUri) {
                try {
                    context.contentResolver.getType(normalizedUri)
                        ?: org.totschnig.myexpenses.util.io.getMimeType(normalizedUri.lastPathSegment ?: "")
                        ?: "image/*"
                } catch (_: Exception) {
                    "image/*"
                }
            }
            val isImage = mimeType.startsWith("image")

            Box(
                modifier = Modifier.size(54.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isImage) MaterialTheme.colorScheme.surfaceContainerHighest else pdfBgColor)
                        .border(
                            1.dp,
                            if (isImage) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f) else pdfBorderColor,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            if (isImage) {
                                previewImageUri = normalizedUri
                            } else {
                                try {
                                    val viewIntent = SystemViewIntentProvider().getViewIntent(context, normalizedUri, mimeType).apply {
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        if (context !is Activity) {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    }
                                    context.startActivity(viewIntent)
                                } catch (e: Exception) {
                                    Timber.e(e, "Failed to open attachment viewer")
                                    android.widget.Toast.makeText(
                                        context,
                                        "No app found to open this file",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isImage) {
                        var thumbnail by remember(normalizedUri) { mutableStateOf<Bitmap?>(null) }
                        var isLoading by remember(normalizedUri) { mutableStateOf(true) }

                        LaunchedEffect(normalizedUri) {
                            isLoading = true
                            withContext(Dispatchers.IO) {
                                try {
                                    val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                        val source = ImageDecoder.createSource(context.contentResolver, normalizedUri)
                                        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                                            decoder.setTargetSampleSize(4)
                                        }
                                    } else {
                                        context.contentResolver.openInputStream(normalizedUri)?.use {
                                            BitmapFactory.decodeStream(it)
                                        }
                                    }
                                    thumbnail = decoded
                                } catch (_: Exception) {
                                    try {
                                        val file = PictureDirHelper.getFileForUri(context, normalizedUri)
                                        if (file.exists() && file.length() > 0) {
                                            thumbnail = BitmapFactory.decodeFile(file.absolutePath)
                                        }
                                    } catch (_: Exception) {}
                                } finally {
                                    isLoading = false
                                }
                            }
                        }

                        when {
                            isLoading -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            thumbnail != null -> Image(
                                bitmap = thumbnail!!.asImageBitmap(),
                                contentDescription = "Receipt thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "PDF Document",
                                tint = pdfAccentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pdfAccentColor
                                )
                            )
                        }
                    }
                }

                // Separate corner remove badge so tapping thumbnail reliably expands it
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .clickable { onRemove(uri) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove attachment",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        // Add attachment [+] square tile
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    RoundedCornerShape(8.dp)
                )
                .clickable(onClick = onAddAttachment),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add attachment",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }

        if (attachments.isEmpty()) {
            Text(
                text = "Add receipt or PDF",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable(onClick = onAddAttachment)
                    .padding(start = 4.dp)
            )
        }
    }

    // In-place fullscreen zoomable image preview so tapping an attached image works reliably inside the editor Dialog
    previewImageUri?.let { uriToPreview ->
        Dialog(
            onDismissRequest = { previewImageUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            org.totschnig.myexpenses.activity.SimpleImageViewerScreen(
                uri = uriToPreview,
                onBack = { previewImageUri = null },
                onShare = {
                    try {
                        val shareUri = org.totschnig.myexpenses.util.AppDirHelper.ensureContentUri(uriToPreview, context)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/*"
                            putExtra(Intent.EXTRA_STREAM, shareUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = Intent.createChooser(shareIntent, context.getString(R.string.share)).apply {
                            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(chooser)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to share attachment")
                    }
                }
            )
        }
    }
}

private fun copyUriToAppStorage(context: Context, sourceUri: Uri): Uri =
    PictureDirHelper.copyUriToAppStorage(context, sourceUri)


