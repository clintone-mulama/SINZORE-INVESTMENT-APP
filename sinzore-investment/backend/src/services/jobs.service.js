const { db, initialized, Timestamp } = require('../firebase/admin');
const mpesaService = require('./mpesa.service');
const integrityService = require('./integrity.service');
const logger = require('../utils/logger');

// Queue state
const jobQueue = [];
const deadLetterQueue = [];
let jobSchedulerInterval = null;

class BackgroundJobSystem {
  constructor() {
    this.isProcessing = false;
    this.isSendingMonthlyReminders = false;
    this.lastMonthlyReminderScanAtMs = 0;
    this.lastMonthlyReminderDateKey = '';
  }

  /**
   * Enqueues a job into the Background Task System
   */
  async enqueueJob({ name, payload = {}, delayMs = 0, maxRetries = 3 }) {
    const jobId = `JOB_${Date.now()}_${Math.random().toString(36).substring(2, 6).toUpperCase()}`;
    const executeAt = Date.now() + delayMs;

    const job = {
      jobId,
      name,
      payload,
      status: 'PENDING',
      retryCount: 0,
      maxRetries,
      executeAt,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };

    logger.info(`[BACKGROUND JOBS] Enqueued Job #${jobId} (${name}) executeAt: ${new Date(executeAt).toISOString()}`);

    jobQueue.push(job);

    if (initialized && db) {
      await db.collection('background_jobs').doc(jobId).set(job);
    }

    return job;
  }

  /**
   * Starts background processing loop
   */
  startScheduler(intervalMs = 30000) {
    if (jobSchedulerInterval) return;
    logger.info(`[BACKGROUND JOBS] Starting background job scheduler loop (interval: ${intervalMs}ms)`);

    jobSchedulerInterval = setInterval(() => {
      this.processPendingJobs();
      this.processMonthlyLoanReminders().catch((err) => {
        logger.error(`[MONTHLY LOAN REMINDER ERROR] ${err.message}`);
      });
    }, intervalMs);
  }

  /**
   * Stops background job scheduler
   */
  stopScheduler() {
    if (jobSchedulerInterval) {
      clearInterval(jobSchedulerInterval);
      jobSchedulerInterval = null;
      logger.info('[BACKGROUND JOBS] Background job scheduler stopped');
    }
  }

  /**
   * Process pending ready jobs
   */
  async processPendingJobs() {
    if (this.isProcessing) return;
    this.isProcessing = true;

    try {
      const now = Date.now();
      const readyById = new Map();

      for (const job of jobQueue) {
        if (job && job.status === 'PENDING' && Number(job.executeAt || 0) <= now) {
          readyById.set(job.jobId, job);
        }
      }

      if (initialized && db) {
        const pendingSnap = await db.collection('background_jobs')
          .where('status', '==', 'PENDING')
          .get();

        for (const doc of pendingSnap.docs) {
          const data = doc.data() || {};
          const jobId = data.jobId || doc.id;
          const executeAt = Number(data.executeAt || 0);
          if (executeAt <= now && !readyById.has(jobId)) {
            const recoveredJob = {
              ...data,
              jobId,
              status: 'PENDING',
              retryCount: Number(data.retryCount || 0),
              maxRetries: Number(data.maxRetries ?? 3),
              executeAt,
            };
            readyById.set(jobId, recoveredJob);
            const existingIndex = jobQueue.findIndex(j => j.jobId === jobId);
            if (existingIndex >= 0) {
              jobQueue[existingIndex] = recoveredJob;
            } else {
              jobQueue.push(recoveredJob);
            }
          }
        }
      }

      for (const job of readyById.values()) {
        await this.executeJob(job);
      }
    } catch (err) {
      logger.error(`[BACKGROUND JOBS SCHEDULER ERROR] ${err.message}`);
    } finally {
      this.isProcessing = false;
    }
  }

  /**
   * Executes an individual job with error handling, retries, and dead-letter queue routing
   */
  async executeJob(job) {
    job.status = 'RUNNING';
    job.updatedAt = new Date().toISOString();

    if (initialized && db) {
      await db.collection('background_jobs').doc(job.jobId).set(job, { merge: true });
    }

    logger.info(`[BACKGROUND JOBS] Executing Job #${job.jobId} (${job.name})`);

    try {
      let result = null;

      switch (job.name) {
        case 'dailyReconciliation':
          result = await mpesaService.reconcileLedgerAndPayments();
          break;

        case 'statisticsVerification':
          result = await this.verifyStatisticsJob();
          break;

        case 'treasuryVerification':
          result = await integrityService.verifyTreasuryIntegrity({ performedBy: 'BACKGROUND_JOB' });
          break;

        case 'auditSnapshot':
          result = await this.createAuditSnapshotJob();
          break;

        case 'paymentRetryProcessing':
          result = await this.processPaymentRetriesJob();
          break;

        case 'cleanupExpiredTempRecords':
          result = await this.cleanupExpiredTempRecordsJob();
          break;

        case 'monthlyLoanReminder':
          result = await this.processMonthlyLoanReminders({ force: Boolean(job.payload?.force) });
          break;

        default:
          throw new Error('Unknown job.');
      }

      job.status = 'COMPLETED';
      job.result = result;
      job.updatedAt = new Date().toISOString();

      logger.info(`[BACKGROUND JOBS SUCCESS] Job #${job.jobId} (${job.name}) completed successfully`);

      if (initialized && db) {
        await db.collection('background_jobs').doc(job.jobId).set(job, { merge: true });
      }
    } catch (error) {
      logger.error(`[BACKGROUND JOBS FAILED] Job #${job.jobId} (${job.name}) failed: ${error.message}`);
      job.retryCount += 1;
      job.lastError = error.message;
      job.updatedAt = new Date().toISOString();

      if (job.retryCount < job.maxRetries) {
        job.status = 'PENDING';
        job.executeAt = Date.now() + (job.retryCount * 10000); // exponential backoff
        logger.info(`[BACKGROUND JOBS RETRY] Scheduling retry #${job.retryCount} for Job #${job.jobId}`);
      } else {
        job.status = 'DEAD_LETTER';
        logger.error(`[BACKGROUND JOBS DEAD-LETTER] Job #${job.jobId} exceeded max retries. Moved to Dead-Letter Queue.`);

        deadLetterQueue.push(job);

        if (initialized && db) {
          await db.collection('dead_letter_jobs').doc(job.jobId).set(job);
        }
      }

      if (initialized && db) {
        await db.collection('background_jobs').doc(job.jobId).set(job, { merge: true });
      }
    }
  }

  /**
   * Job 1: Verify Statistics Job
   */
  async verifyStatisticsJob() {
    logger.info('[JOB: STATS VERIFICATION] Verifying summary statistics against core collections');
    if (!initialized || !db) {
      return { verified: true, totalMembers: 5, status: 'DEV_MODE' };
    }

    const membersSnap = await db.collection('users').get();
    const activeMembersCount = membersSnap.docs.filter((doc) => {
      const data = doc.data() || {};
      const status = String(data.status || '').toUpperCase();
      return data.isDeleted !== true && status !== 'REMOVED' && status !== 'DELETED';
    }).length;
    const loansSnap = await db.collection('loans').get();
    const contribSnap = await db.collection('contributions').get();

    let totalContrib = 0;
    contribSnap.docs.forEach(doc => { totalContrib += Number(doc.data().amount || 0); });

    let pendingLoans = 0;
    let approvedLoans = 0;
    loansSnap.docs.forEach(doc => {
      const st = doc.data().status;
      if (st === 'PENDING') pendingLoans++;
      if (st === 'APPROVED' || st === 'DISBURSED') approvedLoans++;
    });

    const summaryRef = db.collection('summary').doc('statistics');
    await summaryRef.set({
      totalMembers: activeMembersCount,
      pendingLoans,
      approvedLoans,
      lastStatisticsVerification: Timestamp.now(),
    }, { merge: true });

    return {
      verified: true,
      totalMembers: activeMembersCount,
      totalContributionsCalculated: totalContrib,
      pendingLoansCount: pendingLoans,
      approvedLoansCount: approvedLoans,
    };
  }

  /**
   * Job 2: Create Audit Snapshot Job
   */
  async createAuditSnapshotJob() {
    logger.info('[JOB: AUDIT SNAPSHOT] Taking daily audit snapshot');
    const snapshotId = `SNP_${Date.now()}`;
    const timestamp = new Date().toISOString();

    if (!initialized || !db) {
      return { snapshotId, totalAuditLogsProcessed: 0, status: 'DEV_MODE' };
    }

    const auditSnap = await db.collection('audit_logs').limit(100).get();
    await db.collection('audit_snapshots').doc(snapshotId).set({
      snapshotId,
      totalLogsIncluded: auditSnap.size,
      createdAt: Timestamp ? Timestamp.now() : timestamp,
    });

    return { snapshotId, totalLogsIncluded: auditSnap.size };
  }

  /**
   * Job 3: Process Payment Retries Job
   */
  async processPaymentRetriesJob() {
    logger.info('[JOB: PAYMENT RETRIES] Scanning for timeout / pending transactions eligible for safe retry');
    const pendingTxs = await mpesaService.getPaymentTransactions({ status: 'TIMEOUT', limit: 5 });
    const retriedResults = [];

    for (const tx of pendingTxs) {
      try {
        if ((tx.retryCount || 0) < 3) {
          const retryRes = await mpesaService.retryFailedTransaction(tx.transactionId, `JOB_RETRY_${Date.now()}`);
          retriedResults.push({ transactionId: tx.transactionId, success: true, retryRes });
        }
      } catch (err) {
        logger.warn(`[JOB: PAYMENT RETRIES WARNING] Retry skipped/failed for #${tx.transactionId}: ${err.message}`);
      }
    }

    return { processedCount: pendingTxs.length, retriedCount: retriedResults.length, details: retriedResults };
  }

  extractExpiresAtMs(expiresAt) {
    if (expiresAt === undefined || expiresAt === null) return null;
    if (typeof expiresAt === 'number' && Number.isFinite(expiresAt)) return expiresAt;
    if (expiresAt instanceof Date && !Number.isNaN(expiresAt.getTime())) return expiresAt.getTime();
    if (typeof expiresAt.toMillis === 'function') return expiresAt.toMillis();
    if (typeof expiresAt.seconds === 'number') return expiresAt.seconds * 1000;
    if (typeof expiresAt._seconds === 'number') return expiresAt._seconds * 1000;
    if (typeof expiresAt === 'string') {
      const parsed = Date.parse(expiresAt);
      if (!Number.isNaN(parsed)) return parsed;
    }
    return null;
  }

  /**
   * Job 4: Cleanup Expired Temp Records
   */
  async cleanupExpiredTempRecordsJob() {
    logger.info('[JOB: CLEANUP TEMP RECORDS] Cleaning expired temporary tokens & lock records');
    const now = Date.now();
    let expiredRecordsRemoved = 0;

    for (let i = jobQueue.length - 1; i >= 0; i--) {
      const expMs = this.extractExpiresAtMs(jobQueue[i]?.expiresAt);
      if (expMs !== null && expMs <= now) {
        jobQueue.splice(i, 1);
        expiredRecordsRemoved += 1;
      }
    }

    if (!initialized || !db) {
      return { status: 'CLEANED', expiredRecordsRemoved };
    }

    const tempCollections = ['temp_records', 'temp_tokens', 'idempotency_locks', 'locks', 'temp_locks'];
    for (const collName of tempCollections) {
      try {
        const collRef = db.collection(collName);
        const snap = typeof collRef.limit === 'function'
          ? await collRef.limit(500).get()
          : await collRef.get();

        for (const doc of snap.docs) {
          const data = typeof doc.data === 'function' ? doc.data() : {};
          const expMs = this.extractExpiresAtMs(data?.expiresAt);
          if (expMs !== null && expMs <= now) {
            if (doc.ref && typeof doc.ref.delete === 'function') {
              await doc.ref.delete();
              expiredRecordsRemoved += 1;
            } else if (typeof collRef.doc === 'function') {
              const docRef = collRef.doc(doc.id);
              if (docRef && typeof docRef.delete === 'function') {
                await docRef.delete();
                expiredRecordsRemoved += 1;
              }
            }
          }
        }
      } catch (err) {
        logger.warn(`[JOB: CLEANUP TEMP RECORDS] Skipped '${collName}': ${err.message}`);
      }
    }

    return { status: 'CLEANED', expiredRecordsRemoved };
  }

  /**
   * Returns current year, month, day, and keys in Kenya time (Africa/Nairobi, EAT).
   */
  getEatDateParts(now = new Date()) {
    const formatter = new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Africa/Nairobi',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    });
    const parts = formatter.formatToParts(now);
    const get = (type) => parts.find((p) => p.type === type)?.value || '';
    const year = get('year');
    const month = get('month');
    const day = get('day');
    return {
      year: Number(year),
      month: Number(month),
      day: Number(day),
      monthKey: `${year}-${month}`,
      dateKey: `${year}-${month}-${day}`,
    };
  }

  /**
   * Job 5: Monthly Loan Reminder Notifications (1st of every month, EAT)
   * Sends a personalized, immutable notification to each active user with active loan balance > 0.
   * Deduplicates per user/month via `users/{uid}.lastLoanReminderMonth`.
   */
  async processMonthlyLoanReminders({ now = new Date(), force = false } = {}) {
    const eat = this.getEatDateParts(now);
    if (!force && eat.day !== 1) {
      return { skipped: true, reason: 'NOT_FIRST_OF_MONTH', dateKey: eat.dateKey };
    }

    const nowMs = now.getTime();
    const scanIntervalMs = 60 * 60 * 1000; // Re-scan at most once per hour during the 1st
    if (
      !force &&
      this.lastMonthlyReminderDateKey === eat.dateKey &&
      this.lastMonthlyReminderScanAtMs > 0 &&
      (nowMs - this.lastMonthlyReminderScanAtMs) < scanIntervalMs
    ) {
      return { skipped: true, reason: 'THROTTLED', dateKey: eat.dateKey };
    }

    if (this.isSendingMonthlyReminders) {
      return { skipped: true, reason: 'ALREADY_RUNNING', dateKey: eat.dateKey };
    }

    if (!initialized || !db) {
      return { skipped: true, reason: 'DB_NOT_INITIALIZED', dateKey: eat.dateKey };
    }

    this.isSendingMonthlyReminders = true;
    this.lastMonthlyReminderDateKey = eat.dateKey;
    this.lastMonthlyReminderScanAtMs = nowMs;

    let sentCount = 0;
    let skippedCount = 0;
    const errors = [];

    try {
      const loansSnap = await db.collection('loans').get();
      const balancesByUid = new Map();

      for (const doc of (loansSnap.docs || [])) {
        const loan = typeof doc.data === 'function' ? (doc.data() || {}) : {};
        const statusUpper = String(loan.status || '').trim().toUpperCase();
        if (statusUpper !== 'APPROVED' && statusUpper !== 'DISBURSED') continue;

        const uid = String(
          loan.applicantId || loan.memberId || loan.userId || loan.applicantUid || ''
        ).trim();
        if (!uid) continue;

        let remaining = 0;
        if (loan.balanceRemaining !== undefined && loan.balanceRemaining !== null) {
          remaining = Number(loan.balanceRemaining);
        } else if (loan.remainingPrincipal !== undefined && loan.remainingPrincipal !== null) {
          remaining =
            Number(loan.remainingPrincipal || 0) +
            Number(loan.remainingProfit ?? loan.remainingInterest ?? 0) +
            Number(loan.remainingFee || 0);
        } else {
          remaining = Number(loan.totalRepayment || 0);
        }

        if (!Number.isFinite(remaining) || remaining <= 0) continue;
        balancesByUid.set(uid, Math.round(((balancesByUid.get(uid) || 0) + remaining) * 100) / 100);
      }

      for (const [uid, amountOwed] of balancesByUid.entries()) {
        if (amountOwed <= 0) continue;
        try {
          const sent = await db.runTransaction(async (tx) => {
            const userRef = db.collection('users').doc(uid);
            const userSnap = await tx.get(userRef);
            if (!userSnap.exists) return false;

            const user = userSnap.data() || {};
            const userStatus = String(user.status || 'Active').trim().toUpperCase();
            if (
              user.isDeleted === true ||
              userStatus === 'REMOVED' ||
              userStatus === 'DELETED' ||
              userStatus === 'DISABLED'
            ) {
              return false;
            }

            if (user.lastLoanReminderMonth === eat.monthKey) {
              return false;
            }

            const fullName = String(user.fullName || user.name || '').trim();
            const firstName = fullName ? fullName.split(/\s+/)[0] : 'Member';
            const roundedAmount = Math.round(amountOwed * 100) / 100;
            const formattedAmount = roundedAmount.toLocaleString('en-KE', {
              minimumFractionDigits: Number.isInteger(roundedAmount) ? 0 : 2,
              maximumFractionDigits: 2,
            });

            const title = 'Loan Reminder';
            const message = `Hello ${firstName}, you currently have an active loan balance of KES ${formattedAmount}. Whenever you can, please consider making even a small installment to help keep the family strong and moving forward. Thank you!`;

            const notifRef = db.collection('notifications').doc();
            const notifTimestamp = Date.now();
            tx.set(notifRef, {
              id: notifRef.id,
              notificationId: notifRef.id,
              title,
              message,
              timestamp: notifTimestamp,
              senderName: 'System',
              type: 'loan_reminder',
              recipientId: uid,
              reminderMonth: eat.monthKey,
              isSystemGenerated: true,
              createdAt: Timestamp ? Timestamp.now() : new Date(notifTimestamp).toISOString(),
            });

            tx.update(userRef, {
              lastLoanReminderMonth: eat.monthKey,
              lastLoanReminderSentAt: notifTimestamp,
            });

            return true;
          });

          if (sent) {
            sentCount += 1;
          } else {
            skippedCount += 1;
          }
        } catch (err) {
          logger.error(`[JOB: MONTHLY LOAN REMINDER] Failed for user ${uid}: ${err.message}`);
          errors.push({ uid, error: err.message });
        }
      }

      logger.info(`[JOB: MONTHLY LOAN REMINDER] Month ${eat.monthKey}: sent=${sentCount}, skipped=${skippedCount}, errors=${errors.length}`);
      return {
        skipped: false,
        monthKey: eat.monthKey,
        dateKey: eat.dateKey,
        sentCount,
        skippedCount,
        errors,
      };
    } finally {
      this.isSendingMonthlyReminders = false;
    }
  }

  /**
   * Retrieves background job queue status
   */
  getJobStatusSummary() {
    const totalJobs = jobQueue.length;
    const completed = jobQueue.filter(j => j.status === 'COMPLETED').length;
    const pending = jobQueue.filter(j => j.status === 'PENDING').length;
    const running = jobQueue.filter(j => j.status === 'RUNNING').length;
    const deadLetter = deadLetterQueue.length;

    return {
      totalJobs,
      completed,
      pending,
      running,
      deadLetterCount: deadLetter,
      schedulerActive: !!jobSchedulerInterval,
    };
  }

  /**
   * Retrieves dead letter queue jobs
   */
  getDeadLetterQueue() {
    return deadLetterQueue;
  }
}

module.exports = new BackgroundJobSystem();
