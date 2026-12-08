package org.totschnig.myexpenses.util.upi.rules

import org.totschnig.myexpenses.util.upi.ReceiptParserRule
import org.totschnig.myexpenses.util.upi.UpiReceiptData
import org.totschnig.myexpenses.util.upi.UpiReceiptParser
import java.util.Locale

object BhimReceiptRule : ReceiptParserRule {

    override val ruleName: String = "BHIM"

    override fun matches(fullText: String, lines: List<String>): Boolean {
        val lower = fullText.lowercase(Locale.ROOT)
        return lower.contains("bhim") ||
                lower.contains("bharat's own") ||
                (lower.contains("banking name") && (lower.contains("to upi id") || lower.contains("debited account")))
    }

    override fun parse(
        lines: List<String>,
        fullText: String,
        effectiveUserNames: List<String>,
        effectiveUserPhones: List<String>
    ): UpiReceiptData? {
        val amount = UpiReceiptParser.extractAmount(lines, fullText)
        val dateTime = UpiReceiptParser.extractDateTime(lines, fullText)

        val rightColumnNoise = Regex("""(?i)\b(?:no\s+remarks?|remarks?|date\s*&\s*time|date\s+and\s+time|transaction\s+id|paid\s+in\s+[0-9.]+\s*seconds?)\b""")
        val stopLabels = Regex("""(?i)(?:transaction\s+id|date\s*&\s*time|to\s+upi\s+id|from\s+upi\s+id|from\s+upl\s*id|debited\s+account|process\s+details|remarks?)""")

        fun isAmountOrIdNoise(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return true
            if (trimmed.startsWith("-") && trimmed.length >= 4 && trimmed.substring(1).all { it.isDigit() }) return false
            if (Regex("""(?i)^paid\s+in\s+[0-9.]+\s*seconds?$""").matches(trimmed)) return true
            if (Regex("""^\d{10,24}(?:\s*[^\w\s]|(?:\s+[A-Za-z]))?$""").matches(trimmed)) return true
            val amtCleaned = UpiReceiptParser.cleanAmountCandidate(trimmed).replace(",", "")
            if (amtCleaned.matches(Regex("""^[0-9]+(?:\.[0-9]{1,2})?$"""))) return true
            return false
        }

        // 1. Payee: Lines near "Banking Name" (resilient to 2-column OCR interleaving where amount/Transaction ID slips in)
        val bnIdx = lines.indexOfFirst { it.contains("banking name", ignoreCase = true) }
        var payee: String? = null
        if (bnIdx >= 0) {
            val parts = mutableListOf<String>()
            val sameLine = lines[bnIdx].replace(Regex("""(?i).*banking\s+name\s*[:\-]?"""), "").trim()
            if (sameLine.isNotEmpty() && !isAmountOrIdNoise(sameLine)) parts += sameLine
            for (i in (bnIdx + 1) until minOf(lines.size, bnIdx + 6)) {
                val l = lines[i].trim()
                if (isAmountOrIdNoise(l)) continue
                if (l.contains("@")) break
                val m = stopLabels.find(l)
                if (m != null) {
                    val before = l.substring(0, m.range.first).trim()
                    if (before.isNotEmpty() && !isAmountOrIdNoise(before)) parts += before
                    // If we haven't collected a payee yet (e.g. "Transaction ID" interleaved before the banking name value), keep looking
                    if (parts.isNotEmpty()) break else continue
                }
                val candidateClean = UpiReceiptParser.cleanPayee(l)
                if (UpiReceiptParser.isValidPayee(candidateClean)) {
                    parts += l
                    // Single-line banking names stop once a subsequent section label or VPA arrives
                    if (parts.size >= 2) break
                }
            }
            val joinedPayee = parts.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
            val cleaned = UpiReceiptParser.cleanPayee(joinedPayee)
            if (UpiReceiptParser.isValidPayee(cleaned)) {
                payee = cleaned
            }
        }
        // Fallback 1b: BHIM process timeline "Payment received by <Merchant>"
        if (payee == null) {
            val recIdx = lines.indexOfFirst { it.contains("payment received by", ignoreCase = true) }
            if (recIdx >= 0) {
                val recParts = mutableListOf<String>()
                val same = lines[recIdx].replace(Regex("""(?i).*payment\s+received\s+by\s*"""), "").trim()
                if (same.isNotEmpty()) recParts += same
                if (recIdx + 1 < lines.size) {
                    val next = lines[recIdx + 1].trim()
                    if (next.isNotEmpty() &&
                        !Regex("""(?i)(?:hide\s+details|more\s+details|share|powered\s+by|bhim|split\s+this)""").containsMatchIn(next)
                    ) {
                        recParts += next
                    }
                }
                val recClean = UpiReceiptParser.cleanPayee(recParts.joinToString(" "))
                if (UpiReceiptParser.isValidPayee(recClean)) {
                    payee = recClean
                }
            }
        }
        if (payee == null) {
            payee = UpiReceiptParser.extractPayee(lines, null, fullText)
        }

        // 2. UPI ID: Multi-line wrapped text under "To UPI ID" (skipping interleaved Txn ID / speed banner, supporting reversed @handle\nPREFIX)
        val upiIdx = lines.indexOfFirst { it.contains("to upi id", ignoreCase = true) }
        var upiId: String? = null
        if (upiIdx >= 0) {
            val rawParts = mutableListOf<String>()
            val sameLineRaw = lines[upiIdx].replace(Regex("""(?i).*to\s+upi\s+id\s*[:\-]?"""), "")
            val sameLine = rightColumnNoise.replace(sameLineRaw, " ").trim()
            if (sameLine.isNotEmpty()) rawParts += sameLine
            for (i in (upiIdx + 1) until minOf(lines.size, upiIdx + 8)) {
                val l = lines[i].trim()
                if (l.isEmpty()) continue
                if (Regex("""(?i)debited\s+account|process\s+details|from\s+upi|from\s+upl|payment\s+instrument|icici|hdfc|sbi\b|axis""").containsMatchIn(l) && !l.contains("@")) {
                    break
                }
                // Skip interleaved Transaction ID / "Paid in X.XX Seconds" / masked "******8355"
                if (isAmountOrIdNoise(l) || Regex("""\*{2,}|\*\s+\*""").containsMatchIn(l)) continue
                val stripped = rightColumnNoise.replace(l, " ").trim()
                if (stripped.isEmpty()) continue
                rawParts += stripped
                // If line starts with "@handle" and no prefix collected yet, grab 1 following prefix line (ML Kit vertical block flip: "@ybl" before "ZEPTOONLINE")
                if (stripped.startsWith("@") && rawParts.size == 1 && i + 1 < lines.size) {
                    val afterAt = lines[i + 1].trim()
                    if (afterAt.matches(Regex("""^[A-Za-z0-9._\-]{2,}$""")) && !isAmountOrIdNoise(afterAt)) {
                        rawParts.add(0, afterAt)
                    }
                    break
                }
                if (stripped.contains("@")) break
            }
            val stitched = rawParts.joinToString("").replace(Regex("""\s+"""), "")
            upiId = Regex("""[A-Za-z0-9][A-Za-z0-9._\-]*@[A-Za-z]{2,}""").find(stitched)?.value
        }
        if (upiId == null) {
            upiId = UpiReceiptParser.extractUpiId(lines, effectiveUserPhones, fullText)
        }

        // 3. Reference / Transaction ID: Labeled under or nearby "Transaction ID" (handles copy-icon OCR noise like "212251623593 G" or "095336821386 !")
        var utr: String? = null
        val txnIdx = lines.indexOfFirst { it.contains("transaction id", ignoreCase = true) }
        if (txnIdx >= 0) {
            for (i in txnIdx until minOf(lines.size, txnIdx + 5)) {
                val tokens = lines[i].trim().split(Regex("""[\s,;]+""")).map { it.trim(':', ',', ';', '-', '!', '|', '[', ']') }
                val cand = tokens.firstOrNull { it.matches(Regex("""\d{10,24}""")) }
                if (cand != null) {
                    utr = cand
                    break
                }
            }
        }
        if (utr == null) {
            // Also look for 12-digit UTR with trailing single-char icon artifact anywhere in receipt
            for (l in lines) {
                if (l.contains("*") || l.contains("account", ignoreCase = true) || l.contains("@")) continue
                val m = Regex("""^\s*(\d{12})(?:\s*[^\d\s]|\s+[A-Za-z])?\s*$""").find(l)
                if (m != null) {
                    utr = m.groupValues[1]
                    break
                }
            }
        }
        if (utr == null) {
            utr = UpiReceiptParser.extractUtr(lines, fullText)
        }

        // 4. Notes / Remarks: Under "Remarks". Ignore "NO REMARK" or empty
        var comment: String? = null
        val hasNoRemark = Regex("""(?i)\bno\s+remarks?\b""").containsMatchIn(fullText)
        if (!hasNoRemark) {
            val remarksIdx = lines.indexOfFirst { it.contains("remarks", ignoreCase = true) }
            if (remarksIdx >= 0) {
                for (i in remarksIdx until minOf(lines.size, remarksIdx + 3)) {
                    val raw = lines[i].replace(Regex("""(?i).*remarks?\s*[:\-]?"""), "").trim()
                    if (raw.isNotEmpty() && !raw.contains("NO REMARK", ignoreCase = true)) {
                        val cleaned = UpiReceiptParser.cleanComment(raw)
                        if (UpiReceiptParser.isValidUserComment(cleaned, payee)) {
                            comment = cleaned
                            break
                        }
                    }
                }
            }
        }

        // 5. Account: Under "Debited account"
        var bankHint: String? = null
        val debitIdx = lines.indexOfFirst { it.contains("debited account", ignoreCase = true) }
        if (debitIdx >= 0) {
            for (i in (debitIdx + 1) until minOf(lines.size, debitIdx + 3)) {
                val line = lines[i].trim()
                if (line.isNotEmpty() && !line.contains("process details", ignoreCase = true)) {
                    bankHint = line
                    break
                }
            }
        }
        if (bankHint == null) {
            bankHint = UpiReceiptParser.extractBankHint(lines, fullText)
        }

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
            rawText = fullText
        )
    }
}
