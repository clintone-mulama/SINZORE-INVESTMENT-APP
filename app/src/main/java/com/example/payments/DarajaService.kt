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
            val request = StkPushRequest(
                phoneNumber = phoneNumber,
                amount = amount,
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
                    return@withContext StkQueryResult(
                        isCompleted = data.isCompleted,
                        isSuccessful = data.isSuccessful,
                        status = data.status,
                        resultCode = data.resultCode,
                        resultDesc = data.resultDesc,
                        mpesaReceiptNumber = data.mpesaReceiptNumber
                    )
                }
            } else {
                Log.w(TAG, "STK Query returned HTTP ${response.code()}")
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
