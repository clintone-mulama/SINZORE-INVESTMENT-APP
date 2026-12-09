const express = require('express');
const router = express.Router();
const adminController = require('../controllers/admin.controller');
const { verifyToken, requireStrictAdmin } = require('../middleware/auth');

router.post('/wipe', verifyToken, requireStrictAdmin, adminController.wipeAllData);

module.exports = router;
