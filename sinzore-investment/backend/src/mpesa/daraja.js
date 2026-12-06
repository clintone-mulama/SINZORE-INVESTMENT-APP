const https = require('https');
const axios = require('axios');
const env = require('../config/env');
const logger = require('../utils/logger');

const safaricomHttpsAgent = new https.Agent({
  keepAlive: true,
  maxSockets: 20,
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

    // OAuth token caching + in-flight deduplication
    this.accessToken = null;
    this.tokenExpiresAt = 0;
    this.tokenInFlightPromise = null;
  }

  /**
   * Generates Safaricom Daraja timestamp in East Africa Time (UTC+3, YYYYMMDDHHmmss)
   */
  getDarajaTimestamp() {
    const parts = new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Africa/Nairobi',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hourCycle: 'h23',
    }).formatToParts(new Date());
    const map = {};
    for (const part of parts) {
      map[part.type] = part.value;
    }
    const hour = map.hour === '24' ? '00' : map.hour;
    return `${map.year}${map.month}${map.day}${hour}${map.minute}${map.second}`;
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

  /**
   * Generates or fetches cached OAuth token from Safaricom Daraja API
   * (with 120-second safety margin and concurrent request coalescing)
   */
  async getAccessToken(correlationId = '', forceRefresh = false) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';

    if (!this.consumerKey || !this.consumerSecret) {
      throw new Error('Daraja Consumer Key and Consumer Secret are not configured');
    }

    // Reuse valid token if available (with 120-second safety margin)
    if (!forceRefresh && this.accessToken && Date.now() < this.tokenExpiresAt - 120000) {
      logger.info(`${logPrefix}[DARAJA OAUTH] Using cached access token`);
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

        logger.info(`${logPrefix}[DARAJA OAUTH] New access token cached. Valid for ${expiresInSeconds}s`);
        return this.accessToken;
      } catch (error) {
        this.accessToken = null;
        this.tokenExpiresAt = 0;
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
   * Non-blocking OAuth token warm-up (called on server start)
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
    } else if (cleaned.startsWith('+254')) {
      cleaned = cleaned.substring(1);
    } else if (!cleaned.startsWith('254') && cleaned.length === 9) {
      cleaned = '254' + cleaned;
    }
    return cleaned;
  }

  /**
   * Initiates STK Push request to customer phone
   */
  async initiateStkPush({ phoneNumber, amount, accountReference, transactionDesc, callbackUrl, correlationId = '' }) {
    const logPrefix = correlationId ? `[${correlationId}] ` : '';
    const formattedPhone = this.formatPhoneNumber(phoneNumber);
    if (!/^254[17]\d{8}$/.test(formattedPhone)) {
      throw new Error('Invalid Kenyan M-Pesa phone number. Use format 07XXXXXXXX, 01XXXXXXXX, or 254XXXXXXXXX.');
    }

    const rawAmount = Number(amount);
    if (!Number.isFinite(rawAmount) || rawAmount <= 0) {
      throw new Error('STK Push amount must be a positive number of at least KES 1');
    }
    const roundedAmount = Math.ceil(rawAmount);
    if (roundedAmount < 1) {
      throw new Error('STK Push amount must be at least KES 1');
    }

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

    const executeRequest = async (forceTokenRefresh = false) => {
      const accessToken = await this.getAccessToken(correlationId, forceTokenRefresh);
      const timestamp = this.getDarajaTimestamp();
      const password = this.generateStkPassword(timestamp);

      const payload = {
        BusinessShortCode: this.shortcode,
        Password: password,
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

      logger.info(
        `${logPrefix}[DARAJA STK PUSH] Sending STK Push via ${this.endpoints.stkPush} for ${formattedPhone}, Amount: Ksh ${roundedAmount}, BusinessShortCode=${this.shortcode}, PartyB=${resolvedPartyB}, TransactionType=${resolvedTransactionType}, CallBackURL=${resolvedCallbackUrl}`
      );

      return axios.post(
        this.endpoints.stkPush,
        payload,
        {
          headers: {
            Authorization: `Bearer ${accessToken}`,
            'Content-Type': 'application/json',
          },
          httpsAgent: safaricomHttpsAgent,
          timeout: 20000,
        }
      );
    };

    try {
      let response;
      try {
        response = await executeRequest(false);
      } catch (err) {
        if (err.response?.status === 401) {
          logger.warn(`${logPrefix}[DARAJA STK PUSH] Received 401, refreshing OAuth token and retrying once`);
          this.accessToken = null;
          response = await executeRequest(true);
        } else {
          throw err;
        }
      }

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

    const executeQuery = async (forceTokenRefresh = false) => {
      const accessToken = await this.getAccessToken(correlationId, forceTokenRefresh);
      const timestamp = this.getDarajaTimestamp();
      const password = this.generateStkPassword(timestamp);

      const payload = {
        BusinessShortCode: this.shortcode,
        Password: password,
        Timestamp: timestamp,
        CheckoutRequestID: checkoutRequestId,
      };

      logger.info(`${logPrefix}[DARAJA STK QUERY] Querying status at ${this.endpoints.stkPushQuery} for CheckoutRequestID: ${checkoutRequestId}, BusinessShortCode=${this.shortcode}`);

      return axios.post(
        this.endpoints.stkPushQuery,
        payload,
        {
          headers: {
            Authorization: `Bearer ${accessToken}`,
            'Content-Type': 'application/json',
          },
          httpsAgent: safaricomHttpsAgent,
          timeout: 15000,
        }
      );
    };

    try {
      let response;
      try {
        response = await executeQuery(false);
      } catch (err) {
        if (err.response?.status === 401) {
          logger.warn(`${logPrefix}[DARAJA STK QUERY] Received 401, refreshing OAuth token and retrying once`);
          this.accessToken = null;
          response = await executeQuery(true);
        } else {
          throw err;
        }
      }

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
    const formattedPhone = this.formatPhoneNumber(phoneNumber);
    if (!/^254[17]\d{8}$/.test(formattedPhone)) {
      throw new Error('Invalid Kenyan M-Pesa phone number. Use format 07XXXXXXXX, 01XXXXXXXX, or 254XXXXXXXXX.');
    }

    const rawAmount = Number(amount);
    if (!Number.isFinite(rawAmount) || rawAmount <= 0) {
      throw new Error('B2C disbursement amount must be a positive number of at least KES 1');
    }
    const roundedAmount = Math.ceil(rawAmount);
    if (roundedAmount < 1) {
      throw new Error('B2C disbursement amount must be at least KES 1');
    }

    const executeB2c = async (forceTokenRefresh = false) => {
      const accessToken = await this.getAccessToken(correlationId, forceTokenRefresh);
      const payload = {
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

      logger.info(`${logPrefix}[DARAJA B2C] Initiating B2C disbursal for ${formattedPhone}, Amount: Ksh ${roundedAmount}`);

      return axios.post(
        this.endpoints.b2c,
        payload,
        {
          headers: {
            Authorization: `Bearer ${accessToken}`,
            'Content-Type': 'application/json',
          },
          httpsAgent: safaricomHttpsAgent,
          timeout: 20000,
        }
      );
    };

    try {
      let response;
      try {
        response = await executeB2c(false);
      } catch (err) {
        if (err.response?.status === 401) {
          logger.warn(`${logPrefix}[DARAJA B2C] Received 401, refreshing OAuth token and retrying once`);
          this.accessToken = null;
          response = await executeB2c(true);
        } else {
          throw err;
        }
      }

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
