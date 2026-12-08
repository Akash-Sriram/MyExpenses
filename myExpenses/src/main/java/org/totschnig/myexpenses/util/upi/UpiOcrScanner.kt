package org.totschnig.myexpenses.util.upi

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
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

object UpiOcrScanner {

    suspend fun scanReceipt(context: Context, uri: Uri): Result<UpiReceiptData> = withContext(Dispatchers.IO) {
        scanWithMlKit(context, uri)
    }

    private suspend fun scanWithMlKit(context: Context, uri: Uri): Result<UpiReceiptData> {
        return try {
            val image = try {
                InputImage.fromFilePath(context, uri)
            } catch (e: Exception) {
                Timber.w(e, "InputImage.fromFilePath failed, attempting stream decoding")
                val stream = context.contentResolver.openInputStream(uri)
                val bmp = BitmapFactory.decodeStream(stream)
                stream?.close()
                if (bmp != null) InputImage.fromBitmap(bmp, 0) else throw e
            }

            val app = context.applicationContext as? org.totschnig.myexpenses.MyApplication
            val prefHandler = app?.prefHandler
            val userName = prefHandler?.getString(UpiReceiptParser.PREF_KEY_USER_PROFILE_NAME, UpiReceiptParser.DEFAULT_USER_NAME) ?: UpiReceiptParser.DEFAULT_USER_NAME
            val userPhone = prefHandler?.getString(UpiReceiptParser.PREF_KEY_USER_PROFILE_PHONE, UpiReceiptParser.DEFAULT_USER_PHONE) ?: UpiReceiptParser.DEFAULT_USER_PHONE
            val userVpa = prefHandler?.getString(UpiReceiptParser.PREF_KEY_USER_PROFILE_VPA, UpiReceiptParser.DEFAULT_USER_VPA) ?: UpiReceiptParser.DEFAULT_USER_VPA

            // 1. Run ML Kit Latin primary: crisp English letters, digits (no '8'->'৪'->'4'), '@' signs, dates, and merchant names
            val latinText = runRecognizerSafely(
                label = "Latin",
                client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
                image = image
            )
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

            // 2. Run ML Kit Devanagari secondary: helps recover Rupee symbol ('₹'/'३') or Indic script when Latin drops '₹' or misses a field
            val needsDevanagariCheck = latinParsed == null ||
                !latinParsed.isValid ||
                latinParsed.amount == null ||
                latinParsed.payeeName.isNullOrBlank() ||
                latinParsed.dateTime == null ||
                latinParsed.referenceNumber.isNullOrBlank() ||
                // Also double-check when Latin amount could have been affected by missing '₹' (e.g. 2-digit/3-digit integer or leading 3/7)
                (latinText != null && !latinText.contains("₹") && !latinText.contains("Rs", ignoreCase = true) && !latinText.contains("INR", ignoreCase = true))

            val devanagariText = if (needsDevanagariCheck) {
                runRecognizerSafely(
                    label = "Devanagari",
                    client = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()),
                    image = image
                )
            } else null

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

        return latin.copy(
            amount = bestAmount,
            payeeName = latin.payeeName?.takeIf { it.isNotBlank() } ?: dev.payeeName,
            recipientName = latin.recipientName?.takeIf { it.isNotBlank() } ?: dev.recipientName,
            upiId = latin.upiId?.takeIf { it.isNotBlank() } ?: dev.upiId,
            dateTime = latin.dateTime ?: dev.dateTime,
            referenceNumber = latin.referenceNumber?.takeIf { it.isNotBlank() } ?: dev.referenceNumber,
            comment = latin.comment?.takeIf { it.isNotBlank() } ?: dev.comment,
            accountOrBankHint = latin.accountOrBankHint?.takeIf { it.isNotBlank() } ?: dev.accountOrBankHint,
            paymentMethodHint = latin.paymentMethodHint ?: dev.paymentMethodHint
        )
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
        // (e.g., receipt is ₹396 -> Latin reads "396" -> stripped to "96", while Devanagari reads "३396" -> "396")
        val devHasExplicitRupee = devRaw != null && (devRaw.contains("₹") || devRaw.contains('\u0969'))
        if (devHasExplicitRupee && (devStr == "3$latinStr" || devStr == "7$latinStr")) {
            return devAmt
        }

        // Case 2: Devanagari prepended a misread '₹' digit ('7' or '3') onto the real amount
        // (e.g., receipt is ₹3,111.10 -> Latin reads "3,111.10", Devanagari reads "73,111.10")
        if (devStr == "7$latinStr" || devStr == "3$latinStr") {
            return latinAmt
        }

        // Case 3: Latin prepended a misread '₹' digit ('2', '3', '7', '1') while Devanagari saw explicit '₹'/'३' cleanly
        if (devHasExplicitRupee && (latinStr == "2$devStr" || latinStr == "3$devStr" || latinStr == "7$devStr")) {
            return devAmt
        }

        // Default: trust Latin (immune to Bengali '8'->'৪'->'4' digit corruption)
        return latinAmt
    }

    private suspend fun runRecognizerSafely(
        label: String,
        client: TextRecognizer,
        image: InputImage
    ): String? {
        return try {
            processWithRecognizer(client, image)
        } catch (e: Exception) {
            Timber.w(e, "%s OCR recognizer unavailable or failed: %s", label, e.message)
            Log.w("UpiOcrScanner", "$label OCR failed: ${e.message}")
            null
        }
    }

    private suspend fun processWithRecognizer(recognizer: TextRecognizer, image: InputImage): String {
        return suspendCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    cont.resume(visionText.text)
                }
                .addOnFailureListener { e ->
                    cont.resumeWithException(e)
                }
        }
    }
}
