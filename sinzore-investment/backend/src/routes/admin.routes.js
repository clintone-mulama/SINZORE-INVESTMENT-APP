const express = require('express');
const router = express.Router();
const adminController = require('../controllers/admin.controller');
const { verifyToken, requireStrictAdmin } = require('../middleware/auth');

const requireDevTools = (req, res, next) => {
  if (process.env.ENABLE_DEV_TOOLS !== 'true') {
    return res.status(403).json({ error: 'Disabled in production' });
  }
  return next();
};

router.post('/wipe', requireDevTools, verifyToken, requireStrictAdmin, adminController.wipeAllData);

module.exports = router;
