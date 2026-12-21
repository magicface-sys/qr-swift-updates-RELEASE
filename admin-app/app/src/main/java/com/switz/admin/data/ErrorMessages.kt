package com.switz.admin.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException

object ErrorMessages {
    fun signIn(t: Throwable?): String {
        if (t == null) return "Sign-in failed. Please try again."
        if (t is SignInCancelledException) return "Sign-in cancelled."
        if (t is SetupException) return t.message ?: "Setup incomplete."
        if (t is FirebaseNetworkException) return "No internet connection. Check your network and try again."
        return "Sign-in failed: ${t.message ?: t.javaClass.simpleName}"
    }

    fun firestore(t: Throwable?): String {
        if (t == null) return "Unknown error."
        if (t is FirebaseFirestoreException) {
            if (t.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "Permission denied by Firestore rules. Is this account in admins/ with a verified email?"
            }
            if (t.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Firestore is unavailable. Check your connection."
            }
        }
        return t.message ?: t.javaClass.simpleName
    }
}
