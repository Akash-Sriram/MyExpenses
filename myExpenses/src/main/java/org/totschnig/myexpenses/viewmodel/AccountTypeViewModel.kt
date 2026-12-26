package org.totschnig.myexpenses.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.totschnig.myexpenses.db2.addAccountType
import org.totschnig.myexpenses.db2.deleteAccountType
import org.totschnig.myexpenses.db2.getAccountTypes
import org.totschnig.myexpenses.db2.saveAccountTypeOrder
import org.totschnig.myexpenses.db2.saveSelectedAccountsForType
import org.totschnig.myexpenses.db2.updateAccountType
import org.totschnig.myexpenses.model.AccountType
import org.totschnig.myexpenses.provider.KEY_SEALED
import org.totschnig.myexpenses.provider.TransactionProvider.Companion.ACCOUNT_TYPES_URI

data class AccountTypesUiState(
    val isLoading: Boolean = false,
    val accountTypes: List<AccountType> = emptyList(),
    val editingAccountType: AccountType? = null, // For editing an existing one
    val selectingAccountsForType: Pair<AccountType, List<AccountForSelection>>? = null
)

class AccountTypeViewModel(application: Application) : ContentResolvingAndroidViewModel(application) {

    private val editingAccountType = MutableStateFlow<AccountType?>(null)
    private val selectingAccountsForType = MutableStateFlow<Pair<AccountType, List<AccountForSelection>>?>(null)

    val uiState: StateFlow<AccountTypesUiState> by lazy {
        combine(
            repository.getAccountTypes(),
            editingAccountType,
            selectingAccountsForType
        ) { accountTypes, editingAccountType, selectingAccounts ->
            AccountTypesUiState(
                accountTypes = accountTypes,
                editingAccountType = editingAccountType,
                selectingAccountsForType = selectingAccounts
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribedWithTimeout, AccountTypesUiState(isLoading = true))
    }

    fun onAdd() {
        editingAccountType.update {
            AccountType(name = "")
        }
    }

    fun onEdit(accountType: AccountType) {
        editingAccountType.update { accountType }
    }

    fun onDialogDismiss() {
        editingAccountType.update { null }
        selectingAccountsForType.update { null }
    }

    fun onStartSelection(accountType: AccountType) {
        viewModelScope.launch(coroutineDispatcher) {
            val accounts = accountsMinimal(
                query = "$KEY_SEALED = 0",
                withAggregates = false
            ).first().filter { it.flag?.isVisible != false }
            selectingAccountsForType.update {
                accountType to accounts.map {
                    AccountForSelection(
                        id = it.id,
                        label = it.label,
                        selected = it.type?.id == accountType.id
                    )
                }
            }
        }
    }

    fun onSaveSelection(selected: Set<Long>) {
        val currentSelection = selectingAccountsForType.value ?: return
        val targetType = currentSelection.first
        selectingAccountsForType.update { null }
        viewModelScope.launch(coroutineDispatcher) {
            repository.saveSelectedAccountsForType(targetType.id, selected)
            contentResolver.notifyChange(ACCOUNT_TYPES_URI, null, 0)
        }
    }

    fun onSave(
        name: String,
        isAsset: Boolean,
        supportsReconciliation: Boolean
    ) {
        val currentEditingType = editingAccountType.value ?: return
        viewModelScope.launch(coroutineDispatcher) {

            if (currentEditingType.id > 0) {
                val resolvedName = if (currentEditingType.isPredefined &&
                    name.trim() == currentEditingType.title(localizedContext)
                ) {
                    currentEditingType.name
                } else {
                    name.trim()
                }
                val updatedType = currentEditingType.copy(
                    name = resolvedName,
                    isAsset = isAsset,
                    supportsReconciliation = supportsReconciliation
                )
                repository.updateAccountType(updatedType)
            } else {
                // Add new
                val newType = AccountType(
                    name = name,
                    isAsset = isAsset,
                    supportsReconciliation = supportsReconciliation
                )
                repository.addAccountType(newType)
            }
            onDialogDismiss()
        }
    }

    fun onDelete(accountType: AccountType) {
        viewModelScope.launch(coroutineDispatcher) {
            repository.deleteAccountType(accountType.id)
        }
    }

    fun onSortOrderConfirmed(sortedIds: LongArray) {
        repository.saveAccountTypeOrder(sortedIds)
    }
}
