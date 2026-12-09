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

        default:
          throw new Error(`Unknown job handler: ${job.name}`);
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
