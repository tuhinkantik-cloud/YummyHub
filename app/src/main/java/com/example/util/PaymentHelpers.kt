package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlin.random.Random

data class CardValidationResult(
    val isValid: Boolean,
    val error: String? = null,
    val network: String = "Card",
    val last4: String = ""
)

object PaymentHelpers {

    fun isValidUpiId(upiId: String): Boolean {
        val trimmed = upiId.trim()
        return trimmed.matches(Regex("^[a-zA-Z0-9._\\-]{2,64}@[a-zA-Z]{2,32}$"))
    }

    fun launchUpiApp(
        context: Context,
        payeeUpiId: String,
        payeeName: String,
        amountInr: Int,
        transactionNote: String
    ): Boolean {
        return try {
            val uri = Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", payeeUpiId)
                .appendQueryParameter("pn", payeeName)
                .appendQueryParameter("tn", transactionNote)
                .appendQueryParameter("am", "$amountInr.00")
                .appendQueryParameter("cu", "INR")
                .build()
            val intent = Intent(Intent.ACTION_VIEW, uri)
            val chooser = Intent.createChooser(intent, "Pay ₹$amountInr via UPI")
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(chooser)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun validateCard(
        rawNumber: String,
        holderName: String,
        rawExpiry: String,
        rawCvv: String
    ): CardValidationResult {
        val digits = rawNumber.filter { it.isDigit() }
        if (digits.length !in 13..19) {
            return CardValidationResult(false, "Enter a valid 13–19 digit card number.")
        }
        if (!passesLuhnCheck(digits)) {
            return CardValidationResult(false, "Card number check failed. Double-check digits.")
        }
        if (holderName.trim().length < 2) {
            return CardValidationResult(false, "Enter the cardholder name.")
        }
        val cleanExp = rawExpiry.filter { it.isDigit() }
        if (cleanExp.length != 4) {
            return CardValidationResult(false, "Enter expiry in MM/YY format.")
        }
        val month = cleanExp.substring(0, 2).toIntOrNull() ?: 0
        val year = cleanExp.substring(2, 4).toIntOrNull() ?: 0
        if (month !in 1..12 || year < 25) {
            return CardValidationResult(false, "Card expiry date is invalid or expired.")
        }
        val cvv = rawCvv.filter { it.isDigit() }
        if (cvv.length !in 3..4) {
            return CardValidationResult(false, "Enter a valid 3 or 4 digit CVV.")
        }
        val network = when {
            digits.startsWith("4") -> "Visa"
            digits.startsWith("5") || digits.startsWith("2") -> "Mastercard"
            digits.startsWith("6") || digits.startsWith("81") || digits.startsWith("82") -> "RuPay"
            digits.startsWith("34") || digits.startsWith("37") -> "Amex"
            else -> "Card"
        }
        return CardValidationResult(
            isValid = true,
            network = network,
            last4 = digits.takeLast(4)
        )
    }

    private fun passesLuhnCheck(digits: String): Boolean {
        var sum = 0
        var doubleIt = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (doubleIt) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            doubleIt = !doubleIt
        }
        return sum % 10 == 0
    }

    fun generateMaskedRef(prefix: String, detail: String): String {
        val code = Random.nextInt(100000, 999999)
        return "$prefix-$detail-$code".take(80)
    }

    fun formatCardNumberInput(raw: String): String {
        val digits = raw.filter { it.isDigit() }.take(16)
        return digits.chunked(4).joinToString(" ")
    }

    fun formatExpiryInput(raw: String): String {
        val digits = raw.filter { it.isDigit() }.take(4)
        return if (digits.length > 2) "${digits.substring(0, 2)}/${digits.substring(2)}" else digits
    }
}
