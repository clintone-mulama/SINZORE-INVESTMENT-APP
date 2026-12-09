const express = require('express');
const router = express.Router();
const authController = require('../controllers/auth.controller');
const { verifyToken, requireAdmin, requireStrictAdmin } = require('../middleware/auth');

router.post('/verify', verifyToken, authController.verifyAuth);
router.get('/profile', verifyToken, authController.getProfile);
router.post('/role', verifyToken, requireAdmin, authController.updateUserRole);
router.post('/remove-user', verifyToken, requireStrictAdmin, authController.removeUser);
router.delete('/users/:uid', verifyToken, requireStrictAdmin, authController.removeUser);

module.exports = router;
