package com.stanley.testapp

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.database.FirebaseDatabase
import java.util.concurrent.TimeUnit

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var tilLoginIdentifier: TextInputLayout
    private lateinit var tilPassword: TextInputLayout
    private lateinit var inputLoginIdentifier: TextInputEditText
    private lateinit var inputPassword: TextInputEditText
    private lateinit var buttonSubmit: MaterialButton
    private lateinit var buttonForgot: MaterialButton
    private lateinit var progress: ProgressBar
    private lateinit var textCreateAccount: TextView

    private var forgotVerificationId: String? = null
    private var forgotCallbacks: PhoneAuthProvider.OnVerificationStateChangedCallbacks? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        applyAuthBrandWindowInsets()
        auth = FirebaseAuth.getInstance()

        tilLoginIdentifier = findViewById(R.id.til_login_identifier)
        tilPassword = findViewById(R.id.til_password)
        inputLoginIdentifier = findViewById(R.id.input_login_identifier)
        inputPassword = findViewById(R.id.input_password)
        buttonSubmit = findViewById(R.id.button_submit)
        buttonForgot = findViewById(R.id.button_forgot_password)
        progress = findViewById(R.id.progress)
        textCreateAccount = findViewById(R.id.text_create_account)

        buttonSubmit.setOnClickListener { submit() }
        buttonForgot.setOnClickListener { showForgotPasswordDialog() }
        textCreateAccount.setOnClickListener {
            startActivity(Intent(this, CreateAccountActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        if (auth.currentUser != null) {
            goToMain()
        }
    }

    private fun clearFieldErrors() {
        tilLoginIdentifier.error = null
        tilPassword.error = null
    }

    private fun submit() {
        clearFieldErrors()
        val password = inputPassword.text?.toString().orEmpty()
        if (password.isEmpty()) {
            tilPassword.error = getString(R.string.auth_error_password_required)
            return
        }
        if (password.length < 6) {
            tilPassword.error = getString(R.string.auth_error_password_short)
            return
        }

        val raw = inputLoginIdentifier.text?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) {
            tilLoginIdentifier.error = getString(R.string.auth_error_identifier_required)
            return
        }

        when (val parsed = parseLoginIdentifier(raw)) {
            is LoginIdentifier.Email -> {
                setLoading(true)
                auth.signInWithEmailAndPassword(parsed.value, password).addOnCompleteListener { result ->
                    setLoading(false)
                    if (result.isSuccessful) {
                        goToMain()
                    } else {
                        showAuthError(result.exception)
                    }
                }
            }
            is LoginIdentifier.PhoneKey -> {
                setLoading(true)
                FirebaseDatabase.getInstance().reference
                    .child("accountPhones")
                    .child(parsed.key)
                    .get()
                    .addOnSuccessListener { phoneSnap ->
                        val uid = phoneSnap.getValue(String::class.java)
                        if (uid == null) {
                            setLoading(false)
                            tilLoginIdentifier.error =
                                getString(R.string.auth_error_phone_not_registered)
                            return@addOnSuccessListener
                        }
                        FirebaseDatabase.getInstance().reference
                            .child("users")
                            .child(uid)
                            .child("email")
                            .get()
                            .addOnSuccessListener { emailSnap ->
                                val email = emailSnap.getValue(String::class.java)
                                if (email.isNullOrBlank()) {
                                    setLoading(false)
                                    Snackbar.make(
                                        findViewById(android.R.id.content),
                                        getString(R.string.auth_error_generic),
                                        Snackbar.LENGTH_LONG,
                                    ).show()
                                    return@addOnSuccessListener
                                }
                                auth.signInWithEmailAndPassword(email, password)
                                    .addOnCompleteListener { result ->
                                        setLoading(false)
                                        if (result.isSuccessful) {
                                            goToMain()
                                        } else {
                                            showAuthError(result.exception)
                                        }
                                    }
                            }
                            .addOnFailureListener {
                                setLoading(false)
                                Snackbar.make(
                                    findViewById(android.R.id.content),
                                    getString(R.string.auth_error_generic),
                                    Snackbar.LENGTH_LONG,
                                ).show()
                            }
                    }
                    .addOnFailureListener {
                        setLoading(false)
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_error_generic),
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
            }
            LoginIdentifier.Invalid -> {
                tilLoginIdentifier.error = getString(R.string.auth_error_identifier_invalid)
            }
        }
    }

    private sealed class LoginIdentifier {
        data class Email(val value: String) : LoginIdentifier()
        data class PhoneKey(val key: String) : LoginIdentifier()
        data object Invalid : LoginIdentifier()
    }

    private fun parseLoginIdentifier(raw: String): LoginIdentifier {
        val t = raw.trim()
        if (t.contains('@')) {
            return if (AuthValidators.isValidEmail(t)) {
                LoginIdentifier.Email(t)
            } else {
                LoginIdentifier.Invalid
            }
        }
        val phoneKey = GhanaPhone.loginInputToPhoneIndexKey(t)
        return if (phoneKey != null) {
            LoginIdentifier.PhoneKey(phoneKey)
        } else {
            LoginIdentifier.Invalid
        }
    }

    private fun showForgotPasswordDialog() {
        val padding = (24 * resources.displayMetrics.density).toInt()
        val rbEmail =
            RadioButton(this).apply {
                id = View.generateViewId()
                text = getString(R.string.auth_dialog_forgot_email_tab)
                isChecked = true
            }
        val rbPhone =
            RadioButton(this).apply {
                id = View.generateViewId()
                text = getString(R.string.auth_dialog_forgot_phone_tab)
            }
        val radioGroup =
            RadioGroup(this).apply {
                addView(rbEmail)
                addView(rbPhone)
            }
        val input = EditText(this).apply {
            hint = getString(R.string.auth_email_hint)
            inputType =
                android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val container =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padding, padding / 2, padding, padding / 2)
                addView(radioGroup)
                addView(input)
            }

        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            input.text?.clear()
            if (checkedId == rbPhone.id) {
                input.hint = getString(R.string.create_account_phone_hint)
                input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                input.filters = arrayOf(android.text.InputFilter.LengthFilter(128))
            } else {
                input.hint = getString(R.string.auth_email_hint)
                input.inputType =
                    android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                input.filters = arrayOf()
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.auth_dialog_forgot_title)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val isPhone = radioGroup.checkedRadioButtonId == rbPhone.id
                val value = input.text?.toString()?.trim().orEmpty()
                if (isPhone) {
                    val phoneKey = GhanaPhone.loginInputToPhoneIndexKey(value)
                    if (phoneKey == null) {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_error_identifier_invalid),
                            Snackbar.LENGTH_LONG,
                        ).show()
                        return@setPositiveButton
                    }
                    beginForgotPhoneFlow(phoneKey)
                } else {
                    if (!AuthValidators.isValidEmail(value)) {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_error_email_invalid),
                            Snackbar.LENGTH_LONG,
                        ).show()
                        return@setPositiveButton
                    }
                    auth.sendPasswordResetEmail(value).addOnCompleteListener {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_reset_email_sent),
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
                }
            }
            .show()
    }

    private fun beginForgotPhoneFlow(phoneKey: String) {
        FirebaseDatabase.getInstance().reference
            .child("accountPhones")
            .child(phoneKey)
            .get()
            .addOnSuccessListener { snap ->
                val uid = snap.getValue(String::class.java)
                if (uid == null) {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        getString(R.string.auth_error_phone_not_registered),
                        Snackbar.LENGTH_LONG,
                    ).show()
                    return@addOnSuccessListener
                }
                FirebaseDatabase.getInstance().reference
                    .child("users")
                    .child(uid)
                    .child("phone")
                    .get()
                    .addOnSuccessListener { phoneSnap ->
                        val e164 = phoneSnap.getValue(String::class.java)
                        if (e164.isNullOrBlank()) {
                            Snackbar.make(
                                findViewById(android.R.id.content),
                                getString(R.string.auth_error_generic),
                                Snackbar.LENGTH_LONG,
                            ).show()
                            return@addOnSuccessListener
                        }
                        sendForgotSms(e164)
                    }
                    .addOnFailureListener {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_error_generic),
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
            }
            .addOnFailureListener {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    getString(R.string.auth_error_generic),
                    Snackbar.LENGTH_LONG,
                ).show()
            }
    }

    private fun sendForgotSms(e164: String) {
        forgotCallbacks =
            object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    signInForgotThenPromptPassword(credential)
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        e.localizedMessage ?: getString(R.string.auth_error_generic),
                        Snackbar.LENGTH_LONG,
                    ).show()
                }

                override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken,
                ) {
                    forgotVerificationId = verificationId
                    showForgotOtpDialog()
                }
            }
        val options =
            PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164)
                .setTimeout(120L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(forgotCallbacks!!)
                .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
        Snackbar.make(
            findViewById(android.R.id.content),
            getString(R.string.auth_reset_sms_sent),
            Snackbar.LENGTH_LONG,
        ).show()
    }

    private fun showForgotOtpDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.auth_dialog_otp_hint)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.auth_dialog_otp_hint)
            .setView(input.apply {
                val p = (24 * resources.displayMetrics.density).toInt()
                setPadding(p, p / 2, p, 0)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val code = input.text?.toString()?.trim().orEmpty()
                val vid = forgotVerificationId
                if (code.length < 6 || vid == null) {
                    return@setPositiveButton
                }
                val credential = PhoneAuthProvider.getCredential(vid, code)
                signInForgotThenPromptPassword(credential)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun signInForgotThenPromptPassword(credential: PhoneAuthCredential) {
        auth.signInWithCredential(credential).addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Snackbar.make(
                    findViewById(android.R.id.content),
                    getString(R.string.auth_error_generic),
                    Snackbar.LENGTH_LONG,
                ).show()
                return@addOnCompleteListener
            }
            showNewPasswordAfterRecoveryDialog()
        }
    }

    private fun showNewPasswordAfterRecoveryDialog() {
        val padding = (24 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, padding / 2)
        }
        val pass1 = EditText(this).apply {
            hint = getString(R.string.auth_dialog_new_password)
            inputType =
                android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pass2 = EditText(this).apply {
            hint = getString(R.string.auth_dialog_confirm_new_password)
            inputType =
                android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(pass1)
        container.addView(pass2)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.auth_dialog_submit_new_password)
            .setView(container)
            .setPositiveButton(R.string.auth_dialog_submit_new_password) { _, _ ->
                val p1 = pass1.text?.toString().orEmpty()
                val p2 = pass2.text?.toString().orEmpty()
                val issue = AuthValidators.passwordIssue(p1)
                if (issue != null) {
                    auth.signOut()
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        passwordIssueMessage(issue),
                        Snackbar.LENGTH_LONG,
                    ).show()
                    return@setPositiveButton
                }
                if (p1 != p2) {
                    auth.signOut()
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        getString(R.string.auth_error_password_mismatch),
                        Snackbar.LENGTH_LONG,
                    ).show()
                    return@setPositiveButton
                }
                auth.currentUser?.updatePassword(p1)?.addOnCompleteListener { u ->
                    auth.signOut()
                    if (u.isSuccessful) {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_password_updated),
                            Snackbar.LENGTH_LONG,
                        ).show()
                    } else {
                        Snackbar.make(
                            findViewById(android.R.id.content),
                            getString(R.string.auth_error_generic),
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                auth.signOut()
            }
            .show()
    }

    private fun passwordIssueMessage(issue: AuthValidators.PasswordIssue): String =
        when (issue) {
            AuthValidators.PasswordIssue.SHORT ->
                getString(R.string.auth_error_password_weak_short)
            AuthValidators.PasswordIssue.NO_UPPER ->
                getString(R.string.auth_error_password_weak_upper)
            AuthValidators.PasswordIssue.NO_LOWER ->
                getString(R.string.auth_error_password_weak_lower)
            AuthValidators.PasswordIssue.NO_DIGIT ->
                getString(R.string.auth_error_password_weak_digit)
            AuthValidators.PasswordIssue.NO_SYMBOL ->
                getString(R.string.auth_error_password_weak_symbol)
        }

    private fun showAuthError(t: Throwable?) {
        val message = authErrorMessage(t)
        Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show()
    }

    private fun authErrorMessage(t: Throwable?): String {
        return when (t) {
            is FirebaseAuthWeakPasswordException -> getString(R.string.auth_error_password_short)
            is FirebaseAuthInvalidCredentialsException -> t.message
                ?: getString(R.string.auth_error_generic)
            is FirebaseAuthInvalidUserException -> t.message
                ?: getString(R.string.auth_error_generic)
            else -> t?.localizedMessage ?: getString(R.string.auth_error_generic)
        }
    }

    private fun setLoading(loading: Boolean) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        inputLoginIdentifier.isEnabled = !loading
        inputPassword.isEnabled = !loading
        buttonSubmit.isEnabled = !loading
        buttonForgot.isEnabled = !loading
        textCreateAccount.isEnabled = !loading
    }

    private fun goToMain() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            },
        )
        finish()
    }
}
