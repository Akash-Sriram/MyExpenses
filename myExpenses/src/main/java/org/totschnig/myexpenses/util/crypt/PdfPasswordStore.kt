package org.totschnig.myexpenses.util.crypt

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import timber.log.Timber

/**
 * Hardware-backed encrypted store for Credit Card / Bill statement PDF passwords.
 */
object PdfPasswordStore {

    private const val PREFS_NAME = "statement_pdf_passwords"
    private const val KEY_PASSWORDS = "saved_passwords"

    private fun prefs(context: Context): SharedPreferences? = try {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        Timber.w(e, "Failed to open EncryptedSharedPreferences for PDF passwords")
        null
    }

    fun getSavedPasswords(context: Context): List<String> =
        prefs(context)?.getStringSet(KEY_PASSWORDS, emptySet())?.toList().orEmpty()

    fun savePassword(context: Context, password: String) {
        if (password.isBlank()) return
        val p = prefs(context) ?: return
        val updated = p.getStringSet(KEY_PASSWORDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        updated.add(password)
        p.edit().putStringSet(KEY_PASSWORDS, updated).apply()
    }

    fun clearPasswords(context: Context) {
        prefs(context)?.edit()?.remove(KEY_PASSWORDS)?.apply()
    }
}
