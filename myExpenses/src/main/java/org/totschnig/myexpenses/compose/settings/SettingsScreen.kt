package org.totschnig.myexpenses.compose.settings

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.BuildConfig
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.Action
import org.totschnig.myexpenses.activity.ManageAccountFlags
import org.totschnig.myexpenses.activity.ManageAccountTypes
import org.totschnig.myexpenses.activity.ManageCategories
import org.totschnig.myexpenses.activity.ManageMethods
import org.totschnig.myexpenses.activity.ManageParties
import org.totschnig.myexpenses.activity.ManageTags
import org.totschnig.myexpenses.activity.MyExpensesV2
import org.totschnig.myexpenses.compose.backup.ModernRestoreBottomSheet
import org.totschnig.myexpenses.dialog.AppUpdateDialogFragment
import org.totschnig.myexpenses.util.updater.AppUpdateManager
import org.totschnig.myexpenses.viewmodel.BackupOperationState
import org.totschnig.myexpenses.viewmodel.SettingsBackupSnapshot
import org.totschnig.myexpenses.viewmodel.SettingsViewModel2
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GreenAccent = Color(0xFF2E7D32)
private val BlueAccent = Color(0xFF1565C0)
private val PurpleAccent = Color(0xFF6A1B9A)
private val AmberAccent = Color(0xFFE65100)
private val TealAccent = Color(0xFF00796B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel2,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val theme by viewModel.theme.collectAsState()
    val deviceLock by viewModel.deviceLockScreen.collectAsState()
    val secureWindow by viewModel.secureWindow.collectAsState()
    val hideBalances by viewModel.hideBalances.collectAsState()
    val autoBackup by viewModel.autoBackup.collectAsState()
    val backupLocation by viewModel.backupLocation.collectAsState()
    val snapshots by viewModel.backupSnapshots.collectAsState()
    val backupOpState by viewModel.backupOpState.collectAsState()

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.setBackupFolder(uri)
        }
    }

    var showRestoreSheet by remember { mutableStateOf(false) }
    var restoreSheetUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Appearance Section
            item(key = "appearance_section") {
                SettingsCard(title = "Appearance", icon = Icons.Default.SettingsBrightness, iconTint = PurpleAccent) {
                    Text(
                        text = "Theme Preference",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SegmentedButton(
                            selected = theme == "auto",
                            onClick = { viewModel.setTheme("auto") },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.SettingsBrightness,
                                    contentDescription = null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                )
                            },
                            label = { Text("System", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                        SegmentedButton(
                            selected = theme == "light",
                            onClick = { viewModel.setTheme("light") },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.LightMode,
                                    contentDescription = null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                )
                            },
                            label = { Text("Light", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                        SegmentedButton(
                            selected = theme == "dark",
                            onClick = { viewModel.setTheme("dark") },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.DarkMode,
                                    contentDescription = null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                )
                            },
                            label = { Text("Dark", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            // 2. General & Accounts Section
            item(key = "general_section") {
                SettingsCard(title = "General & Accounts", icon = Icons.Default.AccountBalance, iconTint = BlueAccent) {
                    NavigationSettingTile(
                        icon = Icons.Default.Category,
                        title = "Manage Categories",
                        subtitle = "Customize expense & income hierarchies",
                        onClick = { context.startActivity(Intent(context, ManageCategories::class.java)) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    NavigationSettingTile(
                        icon = Icons.Default.Payment,
                        title = "Manage Payment Methods",
                        subtitle = "UPI, Credit Cards, Net Banking, Cash",
                        onClick = { context.startActivity(Intent(context, ManageMethods::class.java)) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    NavigationSettingTile(
                        icon = Icons.Default.AccountBalanceWallet,
                        title = "Manage Account Types",
                        subtitle = "Bank, Cash, Credit Card, Wallet, Loan",
                        onClick = { context.startActivity(Intent(context, ManageAccountTypes::class.java)) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    NavigationSettingTile(
                        icon = Icons.Default.Flag,
                        title = "Manage Account Flags",
                        subtitle = "Favorite, Inactive, and custom account flags",
                        onClick = { context.startActivity(Intent(context, ManageAccountFlags::class.java)) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    NavigationSettingTile(
                        icon = Icons.AutoMirrored.Filled.Label,
                        title = "Manage Tags",
                        subtitle = "Custom tags for transaction tracking",
                        onClick = {
                            context.startActivity(
                                Intent(context, ManageTags::class.java).apply {
                                    action = Action.MANAGE.name
                                }
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    NavigationSettingTile(
                        icon = Icons.Default.Contacts,
                        title = "Payees",
                        subtitle = "Manage merchant and payee names",
                        onClick = { context.startActivity(Intent(context, ManageParties::class.java)) }
                    )
                }
            }

            // 3. Security & App Lock Section
            item(key = "security_section") {
                SettingsCard(title = "Security & Privacy", icon = Icons.Default.Security, iconTint = PurpleAccent) {
                    SwitchSettingTile(
                        title = "Biometric / Device Screen Lock",
                        subtitle = "Require device PIN, pattern, or fingerprint to open app",
                        checked = deviceLock,
                        onCheckedChange = { viewModel.setDeviceLockScreen(it) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    SwitchSettingTile(
                        title = "Secure Screen in Recents",
                        subtitle = "Mask financial details in app switcher and block unauthorized screenshots",
                        checked = secureWindow,
                        onCheckedChange = { viewModel.setSecureWindow(it) }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    SwitchSettingTile(
                        title = "Hide Balances & Micro-Totals",
                        subtitle = "Hide current balance at top and group running totals in transaction list for privacy",
                        checked = hideBalances,
                        onCheckedChange = { viewModel.setHideBalances(it) }
                    )
                }
            }

            // 4. Backup & Data Safety Section (3-Snapshot Retention System)
            item(key = "backup_section") {
                SettingsCard(title = "Backup & Data Safety", icon = Icons.Default.Storage, iconTint = AmberAccent) {
                    Text(
                        text = "Automated daily routine creates fast incremental snapshots with media sync and verified full backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Backup Storage Location Tile
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_folder),
                                    contentDescription = null,
                                    tint = AmberAccent,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Backup Folder",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (backupLocation?.isDefault == false) GreenAccent.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = if (backupLocation?.isDefault == false) "Custom" else "Default",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (backupLocation?.isDefault == false) GreenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = backupLocation?.displayName ?: "Default App Storage",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        try {
                                            pickFolderLauncher.launch(backupLocation?.uri)
                                        } catch (_: Exception) {
                                            pickFolderLauncher.launch(null)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_folder),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Choose Folder", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                if (backupLocation?.isDefault == false) {
                                    OutlinedButton(
                                        onClick = { viewModel.setBackupFolder(null) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Reset", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Backup Now Action Button (Full ZIP Backup)
                    Button(
                        onClick = { viewModel.performBackupNow() },
                        enabled = backupOpState !is BackupOperationState.InProgress,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (backupOpState is BackupOperationState.InProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Creating Backup…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(imageVector = Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Create Full Backup",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { viewModel.performIncrementalBackup() },
                        enabled = backupOpState !is BackupOperationState.InProgress,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Quick DB Snapshot",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Operation state alert
                    when (val state = backupOpState) {
                        is BackupOperationState.Success -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GreenAccent.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GreenAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        is BackupOperationState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.message,
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                        else -> {}
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Verified Backups & Snapshots (${snapshots.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    if (snapshots.isEmpty()) {
                        Text(
                            text = "No backup snapshots created yet. Tap 'Create Verified Backup Now' above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        snapshots.forEach { snapshot ->
                            SnapshotItemCard(snapshot = snapshot, onRestore = {
                                restoreSheetUri = snapshot.uri
                                showRestoreSheet = true
                            })
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            restoreSheetUri = null
                            showRestoreSheet = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Restore from File / Drive",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    SwitchSettingTile(
                        title = "Automated Daily Backup",
                        subtitle = "Creates both incremental snapshots (with media sync) and verified full archives daily",
                        checked = autoBackup,
                        onCheckedChange = { viewModel.setAutoBackup(it) }
                    )
                }
            }

            // 5. About & Updates Section
            item(key = "about_section") {
                SettingsCard(title = "About & Updates", icon = Icons.Default.Info, iconTint = TealAccent) {
                    // App Information Tile
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_myexpenses_background),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize()
                            )
                            Image(
                                painter = painterResource(id = R.drawable.ic_myexpenses_foreground),
                                contentDescription = null,
                                modifier = Modifier.requiredSize(66.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "My Expenses",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = TealAccent.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TealAccent
                                    )
                                }
                            }
                            Text(
                                text = "Build ${BuildConfig.VERSION_CODE} • Open Source Edition",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                    // Check for Updates Action Tile
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isCheckingUpdate) {
                                if (BuildConfig.DEBUG) {
                                    Toast.makeText(context, "Update check disabled in debug builds", Toast.LENGTH_SHORT).show()
                                    return@clickable
                                }
                                coroutineScope.launch {
                                    isCheckingUpdate = true
                                    val result = AppUpdateManager.checkUpdate(context)
                                    isCheckingUpdate = false
                                    result.fold(
                                        onSuccess = { releaseInfo ->
                                            if (releaseInfo != null) {
                                                val fragmentActivity = context as? FragmentActivity
                                                if (fragmentActivity != null) {
                                                    AppUpdateDialogFragment.newInstance(releaseInfo)
                                                        .show(fragmentActivity.supportFragmentManager, AppUpdateDialogFragment.FRAGMENT_TAG)
                                                } else {
                                                    Toast.makeText(context, "Update available: ${releaseInfo.tagName}", Toast.LENGTH_LONG).show()
                                                }
                                            } else {
                                                Toast.makeText(context, "App is up to date (v${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onFailure = { error ->
                                            Toast.makeText(context, "Update check failed: ${error.localizedMessage ?: "Network error"}", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Check for Updates",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isCheckingUpdate) "Checking GitHub for updates..." else "Check GitHub for the latest release",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = TealAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showRestoreSheet) {
        ModernRestoreBottomSheet(
            onDismissRequest = {
                showRestoreSheet = false
                restoreSheetUri = null
            },
            onRestartApp = {
                (context as? android.app.Activity)?.let { activity ->
                    (activity.application as? org.totschnig.myexpenses.MyApplication)?.invalidateHomeCurrency()
                    activity.finishAffinity()
                    val mainClass = (activity.application as? org.totschnig.myexpenses.MyApplication)?.prefHandler?.mainScreenClass
                        ?: MyExpensesV2::class.java
                    activity.startActivity(android.content.Intent(activity, mainClass).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    })
                }
            },
            initialUri = restoreSheetUri
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun NavigationSettingTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SwitchSettingTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
            )
        )
    }
}

@Composable
private fun SnapshotItemCard(
    snapshot: SettingsBackupSnapshot,
    onRestore: () -> Unit
) {
    val dateStr = remember(snapshot.lastModified) {
        val dt = Instant.ofEpochMilli(snapshot.lastModified).atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault()).format(dt)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (snapshot.isFullArchive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            GreenAccent.copy(alpha = 0.15f)
                        }
                    ) {
                        Text(
                            text = if (snapshot.isFullArchive) "Full Backup" else "DB Snapshot",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (snapshot.isFullArchive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                GreenAccent
                            }
                        )
                    }
                    Text(
                        text = snapshot.formattedSize,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = snapshot.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            TextButton(
                onClick = onRestore,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Restore",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
