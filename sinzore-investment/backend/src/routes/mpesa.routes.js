const express = require('express');
const router = express.Router();
const mpesaController = require('../controllers/mpesa.controller');
const { verifyToken, requireTreasuryStaff } = require('../middleware/auth');

// Protected transaction actions
router.post('/stkpush', verifyToken, mpesaController.initiateStkPush);
router.post('/stkpush/query', verifyToken, mpesaController.queryStkStatus);
router.get('/stkpush/status/:checkoutRequestId', verifyToken, mpesaController.queryStkStatus);
router.post('/b2c', verifyToken, requireTreasuryStaff, mpesaController.disburseB2cLoan);
router.post('/retry', verifyToken, mpesaController.retryTransaction);

// Dev Mode simulation routes
const requireDevTools = (req, res, next) => {
  if (process.env.ENABLE_DEV_TOOLS !== 'true') {
    return res.status(403).json({ error: 'Disabled in production' });
  }
  return next();
};
router.post('/simulate/stk-callback', requireDevTools, verifyToken, requireTreasuryStaff, mpesaController.simulateStkCallback);
router.post('/simulate/b2c-callback', requireDevTools, verifyToken, requireTreasuryStaff, mpesaController.simulateB2cCallback);

// Transaction History & Reconciliation
router.get('/transactions', verifyToken, mpesaController.getPaymentTransactions);
router.get('/transactions/:id', verifyToken, mpesaController.getPaymentTransactionById);
router.get('/reconcile', verifyToken, requireTreasuryStaff, mpesaController.reconcileTransactions);

// Public webhook callback routes (triggered directly by Safaricom Daraja servers)
router.post('/callback', mpesaController.handleStkCallback);
router.post('/b2c/callback', mpesaController.handleB2cCallback);

module.exports = router;
