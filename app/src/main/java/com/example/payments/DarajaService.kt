package com.example.payments

import android.util.Log
import com.example.network.ApiClient
import com.example.network.StkPushRequest
import com.example.network.StkQueryRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Routes all Safaricom Daraja M-Pesa STK Push and STK Query operations securely through the
 * Sinzore backend API on Render so that production Daraja credentials never reside in the APK.
 */
object DarajaService {
    private const val TAG = "DarajaService"
    private val KENYAN_PHONE_REGEX = Regex("^254[17]\\d{8}$")

    data class StkResponse(
        val isSuccessful: Boolean,
        val message: String,
        val transactionId: String? = null,
        val merchantRequestId: String? = null,
        val checkoutRequestId: String? = null
    )

    data class StkQueryResult(
        val isCompleted: Boolean,
        val isSuccessful: Boolean,
        val status: String? = null,
        val resultCode: String? = null,
        val resultDesc: String? = null,
        val mpesaReceiptNumber: String? = null
    )

    fun normalizePhoneNumber(phoneNumber: String): String {
        var cleaned = phoneNumber.replace(Regex("[\\s\\-()]"), "")
        if (cleaned.startsWith("+")) {
            cleaned = cleaned.substring(1)
        }
        return when {
            cleaned.startsWith("0") && cleaned.length == 10 -> "254${cleaned.substring(1)}"
            (cleaned.startsWith("7") || cleaned.startsWith("1")) && cleaned.length == 9 -> "254$cleaned"
            else -> cleaned
        }
    }

    fun isValidKenyanPhone(phoneNumber: String): Boolean {
        return KENYAN_PHONE_REGEX.matches(normalizePhoneNumber(phoneNumber))
    }

    private fun extractErrorMessage(errorBody: String?, fallback: String): String {
        if (errorBody.isNullOrBlank()) return fallback
        return try {
            val json = JSONObject(errorBody)
            json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("error").takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    suspend fun warmUp(force: Boolean = false) {
        ApiClient.warmUp(force)
    }

    /**
     * Dispatches a production M-Pesa STK Push via the authenticated Render backend service.
     */
    suspend fun initiateStkPush(
        amount: Double,
        phoneNumber: String,
        type: String = "CONTRIBUTION",
        loanId: String? = null,
        accountReference: String = "SinzoreFund",
        transactionDesc: String = "Contribution",
        memberId: String? = null,
        memberName: String? = null
    ): StkResponse = withContext(Dispatchers.IO) {
        try {
            if (amount.isNaN() || amount.isInfinite() || amount <= 0.0) {
                return@withContext StkResponse(
                    isSuccessful = false,
                    message = "Please enter a valid amount greater than zero."
                )
            }

            val roundedAmount = kotlin.math.ceil(amount)
            if (roundedAmount < 1.0) {
                return@withContext StkResponse(
                    isSuccessful = false,
                    message = "Please enter a valid amount of at least Ksh 1."
                )
            }

            val normalizedPhone = normalizePhoneNumber(phoneNumber)
            if (!KENYAN_PHONE_REGEX.matches(normalizedPhone)) {
                return@withContext StkResponse(
                    isSuccessful = false,
                    message = "Please enter a valid Kenyan M-Pesa phone number (e.g., 0712345678 or 254712345678)."
                )
            }

            val request = StkPushRequest(
                phoneNumber = normalizedPhone,
                amount = roundedAmount,
                accountReference = accountReference,
                transactionDesc = transactionDesc,
                type = type,
                loanId = loanId,
                memberId = memberId,
                memberName = memberName
            )

            val response = ApiClient.apiService.initiateStkPush(request)
            if (response.isSuccessful) {
                val body = response.body()
                val data = body?.data
                if (body?.success == true && data != null) {
                    return@withContext StkResponse(
                        isSuccessful = true,
                        message = data.customerMessage
                            ?: data.responseDescription
                            ?: body.message
                            ?: "STK Push initiated successfully.",
                        transactionId = data.transactionId,
                        merchantRequestId = data.merchantRequestId,
                        checkoutRequestId = data.checkoutRequestId
                    )
                }

                return@withContext StkResponse(
                    isSuccessful = false,
                    message = body?.error ?: body?.message ?: "STK Push was rejected by the payment gateway."
                )
            }

            val rawError = response.errorBody()?.string()
            val errorMsg = extractErrorMessage(rawError, "Payment gateway error (HTTP ${response.code()})")
            Log.w(TAG, "STK Push dispatch rejected with HTTP ${response.code()}")
            return@withContext StkResponse(
                isSuccessful = false,
                message = errorMsg
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception during STK push dispatch", e)
            return@withContext StkResponse(
                isSuccessful = false,
                message = "Network error communicating with payment server: ${e.localizedMessage ?: "Unknown error"}"
            )
        }
    }

    fun isStillProcessing(
        resultCode: String?,
        status: String?,
        resultDesc: String?
    ): Boolean {
        val code = resultCode?.trim()
        val normalizedStatus = status?.trim()?.uppercase()
        if (code == "0" || normalizedStatus == "SUCCESS") return false
        if (code == "4999" || code == "500.001.1001") return true
        if (normalizedStatus == "PENDING" || normalizedStatus == "PROCESSING") return true

        val desc = resultDesc?.lowercase() ?: ""
        return desc.contains("still under processing") ||
            desc.contains("being processed") ||
            desc.contains("under processing") ||
            desc.contains("in progress")
    }

    fun mapFailureMessage(
        resultCode: String?,
        status: String?,
        resultDesc: String?
    ): String {
        val code = resultCode?.trim()
        val normalizedStatus = status?.trim()?.uppercase()
        val desc = resultDesc?.trim().orEmpty()
        val lower = desc.lowercase()

        return when {
            code == "2001" || lower.contains("wrong") || lower.contains("initiator") || lower.contains("pin") ->
                "Transaction failed: Cancelled or wrong M-Pesa PIN entered. Please try again."
            code == "1032" || normalizedStatus == "CANCELLED" || lower.contains("cancelled") || lower.contains("canceled") ->
                "Transaction failed: Cancelled or wrong M-Pesa PIN entered. Please try again."
            code == "1037" || code == "1019" || normalizedStatus == "TIMEOUT" || lower.contains("timeout") || lower.contains("timed out") ->
                "Transaction failed: M-Pesa prompt timed out before PIN confirmation. Please try again."
            code == "1" || lower.contains("insufficient") ->
                "Transaction failed: Insufficient M-Pesa balance. Please top up and try again."
            desc.isNotBlank() ->
                if (desc.startsWith("Transaction failed", ignoreCase = true)) desc else "Transaction failed: $desc"
            else ->
                "Transaction failed: Payment could not be completed. Please try again."
        }
    }

    suspend fun queryStkStatus(
        checkoutRequestId: String,
        transactionId: String? = null
    ): StkQueryResult = queryStkPushStatus(
        checkoutRequestId = checkoutRequestId,
        transactionId = transactionId
    )

    /**
     * Queries STK Push transaction status via the authenticated Render backend service.
     * Backend inspects confirmed Safaricom callback state first and falls back to Safaricom's
     * production STK Push Query endpoint when still pending.
     */
    suspend fun queryStkPushStatus(
        checkoutRequestId: String,
        transactionId: String? = null
    ): StkQueryResult = withContext(Dispatchers.IO) {
        if (checkoutRequestId.isBlank() && transactionId.isNullOrBlank()) {
            return@withContext StkQueryResult(
                isCompleted = false,
                isSuccessful = false,
                status = "PENDING",
                resultDesc = "Invalid transaction identifier"
            )
        }

        try {
            val response = ApiClient.apiService.queryStkPushStatus(
                StkQueryRequest(
                    checkoutRequestId = checkoutRequestId.takeIf { it.isNotBlank() },
                    transactionId = transactionId?.takeIf { it.isNotBlank() }
                )
            )

            if (response.isSuccessful) {
                val data = response.body()?.data
                if (data != null) {
                    val code = data.resultCode?.trim()
                    val statusUpper = data.status?.trim()?.uppercase()
                    val isSuccess = data.isSuccessful || statusUpper == "SUCCESS" || code == "0"
                    if (isSuccess) {
                        return@withContext StkQueryResult(
                            isCompleted = true,
                            isSuccessful = true,
                            status = "SUCCESS",
                            resultCode = code ?: "0",
                            resultDesc = data.resultDesc,
                            mpesaReceiptNumber = data.mpesaReceiptNumber
                        )
                    }

                    if (!data.isCompleted || isStillProcessing(data.resultCode, data.status, data.resultDesc)) {
                        return@withContext StkQueryResult(
                            isCompleted = false,
                            isSuccessful = false,
                            status = "PENDING",
                            resultCode = data.resultCode,
                            resultDesc = data.resultDesc ?: "The transaction is still under processing",
                            mpesaReceiptNumber = data.mpesaReceiptNumber
                        )
                    }

                    return@withContext StkQueryResult(
                        isCompleted = true,
                        isSuccessful = false,
                        status = data.status ?: "FAILED",
                        resultCode = data.resultCode,
                        resultDesc = data.resultDesc,
                        mpesaReceiptNumber = data.mpesaReceiptNumber
                    )
                }
            } else {
                val rawErr = response.errorBody()?.string()
                val errMsg = extractErrorMessage(rawErr, "")
                Log.w(TAG, "STK Query returned HTTP ${response.code()}: $errMsg")
                if (isStillProcessing(null, null, errMsg)) {
                    return@withContext StkQueryResult(
                        isCompleted = false,
                        isSuccessful = false,
                        status = "PENDING",
                        resultDesc = errMsg
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during STK push query", e)
        }

        return@withContext StkQueryResult(
            isCompleted = false,
            isSuccessful = false,
            status = "PENDING",
            resultDesc = "Transaction is being processed"
        )
    }
}
