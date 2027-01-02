package org.totschnig.myexpenses.util.upi.rules

import org.totschnig.myexpenses.util.upi.ReceiptParserRule
import org.totschnig.myexpenses.util.upi.UpiReceiptData
import org.totschnig.myexpenses.util.upi.UpiReceiptParser
import java.util.Locale

object IMobileReceiptRule : ReceiptParserRule {

    override val ruleName: String = "IMobile"

    override fun matches(fullText: String, lines: List<String>): Boolean {
        val lower = fullText.lowercase(Locale.ROOT)
        return lower.contains("imobile") ||
                lower.contains("imobile pay") ||
                (lower.contains("paid successfully") && lower.contains("icici")) ||
                (lower.contains("payment successful") && lower.contains("icici"))
    }

    override fun parse(
        lines: List<String>,
        fullText: String,
        effectiveUserNames: List<String>,
        effectiveUserPhones: List<String>
    ): UpiReceiptData? {
        val amount = UpiReceiptParser.extractAmount(lines, fullText)
        val dateTime = UpiReceiptParser.extractDateTime(lines, fullText)
        val upiId = UpiReceiptParser.extractUpiId(lines, effectiveUserPhones, fullText)

        // 1. Check for Credit Card bill payment (16-digit card number e.g. "4315 8137 1115 5000" or "XXXX XXXX XXXX 5007")
        val cardRegex = Regex("""(?i)\b(?:[0-9]{4}|[xX*]{4})[\s\-]*(?:[0-9]{4}|[xX*]{4})[\s\-]*(?:[0-9]{4}|[xX*]{4})[\s\-]*([0-9]{4})\b""")
        val cardLast4 = lines.firstNotNullOfOrNull { line ->
            cardRegex.find(line)?.groupValues?.get(1)
        }
        val isCcBillPayment = cardLast4 != null

        // 2. Payee: Look for explicit "To <Payee>" line (skip for self Credit Card bill payment)
        var payee: String? = null
        val toRegex = Regex("""(?i)^\s*to\s*[:\-]?\s*(.+)""")
        if (!isCcBillPayment) {
            for (line in lines) {
                val m = toRegex.find(line)
                if (m != null) {
                    val candidate = UpiReceiptParser.cleanPayee(m.groupValues[1])
                    if (UpiReceiptParser.isValidPayee(candidate) && !candidate.contains("bank", ignoreCase = true)) {
                        payee = candidate
                        break
                    }
                }
            }
            if (payee == null) {
                payee = UpiReceiptParser.extractPayee(lines, upiId, fullText)
            }
        }

        // 3. Reference / URN: iMobile uses "URN: ...", "Ref No.: ...", or standalone "FLY8726599" on CC payment receipts
        var utr: String? = null
        val urnRegex = Regex("""(?i)(?:urn|ref\s*no\.?|reference\s*no\.?|rrn)\s*[:\-#]?\s*([0-9A-Za-z]{8,24})""")
        for (line in lines) {
            val m = urnRegex.find(line)
            if (m != null) {
                utr = m.groupValues[1].trim()
                break
            }
        }
        if (utr == null) {
            utr = UpiReceiptParser.extractUtr(lines, fullText)
        }
        if (utr == null) {
            val standaloneRefRegex = Regex("""^[A-Z]{2,6}[0-9]{5,18}$""")
            utr = lines.asReversed().firstOrNull { line ->
                standaloneRefRegex.matches(line.trim())
            }?.trim()
        }

        // 4. User Note / Comment:
        // iMobile often has a remark pill: "for potluck" or a line between amount and "To <Payee>"
        var comment: String? = if (isCcBillPayment) "Credit Card Bill Payment" else null
        val pillRegex = Regex("""(?i)^\s*for\s+([a-zA-Z0-9\s.,'#\-]{2,50})$""")
        for (line in lines) {
            val m = pillRegex.find(line)
            if (m != null) {
                val raw = m.groupValues[1].trim()
                if (UpiReceiptParser.isValidUserComment(raw, payee)) {
                    comment = line.trim()
                    break
                }
            }
        }

        if (comment == null && !isCcBillPayment) {
            // Check line between amount and "To <Payee>"
            val toIdx = lines.indexOfFirst { it.matches(toRegex) }
            if (toIdx > 0) {
                for (idx in (toIdx - 1) downTo 0) {
                    val cand = lines[idx].trim()
                    if (cand.isEmpty()) continue
                    if (cand.contains("Paid successfully", ignoreCase = true) ||
                        cand.contains("Payment successful", ignoreCase = true) ||
                        cand.matches(Regex("""(?i)^[₹\u20B9\u0969\s]*(?:rs\.?|inr)?\s*[0-9,]+(?:\.[0-9]{1,2})?$"""))) break
                    val cleaned = UpiReceiptParser.cleanComment(cand)
                    if (UpiReceiptParser.isValidUserComment(cleaned, payee)) {
                        comment = cleaned
                        break
                    }
                }
            }
        }
        if (comment == null && !isCcBillPayment) {
            comment = UpiReceiptParser.extractComment(lines, payee, fullText)
        }

        // 5. Debit Account: Prefer 12-digit Savings/Salary/Current account last-4 if present (e.g. "1898 0151 2407 Savings a/c"), else "ICICI Bank"
        val bankAccLast4Regex = Regex("""(?i)\b(?:[0-9]{4}|[xX*]{4})[\s\-]*(?:[0-9]{4}|[xX*]{4})[\s\-]*([0-9]{4})\b(?=\s*(?:savings|salary|current|a/c|acct))""")
        val bankHint = lines.firstNotNullOfOrNull { line ->
            bankAccLast4Regex.find(line)?.groupValues?.get(1)
        } ?: "ICICI Bank"

        val paymentMethod = UpiReceiptParser.detectPaymentMethod(fullText)

        return UpiReceiptData(
            amount = amount,
            payeeName = payee,
            recipientName = null,
            upiId = upiId,
            dateTime = dateTime,
            referenceNumber = utr,
            comment = comment,
            accountOrBankHint = bankHint,
            paymentMethodHint = paymentMethod,
            isExpense = true,
            isTransfer = isCcBillPayment,
            targetAccountHint = cardLast4,
            rawText = fullText
        )
    }
}
