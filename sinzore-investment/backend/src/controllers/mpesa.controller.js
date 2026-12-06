const { successResponse, errorResponse } = require('../utils/response');
const mpesaService = require('../services/mpesa.service');
const logger = require('../utils/logger');

class MpesaController {
  /**
   * Initiate STK Push
   */
  async initiateStkPush(req, res, next) {
    try {
      const { phoneNumber, amount, accountReference, transactionDesc, type, loanId } = req.body;

      const cleanedPhone =
        typeof phoneNumber === 'string' || typeof phoneNumber === 'number'
          ? String(phoneNumber).replace(/\D/g, '')
          : '';
      if (!/^(?:07\d{8}|01\d{8}|254\d{9})$/.test(cleanedPhone)) {
        return errorResponse(
          res,
          'Valid Kenyan phone number is required (07XXXXXXXX, 01XXXXXXXX, or 254XXXXXXXXX)',
          400
        );
      }

      const parsedAmount = Number(amount);
      if (amount === null || amount === undefined || amount === '' || !Number.isFinite(parsedAmount) || parsedAmount <= 0) {
        return errorResponse(res, 'Valid finite positive amount is required', 400);
      }

      const normalizedType = typeof type === 'string' && type.trim() ? type.trim() : 'CONTRIBUTION';
      if (normalizedType === 'LOAN_REPAYMENT' && (!loanId || typeof loanId !== 'string' || !loanId.trim())) {
        return errorResponse(res, 'loanId is required when type is LOAN_REPAYMENT', 400);
      }

      const result = await mpesaService.processStkPush({
        phoneNumber: cleanedPhone,
        amount: parsedAmount,
        accountReference,
        transactionDesc,
        userId: req.user?.uid || req.body.memberId || 'ANONYMOUS',
        memberName: req.user?.fullName || req.body.memberName || 'Member',
        type: normalizedType,
        loanId,
      });

      return successResponse(res, result, 'STK Push initiated successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Query STK Push Status (Safaricom Production STK Push Query + DB status check)
   */
  async queryStkStatus(req, res, next) {
    try {
      const checkoutRequestId = req.body?.checkoutRequestId || req.params?.checkoutRequestId || req.query?.checkoutRequestId || null;
      const transactionId = req.body?.transactionId || req.query?.transactionId || null;

      if (!checkoutRequestId && !transactionId) {
        return errorResponse(res, 'checkoutRequestId or transactionId is required', 400);
      }

      const result = await mpesaService.queryStkPushStatus({
        checkoutRequestId,
        transactionId,
      });

      return successResponse(res, result, 'STK Push status retrieved successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * B2C Loan Disbursal (Admin / Treasurer only)
   */
  async disburseB2cLoan(req, res, next) {
    try {
      const { phoneNumber, amount, loanId, memberId, memberName } = req.body;

      if (!phoneNumber || !amount || !loanId) {
        return errorResponse(res, 'Phone number, amount, and loanId are required', 400);
      }

      const performedBy = req.user?.email || req.user?.uid || 'ADMIN';
      const result = await mpesaService.processB2cLoanDisbursal({
        phoneNumber,
        amount: Number(amount),
        loanId,
        memberId: memberId || req.user.uid,
        memberName,
        performedBy,
      });

      return successResponse(res, result, 'B2C Loan disbursal request dispatched');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Public Webhook Callback endpoint for STK Push from Safaricom Daraja
   */
  async handleStkCallback(req, res, next) {
    try {
      logger.info('[MPESA STK CALLBACK ENDPOINT HIT]');
      const callbackResult = await mpesaService.processStkCallback(req.body);

      return res.status(200).json({
        ResultCode: 0,
        ResultDesc: 'Callback processed successfully',
        data: callbackResult,
      });
    } catch (error) {
      logger.error(`[MPESA STK CALLBACK ERROR] ${error.message}`);
      // Safaricom expects a 200 OK HTTP response to acknowledge callback delivery
      return res.status(200).json({
        ResultCode: 1,
        ResultDesc: 'Callback received with internal warnings',
      });
    }
  }

  /**
   * Public Webhook Callback endpoint for B2C Loan Disbursal
   */
  async handleB2cCallback(req, res, next) {
    try {
      logger.info('[MPESA B2C CALLBACK ENDPOINT HIT]');
      const callbackResult = await mpesaService.processB2cCallback(req.body);

      return res.status(200).json({
        ResultCode: 0,
        ResultDesc: 'B2C Callback processed successfully',
        data: callbackResult,
      });
    } catch (error) {
      logger.error(`[MPESA B2C CALLBACK ERROR] ${error.message}`);
      return res.status(200).json({
        ResultCode: 1,
        ResultDesc: 'B2C Callback received with internal warnings',
      });
    }
  }

  /**
   * Safe Retry endpoint
   */
  async retryTransaction(req, res, next) {
    try {
      const { transactionId } = req.body;
      if (!transactionId) {
        return errorResponse(res, 'Target transaction ID is required for retry', 400);
      }

      const result = await mpesaService.retryFailedTransaction(transactionId);
      return successResponse(res, result, 'Transaction retry initiated successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Dev Mode Helper: Simulate STK Callback
   */
  async simulateStkCallback(req, res, next) {
    try {
      if (process.env.NODE_ENV === 'production') {
        return errorResponse(res, 'Simulation endpoints are disabled in production', 403);
      }

      const { checkoutRequestId, resultCode, mpesaReceiptNumber } = req.body;
      if (!checkoutRequestId) {
        return errorResponse(res, 'CheckoutRequestID is required for simulation', 400);
      }

      const result = await mpesaService.simulateStkCallback({
        checkoutRequestId,
        resultCode: resultCode !== undefined ? resultCode : 0,
        mpesaReceiptNumber,
      });

      return successResponse(res, result, 'Simulated STK Callback executed successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Dev Mode Helper: Simulate B2C Callback
   */
  async simulateB2cCallback(req, res, next) {
    try {
      if (process.env.NODE_ENV === 'production') {
        return errorResponse(res, 'Simulation endpoints are disabled in production', 403);
      }

      const { conversationId, resultCode, mpesaReceiptNumber } = req.body;
      if (!conversationId) {
        return errorResponse(res, 'ConversationID is required for simulation', 400);
      }

      const result = await mpesaService.simulateB2cCallback({
        conversationId,
        resultCode: resultCode !== undefined ? resultCode : 0,
        mpesaReceiptNumber,
      });

      return successResponse(res, result, 'Simulated B2C Callback executed successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Fetch payment transactions list
   */
  async getPaymentTransactions(req, res, next) {
    try {
      const { memberId, status, type, limit } = req.query;
      const transactions = await mpesaService.getPaymentTransactions({
        memberId,
        status,
        type,
        limit,
      });

      return successResponse(res, transactions, 'Payment transactions retrieved successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Fetch single payment transaction details
   */
  async getPaymentTransactionById(req, res, next) {
    try {
      const { id } = req.params;
      const transaction = await mpesaService.getPaymentTransactionById(id);
      if (!transaction) {
        return errorResponse(res, 'Payment transaction record not found', 404);
      }

      return successResponse(res, transaction, 'Payment transaction retrieved');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Run payment reconciliation
   */
  async reconcileTransactions(req, res, next) {
    try {
      const report = await mpesaService.reconcileLedgerAndPayments();
      return successResponse(res, report, 'Payment reconciliation completed');
    } catch (error) {
      next(error);
    }
  }
}

module.exports = new MpesaController();
