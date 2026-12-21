package org.totschnig.myexpenses.reconcile

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import timber.log.Timber
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToLong

data class ParsedBillSummary(
    val dueDateMillis: Long? = null,
    val statementDateMillis: Long? = null,
    val totalAmountDuePaise: Long? = null,
    val minimumAmountDuePaise: Long? = null
)

sealed interface BillPdfResult {
    data class Success(
        val fileName: String,
        val unlockedUri: Uri,
        val wasEncrypted: Boolean,
        val summary: ParsedBillSummary
    ) : BillPdfResult

    data class PasswordRequired(
        val fileName: String,
        val uri: Uri,
        val errorMessage: String? = null
    ) : BillPdfResult

    data class Error(
        val message: String
    ) : BillPdfResult
}

object BillPdfHelper {

    private val isInitialized = AtomicBoolean(false)

    private fun ensurePdfBox(context: Context) {
        if (isInitialized.compareAndSet(false, true)) {
            try {
                PDFBoxResourceLoader.init(context.applicationContext)
            } catch (e: Exception) {
                Timber.w(e, "PDFBoxResourceLoader initialization failed")
            }
        }
    }

    /**
     * Loads a PDF (using [password] if encrypted), extracts due date & total amount due from
     * pages 1–2, and optionally saves an unlocked copy in private app storage so later views
     * don't prompt for the password again.
     */
    fun inspectAndUnlockPdf(
        context: Context,
        uri: Uri,
        password: String? = null,
        saveUnlockedCopy: Boolean = true,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BillPdfResult {
        ensurePdfBox(context)
        val fileName = resolveFileName(context, uri)
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return BillPdfResult.Error("Unable to open PDF: $fileName")

            val document = stream.use { input ->
                try {
                    if (password != null) PDDocument.load(input, password)
                    else PDDocument.load(input)
                } catch (_: InvalidPasswordException) {
                    return BillPdfResult.PasswordRequired(
                        fileName = fileName,
                        uri = uri,
                        errorMessage = if (password != null) "Incorrect password. Please try again." else null
                    )
                } catch (e: Exception) {
                    if (e.message?.contains("password", ignoreCase = true) == true ||
                        e.message?.contains("encrypted", ignoreCase = true) == true
                    ) {
                        return BillPdfResult.PasswordRequired(
                            fileName = fileName,
                            uri = uri,
                            errorMessage = if (password != null) "Incorrect password. Please try again." else null
                        )
                    }
                    throw e
                }
            }

            document.use { doc ->
                val wasEncrypted = doc.isEncrypted
                val stripper = PDFTextStripper().apply {
                    startPage = 1
                    endPage = minOf(2, doc.numberOfPages.coerceAtLeast(1))
                }
                val text = stripper.getText(doc)
                val summary = parseStatementSummary(text, zoneId)

                val outputUri = if (saveUnlockedCopy && wasEncrypted) {
                    saveDecryptedCopy(context, doc, fileName) ?: uri
                } else {
                    uri
                }

                BillPdfResult.Success(
                    fileName = fileName,
                    unlockedUri = outputUri,
                    wasEncrypted = wasEncrypted,
                    summary = summary
                )
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to inspect PDF %s", fileName)
            BillPdfResult.Error(e.message ?: "Failed to read PDF")
        }
    }

    private fun saveDecryptedCopy(
        context: Context,
        document: PDDocument,
        originalName: String
    ): Uri? = try {
        val dir = File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }
        val base = originalName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(dir, "${base}_unlocked_${System.currentTimeMillis()}.pdf")
        document.isAllSecurityToBeRemoved = true
        document.save(dest)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
    } catch (e: Exception) {
        Timber.e(e, "Failed to save unlocked PDF copy")
        null
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        c.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "statement.pdf"
    }

    // ==================== GENERIC STATEMENT TEXT PARSER ====================

    private val dateFormatters: List<DateTimeFormatter> = listOf(
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d, yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMMM yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd/MM/yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MM-yyyy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d/M/yyyy").toFormatter(Locale.ENGLISH)
    )

    private val dateRegex = Regex(
        """\b((?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2},?\s+\d{4}|\d{1,2}[\s/\-](?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?|\d{1,2})[\s/\-]\d{4})\b""",
        RegexOption.IGNORE_CASE
    )

    // Indian bank PDFs commonly encode the Rupee symbol as backtick (`) in PDFBox/pdftotext output
    private val amountRegex = Regex(
        """(?:[`₹]|Rs\.?|INR)?\s*([\d,]+\.\d{2})\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseStatementSummary(
        rawText: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedBillSummary {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ParsedBillSummary()

        val dueDate = findDateAfterLabel(
            lines = lines,
            labelPattern = Regex("""\b(payment\s+due\s+date|due\s+date|due\s+on|pay\s+by)\b""", RegexOption.IGNORE_CASE),
            zoneId = zoneId
        )
        val statementDate = findDateAfterLabel(
            lines = lines,
            labelPattern = Regex("""\b(statement\s+date|bill\s+date)\b""", RegexOption.IGNORE_CASE),
            zoneId = zoneId
        )
        val totalDue = findAmountAfterLabel(
            lines = lines,
            labelPattern = Regex("""\b(total\s+amount\s+due|total\s+dues|total\s+due|amount\s+payable|net\s+payable)\b""", RegexOption.IGNORE_CASE)
        )
        val minDue = findAmountAfterLabel(
            lines = lines,
            labelPattern = Regex("""\b(minimum\s+amount\s+due|min\.?\s+amount\s+due|minimum\s+due)\b""", RegexOption.IGNORE_CASE)
        )

        return ParsedBillSummary(
            dueDateMillis = dueDate,
            statementDateMillis = statementDate,
            totalAmountDuePaise = totalDue,
            minimumAmountDuePaise = minDue
        )
    }

    private fun findDateAfterLabel(
        lines: List<String>,
        labelPattern: Regex,
        zoneId: ZoneId
    ): Long? {
        for (i in lines.indices) {
            if (!labelPattern.containsMatchIn(lines[i])) continue
            val end = minOf(lines.lastIndex, i + 6)
            for (j in i..end) {
                val match = dateRegex.find(lines[j]) ?: continue
                val parsed = parseLocalDate(match.groupValues[1]) ?: continue
                return parsed.atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun findAmountAfterLabel(
        lines: List<String>,
        labelPattern: Regex
    ): Long? {
        for (i in lines.indices) {
            if (!labelPattern.containsMatchIn(lines[i])) continue
            val end = minOf(lines.lastIndex, i + 6)
            for (j in i..end) {
                val candidateLine = if (j == i) lines[j].replace(labelPattern, "") else lines[j]
                val match = amountRegex.find(candidateLine) ?: continue
                val value = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
                if (value > 0.0) return (value * 100.0).roundToLong()
            }
        }
        return null
    }

    private fun parseLocalDate(raw: String): LocalDate? {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        for (formatter in dateFormatters) {
            try {
                return LocalDate.parse(cleaned, formatter)
            } catch (_: Exception) {
            }
        }
        return null
    }
}
