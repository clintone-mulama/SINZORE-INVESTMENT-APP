package com.example.common

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserErrorMapperTest {

    @Test
    fun `network exceptions map to offline message`() {
        val networkThrowables = listOf(
            UnknownHostException("Unable to resolve host firestore.googleapis.com"),
            SocketTimeoutException("connect timed out"),
            FirebaseNetworkException("A network error occurred"),
            FirebaseFirestoreException("UNAVAILABLE", FirebaseFirestoreException.Code.UNAVAILABLE),
            RuntimeException("wrapper", UnknownHostException("no address"))
        )

        for (error in networkThrowables) {
            assertTrue(UserErrorMapper.isNetworkError(error))
            assertEquals(UserErrorMapper.OFFLINE_MESSAGE, UserErrorMapper.fromException(error))
            assertEquals(
                UserErrorMapper.OFFLINE_MESSAGE,
                UserErrorMapper.fromAuthException(error, isLogin = true)
            )
        }
    }

    @Test
    fun `login credential failures return uniform neutral message`() {
        val loginCredentialMessages = listOf(
            "There is no user record corresponding to this identifier.",
            "The password is invalid or the user does not have a password.",
            "The supplied auth credential is incorrect, malformed or has expired.",
            "The email address is badly formatted.",
            "Wrong password"
        )

        for (msg in loginCredentialMessages) {
            val ex = RuntimeException(msg)
            assertEquals(
                UserErrorMapper.LOGIN_INVALID_CREDENTIALS,
                UserErrorMapper.fromAuthException(ex, isLogin = true)
            )
        }

        val sanitizeCredentialMessages = listOf(
            "There is no user record corresponding to this identifier.",
            "The password is invalid or the user does not have a password.",
            "The supplied auth credential is incorrect, malformed or has expired.",
            "Wrong password",
            "Incorrect email or password."
        )
        for (msg in sanitizeCredentialMessages) {
            assertEquals(
                UserErrorMapper.LOGIN_INVALID_CREDENTIALS,
                UserErrorMapper.sanitize(msg, "Sign in failed.")
            )
        }

        assertEquals(
            "Invalid email.",
            UserErrorMapper.fromAuthException(
                RuntimeException("The email address is badly formatted."),
                isLogin = false
            )
        )
    }

    @Test
    fun `insufficient balance messages collapse to Insufficient funds`() {
        val inputs = listOf(
            "Insufficient balance for loan plus transaction.",
            "No enough fund for 250000 plus till transaction cost 54",
            "Loan principal plus Buy Goods disbursement fee exceeds treasury cash balance.",
            "Insufficient funds for transaction",
            "Not enough balance"
        )

        for (msg in inputs) {
            assertEquals(UserErrorMapper.INSUFFICIENT_FUNDS, UserErrorMapper.sanitize(msg))
        }
    }

    @Test
    fun `permission and session errors return short clean messages`() {
        assertEquals(
            UserErrorMapper.PERMISSION_DENIED,
            UserErrorMapper.fromException(
                FirebaseFirestoreException("PERMISSION_DENIED", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            )
        )
        assertEquals(
            UserErrorMapper.SESSION_EXPIRED,
            UserErrorMapper.fromException(
                FirebaseFirestoreException("UNAUTHENTICATED", FirebaseFirestoreException.Code.UNAUTHENTICATED)
            )
        )
    }

    @Test
    fun `technical implementation details are stripped cleanly`() {
        val leaks = listOf(
            "Check Firebase Console -> Firestore -> Rules",
            "Render service redeploy pending (wait up to 15 minutes)",
            "Daraja OAuth 401 http https://sandbox.safaricom.co.ke",
            "Retrofit HTTP 500 Internal Server Error",
            "JSON ParseException at line 1"
        )

        for (leak in leaks) {
            val result = UserErrorMapper.sanitize(leak, "Action failed.")
            assertEquals("Action failed.", result)
            assertFalse(result.lowercase().contains("firebase"))
            assertFalse(result.lowercase().contains("firestore"))
            assertFalse(result.lowercase().contains("render"))
            assertFalse(result.lowercase().contains("daraja"))
            assertFalse(result.lowercase().contains("http"))
        }
    }
}
