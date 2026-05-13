package com.stanley.testapp

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import java.security.MessageDigest
import java.util.Locale

object AccountIndex {

    private fun ref() = FirebaseDatabase.getInstance().reference

    fun emailIndexKey(email: String): String {
        val norm = email.trim().lowercase(Locale.US)
        val digest = MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** 12 digits without leading +, e.g. 233XXXXXXXXX */
    fun phoneIndexKey(e164: String): String = e164.filter { it.isDigit() }

    fun claimPhone(
        phoneKey: String,
        uid: String,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        ref().child("accountPhones").child(phoneKey).runTransaction(
            object : Transaction.Handler {
                override fun doTransaction(currentData: MutableData): Transaction.Result {
                    val existing = currentData.getValue(String::class.java)
                    return when {
                        existing == null -> {
                            currentData.value = uid
                            Transaction.success(currentData)
                        }
                        existing == uid -> Transaction.success(currentData)
                        else -> Transaction.abort()
                    }
                }

                override fun onComplete(
                    error: DatabaseError?,
                    committed: Boolean,
                    currentData: DataSnapshot?,
                ) {
                    when {
                        error != null -> onComplete(Result.failure(Exception(error.message)))
                        !committed -> onComplete(Result.failure(PhoneTakenException()))
                        else -> onComplete(Result.success(Unit))
                    }
                }
            },
        )
    }

    fun claimEmail(
        emailKey: String,
        uid: String,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        ref().child("accountEmails").child(emailKey).runTransaction(
            object : Transaction.Handler {
                override fun doTransaction(currentData: MutableData): Transaction.Result {
                    val existing = currentData.getValue(String::class.java)
                    return when {
                        existing == null -> {
                            currentData.value = uid
                            Transaction.success(currentData)
                        }
                        existing == uid -> Transaction.success(currentData)
                        else -> Transaction.abort()
                    }
                }

                override fun onComplete(
                    error: DatabaseError?,
                    committed: Boolean,
                    currentData: DataSnapshot?,
                ) {
                    when {
                        error != null -> onComplete(Result.failure(Exception(error.message)))
                        !committed -> onComplete(Result.failure(EmailTakenException()))
                        else -> onComplete(Result.success(Unit))
                    }
                }
            },
        )
    }

    fun releasePhone(phoneKey: String, uid: String) {
        val r = ref().child("accountPhones").child(phoneKey)
        r.get().addOnSuccessListener { snap ->
            if (snap.getValue(String::class.java) == uid) {
                r.removeValue()
            }
        }
    }

    fun releaseEmail(emailKey: String, uid: String) {
        val r = ref().child("accountEmails").child(emailKey)
        r.get().addOnSuccessListener { snap ->
            if (snap.getValue(String::class.java) == uid) {
                r.removeValue()
            }
        }
    }

    fun deleteUserNode(uid: String) {
        ref().child("users").child(uid).removeValue()
    }

    class PhoneTakenException : Exception()
    class EmailTakenException : Exception()
}
