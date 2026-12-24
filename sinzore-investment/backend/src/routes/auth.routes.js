const express = require('express');
const router = express.Router();
const authController = require('../controllers/auth.controller');
const { verifyToken, requireAdmin, requireStrictAdmin } = require('../middleware/auth');

router.post('/verify', verifyToken, authController.verifyAuth);
router.post('/onboard', verifyToken, authController.onboardUser);
router.get('/profile', verifyToken, authController.getProfile);
router.post('/role', verifyToken, requireStrictAdmin, authController.updateUserRole);
router.get('/treasurer-transfer/pending', verifyToken, authController.getPendingTreasurerTransfer);
router.post('/treasurer-transfer/respond', verifyToken, authController.respondToTreasurerTransfer);
router.post('/treasurer-transfer/:transferId/respond', verifyToken, authController.respondToTreasurerTransfer);
router.get('/secretary-transfer/pending', verifyToken, authController.getPendingSecretaryTransfer);
router.post('/secretary-transfer/respond', verifyToken, authController.respondToSecretaryTransfer);
router.post('/secretary-transfer/:transferId/respond', verifyToken, authController.respondToSecretaryTransfer);
router.post('/remove-user', verifyToken, requireStrictAdmin, authController.removeUser);
router.delete('/users/:uid', verifyToken, requireStrictAdmin, authController.removeUser);

module.exports = router;
