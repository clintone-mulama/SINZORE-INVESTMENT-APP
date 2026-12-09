const https = require('https');
const axios = require('axios');
const env = require('../config/env');
const logger = require('../utils/logger');

const safaricomHttpsAgent = new https.Agent({
  keepAlive: true,
  keepAliveMsecs: 15000,
  maxSockets: 20,
  scheduling: 'lifo',
});

class DarajaClient {
  constructor() {
    this.environment = env.mpesa.environment;
    this.consumerKey = String(env.mpesa.consumerKey || '').replace(/^(['"])(.*)\1$/, '$2').trim();
    this.consumerSecret = String(env.mpesa.consumerSecret || '').replace(/^(['"])(.*)\1$/, '$2').trim();
    this.shortcode = String(env.mpesa.shortcode || '').replace(/^(['"])(.*)\1$/, '$2').trim();
    this.partyB = String(env.mpesa.partyB || this.shortcode || '').replace(/^(['"])(.*)\1$/, '$2').trim();
    this.transactionType = String(env.mpesa.transactionType || 'CustomerBuyGoodsOnline').replace(/^(['"])(.*)\1$/, '$2').trim();
    this.passkey = String(env.mpesa.passkey || '').replace(/^(['"])(.*)\1$/, '$2').trim();
    this.callbackUrl = String(env.mpesa.callbackUrl || '').replace(/^(['"])(.*)\1$/, '$2').trim();

    this.baseUrl = this.environment === 'production'
      ? 'https://api.safaricom.co.ke'
      : 'https://sandbox.safaricom.co.ke';

    this.endpoints = {
      oauth: `${this.baseUrl}/oauth/v1/generate?grant_type=client_credentials`,
      stkPush: `${this.baseUrl}/mpesa/stkpush/v1/processrequest`,
      stkPushQuery: `${this.baseUrl}/mpesa/stkpushquery/v1/query`,
      b2c: `${this.baseUrl}/mpesa/b2c/v1/paymentrequest`,
    };

    // OAuth token caching + in-flight deduplication + background proactive refresh
    this.accessToken = null;
    this.tokenExpiresAt = 0;
    this.tokenInFlightPromise = null;
    this.refreshTimer = null;
  }

  /**
   * Generates Safaricom Daraja timestamp in East Africa Time (UTC+3, YYYYMMDDHHmmss)
   */
  getDarajaTimestamp() {
    const eat = new Date(Date.now() + 3 * 60 * 60 * 1000);
    const pad = (n) => (n < 10 ? `0${n}` : String(n));
    return (
      `${eat.getUTCFullYear()}` +
      `${pad(eat.getUTCMonth() + 1)}` +
      `${pad(eat.getUTCDate())}` +
      `${pad(eat.getUTCHours())}` +
      `${pad(eat.getUTCMinutes())}` +
      `${pad(eat.getUTCSeconds())}`
    );
  }

  /**
   * Generates Base64 STK Push password using ShortCode + Passkey + Timestamp
   */
  generateStkPassword(timestamp) {
    if (!this.shortcode || !this.passkey) {
      throw new Error('Daraja Business Short Code and Passkey must be configured');
    }
    return Buffer.from(`${this.shortcode}${this.passkey}${timestamp}`).toString('base64');
  }

  _clearRefreshTimer() {
    if (this.refreshTimer) {
      clearTimeout(this.refreshTimer);
      this.refreshTimer = null;
    }
  }

  stopProactiveRefresh() {
    this._clearRefreshTimer();
  }

  _scheduleTokenRefresh(expiresInSeconds) {
    this._clearRefreshTimer();
    if (env.mpesa.developmentMode || !this.consumerKey || !this.consumerSecret) return;
    if (!Number.isFinite(expiresInSeconds) || expiresInSeconds <= 360) return;

    const refreshDelayMs = Math.max(30000, (expiresInSeconds - 300) * 1000);
    this.refreshTimer = setTimeout(() => {
      this.refreshTimer = null;
      this.getAccessToken('PREFETCH', true).catch((err) => {
        logger.warn(`[DARAJA OAUTH PREFETCH] Background refresh deferred: ${err.message}`);
      });
    }, refreshDelayMs);
    if (typeof this.refreshTimer.unref === 'function') {
      this.refreshTimer.unref();
    }
  }

  /**
   * Generates or fetches cached OAuth token from Safaricom Daraja API
   * (with proactive background refresh, 30s hard margin, and concurrent request coalescing)
   */
  async getAccessToken(correlationId = '', forceRefresh = false) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';

    if (!this.consumerKey || !this.consumerSecret) {
      throw new Error('Daraja Consumer Key and Consumer Secret are not configured');
    }

    const now = Date.now();
    // Reuse valid token immediately if available (>120s left)
    if (!forceRefresh && this.accessToken && now < this.tokenExpiresAt - 120000) {
      logger.info(`${logPrefix}[DARAJA OAUTH] Using cached access token`);
      return this.accessToken;
    }

    // Soft-refresh window (30s..120s remaining): return still-valid token immediately and refresh in background
    if (!forceRefresh && this.accessToken && now < this.tokenExpiresAt - 30000) {
      if (!this.tokenInFlightPromise) {
        this.getAccessToken('PREFETCH', true).catch(() => {});
      }
      logger.info(`${logPrefix}[DARAJA OAUTH] Returning valid token while refreshing in background`);
      return this.accessToken;
    }

    // Coalesce concurrent OAuth requests so simultaneous STK dispatches share one round-trip
    if (!forceRefresh && this.tokenInFlightPromise) {
      logger.info(`${logPrefix}[DARAJA OAUTH] Awaiting in-flight OAuth token request`);
      return this.tokenInFlightPromise;
    }

    const fetchTokenPromise = (async () => {
      try {
        logger.info(`${logPrefix}[DARAJA OAUTH] Fetching new access token from ${this.baseUrl}`);
        const authHeader = Buffer.from(`${this.consumerKey}:${this.consumerSecret}`).toString('base64');
        const response = await axios.get(this.endpoints.oauth, {
          headers: {
            Authorization: `Basic ${authHeader}`,
            Accept: 'application/json',
          },
          httpsAgent: safaricomHttpsAgent,
          timeout: 15000,
        });

        if (!response.data || !response.data.access_token) {
          throw new Error('OAuth response did not include an access token');
        }

        this.accessToken = response.data.access_token;
        const expiresInSeconds = parseInt(response.data.expires_in, 10) || 3599;
        this.tokenExpiresAt = Date.now() + (expiresInSeconds * 1000);
        this._scheduleTokenRefresh(expiresInSeconds);

        logger.info(`${logPrefix}[DARAJA OAUTH] New access token cached. Valid for ${expiresInSeconds}s`);
        return this.accessToken;
      } catch (error) {
        this.accessToken = null;
        this.tokenExpiresAt = 0;
        this._clearRefreshTimer();
        const errMsg = error.response?.data?.errorMessage || error.message || 'OAuth request failed';
        logger.error(`${logPrefix}[DARAJA OAUTH ERROR] Failed to fetch access token: ${errMsg}`);
        throw new Error(`Daraja Authentication Failed: ${errMsg}`);
      } finally {
        if (this.tokenInFlightPromise === fetchTokenPromise) {
          this.tokenInFlightPromise = null;
        }
      }
    })();

    this.tokenInFlightPromise = fetchTokenPromise;
    return fetchTokenPromise;
  }

  /**
   * Non-blocking OAuth token warm-up (called on server start and warmup ping)
   */
  async warmAccessToken() {
    if (!env.mpesa.developmentMode && this.consumerKey && this.consumerSecret) {
      return this.getAccessToken('WARMUP');
    }
    return null;
  }

  /**
   * Formats and validates a Kenyan phone number to standard 254XXXXXXXXX format
   */
  formatPhoneNumber(phone) {
    if (!phone) return '';
    let cleaned = phone.toString().replace(/[^0-9]/g, '');
    if (cleaned.startsWith('0')) {
      cleaned = '254' + cleaned.substring(1);
    } else if (!cleaned.startsWith('254') && cleaned.length === 9) {
      cleaned = '254' + cleaned;
    }
    return cleaned;
  }

  /**
   * Validates Kenyan M-Pesa phone number and integer-rounded positive KES amount
   */
  _validatePhoneAndAmount(phoneNumber, amount, label) {
    const formattedPhone = this.formatPhoneNumber(phoneNumber);
    if (!/^254[17]\d{8}$/.test(formattedPhone)) {
      throw new Error('Invalid Kenyan M-Pesa phone number. Use format 07XXXXXXXX, 01XXXXXXXX, or 254XXXXXXXXX.');
    }

    const rawAmount = Number(amount);
    if (!Number.isFinite(rawAmount) || rawAmount <= 0) {
      throw new Error(`${label} amount must be a positive number of at least KES 1`);
    }
    const roundedAmount = Math.ceil(rawAmount);
    if (roundedAmount < 1) {
      throw new Error(`${label} amount must be at least KES 1`);
    }
    return { formattedPhone, roundedAmount };
  }

  /**
   * Executes an authenticated Daraja POST request with single-retry on HTTP 401
   */
  async _postWithTokenRetry(url, buildPayload, correlationId, actionLabel, timeout = 20000) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';
    const send = async (forceRefresh) => {
      const accessToken = await this.getAccessToken(correlationId, forceRefresh);
      const payload = buildPayload();
      return axios.post(url, payload, {
        headers: {
          Authorization: `Bearer ${accessToken}`,
          'Content-Type': 'application/json',
        },
        httpsAgent: safaricomHttpsAgent,
        timeout,
      });
    };

    try {
      return await send(false);
    } catch (err) {
      if (err.response?.status === 401) {
        logger.warn(`${logPrefix}[${actionLabel}] Received 401, refreshing OAuth token and retrying once`);
        this.accessToken = null;
        return send(true);
      }
      throw err;
    }
  }

  /**
   * Initiates STK Push request to customer phone
   */
  async initiateStkPush({ phoneNumber, amount, accountReference, transactionDesc, callbackUrl, correlationId = '' }) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';
    const { formattedPhone, roundedAmount } = this._validatePhoneAndAmount(phoneNumber, amount, 'STK Push');

    const resolvedCallbackUrl = (callbackUrl || this.callbackUrl || '').trim();
    if (!resolvedCallbackUrl) {
      throw new Error('Daraja Callback URL (MP_CALLBACK_URL) is not configured');
    }
    if (!this.shortcode) {
      throw new Error('Daraja Business Short Code (MP_SHORTCODE) is not configured');
    }

    const resolvedPartyB = this.partyB || this.shortcode;
    const resolvedTransactionType = this.transactionType;
    if (!['CustomerBuyGoodsOnline', 'CustomerPayBillOnline'].includes(resolvedTransactionType)) {
      throw new Error(`Invalid Daraja MP_TRANSACTION_TYPE configured: ${resolvedTransactionType}`);
    }

    try {
      const response = await this._postWithTokenRetry(
        this.endpoints.stkPush,
        () => {
          const timestamp = this.getDarajaTimestamp();
          logger.info(
            `${logPrefix}[DARAJA STK PUSH] Sending STK Push via ${this.endpoints.stkPush} for ${formattedPhone}, Amount: Ksh ${roundedAmount}, BusinessShortCode=${this.shortcode}, PartyB=${resolvedPartyB}, TransactionType=${resolvedTransactionType}, CallBackURL=${resolvedCallbackUrl}`
          );
          return {
            BusinessShortCode: this.shortcode,
            Password: this.generateStkPassword(timestamp),
            Timestamp: timestamp,
            TransactionType: resolvedTransactionType,
            Amount: roundedAmount,
            PartyA: formattedPhone,
            PartyB: resolvedPartyB,
            PhoneNumber: formattedPhone,
            CallBackURL: resolvedCallbackUrl,
            AccountReference: String(accountReference || 'SinzoreFund').slice(0, 12),
            TransactionDesc: String(transactionDesc || 'Contribution').slice(0, 13),
          };
        },
        correlationId,
        'DARAJA STK PUSH',
        20000
      );

      const data = response.data || {};
      if (String(data.ResponseCode) !== '0') {
        throw new Error(data.ResponseDescription || data.errorMessage || 'M-Pesa STK Push rejected by Safaricom');
      }

      logger.info(`${logPrefix}[DARAJA STK SUCCESS] Response received: CheckoutRequestID=${data.CheckoutRequestID}`);
      return data;
    } catch (error) {
      const errMsg = error.response?.data?.errorMessage || error.response?.data?.ResponseDescription || error.message || 'M-Pesa STK Push request failed';
      logger.error(`${logPrefix}[DARAJA STK ERROR] STK Push failed: ${errMsg}`);
      throw new Error(errMsg);
    }
  }

  /**
   * Queries status of STK Push request
   */
  async queryStkPushStatus({ checkoutRequestId, correlationId = '' }) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';
    if (!checkoutRequestId) {
      throw new Error('CheckoutRequestID is required to query STK Push status');
    }

    try {
      const response = await this._postWithTokenRetry(
        this.endpoints.stkPushQuery,
        () => {
          const timestamp = this.getDarajaTimestamp();
          logger.info(`${logPrefix}[DARAJA STK QUERY] Querying status at ${this.endpoints.stkPushQuery} for CheckoutRequestID: ${checkoutRequestId}, BusinessShortCode=${this.shortcode}`);
          return {
            BusinessShortCode: this.shortcode,
            Password: this.generateStkPassword(timestamp),
            Timestamp: timestamp,
            CheckoutRequestID: checkoutRequestId,
          };
        },
        correlationId,
        'DARAJA STK QUERY',
        15000
      );

      return response.data;
    } catch (error) {
      const errData = error.response?.data || {};
      const errCode = String(errData.errorCode || '');
      const errMsg = String(errData.errorMessage || error.message || '');

      // Safaricom Daraja returns 500.001.1001 ("The transaction is being processed") while waiting for PIN entry
      if (errCode === '500.001.1001' || errMsg.toLowerCase().includes('being processed')) {
        logger.info(`${logPrefix}[DARAJA STK QUERY] Transaction still pending user action: ${checkoutRequestId}`);
        return {
          pending: true,
          CheckoutRequestID: checkoutRequestId,
          ResultCode: null,
          ResultDesc: 'The transaction is being processed',
        };
      }

      logger.error(`${logPrefix}[DARAJA STK QUERY ERROR] Query failed: ${errMsg || 'Unknown error'}`);
      throw new Error(errMsg || 'M-Pesa STK status query failed');
    }
  }

  /**
   * Initiates B2C Loan Disbursement
   */
  async disburseB2cLoan({ phoneNumber, amount, remarks, callbackUrl, correlationId = '' }) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';
    const { formattedPhone, roundedAmount } = this._validatePhoneAndAmount(phoneNumber, amount, 'B2C disbursement');

    try {
      const response = await this._postWithTokenRetry(
        this.endpoints.b2c,
        () => {
          logger.info(`${logPrefix}[DARAJA B2C] Initiating B2C disbursal for ${formattedPhone}, Amount: Ksh ${roundedAmount}`);
          return {
            InitiatorName: env.mpesa.initiatorName,
            SecurityCredential: env.mpesa.securityCredential,
            CommandID: 'BusinessPayment',
            Amount: roundedAmount,
            PartyA: this.shortcode,
            PartyB: formattedPhone,
            Remarks: remarks || 'Loan Disbursement',
            QueueTimeOutURL: callbackUrl || this.callbackUrl,
            ResultURL: callbackUrl || this.callbackUrl,
            Occasion: 'LoanDisbursal',
          };
        },
        correlationId,
        'DARAJA B2C',
        20000
      );

      logger.info(`${logPrefix}[DARAJA B2C SUCCESS] ConversationID=${response.data?.ConversationID}`);
      return response.data;
    } catch (error) {
      const errMsg = error.response?.data?.errorMessage || error.message || 'M-Pesa B2C payment failed';
      logger.error(`${logPrefix}[DARAJA B2C ERROR] B2C Disbursal failed: ${errMsg}`);
      throw new Error(errMsg);
    }
  }

  /**
   * Parses and validates STK Callback response
   */
  parseStkCallback(callbackData) {
    if (!callbackData || !callbackData.Body || !callbackData.Body.stkCallback) {
      throw new Error('Invalid STK Callback payload format');
    }

    const stk = callbackData.Body.stkCallback;
    const resultCode = Number(stk.ResultCode);
    const resultDesc = stk.ResultDesc || '';
    const merchantRequestId = stk.MerchantRequestID || null;
    const checkoutRequestId = stk.CheckoutRequestID || null;

    let mpesaReceiptNumber = null;
    let amount = 0;
    let phoneNumber = null;
    let transactionDate = null;

    if (resultCode === 0 && stk.CallbackMetadata && Array.isArray(stk.CallbackMetadata.Item)) {
      stk.CallbackMetadata.Item.forEach((item) => {
        if (item.Name === 'MpesaReceiptNumber') mpesaReceiptNumber = item.Value;
        if (item.Name === 'Amount') amount = Number(item.Value) || 0;
        if (item.Name === 'PhoneNumber') phoneNumber = item.Value ? String(item.Value) : null;
        if (item.Name === 'TransactionDate') transactionDate = item.Value;
      });
    }

    return {
      success: resultCode === 0,
      resultCode,
      resultDesc,
      merchantRequestId,
      checkoutRequestId,
      mpesaReceiptNumber,
      amount,
      phoneNumber,
      transactionDate,
    };
  }

  /**
   * Parses and validates B2C Callback response
   */
  parseB2cCallback(callbackData) {
    if (!callbackData || !callbackData.Result) {
      throw new Error('Invalid B2C Callback payload format');
    }

    const res = callbackData.Result;
    const resultCode = res.ResultCode;
    const resultDesc = res.ResultDesc;
    const conversationId = res.ConversationID;
    const originatorConversationId = res.OriginatorConversationID;
    const transactionId = res.TransactionID || null;

    let amount = 0;
    let mpesaReceiptNumber = transactionId;
    let recipientName = null;

    if (res.ResultParameters && res.ResultParameters.ResultParameter) {
      res.ResultParameters.ResultParameter.forEach((param) => {
        if (param.Key === 'TransactionAmount') amount = Number(param.Value) || 0;
        if (param.Key === 'TransactionReceipt') mpesaReceiptNumber = param.Value;
        if (param.Key === 'ReceiverPartyPublicName') recipientName = param.Value;
      });
    }

    return {
      success: resultCode === 0,
      resultCode,
      resultDesc,
      conversationId,
      originatorConversationId,
      mpesaReceiptNumber,
      amount,
      recipientName,
    };
  }
}

module.exports = new DarajaClient();
