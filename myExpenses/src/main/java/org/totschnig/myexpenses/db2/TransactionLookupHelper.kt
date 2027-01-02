package org.totschnig.myexpenses.db2

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.totschnig.myexpenses.provider.KEY_DESCRIPTION
import org.totschnig.myexpenses.provider.KEY_LABEL
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.TransactionProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared lookup helper for payment methods and accounts across receipt OCR and edit flows.
 */
@Singleton
class TransactionLookupHelper @Inject constructor(
    private val repository: Repository,
    private val repositoryBankAccount: RepositoryBankAccount,
) {
    private val contentResolver get() = repository.contentResolver

    suspend fun findMethodIdForLabel(label: String): Long? =
        findMethodIdWithFallbacks(label)

    /**
     * Resolves the first matching payment method ID from [labels] in priority order using a single query.
     */
    suspend fun findMethodIdWithFallbacks(vararg labels: String): Long? = withContext(Dispatchers.IO) {
        val candidates = labels.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (candidates.isEmpty()) return@withContext null
        try {
            val placeholders = candidates.joinToString(",") { "?" }
            val matches = HashMap<String, Long>(candidates.size)
            contentResolver.query(
                TransactionProvider.METHODS_URI,
                arrayOf(KEY_ROWID, KEY_LABEL),
                "$KEY_LABEL COLLATE NOCASE IN ($placeholders)",
                candidates.toTypedArray(),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val label = cursor.getString(1)?.lowercase() ?: continue
                    matches.putIfAbsent(label, id)
                }
            }
            candidates.firstNotNullOfOrNull { matches[it.lowercase()] }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun findAccountIdForHint(hint: String): Long? = withContext(Dispatchers.IO) {
        try {
            val cleanHint = hint.trim()
            if (cleanHint.length == 4 && cleanHint.all { it.isDigit() }) {
                repositoryBankAccount.getAllBankAccountDetails().first().find {
                    it.accountLast4?.equals(cleanHint, ignoreCase = true) == true
                }?.let { return@withContext it.accountId }
            }

            // 1. Direct match on label or description
            contentResolver.query(
                TransactionProvider.ACCOUNTS_URI,
                arrayOf(KEY_ROWID),
                "$KEY_LABEL LIKE ? OR $KEY_DESCRIPTION LIKE ?",
                arrayOf("%$cleanHint%", "%$cleanHint%"),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) return@withContext cursor.getLong(0)
            }

            // 2. Routing sponsors & Card aliases in India
            val normalizedHint = when {
                cleanHint.contains("Samsung", ignoreCase = true) || cleanHint.contains("Axis", ignoreCase = true) -> "ICICI"
                cleanHint.contains("Coral", ignoreCase = true) || cleanHint.contains("Visa", ignoreCase = true) -> "Coral"
                cleanHint.contains("Amazon", ignoreCase = true) -> "Amazon"
                else -> cleanHint
            }
            if (!normalizedHint.equals(cleanHint, ignoreCase = true)) {
                contentResolver.query(
                    TransactionProvider.ACCOUNTS_URI,
                    arrayOf(KEY_ROWID),
                    "$KEY_LABEL LIKE ? OR $KEY_DESCRIPTION LIKE ?",
                    arrayOf("%$normalizedHint%", "%$normalizedHint%"),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) return@withContext cursor.getLong(0)
                }
            }
            null
        } catch (_: Exception) {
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
        } catch (_: Exception) {
            null
        }
    }
}
