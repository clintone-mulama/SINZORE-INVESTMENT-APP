const { db, auth, Timestamp, initialized } = require('../firebase/admin');
const { clearUserAuthCache } = require('../middleware/auth');
const notificationService = require('./notification.service');
const firebaseService = require('./firebase.service');
const logger = require('../utils/logger');

const COLLECTIONS_TO_WIPE = [
  'users',
  'member_profiles',
  'loans',
  'contributions',
  'repayments',
  'payments',
  'ledger',
  'manual_records',
  'activities',
  'notifications',
  'mpesa_transactions',
  'payment_transactions',
  'processed_receipts',
  'background_jobs',
  'audit_logs',
  'audit_snapshots',
  'backups',
  'system_health',
  'summary',
  'config',
  'treasurer_transfers',
  'secretary_transfers',
];

const BATCH_LIMIT = 450;

class AdminService {
  async deleteCollectionInBatches(collectionName) {
    let deletedCount = 0;
    const colRef = db.collection(collectionName);

    while (true) {
      const snapshot = await colRef.limit(BATCH_LIMIT).get();
      if (!snapshot || snapshot.empty || !snapshot.docs || snapshot.docs.length === 0) {
        break;
      }

      const batch = db.batch();
      for (const doc of snapshot.docs) {
        batch.delete(doc.ref);
        deletedCount += 1;
      }
      await batch.commit();

      if (snapshot.docs.length < BATCH_LIMIT) {
        break;
      }
    }

    return deletedCount;
  }

  /**
   * Permanently wipes all Firestore collections and non-admin Firebase Auth users,
   * resets config/global and summary/statistics to 0.00, and optionally preserves
   * the executing Admin's profile so they are not locked out.
   */
  async wipeAllAppData({ adminUser, preserveCurrentAdmin = true }) {
    if (!initialized || !db) {
      const err = new Error('Service unavailable.');
      err.statusCode = 503;
      throw err;
    }

    const adminUid = adminUser.uid;
    let preservedAdminDoc = null;

    if (preserveCurrentAdmin && adminUid) {
      const adminSnap = await db.collection('users').doc(adminUid).get();
      const existing = adminSnap.exists ? (adminSnap.data() || {}) : {};
      preservedAdminDoc = {
        uid: adminUid,
        fullName: existing.fullName || adminUser.fullName || 'System Admin',
        email: existing.email || adminUser.email || '',
        phoneNumber: existing.phoneNumber || adminUser.phoneNumber || '',
        idNumber: existing.idNumber || '',
        role: 'Admin',
        status: 'Active',
        isDeleted: false,
        createdAt: existing.createdAt || Date.now(),
        lastLogin: Date.now(),
      };
    }

    // 1. Delete non-admin Firebase Auth users so emails/phones/IDs are freed
    let deletedAuthUsers = 0;
    if (auth && typeof auth.listUsers === 'function') {
      const uidsToDelete = [];
      let pageToken;
      do {
        const listResult = await auth.listUsers(1000, pageToken);
        for (const userRecord of (listResult.users || [])) {
          if (!preserveCurrentAdmin || userRecord.uid !== adminUid) {
            uidsToDelete.push(userRecord.uid);
          }
        }
        pageToken = listResult.pageToken;
      } while (pageToken);

      for (let i = 0; i < uidsToDelete.length; i += 1000) {
        const chunk = uidsToDelete.slice(i, i + 1000);
        if (chunk.length === 0) continue;
        if (typeof auth.deleteUsers === 'function') {
          const res = await auth.deleteUsers(chunk);
          deletedAuthUsers += res?.successCount ?? chunk.length;
        } else if (typeof auth.deleteUser === 'function') {
          for (const uid of chunk) {
            await auth.deleteUser(uid);
            deletedAuthUsers += 1;
          }
        }
      }
    }

    // 2. Delete all collections in <= 500-write batches
    const collectionCounts = {};
    let totalDeletedDocuments = 0;

    for (const collectionName of COLLECTIONS_TO_WIPE) {
      const count = await this.deleteCollectionInBatches(collectionName);
      collectionCounts[collectionName] = count;
      totalDeletedDocuments += count;
    }

    // 3. Re-seed clean initial system docs + preserved Admin profile
    const nowTimestamp = Timestamp ? Timestamp.now() : new Date().toISOString();
    const initialMemberCount = preservedAdminDoc ? 1 : 0;

    const resetBatch = db.batch();
    if (preservedAdminDoc) {
      resetBatch.set(db.collection('users').doc(adminUid), preservedAdminDoc);
      resetBatch.set(db.collection('config').doc('admin_lock'), {
        adminUid,
        initializedAt: Date.now(),
      });
      resetBatch.set(db.collection('config').doc('role_governance'), {
        adminUids: [adminUid],
        treasurerUid: '',
        pendingTransferId: '',
        secretaryUid: '',
        pendingSecretaryTransferId: '',
        updatedAt: Date.now(),
      });
    }

    resetBatch.set(db.collection('config').doc('global'), {
      totalBalance: 0.0,
      totalExpectedBalance: 0.0,
      activeLoans: 0.0,
      numActiveLoans: 0,
      numPendingLoans: 0,
      totalContributions: 0.0,
      pendingLoans: 0.0,
      registeredMembers: initialMemberCount,
      hasAdmin: Boolean(preservedAdminDoc),
      lastUpdated: Date.now(),
    });

    resetBatch.set(db.collection('summary').doc('statistics'), {
      availableTreasuryCash: 0.0,
      totalBalance: 0.0,
      outstandingLoanBalance: 0.0,
      outstandingLoans: 0.0,
      totalAssets: 0.0,
      totalContributions: 0.0,
      totalLoans: 0.0,
      totalRepayments: 0.0,
      pendingLoans: 0,
      approvedLoans: 0,
      clearedLoans: 0,
      totalMembers: initialMemberCount,
      updatedAt: nowTimestamp,
    });

    await resetBatch.commit();

    // 4. Clear server-side caches
    clearUserAuthCache();
    notificationService.clearInMemoryNotifications();

    // 5. Record a single clean audit log entry for accountability
    await firebaseService.logAuditEvent({
      action: 'WIPE_ALL_APP_DATA',
      userId: adminUid,
      userEmail: adminUser.email || '',
      details: {
        totalDeletedDocuments,
        deletedAuthUsers,
        preservedAdmin: Boolean(preservedAdminDoc),
      },
    });

    logger.warn(`[ADMIN WIPE] Full database wipe completed by ${adminUid}. Deleted docs: ${totalDeletedDocuments}, auth users: ${deletedAuthUsers}`);

    return {
      wipedAt: new Date().toISOString(),
      totalDeletedDocuments,
      deletedAuthUsers,
      preservedAdminUid: preservedAdminDoc ? adminUid : null,
      collectionCounts,
    };
  }
}

module.exports = new AdminService();
