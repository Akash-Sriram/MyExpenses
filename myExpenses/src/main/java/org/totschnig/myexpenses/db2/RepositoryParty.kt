package org.totschnig.myexpenses.db2

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import androidx.annotation.VisibleForTesting
import androidx.core.database.getLongOrNull
import androidx.core.database.getStringOrNull
import app.cash.copper.flow.observeQuery
import kotlinx.coroutines.flow.Flow
import org.totschnig.myexpenses.model2.Party
import org.totschnig.myexpenses.provider.KEY_IBAN
import org.totschnig.myexpenses.provider.KEY_PARENTID
import org.totschnig.myexpenses.provider.KEY_PAYEE_NAME
import org.totschnig.myexpenses.provider.KEY_ROWID
import org.totschnig.myexpenses.provider.TransactionProvider
import org.totschnig.myexpenses.provider.TransactionProvider.Companion.METHOD_CLEANUP_UNUSED_PAYEES
import org.totschnig.myexpenses.provider.TransactionProvider.Companion.PAYEES_URI
import org.totschnig.myexpenses.provider.mapToMap
import org.totschnig.myexpenses.util.crashreporting.CrashHandler

fun Repository.createParty(party: Party) = contentResolver.createParty(party)
fun Repository.createParty(party: String) = Party.create(name = party)
    ?.let { contentResolver.createParty(it) }

fun Repository.saveParty(party: Party) {
    contentResolver.update(
        ContentUris.withAppendedId(PAYEES_URI, party.id),
        party.asContentValues,
        null,
        null
    )
}

/**
 * Looks for a party by name and iban
 * @return id or null if not found
 */
fun Repository.findParty(party: Party) = contentResolver.findParty(party.name, party.iban)

fun Repository.findParty(name: String) = contentResolver.findParty(name)
fun Repository.requireParty(name: String) = contentResolver.requireParty(name)

@VisibleForTesting
fun Repository.deleteParty(id: Long) {
    contentResolver.delete(ContentUris.withAppendedId(PAYEES_URI, id), null, null)
}

// legacy methods with ContentResolver receiver
fun ContentResolver.requireParty(name: String): Long? {
    return findParty(name) ?: Party.create(name = name)
        ?.let { createParty(it) }?.id
}

fun ContentResolver.createParty(party: Party) =
    insert(
        PAYEES_URI,
        party.asContentValues
    )?.let {
        party.copy(id = ContentUris.parseId(it))
    }.also {
        if (it == null) {
            CrashHandler.report(
                Exception("failed to create party")
            )
        }
    }

fun ContentResolver.findParty(party: String, iban: String? = null): Long? {
    val trimmedParty = party.trim()
    if (trimmedParty.isEmpty()) return null
    val cleanIban = iban?.trim()?.takeIf { it.isNotEmpty() }

    // 1. Direct match with COLLATE NOCASE
    query(
        PAYEES_URI,
        arrayOf(KEY_ROWID),
        "$KEY_PAYEE_NAME = ? COLLATE NOCASE AND $KEY_IBAN " + if (cleanIban == null) "IS NULL" else "= ? COLLATE NOCASE",
        if (cleanIban == null) arrayOf(trimmedParty) else arrayOf(trimmedParty, cleanIban),
        null
    )?.use { if (it.moveToFirst()) return it.getLong(0) }

    // 2. Space-normalized match (e.g. "Hunger Box" vs "Hungerbox")
    val noSpaces = trimmedParty.replace(" ", "")
    query(
        PAYEES_URI,
        arrayOf(KEY_ROWID),
        "REPLACE($KEY_PAYEE_NAME, ' ', '') = ? COLLATE NOCASE AND $KEY_IBAN " + if (cleanIban == null) "IS NULL" else "= ? COLLATE NOCASE",
        if (cleanIban == null) arrayOf(noSpaces) else arrayOf(noSpaces, cleanIban),
        null
    )?.use { if (it.moveToFirst()) return it.getLong(0) }

    return null
}

fun ContentResolver.requireRootParty(name: String, iban: String? = null): Long? {
    val rawTrimmed = name.replace(Regex("""[\r\n]+"""), " ").replace(Regex("""\s+"""), " ").trim()
    if (rawTrimmed.isEmpty()) return null
    val clean = org.totschnig.myexpenses.util.upi.UpiReceiptParser.cleanPayee(rawTrimmed).ifBlank { rawTrimmed }
    val cleanIban = iban?.trim()?.takeIf { it.isNotEmpty() }

    // 0. If UPI ID / IBAN is provided, exact IBAN match takes priority
    if (cleanIban != null) {
        val ibanMatchId = query(
            PAYEES_URI,
            arrayOf(KEY_ROWID, KEY_PARENTID),
            "$KEY_IBAN = ? COLLATE NOCASE",
            arrayOf(cleanIban),
            null
        )?.use {
            if (it.moveToFirst()) {
                val parentCol = it.getColumnIndex(KEY_PARENTID)
                if (parentCol != -1 && !it.isNull(parentCol)) it.getLong(parentCol) else it.getLong(0)
            } else null
        }
        if (ibanMatchId != null) return ibanMatchId
    }

    // 1. Look for root party (parent_id IS NULL) with clean name or raw name (case-insensitive)
    for (candidate in listOf(clean, rawTrimmed).distinct()) {
        val rootId = query(
            PAYEES_URI,
            arrayOf(KEY_ROWID, KEY_IBAN),
            "$KEY_PAYEE_NAME = ? COLLATE NOCASE AND $KEY_PARENTID IS NULL",
            arrayOf(candidate),
            null
        )?.use {
            var matched: Long? = null
            while (it.moveToNext()) {
                val existingIban = if (it.isNull(1)) null else it.getString(1)?.trim()?.takeIf { s -> s.isNotEmpty() }
                if (cleanIban == null || existingIban == null || existingIban.equals(cleanIban, ignoreCase = true)) {
                    matched = it.getLong(0)
                    break
                }
            }
            matched
        }

        if (rootId != null) return rootId

        // Space-normalized match for root party (e.g. "Hunger Box" vs "Hungerbox")
        val noSpaces = candidate.replace(" ", "")
        val noSpaceId = query(
            PAYEES_URI,
            arrayOf(KEY_ROWID, KEY_IBAN),
            "REPLACE($KEY_PAYEE_NAME, ' ', '') = ? COLLATE NOCASE AND $KEY_PARENTID IS NULL",
            arrayOf(noSpaces),
            null
        )?.use {
            var matched: Long? = null
            while (it.moveToNext()) {
                val existingIban = if (it.isNull(1)) null else it.getString(1)?.trim()?.takeIf { s -> s.isNotEmpty() }
                if (cleanIban == null || existingIban == null || existingIban.equals(cleanIban, ignoreCase = true)) {
                    matched = it.getLong(0)
                    break
                }
            }
            matched
        }

        if (noSpaceId != null) return noSpaceId
    }

    // 2. Prefix match only for long/multi-word truncated merchant names (e.g. "TAMILNADU MUTTON" -> "TAMILNADU MUTTON AND CHICKEN")
    // Never let a short existing name (e.g. "Babu" or "Divya") swallow a fuller name (e.g. "Babu Enterprises" or "Divya M")
    val prefix = clean.replace(Regex("""(?i)\s+(?:and|&)\s*$"""), "").trim()
    if (prefix.length >= 8 && prefix.contains(" ")) {
        val prefixId = query(
            PAYEES_URI,
            arrayOf(KEY_ROWID, KEY_IBAN),
            "$KEY_PAYEE_NAME LIKE ? COLLATE NOCASE AND $KEY_PARENTID IS NULL",
            arrayOf("$prefix %"),
            "$KEY_ROWID ASC"
        )?.use {
            var matched: Long? = null
            while (it.moveToNext()) {
                val existingIban = if (it.isNull(1)) null else it.getString(1)?.trim()?.takeIf { s -> s.isNotEmpty() }
                if (cleanIban == null || existingIban == null || existingIban.equals(cleanIban, ignoreCase = true)) {
                    matched = it.getLong(0)
                    break
                }
            }
            matched
        }
        if (prefixId != null) return prefixId
    }

    // 3. If no root party, check if any party exists with this exact name (case-insensitive)
    if (cleanIban == null) {
        val anyId = findParty(clean) ?: findParty(rawTrimmed)
        if (anyId != null) return anyId
    }

    // 4. Create a new root party using the CLEAN name
    return Party.create(name = clean, iban = cleanIban)?.let { createParty(it) }?.id
}

fun ContentResolver.requireBranchParty(rootId: Long, name: String, iban: String?): Long {
    val cleanIban = iban?.trim()?.takeIf { it.isNotEmpty() } ?: return rootId
    val trimmedName = name.trim()

    // 1. If ANY payee in the database already has this IBAN/UPI ID (case-insensitive), return its ID immediately!
    val existingIbanPartyId = query(
        PAYEES_URI,
        arrayOf(KEY_ROWID),
        "$KEY_IBAN = ? COLLATE NOCASE",
        arrayOf(cleanIban),
        null
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    if (existingIbanPartyId != null) return existingIbanPartyId

    // 2. Check if a branch under rootId already exists with this IBAN/UPI ID
    val branchId = query(
        PAYEES_URI,
        arrayOf(KEY_ROWID),
        "$KEY_PARENTID = ? AND $KEY_IBAN = ? COLLATE NOCASE",
        arrayOf(rootId.toString(), cleanIban),
        null
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    if (branchId != null) return branchId

    // 3. Check if the root party itself already has this exact IBAN or has NO IBAN yet
    val rootPartyIban = query(
        ContentUris.withAppendedId(PAYEES_URI, rootId),
        arrayOf(KEY_ROWID, KEY_IBAN),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val ibanIndex = cursor.getColumnIndex(KEY_IBAN)
            if (ibanIndex != -1 && !cursor.isNull(ibanIndex)) cursor.getString(ibanIndex) else null
        } else null
    }

    if (rootPartyIban == null) {
        // Root has no IBAN yet! Attach this IBAN directly to the root party instead of creating an extra branch
        val values = ContentValues().apply { put(KEY_IBAN, cleanIban) }
        update(ContentUris.withAppendedId(PAYEES_URI, rootId), values, null, null)
        return rootId
    } else if (rootPartyIban.equals(cleanIban, ignoreCase = true)) {
        return rootId
    }

    // 4. Guard against UNIQUE constraint failure: check if (trimmedName, cleanIban) already exists
    val duplicatePairId = query(
        PAYEES_URI,
        arrayOf(KEY_ROWID),
        "$KEY_PAYEE_NAME = ? COLLATE NOCASE AND $KEY_IBAN = ? COLLATE NOCASE",
        arrayOf(trimmedName, cleanIban),
        null
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    if (duplicatePairId != null) return duplicatePairId

    // 5. Create a new child branch payee linked to rootId
    val branchParty = Party.create(
        name = trimmedName,
        iban = cleanIban,
        parentId = rootId
    )
    return branchParty?.let { createParty(it) }?.id ?: rootId
}

fun ContentResolver.getRootPartyId(partyId: Long): Long? = query(
    ContentUris.withAppendedId(PAYEES_URI, partyId),
    arrayOf(KEY_PARENTID),
    null, null, null
)?.use {
    if (it.moveToFirst()) {
        it.getLongOrNull(0) ?: partyId
    } else partyId
}

fun Repository.requireRootParty(name: String, iban: String? = null): Long? =
    contentResolver.requireRootParty(name, iban)

fun Repository.requireBranchParty(rootId: Long, name: String, iban: String?): Long =
    contentResolver.requireBranchParty(rootId, name, iban)

fun Repository.getRootPartyId(partyId: Long): Long? =
    contentResolver.getRootPartyId(partyId)

fun Repository.unsetParentId(partyId: Long) {
    setParentId(partyId, null)
}

fun Repository.getPartyName(partyId: Long) = contentResolver.query(
    ContentUris.withAppendedId(PAYEES_URI, partyId),
    arrayOf(KEY_PAYEE_NAME), null, null, null
)?.use {
    it.moveToFirst()
    it.getString(0)
}

@VisibleForTesting
fun Repository.getParty(partyId: Long) = contentResolver.query(
    ContentUris.withAppendedId(PAYEES_URI, partyId),
    arrayOf(KEY_PAYEE_NAME, KEY_PARENTID), null, null, null
)?.use {
    if (it.moveToFirst()) {
        Party(partyId, it.getString(0), parentId = it.getLongOrNull(1))
    } else
        null
}

@VisibleForTesting
fun Repository.setParentId(partyId: Long, parentId: Long?) {
    contentResolver.update(
        ContentUris.withAppendedId(PAYEES_URI, partyId),
        ContentValues(1).apply { put(KEY_PARENTID, parentId) },
        null, null
    )
}

fun Repository.cleanupUnusedParties() {
    contentResolver.call(
        TransactionProvider.DUAL_URI,
        METHOD_CLEANUP_UNUSED_PAYEES,
        null,
        null
    )
}


fun Repository.observePayeeMap(): Flow<Map<Long, String>> {
    return contentResolver.observeQuery(
        PAYEES_URI,
        arrayOf(KEY_ROWID, KEY_PAYEE_NAME)
    ).mapToMap { cursor ->
        cursor.getLong(0) to cursor.getString(1)
    }
}
