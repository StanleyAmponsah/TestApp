package com.stanley.testapp

/**
 * Ghana mobile: fixed **+233** and exactly **9** national digits (user enters only the 9).
 * Full digits: 233 + 9 = 12 digits. E.164: +233XXXXXXXXX
 */
object GhanaPhone {

    private const val PREFIX_DIGITS = "233"

    fun digitsOnly(raw: String): String = raw.filter { it.isDigit() }

    /** User enters only national 9 digits (no country code in the field). */
    fun isValidNineNational(nine: String): Boolean {
        val d = digitsOnly(nine)
        return d.length == 9 && d.all { it.isDigit() }
    }

    fun toE164FromNineNational(nineDigits: String): String? {
        if (!isValidNineNational(nineDigits)) return null
        val d = digitsOnly(nineDigits)
        return "+$PREFIX_DIGITS$d"
    }

    /** 12 digits starting with 233, no + prefix in string. */
    fun phoneIndex12FromNine(nineDigits: String): String? {
        if (!isValidNineNational(nineDigits)) return null
        return PREFIX_DIGITS + digitsOnly(nineDigits)
    }

    /**
     * Login field: strip non-digits, then normalize to `accountPhones` key (12 digits, 233…).
     * Accepts flexible typing (spaces, +, dashes): full international, 9-digit national, or local 0XXXXXXXXX.
     */
    fun loginInputToPhoneIndexKey(input: String): String? {
        val d = digitsOnly(input)
        return when {
            d.length == 12 && d.startsWith(PREFIX_DIGITS) -> d
            d.length == 9 -> PREFIX_DIGITS + d
            d.length == 10 && d.startsWith("0") -> PREFIX_DIGITS + d.substring(1)
            else -> null
        }
    }
}
