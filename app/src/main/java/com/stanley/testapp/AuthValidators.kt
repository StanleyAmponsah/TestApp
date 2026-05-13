package com.stanley.testapp

import android.util.Patterns
import java.util.regex.Pattern

object AuthValidators {

    private val extraEmail =
        Pattern.compile(
            "^[\\w.+-]+@[\\w.-]+\\.[a-zA-Z]{2,}$",
        )

    fun isValidEmail(email: String): Boolean {
        val t = email.trim()
        if (t.isEmpty()) return false
        if (!Patterns.EMAIL_ADDRESS.matcher(t).matches()) return false
        return extraEmail.matcher(t).matches()
    }

    enum class PasswordIssue {
        SHORT,
        NO_UPPER,
        NO_LOWER,
        NO_DIGIT,
        NO_SYMBOL,
    }

    private val symbol = Pattern.compile("[!\"#$%&'()*+,\\-./:;<=>?@\\[\\\\\\]^_`{|}~]")

    fun passwordIssue(password: String): PasswordIssue? {
        if (password.length < 8) return PasswordIssue.SHORT
        if (!password.any { it.isUpperCase() }) return PasswordIssue.NO_UPPER
        if (!password.any { it.isLowerCase() }) return PasswordIssue.NO_LOWER
        if (!password.any { it.isDigit() }) return PasswordIssue.NO_DIGIT
        if (!symbol.matcher(password).find()) return PasswordIssue.NO_SYMBOL
        return null
    }
}
