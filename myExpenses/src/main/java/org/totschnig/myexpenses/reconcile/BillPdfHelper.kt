package org.totschnig.myexpenses.reconcile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.totschnig.myexpenses.util.crypt.PdfPasswordStore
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
    val minimumAmountDuePaise: Long? = null,
    val cardLast4: String? = null
)

data class ParsedPaymentScreenshot(
    val amountPaise: Long? = null,
    val paidDateMillis: Long? = null,
    val cardLast4: String? = null,
    val referenceNumber: String? = null,
    val fromAccountLast4: String? = null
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
            val candidates = if (password != null) {
                listOf<String?>(password)
            } else {
                listOf<String?>(null) + PdfPasswordStore.getSavedPasswords(context)
            }

            var loadedDoc: PDDocument? = null
            var usedPassword: String? = null
            for (pwd in candidates) {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: return BillPdfResult.Error("Unable to open PDF: $fileName")
                val attempt = stream.use { input ->
                    try {
                        if (pwd != null) PDDocument.load(input, pwd) else PDDocument.load(input)
                    } catch (_: InvalidPasswordException) {
                        null
                    } catch (e: Exception) {
                        if (e.message?.contains("password", ignoreCase = true) == true ||
                            e.message?.contains("encrypted", ignoreCase = true) == true
                        ) {
                            null
                        } else {
                            throw e
                        }
                    }
                }
                if (attempt != null) {
                    loadedDoc = attempt
                    usedPassword = pwd
                    break
                }
            }

            val doc = loadedDoc ?: return BillPdfResult.PasswordRequired(
                fileName = fileName,
                uri = uri,
                errorMessage = if (password != null) "Incorrect password. Please try again." else null
            )

            doc.use { document ->
                val wasEncrypted = document.isEncrypted
                if (wasEncrypted && !usedPassword.isNullOrBlank()) {
                    PdfPasswordStore.savePassword(context, usedPassword)
                }

                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = 1
                    endPage = minOf(2, document.numberOfPages.coerceAtLeast(1))
                }
                val text = stripper.getText(document)
                var summary = parseStatementSummary(text, zoneId, fileNameFallback = fileName)

                val outputUri = if (saveUnlockedCopy && wasEncrypted) {
                    saveDecryptedCopy(context, document, fileName) ?: uri
                } else {
                    uri
                }

                // Fallback to Page-1 OCR when summary amount is font-obfuscated (e.g. Coral `UYZ.AA`)
                if (summary.totalAmountDuePaise == null || summary.dueDateMillis == null || summary.statementDateMillis == null) {
                    val ocrSummary = runPage1OcrFallback(context, outputUri, uri, usedPassword, zoneId, fileName)
                    if (ocrSummary != null) {
                        summary = summary.copy(
                            dueDateMillis = summary.dueDateMillis ?: ocrSummary.dueDateMillis,
                            statementDateMillis = summary.statementDateMillis ?: ocrSummary.statementDateMillis,
                            totalAmountDuePaise = summary.totalAmountDuePaise ?: ocrSummary.totalAmountDuePaise,
                            minimumAmountDuePaise = summary.minimumAmountDuePaise ?: ocrSummary.minimumAmountDuePaise,
                            cardLast4 = summary.cardLast4 ?: ocrSummary.cardLast4
                        )
                    }
                }
                android.util.Log.i(
                    "BillPdfHelper",
                    "parsed card=${summary.cardLast4} stmtDate=${summary.statementDateMillis != null} dueDate=${summary.dueDateMillis != null} total=${summary.totalAmountDuePaise} min=${summary.minimumAmountDuePaise}"
                )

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

    private fun openPdfRenderer(
        context: Context,
        decryptedUri: Uri,
        originalUri: Uri,
        password: String?
    ): PdfRenderer? {
        if (Build.VERSION.SDK_INT >= 35 && !password.isNullOrBlank()) {
            try {
                val pfd = context.contentResolver.openFileDescriptor(originalUri, "r")
                if (pfd != null) {
                    return PdfRenderer(pfd, LoadParams.Builder().setPassword(password).build())
                }
            } catch (e: Exception) {
                android.util.Log.w("BillPdfHelper", "API35 LoadParams PdfRenderer failed, trying decryptedUri", e)
            }
        }
        val pfd = context.contentResolver.openFileDescriptor(decryptedUri, "r") ?: return null
        return PdfRenderer(pfd)
    }

    private fun runPage1OcrFallback(
        context: Context,
        pdfUri: Uri,
        originalUri: Uri,
        password: String?,
        zoneId: ZoneId,
        fileNameFallback: String
    ): ParsedBillSummary? = try {
        openPdfRenderer(context, pdfUri, originalUri, password)?.use { renderer ->
                android.util.Log.i("BillPdfHelper", "PdfRenderer opened pageCount=${renderer.pageCount}")
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    val scale = 3
                    val width = (page.width * scale).coerceAtMost(2400)
                    val height = (page.height * scale).coerceAtMost(3400)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    val visionText = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))

                    val ocrLines = visionText.textBlocks
                        .flatMap { it.lines }
                        .filter { it.text.isNotBlank() }

                    android.util.Log.i("BillPdfHelper", "OCR lines=${ocrLines.size}: " + ocrLines.take(25).joinToString(" | ") { it.text })

                    val flatSummary = parseStatementSummary(visionText.text, zoneId, fileNameFallback)
                    val ocrAmountRegex = Regex("""(?:[`₹FTR]|Rs\.?|INR)?\s*([\d,]+\s*\.\s*\d{2})\b""", RegexOption.IGNORE_CASE)

                    // Spatial column-aware matching handles multi-column layouts (e.g. maroon summary box on left)
                    fun findNearbyAmount(linesToSearch: List<com.google.mlkit.vision.text.Text.Line>, labelPattern: Regex): Long? {
                        val labelLine = linesToSearch.firstOrNull { labelPattern.containsMatchIn(it.text) } ?: return null
                        val labelBox = labelLine.boundingBox ?: return null
                        val sameLineMatch = ocrAmountRegex.find(labelLine.text.replace(labelPattern, ""))
                        if (sameLineMatch != null) {
                            val v = sameLineMatch.groupValues[1].replace(",", "").replace(" ", "").toDoubleOrNull()
                            if (v != null && v > 0.0) return (v * 100.0).roundToLong()
                        }
                        val labelCx = labelBox.exactCenterX()
                        val candidates = linesToSearch
                            .filter { line ->
                                val box = line.boundingBox ?: return@filter false
                                val verticalOk = box.top >= labelBox.top - 12 && box.top - labelBox.bottom <= height * 0.14f
                                val sameColOk = kotlin.math.abs(box.exactCenterX() - labelCx) <= width * 0.22f
                                line !== labelLine && verticalOk && sameColOk
                            }
                            .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
                        for (cand in candidates) {
                            val match = ocrAmountRegex.find(cand.text) ?: continue
                            val v = match.groupValues[1].replace(",", "").replace(" ", "").toDoubleOrNull() ?: continue
                            if (v > 0.0) return (v * 100.0).roundToLong()
                        }
                        return null
                    }

                    fun findNearbyDate(linesToSearch: List<com.google.mlkit.vision.text.Text.Line>, labelPattern: Regex): Long? {
                        val labelLine = linesToSearch.firstOrNull { labelPattern.containsMatchIn(it.text) } ?: return null
                        val labelBox = labelLine.boundingBox ?: return null
                        val sameLineMatch = dateRegex.find(labelLine.text)
                        if (sameLineMatch != null) {
                            parseLocalDate(sameLineMatch.groupValues[1])?.let {
                                return it.atStartOfDay(zoneId).toInstant().toEpochMilli()
                            }
                        }
                        val labelCx = labelBox.exactCenterX()
                        val candidates = linesToSearch
                            .filter { line ->
                                val box = line.boundingBox ?: return@filter false
                                val verticalOk = box.top >= labelBox.top - 12 && box.top - labelBox.bottom <= height * 0.14f
                                val sameColOk = kotlin.math.abs(box.exactCenterX() - labelCx) <= width * 0.25f
                                line !== labelLine && verticalOk && sameColOk
                            }
                            .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
                        for (cand in candidates) {
                            val match = dateRegex.find(cand.text) ?: continue
                            val parsed = parseLocalDate(match.groupValues[1]) ?: continue
                            return parsed.atStartOfDay(zoneId).toInstant().toEpochMilli()
                        }
                        return null
                    }

                    val totalLabel = Regex("""\b(total\s+amount\s+due|total\s+dues|total\s+due|amount\s+payable|net\s+payable)\b""", RegexOption.IGNORE_CASE)
                    val minLabel = Regex("""\b(minimum\s+amount\s+due|min\.?\s+amount\s+due|minimum\s+due)\b""", RegexOption.IGNORE_CASE)
                    val dueLabel = Regex("""\b(payment\s+due\s+date|due\s+date|due\s+on|pay\s+by)\b""", RegexOption.IGNORE_CASE)
                    val stmtLabel = Regex("""\b(statement\s+date|bill\s+date)\b""", RegexOption.IGNORE_CASE)

                    var totalDue = findNearbyAmount(ocrLines, totalLabel) ?: flatSummary.totalAmountDuePaise
                    var minDue = findNearbyAmount(ocrLines, minLabel) ?: flatSummary.minimumAmountDuePaise

                    // If white-on-maroon text wasn't read cleanly, invert bitmap colors so dark boxes become crisp black-on-white
                    if (totalDue == null) {
                        val inverted = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        val invCanvas = Canvas(inverted)
                        val paint = android.graphics.Paint().apply {
                            colorFilter = android.graphics.ColorMatrixColorFilter(
                                floatArrayOf(
                                    -1f, 0f, 0f, 0f, 255f,
                                    0f, -1f, 0f, 0f, 255f,
                                    0f, 0f, -1f, 0f, 255f,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        }
                        invCanvas.drawBitmap(bitmap, 0f, 0f, paint)
                        val invVisionText = Tasks.await(recognizer.process(InputImage.fromBitmap(inverted, 0)))
                        inverted.recycle()
                        val invLines = invVisionText.textBlocks.flatMap { it.lines }.filter { it.text.isNotBlank() }
                        android.util.Log.i("BillPdfHelper", "Inverted OCR lines=${invLines.size}: " + invLines.take(25).joinToString(" | ") { it.text })
                        val invFlat = parseStatementSummary(invVisionText.text, zoneId, fileNameFallback)
                        totalDue = findNearbyAmount(invLines, totalLabel) ?: invFlat.totalAmountDuePaise
                        minDue = minDue ?: findNearbyAmount(invLines, minLabel) ?: invFlat.minimumAmountDuePaise
                    }

                    bitmap.recycle()

                    ParsedBillSummary(
                        dueDateMillis = findNearbyDate(ocrLines, dueLabel) ?: flatSummary.dueDateMillis,
                        statementDateMillis = findNearbyDate(ocrLines, stmtLabel) ?: flatSummary.statementDateMillis,
                        totalAmountDuePaise = totalDue,
                        minimumAmountDuePaise = sanitizeOcrMinimumDue(minDue, totalDue),
                        cardLast4 = flatSummary.cardLast4
                    )
                }
        }
    } catch (e: Exception) {
        android.util.Log.e("BillPdfHelper", "Page-1 OCR fallback failed", e)
        null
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
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd MMM ''yy").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-''yy").toFormatter(Locale.ENGLISH),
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

    private val maskedCardRegex = Regex("""\b\d{4}[\s-]*[Xx*]{4}(?:[\s-]*[Xx*]{4})?[\s-]*(\d{4})(?!\d)""")

    // Matches 16-digit card numbers (spaced or hyphenated) and 12-digit bank account numbers in payment receipts
    private val fullCardNumberRegex = Regex("""\b\d{4}[\s-]+(?:\d{4}|[Xx*]{4})[\s-]+(?:\d{4}|[Xx*]{4})[\s-]+(\d{4})\b""")
    private val bankAccNumberRegex = Regex("""\b\d{4}[\s-]+\d{4}[\s-]+(\d{4})(?![\s-]*\d{4})\b""")
    private val receiptDateRegex = Regex(
        """\b(\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+'?\d{2,4})\b""",
        RegexOption.IGNORE_CASE
    )
    private val labeledRefRegex = Regex(
        """\b(?:Ref(?:erence)?(?:\s*(?:No|#|Id))?|UTR|Txn\s*Id|Transaction\s*Id)\s*[:#\-]?\s*([A-Z0-9]{6,22})\b""",
        RegexOption.IGNORE_CASE
    )
    private val standaloneRefRegex = Regex("""\b([A-Z]{2,5}\d{6,16})\b""")

    fun inspectPaymentScreenshot(
        context: Context,
        imageUri: Uri,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedPaymentScreenshot? = try {
        val image = InputImage.fromFilePath(context, imageUri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val visionText = Tasks.await(recognizer.process(image))
        parsePaymentScreenshot(visionText.text, zoneId)
    } catch (e: Exception) {
        android.util.Log.e("BillPdfHelper", "Payment screenshot OCR failed", e)
        null
    }

    fun parsePaymentScreenshot(
        rawText: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedPaymentScreenshot {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val amountPaise = lines.firstNotNullOfOrNull { line ->
            val m = amountRegex.find(line) ?: return@firstNotNullOfOrNull null
            val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@firstNotNullOfOrNull null
            if (v > 0.0) (v * 100.0).roundToLong() else null
        }
        val cardLast4 = maskedCardRegex.find(rawText)?.groupValues?.getOrNull(1)
            ?: fullCardNumberRegex.find(rawText)?.groupValues?.getOrNull(1)
        val fromAccountLast4 = bankAccNumberRegex.findAll(rawText)
            .map { it.groupValues[1] }
            .firstOrNull { it != cardLast4 }
        val paidDateMillis = (dateRegex.find(rawText) ?: receiptDateRegex.find(rawText))
            ?.groupValues?.getOrNull(1)
            ?.let { parseLocalDate(it) }
            ?.atStartOfDay(zoneId)?.toInstant()?.toEpochMilli()
        val referenceNumber = labeledRefRegex.find(rawText)?.groupValues?.getOrNull(1)
            ?: standaloneRefRegex.find(rawText)?.groupValues?.getOrNull(1)

        return ParsedPaymentScreenshot(
            amountPaise = amountPaise,
            paidDateMillis = paidDateMillis,
            cardLast4 = cardLast4,
            referenceNumber = referenceNumber,
            fromAccountLast4 = fromAccountLast4
        )
    }

    fun parseStatementSummary(
        rawText: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        fileNameFallback: String? = null
    ): ParsedBillSummary {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val cardLast4 = maskedCardRegex.find(rawText)?.groupValues?.getOrNull(1)
            ?: fileNameFallback?.let { maskedCardRegex.find(it)?.groupValues?.getOrNull(1) }
        if (lines.isEmpty()) return ParsedBillSummary(cardLast4 = cardLast4)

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
            minimumAmountDuePaise = minDue,
            cardLast4 = cardLast4
        )
    }

    /**
     * ML Kit OCR sometimes misreads the '₹' glyph on dark backgrounds as a leading '7'
     * (e.g. "₹100.00" -> "7100.00"). Minimum due can never exceed total due, so recover
     * the stripped amount when valid, or drop an impossible value.
     */
    internal fun sanitizeOcrMinimumDue(minDuePaise: Long?, totalDuePaise: Long?): Long? {
        if (minDuePaise == null) return null
        if (totalDuePaise == null || minDuePaise <= totalDuePaise) return minDuePaise
        val rupeesStr = (minDuePaise / 100L).toString()
        if (rupeesStr.length >= 4 && rupeesStr.startsWith("7")) {
            val strippedPaise = minDuePaise - ("7" + "0".repeat(rupeesStr.length - 1)).toLong() * 100L
            if (strippedPaise in 1L..totalDuePaise) return strippedPaise
        }
        return null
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
