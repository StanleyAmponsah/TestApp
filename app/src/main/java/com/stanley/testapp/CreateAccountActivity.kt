package com.stanley.testapp

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ProgressBar
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import java.util.concurrent.TimeUnit

class CreateAccountActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var tilName: TextInputLayout
    private lateinit var tilEmail: TextInputLayout
    private lateinit var tilPhone: TextInputLayout
    private lateinit var tilPassword: TextInputLayout
    private lateinit var tilConfirm: TextInputLayout
    private lateinit var inputName: TextInputEditText
    private lateinit var inputEmail: TextInputEditText
    private lateinit var inputPhone: TextInputEditText
    private lateinit var inputPassword: TextInputEditText
    private lateinit var inputConfirm: TextInputEditText
    private lateinit var buttonCreate: MaterialButton
    private lateinit var progress: ProgressBar

    private var pendingUid: String? = null
    private var pendingPhoneKey: String? = null
    private var pendingEmailKey: String? = null
    private var pendingE164: String? = null
    private var smsVerificationId: String? = null

    private val linkCallbacks =
        object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                linkPhoneCredential(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                setLoading(false)
                rollbackFull(getString(R.string.create_account_sms_link_failed))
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
                smsVerificationId = verificationId
                setLoading(false)
                showSmsCodeDialog()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_create_account)
        applyAuthBrandWindowInsets()
        auth = FirebaseAuth.getInstance()

        val toolbar = findViewById<MaterialToolbar>(R.id.create_account_toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        tilName = findViewById(R.id.til_name)
        tilEmail = findViewById(R.id.til_email)
        tilPhone = findViewById(R.id.til_phone)
        tilPassword = findViewById(R.id.til_password)
        tilConfirm = findViewById(R.id.til_confirm_password)
        inputName = findViewById(R.id.input_name)
        inputEmail = findViewById(R.id.input_email)
        inputPhone = findViewById(R.id.input_phone)
        inputPassword = findViewById(R.id.input_password)
        inputConfirm = findViewById(R.id.input_confirm_password)
        buttonCreate = findViewById(R.id.button_create_account)
        progress = findViewById(R.id.progress)

        buttonCreate.setOnClickListener { submit() }
    }

    private fun clearErrors() {
        tilName.error = null
        tilEmail.error = null
        tilPhone.error = null
        tilPassword.error = null
        tilConfirm.error = null
    }

    private fun passwordIssueString(issue: AuthValidators.PasswordIssue): String =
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

    private fun submit() {
        clearErrors()
        val name = inputName.text?.toString()?.trim().orEmpty()
        val email = inputEmail.text?.toString()?.trim().orEmpty()
        val nine = inputPhone.text?.toString().orEmpty()
        val password = inputPassword.text?.toString().orEmpty()
        val confirm = inputConfirm.text?.toString().orEmpty()

        if (name.isEmpty()) {
            tilName.error = getString(R.string.create_account_error_name_required)
            return
        }
        if (email.isEmpty()) {
            tilEmail.error = getString(R.string.auth_error_email_required)
            return
        }
        if (!AuthValidators.isValidEmail(email)) {
            tilEmail.error = getString(R.string.auth_error_email_invalid)
            return
        }
        val phoneE164 = GhanaPhone.toE164FromNineNational(nine)
        val phoneKey = GhanaPhone.phoneIndex12FromNine(nine)
        if (phoneE164 == null || phoneKey == null) {
            tilPhone.error = getString(R.string.create_account_error_phone_invalid)
            return
        }
        val passIssue = AuthValidators.passwordIssue(password)
        if (passIssue != null) {
            tilPassword.error = passwordIssueString(passIssue)
            return
        }
        if (confirm != password) {
            tilConfirm.error = getString(R.string.auth_error_password_mismatch)
            return
        }

        val emailKey = AccountIndex.emailIndexKey(email)

        setLoading(true)
        auth.createUserWithEmailAndPassword(email, password).addOnCompleteListener { result ->
            if (!result.isSuccessful) {
                setLoading(false)
                val t = result.exception
                val msg =
                    when (t) {
                        is FirebaseAuthWeakPasswordException ->
                            getString(R.string.auth_error_password_weak_short)
                        is FirebaseAuthUserCollisionException ->
                            getString(R.string.create_account_error_email_in_use)
                        else -> t?.localizedMessage ?: getString(R.string.auth_error_generic)
                    }
                Snackbar.make(findViewById(android.R.id.content), msg, Snackbar.LENGTH_LONG).show()
                return@addOnCompleteListener
            }
            val user = auth.currentUser
            if (user == null) {
                setLoading(false)
                return@addOnCompleteListener
            }
            val uid = user.uid
            pendingUid = uid
            pendingPhoneKey = phoneKey
            pendingEmailKey = emailKey
            pendingE164 = phoneE164

            AccountIndex.claimPhone(phoneKey, uid) { phoneResult ->
                phoneResult.fold(
                    onSuccess = {
                        AccountIndex.claimEmail(emailKey, uid) { emailResult ->
                            emailResult.fold(
                                onSuccess = { saveProfileThenSms(name, email, phoneE164, uid) },
                                onFailure = { e ->
                                    AccountIndex.releasePhone(phoneKey, uid)
                                    rollbackAuthOnly(
                                        if (e is AccountIndex.EmailTakenException) {
                                            getString(R.string.create_account_error_email_in_use)
                                        } else {
                                            e.message ?: getString(R.string.auth_error_generic)
                                        },
                                    )
                                },
                            )
                        }
                    },
                    onFailure = { e ->
                        rollbackAuthOnly(
                            if (e is AccountIndex.PhoneTakenException) {
                                getString(R.string.create_account_error_phone_in_use)
                            } else {
                                e.message ?: getString(R.string.auth_error_generic)
                            },
                        )
                    },
                )
            }
        }
    }

    private fun saveProfileThenSms(name: String, email: String, phoneE164: String, uid: String) {
        val profile =
            UserProfileChangeRequest.Builder()
                .setDisplayName(name)
                .build()
        auth.currentUser!!.updateProfile(profile).addOnCompleteListener { profileTask ->
            if (!profileTask.isSuccessful) {
                rollbackFull(getString(R.string.auth_error_generic))
                return@addOnCompleteListener
            }
            val updates =
                mapOf(
                    "name" to name,
                    "email" to email,
                    "phone" to phoneE164,
                )
            FirebaseDatabase.getInstance().reference
                .child("users")
                .child(uid)
                .updateChildren(updates)
                .addOnCompleteListener { dbTask ->
                    if (!dbTask.isSuccessful) {
                        rollbackFull(getString(R.string.auth_error_generic))
                    } else {
                        startPhoneVerification(phoneE164)
                    }
                }
        }
    }

    private fun startPhoneVerification(phoneE164: String) {
        setLoading(true)
        val options =
            PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phoneE164)
                .setTimeout(120L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(linkCallbacks)
                .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    private fun showSmsCodeDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.auth_dialog_otp_hint)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.create_account_sms_title)
            .setMessage(R.string.create_account_sms_message)
            .setView(input)
            .setCancelable(false)
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                rollbackFull(getString(R.string.create_account_sms_link_failed))
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val code = input.text?.toString()?.trim().orEmpty()
                val vid = smsVerificationId
                if (code.length < 6 || vid == null) {
                    rollbackFull(getString(R.string.create_account_sms_link_failed))
                    return@setPositiveButton
                }
                setLoading(true)
                val credential = PhoneAuthProvider.getCredential(vid, code)
                linkPhoneCredential(credential)
            }
            .show()
    }

    private fun linkPhoneCredential(credential: PhoneAuthCredential) {
        val user = auth.currentUser
        if (user == null) {
            setLoading(false)
            return
        }
        user.linkWithCredential(credential).addOnCompleteListener { task ->
            setLoading(false)
            if (task.isSuccessful) {
                pendingUid = null
                pendingPhoneKey = null
                pendingEmailKey = null
                pendingE164 = null
                smsVerificationId = null
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        flags =
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    },
                )
                finish()
            } else {
                rollbackFull(getString(R.string.create_account_sms_link_failed))
                Snackbar.make(
                    findViewById(android.R.id.content),
                    task.exception?.localizedMessage
                        ?: getString(R.string.auth_error_generic),
                    Snackbar.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun rollbackAuthOnly(message: String) {
        setLoading(false)
        pendingUid = null
        pendingPhoneKey = null
        pendingEmailKey = null
        pendingE164 = null
        auth.currentUser?.delete()?.addOnCompleteListener {
            auth.signOut()
            Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show()
        } ?: run {
            auth.signOut()
            Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun rollbackFull(message: String) {
        val uid = pendingUid ?: auth.currentUser?.uid
        val phoneKey = pendingPhoneKey
        val emailKey = pendingEmailKey
        setLoading(false)
        pendingUid = null
        pendingPhoneKey = null
        pendingEmailKey = null
        pendingE164 = null
        smsVerificationId = null
        if (uid != null) {
            if (phoneKey != null) {
                AccountIndex.releasePhone(phoneKey, uid)
            }
            if (emailKey != null) {
                AccountIndex.releaseEmail(emailKey, uid)
            }
            AccountIndex.deleteUserNode(uid)
        }
        auth.currentUser?.delete()?.addOnCompleteListener {
            auth.signOut()
            Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show()
        } ?: run {
            auth.signOut()
            Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun setLoading(loading: Boolean) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        inputName.isEnabled = !loading
        inputEmail.isEnabled = !loading
        inputPhone.isEnabled = !loading
        inputPassword.isEnabled = !loading
        inputConfirm.isEnabled = !loading
        buttonCreate.isEnabled = !loading
    }
}
