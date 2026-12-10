package com.example.common

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Centralizes conversion of raw exceptions, Firebase errors, and backend messages into
 * concise, user-friendly statements that never leak technical or implementation details.
 */
object UserErrorMapper {

    const val OFFLINE_TITLE = "You are offline"
    const val OFFLINE_MESSAGE = "You are offline. Connect to the internet."
    const val LOGIN_INVALID_CREDENTIALS = "Incorrect email or password."
    const val INSUFFICIENT_FUNDS = "Insufficient funds."
    const val PERMISSION_DENIED = "Permission denied."
    const val SESSION_EXPIRED = "Session expired. Sign in again."

    fun isNetworkError(throwable: Throwable? = null, rawMessage: String? = null): Boolean {
        var current = throwable
        var depth = 0
        while (current != null && depth < 12) {
            if (current is UnknownHostException ||
                current is ConnectException ||
                current is SocketTimeoutException ||
                current is NoRouteToHostException ||
                current is SocketException ||
                current is InterruptedIOException ||
                current is TimeoutCancellationException ||
                current is FirebaseNetworkException ||
                (current is IOException && current !is FirebaseException)
            ) {
                return true
            }
            if (current is FirebaseFirestoreException) {
                val code = current.code
                if (code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    return true
                }
            }
            if (current is FirebaseAuthException && current.errorCode == "ERROR_NETWORK_REQUEST_FAILED") {
                return true
            }
            if (hasNetworkText(current.message)) {
                return true
            }
            current = current.cause
            depth++
        }
        return hasNetworkText(rawMessage)
    }

    private fun hasNetworkText(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase()
        return lower.contains("unable to resolve host") ||
            lower.contains("failed to connect") ||
            lower.contains("no address associated with hostname") ||
            lower.contains("network is unreachable") ||
            lower.contains("network error") ||
            lower.contains("connection reset") ||
            lower.contains("connection refused") ||
            lower.contains("connection aborted") ||
            lower.contains("software caused connection abort") ||
            lower.contains("timed out") ||
            lower.contains("timeout") ||
            lower.contains("you are offline") ||
            lower.contains("no internet") ||
            lower.contains("offline") ||
            lower.contains("unavailable") ||
            lower.contains("client is offline")
    }

    fun fromAuthException(
        throwable: Throwable?,
        isLogin: Boolean,
        fallback: String = if (isLogin) "Sign in failed." else "Sign up failed."
    ): String {
        if (isNetworkError(throwable)) {
            return OFFLINE_MESSAGE
        }

        val authCode = (throwable as? FirebaseAuthException)?.errorCode
        val raw = throwable?.message.orEmpty()
        val lower = raw.lowercase()

        if (authCode == "ERROR_USER_DISABLED" || lower.contains("user-disabled") || lower.contains("account has been disabled")) {
            return "Account disabled."
        }
        if (authCode == "ERROR_TOO_MANY_REQUESTS" || lower.contains("too many requests") || lower.contains("unusual activity") || lower.contains("blocked all requests")) {
            return "Too many attempts. Try later."
        }
        if (authCode == "ERROR_REQUIRES_RECENT_LOGIN" || lower.contains("recent login")) {
            return SESSION_EXPIRED
        }

        if (isLogin) {
            if (throwable is FirebaseAuthInvalidUserException ||
                throwable is FirebaseAuthInvalidCredentialsException ||
                authCode in setOf(
                    "ERROR_WRONG_PASSWORD",
                    "ERROR_USER_NOT_FOUND",
                    "ERROR_INVALID_CREDENTIAL",
                    "ERROR_INVALID_EMAIL"
                ) ||
                lower.contains("wrong password") ||
                lower.contains("password is invalid") ||
                lower.contains("invalid password") ||
                lower.contains("no user record") ||
                lower.contains("user not found") ||
                lower.contains("invalid credential") ||
                lower.contains("supplied auth credential") ||
                lower.contains("invalid email") ||
                lower.contains("badly formatted")
            ) {
                return LOGIN_INVALID_CREDENTIALS
            }
            if (lower.contains("removed") || lower.contains("deleted")) {
                return "Account removed."
            }
            if (lower.contains("inactive")) {
                return "Account inactive."
            }
            return sanitize(raw, fallback)
        }

        // Registration / password reset / account creation paths
        return when {
            authCode == "ERROR_EMAIL_ALREADY_IN_USE" || lower.contains("already in use") ->
                "Email already in use."
            authCode == "ERROR_WEAK_PASSWORD" || lower.contains("weak password") ->
                "Password is too weak."
            authCode == "ERROR_INVALID_EMAIL" || lower.contains("badly formatted") || lower.contains("invalid email") ->
                "Invalid email."
            authCode == "ERROR_USER_NOT_FOUND" || lower.contains("no user record") ->
                "Account not found."
            else -> sanitize(raw, fallback)
        }
    }

    fun fromException(
        throwable: Throwable?,
        fallback: String = "Action failed."
    ): String {
        if (throwable == null) return fallback
        if (isNetworkError(throwable)) return OFFLINE_MESSAGE

        if (throwable is FirebaseAuthException) {
            return fromAuthException(throwable, isLogin = false, fallback = fallback)
        }

        if (throwable is FirebaseFirestoreException) {
            return when (throwable.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> PERMISSION_DENIED
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> SESSION_EXPIRED
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> OFFLINE_MESSAGE
                FirebaseFirestoreException.Code.NOT_FOUND -> "Not found."
                FirebaseFirestoreException.Code.ALREADY_EXISTS -> "Already exists."
                FirebaseFirestoreException.Code.ABORTED -> "Action conflicted. Try again."
                else -> fallback
            }
        }

        return sanitize(throwable.message, fallback)
    }

    fun sanitize(rawMessage: String?, fallback: String = "Action failed."): String {
        val trimmed = rawMessage?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallback
        if (isNetworkError(rawMessage = trimmed)) return OFFLINE_MESSAGE

        val lower = trimmed.lowercase()

        // 1. Insufficient funds / treasury or M-Pesa balance messages
        if (lower.contains("insufficient") ||
            lower.contains("exceeds treasury") ||
            lower.contains("not enough fund") ||
            lower.contains("no enough fund") ||
            lower.contains("not enough balance") ||
            lower.contains("balance for loan plus")
        ) {
            return INSUFFICIENT_FUNDS
        }

        // 2. Credential errors (never reveal which credential failed)
        if (lower.contains("incorrect email or password") ||
            lower.contains("invalid email or password") ||
            lower.contains("wrong password") ||
            lower.contains("password is invalid") ||
            lower.contains("invalid password") ||
            lower.contains("supplied auth credential") ||
            lower.contains("no user record") ||
            lower.contains("user not found") ||
            lower.contains("invalid credential")
        ) {
            return LOGIN_INVALID_CREDENTIALS
        }

        // 3. Permission / auth session errors
        if (lower.contains("permission_denied") ||
            lower.contains("permission denied") ||
            lower.contains("insufficient permissions") ||
            lower.contains("unauthorized role") ||
            lower.contains("forbidden")
        ) {
            return PERMISSION_DENIED
        }

        if (lower.contains("unauthenticated") ||
            lower.contains("session expired") ||
            lower.contains("token expired") ||
            lower.contains("invalid token") ||
            lower.contains("sign in again")
        ) {
            return SESSION_EXPIRED
        }

        if (lower.contains("removed by an administrator") || lower.contains("account removed")) {
            return "Account removed."
        }

        // 4. Block internal/technical implementation leaks completely
        if (containsTechnicalLeak(lower)) {
            return fallback
        }

        // 5. Keep clear short domain messages, trim overly long ones
        return if (trimmed.length <= 90) {
            trimmed
        } else {
            fallback
        }
    }

    private fun containsTechnicalLeak(lower: String): Boolean {
        return lower.contains("firebase") ||
            lower.contains("firestore") ||
            lower.contains("render") ||
            lower.contains("daraja") ||
            lower.contains("safaricom") ||
            lower.contains("security rules") ||
            lower.contains("console") ||
            lower.contains("15 minutes") ||
            lower.contains("http ") ||
            lower.contains("https://") ||
            lower.contains("http://") ||
            lower.contains("exception") ||
            lower.contains("stacktrace") ||
            lower.contains("json") ||
            lower.contains("code:") ||
            lower.contains("status_code") ||
            lower.contains("sql") ||
            lower.contains("retrofit") ||
            lower.contains("okhttp") ||
            lower.contains("localhost") ||
            lower.contains("127.0.0.1") ||
            lower.contains("0.0.0.0") ||
            lower.contains("redeploy")
    }
}
