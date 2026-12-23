const express = require('express');
const router = express.Router();
const jobsController = require('../controllers/jobs.controller');
const { verifyToken, requireTreasuryStaff } = require('../middleware/auth');

router.get('/status', verifyToken, requireTreasuryStaff, jobsController.getQueueStatus);
router.post('/enqueue', verifyToken, requireTreasuryStaff, jobsController.enqueueJob);
router.post('/process', verifyToken, requireTreasuryStaff, jobsController.processJobs);
router.get('/dead-letter', verifyToken, requireTreasuryStaff, jobsController.getDeadLetterQueue);

module.exports = router;
