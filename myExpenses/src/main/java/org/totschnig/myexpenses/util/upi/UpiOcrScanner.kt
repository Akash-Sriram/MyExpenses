package org.totschnig.myexpenses.util.upi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.math.BigDecimal
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs

object UpiOcrScanner {

    private val LEADING_MISREAD_RUPEE_AMOUNT_REGEX = Regex(
        """^([37])([0-9]{1,2}(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?|[0-9]{2,}(?:\.[0-9]{1,2})?)$"""
    )

    suspend fun scanReceipt(context: Context, uri: Uri): Result<UpiReceiptData> = withContext(Dispatchers.IO) {
        scanWithMlKit(context, uri)
    }

    private suspend fun scanWithMlKit(context: Context, uri: Uri): Result<UpiReceiptData> {
        return try {
            val bitmap = loadSoftwareBitmap(context, uri)
            val image = if (bitmap != null) {
                InputImage.fromBitmap(bitmap, 0)
            } else {
                InputImage.fromFilePath(context, uri)
            }

            val app = context.applicationContext as? org.totschnig.myexpenses.MyApplication
            val prefHandler = app?.prefHandler
            val userName = prefHandler?.getString(UpiReceiptParser.PREF_KEY_USER_PROFILE_NAME, UpiReceiptParser.DEFAULT_USER_NAME) ?: UpiReceiptParser.DEFAULT_USER_NAME
            val userPhone = prefHandler?.getString(UpiReceiptParser.PREF_KEY_USER_PROFILE_PHONE, UpiReceiptParser.DEFAULT_USER_PHONE) ?: UpiReceiptParser.DEFAULT_USER_PHONE
            val userVpa = prefHandler?.getString(UpiReceiptParser.PREF_KEY_USER_PROFILE_VPA, UpiReceiptParser.DEFAULT_USER_VPA) ?: UpiReceiptParser.DEFAULT_USER_VPA

            // 1. Run ML Kit Latin primary: crisp English letters, digits (no '8'->'৪'->'4'), '@' signs, dates, and merchant names
            val latinVision = runRecognizerSafely(
                label = "Latin",
                client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
                image = image
            )
            val latinText = latinVision?.let { vt ->
                if (bitmap != null) repairMisreadRupeeSymbols(vt, bitmap) else vt.text
            }
            val latinParsed = latinText?.takeIf { it.isNotBlank() }?.let {
                Log.i("UpiOcrScanner", "Raw ML Kit Latin OCR Text:\n$it")
                Timber.d("Raw ML Kit Latin OCR Text:\n%s", it)
                UpiReceiptParser.parse(
                    rawText = it,
                    userName = userName,
                    userPhone = userPhone,
                    userVpa = userVpa
                )
            }

            // 2. Run ML Kit Devanagari secondary: helps recover Rupee symbol ('₹'/'३') or clean trailing badge artifacts when Latin misses them
            val needsDevanagariCheck = latinParsed == null ||
                !latinParsed.isValid ||
                latinParsed.amount == null ||
                latinParsed.payeeName.isNullOrBlank() ||
                latinParsed.dateTime == null ||
                latinParsed.referenceNumber.isNullOrBlank() ||
                (latinParsed.payeeName?.endsWith("O") == true) ||
                (latinText != null && !latinText.contains("₹") && !latinText.contains("Rs", ignoreCase = true) && !latinText.contains("INR", ignoreCase = true))

            val devVision = if (needsDevanagariCheck) {
                runRecognizerSafely(
                    label = "Devanagari",
                    client = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()),
                    image = image
                )
            } else null

            val devanagariText = devVision?.let { vt ->
                if (bitmap != null) repairMisreadRupeeSymbols(vt, bitmap) else vt.text
            }

            val devParsed = devanagariText?.takeIf { it.isNotBlank() }?.let {
                Log.i("UpiOcrScanner", "Raw ML Kit Devanagari OCR Text:\n$it")
                Timber.d("Raw ML Kit Devanagari OCR Text:\n%s", it)
                UpiReceiptParser.parse(
                    rawText = it,
                    userName = userName,
                    userPhone = userPhone,
                    userVpa = userVpa
                )
            }

            val parsed = mergeParsedResults(latinParsed, devParsed, latinText, devanagariText)
                ?: throw IllegalStateException("Both Latin and Devanagari ML Kit OCR produced no text")

            Log.i("UpiOcrScanner", "UPI receipt parsed via ML Kit: amount=${parsed.amount}, payee=${parsed.payeeName}, dt=${parsed.dateTime}, utr=${parsed.referenceNumber}")
            Timber.d(
                "UPI receipt parsed via ML Kit: isExpense=%b, amount=%s, payee=%s, recipient=%s, upiId=%s, utr=%s",
                parsed.isExpense,
                parsed.amount,
                parsed.payeeName,
                parsed.recipientName,
                parsed.upiId,
                parsed.referenceNumber
            )
            Result.success(parsed)
        } catch (e: Exception) {
            Log.e("UpiOcrScanner", "Failed to scan UPI receipt via ML Kit", e)
            Timber.e(e, "Failed to scan UPI receipt via ML Kit")
            Result.failure(e)
        }
    }

    private fun loadSoftwareBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = if (uri.scheme == "file" && uri.path != null) {
                    ImageDecoder.createSource(java.io.File(uri.path!!))
                } else {
                    ImageDecoder.createSource(context.contentResolver, uri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
        } catch (e: Exception) {
            Timber.w(e, "loadSoftwareBitmap failed for %s, falling back to stream", uri)
            try {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Reconstructs OCR text from ML Kit Vision [Text] blocks, verifying the actual glyph pixels
     * inside and immediately left of any amount-like token starting with '7' or '3' (without '₹').
     *
     * Two distinct cases are separated deterministically by counting foreground glyph columns:
     * 1. **Misread '₹' absorbed as '7'/'3'** (e.g. "73,111.10" for "₹3,111.10" or "7681.00" for "₹681.00"):
     *    - Connected glyph count inside `element.boundingBox` == `element.text.length`
     *    - No separate '₹' glyph sits immediately to the left of `element.boundingBox`
     *    - The first glyph segment inside `element.boundingBox` matches `isRupeeGlyphPixels`
     *    -> Replace leading '7'/'3' with '₹' ("73,111.10" -> "₹3,111.10").
     * 2. **Dropped '₹' left outside (or extra glyph inside) `element.boundingBox`** (e.g. "75.00" for "₹75.00", "396" for "₹ 396"):
     *    - Either connected glyph count == `element.text.length + 1` (with glyph[0] == '₹'),
     *      OR a separate '₹' glyph exists immediately to the left of `element.boundingBox`
     *    -> Prepend '₹' ("75.00" -> "₹75.00", "396" -> "₹396") so the real leading '7'/'3' is NEVER stripped!
     */
    private fun repairMisreadRupeeSymbols(visionText: Text, bitmap: Bitmap): String {
        val outLines = mutableListOf<String>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val elements = line.elements
                if (elements.isEmpty()) {
                    outLines += line.text
                    continue
                }
                val rebuilt = StringBuilder()
                for ((idx, element) in elements.withIndex()) {
                    if (idx > 0) rebuilt.append(' ')
                    val text = element.text
                    val match = LEADING_MISREAD_RUPEE_AMOUNT_REGEX.matchEntire(text)
                    val prevEndsWithCurrency = idx > 0 && elements[idx - 1].text.let {
                        it.contains("₹") || it.equals("Rs", true) || it.equals("Rs.", true) || it.equals("INR", true)
                    }
                    val eb = element.boundingBox
                    if (match != null && !prevEndsWithCurrency && eb != null && eb.width() >= 12 && eb.height() >= 10) {
                        val segments = findGlyphXSegments(bitmap, eb)
                        val avgCharW = (eb.width() / text.length.coerceAtLeast(1)).coerceAtLeast(8)
                        val leftProbe = Rect(
                            (eb.left - (avgCharW * 2.2f).toInt()).coerceAtLeast(0),
                            eb.top,
                            (eb.left - 1).coerceAtLeast(0),
                            eb.bottom
                        )
                        val leftSegments = if (leftProbe.width() >= 6) findGlyphXSegments(bitmap, leftProbe) else emptyList()
                        val hasRupeeToLeft = leftSegments.lastOrNull()?.let { seg ->
                            isRupeeGlyphPixels(bitmap, Rect(seg.first, eb.top, seg.second, eb.bottom))
                        } == true

                        if (hasRupeeToLeft) {
                            val preserved = "₹$text"
                            Log.i("UpiOcrScanner", "Pixel dropped rupee found to left: '$text' -> '$preserved'")
                            rebuilt.append(preserved)
                            continue
                        }

                        if (segments.size == text.length + 1 &&
                            isRupeeGlyphPixels(bitmap, Rect(segments[0].first, eb.top, segments[0].second, eb.bottom))
                        ) {
                            val preserved = "₹$text"
                            Log.i("UpiOcrScanner", "Pixel extra rupee inside bbox (${segments.size} glyphs for ${text.length} chars): '$text' -> '$preserved'")
                            rebuilt.append(preserved)
                            continue
                        }

                        if (segments.size == text.length &&
                            isRupeeGlyphPixels(bitmap, Rect(segments[0].first, eb.top, segments[0].second, eb.bottom))
                        ) {
                            val repaired = "₹${match.groupValues[2]}"
                            Log.i("UpiOcrScanner", "Pixel rupee glyph verified (${segments.size} glyphs): '$text' -> '$repaired'")
                            rebuilt.append(repaired)
                            continue
                        }
                    }
                    rebuilt.append(text)
                }
                outLines += rebuilt.toString()
            }
        }
        return outLines.joinToString("\n")
    }

    private fun findGlyphXSegments(bitmap: Bitmap, box: Rect): List<Pair<Int, Int>> {
        val left = box.left.coerceIn(0, bitmap.width - 1)
        val top = box.top.coerceIn(0, bitmap.height - 1)
        val right = box.right.coerceIn(left + 1, bitmap.width)
        val bottom = box.bottom.coerceIn(top + 1, bitmap.height)
        val w = right - left
        val h = bottom - top
        if (w < 4 || h < 6) return emptyList()

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, left, top, w, h)

        fun luma(px: Int): Int = (299 * Color.red(px) + 587 * Color.green(px) + 114 * Color.blue(px)) / 1000

        val corners = intArrayOf(
            luma(pixels[0]),
            luma(pixels[w - 1]),
            luma(pixels[(h - 1) * w]),
            luma(pixels[h * w - 1])
        ).apply { sort() }
        val bg = corners[1]
        val diffThreshold = 45

        val segs = mutableListOf<Pair<Int, Int>>()
        var inSeg = false
        var segStart = 0
        for (x in 0 until w) {
            var colHasFg = false
            for (y in 0 until h) {
                if (abs(luma(pixels[y * w + x]) - bg) > diffThreshold) {
                    colHasFg = true
                    break
                }
            }
            if (colHasFg && !inSeg) {
                segStart = x
                inSeg = true
            } else if (!colHasFg && inSeg) {
                if (x - segStart >= 2) {
                    segs += (left + segStart) to (left + x)
                }
                inSeg = false
            }
        }
        if (inSeg && w - segStart >= 2) {
            segs += (left + segStart) to (left + w)
        }
        return segs
    }

    private fun isRupeeGlyphPixels(bitmap: Bitmap, box: Rect): Boolean {
        val pad = 2
        val left = (box.left - pad).coerceIn(0, bitmap.width - 1)
        val top = (box.top - pad).coerceIn(0, bitmap.height - 1)
        val right = (box.right + pad).coerceIn(left + 1, bitmap.width)
        val bottom = (box.bottom + pad).coerceIn(top + 1, bitmap.height)
        val w = right - left
        val h = bottom - top
        if (w < 6 || h < 8) return false

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, left, top, w, h)

        fun luma(px: Int): Int {
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            return (299 * r + 587 * g + 114 * b) / 1000
        }

        val corners = intArrayOf(
            luma(pixels[0]),
            luma(pixels[w - 1]),
            luma(pixels[(h - 1) * w]),
            luma(pixels[h * w - 1])
        ).apply { sort() }
        val bg = corners[1]
        val diffThreshold = 45

        var minX = w
        var maxX = -1
        var minY = h
        var maxY = -1
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                if (abs(luma(pixels[rowOff + x]) - bg) > diffThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return false

        val gw = maxX - minX + 1
        val gh = maxY - minY + 1
        if (gw < 5 || gh < 8) return false

        // Check top 48% of glyph: '₹' always has >= 2 distinct full-width horizontal bars in top 48%,
        // whereas real digits '7' and '3' have at most 1 full-width left-to-right bar in top 48%.
        val topH = (gh * 0.48f).toInt().coerceAtLeast(1)
        val leftSpan = (gw / 4).coerceAtLeast(1)
        val rightStart = (gw * 0.60f).toInt().coerceAtMost(gw - 1)

        var bars = 0
        var inBar = false
        for (dy in 0 until topH) {
            val rowOff = (minY + dy) * w
            var fgCount = 0
            var touchesLeft = false
            var touchesRight = false
            for (dx in 0 until gw) {
                if (abs(luma(pixels[rowOff + minX + dx]) - bg) > diffThreshold) {
                    fgCount++
                    if (dx < leftSpan) touchesLeft = true
                    if (dx >= rightStart) touchesRight = true
                }
            }
            val coverage = fgCount.toFloat() / gw.toFloat()
            val isBarRow = coverage >= 0.55f && touchesLeft && touchesRight
            if (isBarRow && !inBar) {
                bars++
                inBar = true
            } else if (!isBarRow && coverage < 0.45f) {
                inBar = false
            }
        }
        return bars >= 2
    }

    internal fun mergeParsedResults(
        latin: UpiReceiptData?,
        dev: UpiReceiptData?,
        latinRaw: String?,
        devRaw: String?
    ): UpiReceiptData? {
        if (latin == null) return dev
        if (dev == null) return latin
        if (!latin.isValid && dev.isValid) return dev

        val bestAmount = resolveBestAmount(latin.amount, dev.amount, latinRaw, devRaw)
        val bestPayee = resolveBestPayee(latin.payeeName, dev.payeeName)

        return latin.copy(
            amount = bestAmount,
            payeeName = bestPayee,
            recipientName = latin.recipientName?.takeIf { it.isNotBlank() } ?: dev.recipientName,
            upiId = latin.upiId?.takeIf { it.isNotBlank() } ?: dev.upiId,
            dateTime = latin.dateTime ?: dev.dateTime,
            referenceNumber = latin.referenceNumber?.takeIf { it.isNotBlank() } ?: dev.referenceNumber,
            comment = latin.comment?.takeIf { it.isNotBlank() } ?: dev.comment,
            accountOrBankHint = latin.accountOrBankHint?.takeIf { it.isNotBlank() } ?: dev.accountOrBankHint,
            paymentMethodHint = latin.paymentMethodHint ?: dev.paymentMethodHint
        )
    }

    internal fun resolveBestPayee(latinPayee: String?, devPayee: String?): String? {
        val l = latinPayee?.takeIf { it.isNotBlank() }
        val d = devPayee?.takeIf { it.isNotBlank() }
        if (l == null) return d
        if (d == null) return l
        // Samsung Wallet verified green checkmark circle is sometimes glued by Latin OCR as a trailing 'O'/'0'/'Q'
        // (e.g. Latin "MEERA SUPER STORESO" vs Devanagari cleaned "MEERA SUPER STORES")
        if (l.length == d.length + 1 &&
            l.startsWith(d, ignoreCase = true) &&
            l.last() in setOf('O', 'o', '0', 'Q', 'D')
        ) {
            return d
        }
        return l
    }

    private fun resolveBestAmount(
        latinAmt: BigDecimal?,
        devAmt: BigDecimal?,
        latinRaw: String?,
        devRaw: String?
    ): BigDecimal? {
        if (latinAmt == null) return devAmt
        if (devAmt == null) return latinAmt
        if (latinAmt.compareTo(devAmt) == 0) return latinAmt

        val latinStr = latinAmt.stripTrailingZeros().toPlainString()
        val devStr = devAmt.stripTrailingZeros().toPlainString()

        // Case 1: Latin lost a leading '3' or '7' because Latin dropped '₹' and stripMisreadDigitRupee stripped a real digit
        val devHasExplicitRupee = devRaw != null && (devRaw.contains("₹") || devRaw.contains('\u0969'))
        if (devHasExplicitRupee && (devStr == "3$latinStr" || devStr == "7$latinStr")) {
            return devAmt
        }

        // Case 2: Devanagari prepended a misread '₹' digit ('7' or '3') onto the real amount
        if (devStr == "7$latinStr" || devStr == "3$latinStr") {
            return latinAmt
        }

        // Case 3: Latin prepended a misread '₹' digit ('2', '3', '7') while Devanagari saw explicit '₹'/'३' cleanly
        if (devHasExplicitRupee && (latinStr == "2$devStr" || latinStr == "3$devStr" || latinStr == "7$devStr")) {
            return devAmt
        }

        return latinAmt
    }

    private suspend fun runRecognizerSafely(
        label: String,
        client: TextRecognizer,
        image: InputImage
    ): Text? {
        return try {
            processWithRecognizer(client, image)
        } catch (e: Exception) {
            Timber.w(e, "%s OCR recognizer unavailable or failed: %s", label, e.message)
            Log.w("UpiOcrScanner", "$label OCR failed: ${e.message}")
            null
        }
    }

    private suspend fun processWithRecognizer(recognizer: TextRecognizer, image: InputImage): Text {
        return suspendCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    cont.resume(visionText)
                }
                .addOnFailureListener { e ->
                    cont.resumeWithException(e)
                }
        }
    }
}
