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

            var textResult = recognizeText(image)
            var parsed = UpiReceiptParser.parse(
                rawText = textResult,
                userName = userName,
                userPhone = userPhone,
                userVpa = userVpa
            )

            // If Devanagari yielded no valid details (e.g. amount or payee couldn't be parsed), try Latin recognizer
            if (!parsed.isValid) {
                try {
                    val latinClient = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    val latinText = processWithRecognizer(latinClient, image)
                    if (latinText.isNotBlank() && latinText != textResult) {
                        val latinParsed = UpiReceiptParser.parse(
                            rawText = latinText,
                            userName = userName,
                            userPhone = userPhone,
                            userVpa = userVpa
                        )
                        if (latinParsed.isValid) {
                            textResult = latinText
                            parsed = latinParsed
                            Log.i("UpiOcrScanner", "Latin OCR fallback successfully parsed receipt: amount=${parsed.amount}, payee=${parsed.payeeName}")
                        }
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Latin OCR secondary attempt failed: %s", e.message)
                }
            }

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

    private suspend fun recognizeText(image: InputImage): String {
        // 1. Try Devanagari first (supports both Devanagari script and Latin digits/characters)
        val devanagariText = try {
            val devanagariClient = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            processWithRecognizer(devanagariClient, image)
        } catch (e: Exception) {
            Timber.w(e, "Devanagari OCR recognizer unavailable or failed, falling back to Latin")
            Log.w("UpiOcrScanner", "Devanagari OCR failed: ${e.message}")
            null
        }

        // 2. If Devanagari succeeded and produced text, return it
        if (!devanagariText.isNullOrBlank()) {
            Log.i("UpiOcrScanner", "Raw ML Kit Devanagari OCR Text:\n$devanagariText")
            Timber.d("Raw ML Kit OCR Text:\n%s", devanagariText)
            return devanagariText
        }

        // 3. Fallback to standard Latin recognizer
        return try {
            val latinClient = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val latinText = processWithRecognizer(latinClient, image)
            Log.i("UpiOcrScanner", "Raw ML Kit Latin OCR Text:\n$latinText")
            Timber.d("Raw ML Kit Latin OCR Text:\n%s", latinText)
            latinText
        } catch (e: Exception) {
            Timber.e(e, "Latin OCR recognizer failed: %s", e.message)
            devanagariText ?: throw e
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
