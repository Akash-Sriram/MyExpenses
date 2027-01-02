package org.totschnig.myexpenses.db2

import android.content.ContentUris
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.totschnig.myexpenses.provider.KEY_IBAN
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.TransactionProvider
import org.totschnig.myexpenses.util.upi.UpiReceiptParser
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for resolving, matching, and looking up Payees
 * by UPI ID / IBAN or normalized name across receipt OCR and transaction editing.
 */
@Singleton
class PayeeResolver @Inject constructor(
    private val repository: Repository
) {
    private val contentResolver get() = repository.contentResolver

    suspend fun resolvePayeeId(name: String, upiId: String? = null): Long? = withContext(Dispatchers.IO) {
        val cleanName = UpiReceiptParser.cleanPayee(name)
        val cleanUpi = upiId?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName.isBlank() && cleanUpi == null) return@withContext null

        try {
            // 1. Exact UPI ID / IBAN match first (disambiguates payees with similar names)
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

            fun findCompatiblePayee(
                selection: String,
                selectionArgs: Array<String>,
                sortOrder: String? = null
            ): Long? {
                contentResolver.query(
                    TransactionProvider.PAYEES_URI,
                    arrayOf(KEY_ROWID, KEY_IBAN),
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val existingIban = (if (cursor.isNull(1)) null else cursor.getString(1))
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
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
                ContentUris.withAppendedId(TransactionProvider.PAYEES_URI, payeeId),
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
        } catch (_: Exception) {
            null
        }
    }
}
