const express = require('express');
const router = express.Router();
const loansController = require('../controllers/loans.controller');
const { verifyToken, requireTreasuryStaff } = require('../middleware/auth');

router.post('/apply', verifyToken, loansController.applyLoan);
router.post('/approve', verifyToken, requireTreasuryStaff, loansController.approveLoan);
router.post('/deny', verifyToken, requireTreasuryStaff, loansController.denyLoan);
router.post('/manual', verifyToken, requireTreasuryStaff, loansController.recordManualLoan);
router.post('/clear', verifyToken, requireTreasuryStaff, loansController.clearLoan);
router.get('/my-loans', verifyToken, loansController.getMyLoans);
router.get('/:loanId', verifyToken, loansController.getLoanStatus);

module.exports = router;
