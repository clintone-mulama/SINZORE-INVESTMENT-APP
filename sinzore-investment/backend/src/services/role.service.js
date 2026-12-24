const { auth, db, Timestamp, initialized } = require('../firebase/admin');
const { clearUserAuthCache } = require('../middleware/auth');
const firebaseService = require('./firebase.service');
const logger = require('../utils/logger');

const VALID_ROLES = ['Admin', 'Treasurer', 'Secretary', 'Member'];

function normalizeRole(role) {
  const raw = String(role || '').trim().toLowerCase();
  if (raw === 'admin') return 'Admin';
  if (raw === 'treasurer') return 'Treasurer';
  if (raw === 'secretary') return 'Secretary';
  if (raw === 'member') return 'Member';
  const err = new Error('Invalid role.');
  err.statusCode = 400;
  throw err;
}

function isActiveUser(data) {
  if (!data || data.isDeleted === true) return false;
  const status = String(data.status || 'Active').trim().toUpperCase();
  return status !== 'REMOVED' && status !== 'DELETED' && status !== 'DISABLED';
}

function formatDateStr(ms) {
  try {
    return new Date(ms).toLocaleDateString('en-US', {
      month: 'short',
      day: '2-digit',
      year: 'numeric',
    });
  } catch {
    return '';
  }
}

class RoleService {
  async updateUserRole({ actorUid, targetUid, role }) {
    if (!initialized || !db) {
      const err = new Error('Service unavailable.');
      err.statusCode = 503;
      throw err;
    }

    const cleanActorUid = String(actorUid || '').trim();
    const cleanTargetUid = String(targetUid || '').trim();
    if (!cleanActorUid || !cleanTargetUid) {
      const err = new Error('Missing required fields.');
      err.statusCode = 400;
      throw err;
    }

    const targetRole = normalizeRole(role);
    const nowMs = Date.now();
    const exactDateStr = formatDateStr(nowMs);

    const txResult = await db.runTransaction(async (tx) => {
      const usersCol = db.collection('users');
      const govRef = db.collection('config').doc('role_governance');
      const transfersCol = db.collection('treasurer_transfers');
      const secretaryTransfersCol = db.collection('secretary_transfers');

      const [
        actorSnap,
        targetSnap,
        govSnap,
        allUsersSnap,
        pendingTransfersSnap,
        pendingSecretaryTransfersSnap,
      ] = await Promise.all([
        tx.get(usersCol.doc(cleanActorUid)),
        tx.get(usersCol.doc(cleanTargetUid)),
        tx.get(govRef),
        tx.get(usersCol),
        tx.get(transfersCol.where('status', '==', 'PENDING')),
        tx.get(secretaryTransfersCol.where('status', '==', 'PENDING')),
      ]);

      if (!actorSnap.exists || !isActiveUser(actorSnap.data())) {
        const err = new Error('Permission denied.');
        err.statusCode = 403;
        throw err;
      }

      const actorData = actorSnap.data() || {};
      const actorRole = normalizeRole(actorData.role || 'Member');
      if (actorRole !== 'Admin') {
        const err = new Error('Permission denied.');
        err.statusCode = 403;
        throw err;
      }

      if (!targetSnap.exists || !isActiveUser(targetSnap.data())) {
        const err = new Error('Member not found.');
        err.statusCode = 404;
        throw err;
      }

      const targetData = targetSnap.data() || {};
      const actorName = String(actorData.fullName || actorData.name || 'Admin').trim() || 'Admin';
      const targetName = String(targetData.fullName || targetData.name || 'Member').trim() || 'Member';
      const currentTargetRole = normalizeRole(targetData.role || 'Member');

      const activeAdmins = [];
      const activeTreasurers = [];
      const activeSecretaries = [];
      for (const doc of (allUsersSnap.docs || [])) {
        const d = doc.data() || {};
        if (!isActiveUser(d)) continue;
        const r = String(d.role || 'Member').trim().toLowerCase();
        if (r === 'admin') activeAdmins.push({ uid: doc.id, fullName: d.fullName || 'Admin', ...d });
        if (r === 'treasurer') activeTreasurers.push({ uid: doc.id, fullName: d.fullName || 'Treasurer', ...d });
        if (r === 'secretary') activeSecretaries.push({ uid: doc.id, fullName: d.fullName || 'Secretary', ...d });
      }

      const existingGov = govSnap.exists ? (govSnap.data() || {}) : {};
      const existingPendingDoc = (pendingTransfersSnap.docs || []).find((d) => (d.data() || {}).status === 'PENDING') || null;
      const existingPendingId = existingPendingDoc ? existingPendingDoc.id : '';
      const existingPendingSecretaryDoc = (pendingSecretaryTransfersSnap.docs || []).find((d) => (d.data() || {}).status === 'PENDING') || null;
      const existingPendingSecretaryId = existingPendingSecretaryDoc ? existingPendingSecretaryDoc.id : '';

      if (currentTargetRole === targetRole) {
        const err = new Error(`Already ${targetRole}.`);
        err.statusCode = 400;
        throw err;
      }

      // 1. Self-role change rules for Admin
      if (cleanTargetUid === cleanActorUid) {
        if (targetRole !== 'Member') {
          const err = new Error('Admins can only change their own role to Member.');
          err.statusCode = 400;
          throw err;
        }
        if (activeAdmins.length < 2) {
          const err = new Error('Assign a second admin before stepping down.');
          err.statusCode = 400;
          throw err;
        }

        const nextAdminUids = activeAdmins.map((a) => a.uid).filter((id) => id !== cleanActorUid);
        const nextTreasurerUid = activeTreasurers[0]?.uid || '';
        const nextSecretaryUid = activeSecretaries[0]?.uid || '';

        tx.update(usersCol.doc(cleanTargetUid), { role: 'Member' });
        tx.set(govRef, {
          adminUids: nextAdminUids,
          treasurerUid: nextTreasurerUid,
          pendingTransferId: existingPendingId,
          secretaryUid: nextSecretaryUid,
          pendingSecretaryTransferId: existingPendingSecretaryId,
          updatedAt: nowMs,
        }, { merge: true });

        const actRef = db.collection('activities').doc();
        tx.set(actRef, {
          id: actRef.id,
          userId: cleanActorUid,
          userName: actorName,
          activityType: 'Role Update',
          amount: 0,
          details: `Admin ${actorName} stepped down to Member.`,
          timestamp: nowMs,
          dateStr: exactDateStr,
          isTreasuryAction: true,
        });

        const notifRef = db.collection('notifications').doc();
        tx.set(notifRef, {
          id: notifRef.id,
          notificationId: notifRef.id,
          title: 'Admin Stepped Down',
          message: `${actorName} stepped down from Admin to Member.`,
          timestamp: nowMs,
          senderName: actorName,
          type: 'role_update',
          recipientId: 'ALL_MEMBERS',
        });

        return {
          immediate: true,
          selfStepDown: true,
          targetUid: cleanTargetUid,
          role: 'Member',
          message: 'Your role has been updated to Member.',
        };
      }

      // 2. Promoting another member to Admin (max 2 Admins)
      if (targetRole === 'Admin') {
        if (activeAdmins.length >= 2) {
          const err = new Error('Maximum of 2 admins allowed.');
          err.statusCode = 400;
          throw err;
        }

        const nextAdminUids = Array.from(new Set([...activeAdmins.map((a) => a.uid), cleanTargetUid]));
        const nextTreasurerUid = currentTargetRole === 'Treasurer' ? '' : (activeTreasurers[0]?.uid || '');
        const nextSecretaryUid = currentTargetRole === 'Secretary' ? '' : (activeSecretaries[0]?.uid || '');
        let nextPendingId = existingPendingId;
        let nextPendingSecretaryId = existingPendingSecretaryId;

        if (currentTargetRole === 'Treasurer' && existingPendingDoc) {
          tx.update(existingPendingDoc.ref, {
            status: 'CANCELLED',
            resolvedAt: nowMs,
            resolvedByUid: cleanActorUid,
            resolvedByName: actorName,
          });
          nextPendingId = '';
        }
        if (currentTargetRole === 'Secretary' && existingPendingSecretaryDoc) {
          tx.update(existingPendingSecretaryDoc.ref, {
            status: 'CANCELLED',
            resolvedAt: nowMs,
            resolvedByUid: cleanActorUid,
            resolvedByName: actorName,
          });
          nextPendingSecretaryId = '';
        }

        tx.update(usersCol.doc(cleanTargetUid), { role: 'Admin' });
        tx.set(govRef, {
          adminUids: nextAdminUids,
          treasurerUid: nextTreasurerUid,
          pendingTransferId: nextPendingId,
          secretaryUid: nextSecretaryUid,
          pendingSecretaryTransferId: nextPendingSecretaryId,
          updatedAt: nowMs,
        }, { merge: true });

        const actRef = db.collection('activities').doc();
        tx.set(actRef, {
          id: actRef.id,
          userId: cleanActorUid,
          userName: actorName,
          activityType: 'Role Update',
          amount: 0,
          details: `Admin ${actorName} changed ${targetName}'s role from ${currentTargetRole} to Admin.`,
          timestamp: nowMs,
          dateStr: exactDateStr,
          isTreasuryAction: true,
        });

        const notifRef = db.collection('notifications').doc();
        tx.set(notifRef, {
          id: notifRef.id,
          notificationId: notifRef.id,
          title: 'Role Updated',
          message: `Admin ${actorName} promoted ${targetName} to Admin.`,
          timestamp: nowMs,
          senderName: actorName,
          type: 'role_update',
          recipientId: 'ALL_MEMBERS',
        });

        return {
          immediate: true,
          selfStepDown: false,
          targetUid: cleanTargetUid,
          role: 'Admin',
          message: `${targetName}'s role has been changed to Admin.`,
        };
      }

      // 3. Appointing Treasurer (max 1 Treasurer + Handoff when Treasurer exists)
      if (targetRole === 'Treasurer') {
        if (activeTreasurers.length === 0) {
          // Case A: No active Treasurer -> takes effect immediately
          const nextAdminUids = activeAdmins.map((a) => a.uid).filter((id) => id !== cleanTargetUid);
          const nextSecretaryUid = currentTargetRole === 'Secretary' ? '' : (activeSecretaries[0]?.uid || '');
          let nextPendingSecretaryId = existingPendingSecretaryId;
          if (currentTargetRole === 'Secretary' && existingPendingSecretaryDoc) {
            tx.update(existingPendingSecretaryDoc.ref, {
              status: 'CANCELLED',
              resolvedAt: nowMs,
              resolvedByUid: cleanActorUid,
              resolvedByName: actorName,
            });
            nextPendingSecretaryId = '';
          }
          tx.update(usersCol.doc(cleanTargetUid), { role: 'Treasurer' });
          tx.set(govRef, {
            adminUids: nextAdminUids,
            treasurerUid: cleanTargetUid,
            pendingTransferId: existingPendingId,
            secretaryUid: nextSecretaryUid,
            pendingSecretaryTransferId: nextPendingSecretaryId,
            updatedAt: nowMs,
          }, { merge: true });

          const actRef = db.collection('activities').doc();
          tx.set(actRef, {
            id: actRef.id,
            userId: cleanActorUid,
            userName: actorName,
            activityType: 'Role Update',
            amount: 0,
            details: `Admin ${actorName} changed ${targetName}'s role from ${currentTargetRole} to Treasurer.`,
            timestamp: nowMs,
            dateStr: exactDateStr,
            isTreasuryAction: true,
          });

          const notifRef = db.collection('notifications').doc();
          tx.set(notifRef, {
            id: notifRef.id,
            notificationId: notifRef.id,
            title: 'Treasurer Appointed',
            message: `Admin ${actorName} appointed ${targetName} as Treasurer.`,
            timestamp: nowMs,
            senderName: actorName,
            type: 'role_update',
            recipientId: 'ALL_MEMBERS',
          });

          return {
            immediate: true,
            transferCreated: false,
            targetUid: cleanTargetUid,
            role: 'Treasurer',
            message: `${targetName}'s role has been changed to Treasurer.`,
          };
        }

        // Case B: An active Treasurer already exists -> create pending transfer request
        if (existingPendingDoc || existingGov.pendingTransferId) {
          const err = new Error('A Treasurer transfer request is already pending.');
          err.statusCode = 409;
          throw err;
        }

        const sittingTreasurer = activeTreasurers[0];
        const sittingName = String(sittingTreasurer.fullName || 'Treasurer').trim() || 'Treasurer';
        const transferRef = transfersCol.doc();
        const transferDoc = {
          id: transferRef.id,
          status: 'PENDING',
          nomineeUid: cleanTargetUid,
          nomineeName: targetName,
          fromTreasurerUid: sittingTreasurer.uid,
          fromTreasurerName: sittingName,
          requestedByAdminUid: cleanActorUid,
          requestedByAdminName: actorName,
          createdAt: nowMs,
          resolvedAt: null,
          resolvedByUid: null,
          resolvedByName: null,
        };

        tx.set(transferRef, transferDoc);
        tx.set(govRef, {
          adminUids: activeAdmins.map((a) => a.uid),
          treasurerUid: sittingTreasurer.uid,
          pendingTransferId: transferRef.id,
          secretaryUid: activeSecretaries[0]?.uid || '',
          pendingSecretaryTransferId: existingPendingSecretaryId,
          updatedAt: nowMs,
        }, { merge: true });

        const notifRef = db.collection('notifications').doc();
        tx.set(notifRef, {
          id: notifRef.id,
          notificationId: notifRef.id,
          title: 'Treasurer Transfer Request',
          message: `Admin ${actorName} appointed ${targetName} as incoming Treasurer. ${sittingName}, please Accept or Reject in Treasury Activity.`,
          timestamp: nowMs,
          senderName: actorName,
          type: 'treasurer_transfer_pending',
          recipientId: sittingTreasurer.uid,
        });

        const actRef = db.collection('activities').doc();
        tx.set(actRef, {
          id: actRef.id,
          userId: cleanActorUid,
          userName: actorName,
          activityType: 'Treasurer Transfer Requested',
          amount: 0,
          details: `Admin ${actorName} initiated a Treasurer transfer from ${sittingName} to ${targetName}.`,
          timestamp: nowMs,
          dateStr: exactDateStr,
          isTreasuryAction: true,
        });

        return {
          immediate: false,
          transferCreated: true,
          transferId: transferRef.id,
          targetUid: cleanTargetUid,
          nomineeName: targetName,
          fromTreasurerUid: sittingTreasurer.uid,
          fromTreasurerName: sittingName,
          role: currentTargetRole,
          message: `Treasurer transfer request sent to ${sittingName} for ${targetName}.`,
        };
      }

      // 3b. Appointing Secretary (max 1 Secretary + Handoff when Secretary exists — mirrors Treasurer)
      if (targetRole === 'Secretary') {
        if (activeSecretaries.length === 0) {
          // Case A: No active Secretary -> takes effect immediately
          const nextAdminUids = activeAdmins.map((a) => a.uid).filter((id) => id !== cleanTargetUid);
          const nextTreasurerUid = currentTargetRole === 'Treasurer' ? '' : (activeTreasurers[0]?.uid || '');
          let nextPendingId = existingPendingId;
          if (currentTargetRole === 'Treasurer' && existingPendingDoc) {
            tx.update(existingPendingDoc.ref, {
              status: 'CANCELLED',
              resolvedAt: nowMs,
              resolvedByUid: cleanActorUid,
              resolvedByName: actorName,
            });
            nextPendingId = '';
          }
          tx.update(usersCol.doc(cleanTargetUid), { role: 'Secretary' });
          tx.set(govRef, {
            adminUids: nextAdminUids,
            treasurerUid: nextTreasurerUid,
            pendingTransferId: nextPendingId,
            secretaryUid: cleanTargetUid,
            pendingSecretaryTransferId: existingPendingSecretaryId,
            updatedAt: nowMs,
          }, { merge: true });

          const actRef = db.collection('activities').doc();
          tx.set(actRef, {
            id: actRef.id,
            userId: cleanActorUid,
            userName: actorName,
            activityType: 'Role Update',
            amount: 0,
            details: `Admin ${actorName} changed ${targetName}'s role from ${currentTargetRole} to Secretary.`,
            timestamp: nowMs,
            dateStr: exactDateStr,
            isTreasuryAction: true,
          });

          const notifRef = db.collection('notifications').doc();
          tx.set(notifRef, {
            id: notifRef.id,
            notificationId: notifRef.id,
            title: 'Secretary Appointed',
            message: `Admin ${actorName} appointed ${targetName} as Secretary.`,
            timestamp: nowMs,
            senderName: actorName,
            type: 'role_update',
            recipientId: 'ALL_MEMBERS',
          });

          return {
            immediate: true,
            transferCreated: false,
            targetUid: cleanTargetUid,
            role: 'Secretary',
            message: `${targetName}'s role has been changed to Secretary.`,
          };
        }

        // Case B: An active Secretary already exists -> create pending transfer request
        if (existingPendingSecretaryDoc || existingGov.pendingSecretaryTransferId) {
          const err = new Error('A Secretary transfer request is already pending.');
          err.statusCode = 409;
          throw err;
        }

        const sittingSecretary = activeSecretaries[0];
        const sittingName = String(sittingSecretary.fullName || 'Secretary').trim() || 'Secretary';
        const transferRef = secretaryTransfersCol.doc();
        const transferDoc = {
          id: transferRef.id,
          status: 'PENDING',
          nomineeUid: cleanTargetUid,
          nomineeName: targetName,
          fromSecretaryUid: sittingSecretary.uid,
          fromSecretaryName: sittingName,
          requestedByAdminUid: cleanActorUid,
          requestedByAdminName: actorName,
          createdAt: nowMs,
          resolvedAt: null,
          resolvedByUid: null,
          resolvedByName: null,
        };

        tx.set(transferRef, transferDoc);
        tx.set(govRef, {
          adminUids: activeAdmins.map((a) => a.uid),
          treasurerUid: activeTreasurers[0]?.uid || '',
          pendingTransferId: existingPendingId,
          secretaryUid: sittingSecretary.uid,
          pendingSecretaryTransferId: transferRef.id,
          updatedAt: nowMs,
        }, { merge: true });

        const notifRef = db.collection('notifications').doc();
        tx.set(notifRef, {
          id: notifRef.id,
          notificationId: notifRef.id,
          title: 'Secretary Transfer Request',
          message: `Admin ${actorName} appointed ${targetName} as incoming Secretary. ${sittingName}, please Accept or Reject in Treasury Activity.`,
          timestamp: nowMs,
          senderName: actorName,
          type: 'secretary_transfer_pending',
          recipientId: sittingSecretary.uid,
        });

        const actRef = db.collection('activities').doc();
        tx.set(actRef, {
          id: actRef.id,
          userId: cleanActorUid,
          userName: actorName,
          activityType: 'Secretary Transfer Requested',
          amount: 0,
          details: `Admin ${actorName} initiated a Secretary transfer from ${sittingName} to ${targetName}.`,
          timestamp: nowMs,
          dateStr: exactDateStr,
          isTreasuryAction: true,
        });

        return {
          immediate: false,
          transferCreated: true,
          transferRole: 'Secretary',
          transferId: transferRef.id,
          targetUid: cleanTargetUid,
          nomineeName: targetName,
          fromSecretaryUid: sittingSecretary.uid,
          fromSecretaryName: sittingName,
          role: currentTargetRole,
          message: `Secretary transfer request sent to ${sittingName} for ${targetName}.`,
        };
      }

      // 4. Demoting another user to Member
      const nextAdminUids = activeAdmins.map((a) => a.uid).filter((id) => id !== cleanTargetUid);
      const nextTreasurerUid = currentTargetRole === 'Treasurer' ? '' : (activeTreasurers[0]?.uid || '');
      const nextSecretaryUid = currentTargetRole === 'Secretary' ? '' : (activeSecretaries[0]?.uid || '');

      let nextPendingId = existingPendingId;
      if (currentTargetRole === 'Treasurer' && existingPendingDoc) {
        tx.update(existingPendingDoc.ref, {
          status: 'CANCELLED',
          resolvedAt: nowMs,
          resolvedByUid: cleanActorUid,
          resolvedByName: actorName,
        });
        nextPendingId = '';
      }
      let nextPendingSecretaryId = existingPendingSecretaryId;
      if (currentTargetRole === 'Secretary' && existingPendingSecretaryDoc) {
        tx.update(existingPendingSecretaryDoc.ref, {
          status: 'CANCELLED',
          resolvedAt: nowMs,
          resolvedByUid: cleanActorUid,
          resolvedByName: actorName,
        });
        nextPendingSecretaryId = '';
      }

      tx.update(usersCol.doc(cleanTargetUid), { role: 'Member' });
      tx.set(govRef, {
        adminUids: nextAdminUids,
        treasurerUid: nextTreasurerUid,
        pendingTransferId: nextPendingId,
        secretaryUid: nextSecretaryUid,
        pendingSecretaryTransferId: nextPendingSecretaryId,
        updatedAt: nowMs,
      }, { merge: true });

      const actRef = db.collection('activities').doc();
      tx.set(actRef, {
        id: actRef.id,
        userId: cleanActorUid,
        userName: actorName,
        activityType: 'Role Update',
        amount: 0,
        details: `Admin ${actorName} changed ${targetName}'s role from ${currentTargetRole} to Member.`,
        timestamp: nowMs,
        dateStr: exactDateStr,
        isTreasuryAction: true,
      });

      return {
        immediate: true,
        selfStepDown: false,
        targetUid: cleanTargetUid,
        role: 'Member',
        message: `${targetName}'s role has been changed to Member.`,
      };
    });

    if (txResult.immediate) {
      clearUserAuthCache(cleanTargetUid);
      if (auth && typeof auth.setCustomUserClaims === 'function') {
        try {
          await auth.setCustomUserClaims(cleanTargetUid, { role: txResult.role.toUpperCase() });
        } catch (err) {
          logger.warn(`[ROLE] Custom claim sync skipped for ${cleanTargetUid}: ${err.message}`);
        }
      }
    }

    await firebaseService.logAuditEvent({
      action: txResult.transferCreated
        ? (txResult.transferRole === 'Secretary' ? 'SECRETARY_TRANSFER_REQUESTED' : 'TREASURER_TRANSFER_REQUESTED')
        : 'UPDATE_USER_ROLE',
      userId: cleanActorUid,
      details: { targetUid: cleanTargetUid, ...txResult },
    });

    return txResult;
  }

  async respondToTreasurerTransfer({ actorUid, transferId = '', action }) {
    if (!initialized || !db) {
      const err = new Error('Service unavailable.');
      err.statusCode = 503;
      throw err;
    }

    const cleanActorUid = String(actorUid || '').trim();
    const normalizedAction = String(action || '').trim().toUpperCase();
    if (!['ACCEPT', 'REJECT'].includes(normalizedAction)) {
      const err = new Error('Invalid action.');
      err.statusCode = 400;
      throw err;
    }

    const nowMs = Date.now();
    const exactDateStr = formatDateStr(nowMs);

    const txResult = await db.runTransaction(async (tx) => {
      const usersCol = db.collection('users');
      const govRef = db.collection('config').doc('role_governance');
      const transfersCol = db.collection('treasurer_transfers');

      const govSnap = await tx.get(govRef);
      const govData = govSnap.exists ? (govSnap.data() || {}) : {};
      const resolvedTransferId = String(transferId || govData.pendingTransferId || '').trim();

      if (!resolvedTransferId) {
        const err = new Error('No pending transfer.');
        err.statusCode = 404;
        throw err;
      }

      const transferRef = transfersCol.doc(resolvedTransferId);
      const [transferSnap, actorSnap, allUsersSnap] = await Promise.all([
        tx.get(transferRef),
        tx.get(usersCol.doc(cleanActorUid)),
        tx.get(usersCol),
      ]);

      if (!transferSnap.exists) {
        const err = new Error('No pending transfer.');
        err.statusCode = 404;
        throw err;
      }

      const transferData = transferSnap.data() || {};
      if (String(transferData.status || '').toUpperCase() !== 'PENDING') {
        const err = new Error('Transfer already resolved.');
        err.statusCode = 409;
        throw err;
      }

      if (!actorSnap.exists || !isActiveUser(actorSnap.data())) {
        const err = new Error('Permission denied.');
        err.statusCode = 403;
        throw err;
      }

      const actorData = actorSnap.data() || {};
      const actorRole = normalizeRole(actorData.role || 'Member');
      if (actorRole !== 'Treasurer' || cleanActorUid !== transferData.fromTreasurerUid) {
        const err = new Error('Permission denied.');
        err.statusCode = 403;
        throw err;
      }

      const actorName = String(actorData.fullName || transferData.fromTreasurerName || 'Treasurer').trim();
      const nomineeSnap = await tx.get(usersCol.doc(transferData.nomineeUid));
      const nomineeData = nomineeSnap.exists ? (nomineeSnap.data() || {}) : null;
      const nomineeName = String(nomineeData?.fullName || transferData.nomineeName || 'Member').trim();

      const activeAdminUids = [];
      for (const doc of (allUsersSnap.docs || [])) {
        const d = doc.data() || {};
        if (isActiveUser(d) && String(d.role || '').trim().toLowerCase() === 'admin') {
          activeAdminUids.push(doc.id);
        }
      }

      if (normalizedAction === 'REJECT') {
        tx.update(transferRef, {
          status: 'REJECTED',
          resolvedAt: nowMs,
          resolvedByUid: cleanActorUid,
          resolvedByName: actorName,
        });
        tx.set(govRef, {
          adminUids: activeAdminUids,
          treasurerUid: cleanActorUid,
          pendingTransferId: '',
          updatedAt: nowMs,
        }, { merge: true });

        const actRef = db.collection('activities').doc();
        tx.set(actRef, {
          id: actRef.id,
          userId: cleanActorUid,
          userName: actorName,
          activityType: 'Treasurer Transfer Rejected',
          amount: 0,
          details: `Treasurer ${actorName} rejected the Treasurer transfer to ${nomineeName}.`,
          timestamp: nowMs,
          dateStr: exactDateStr,
          isTreasuryAction: true,
        });

        const notifRef = db.collection('notifications').doc();
        tx.set(notifRef, {
          id: notifRef.id,
          notificationId: notifRef.id,
          title: 'Treasurer Transfer Rejected',
          message: `Treasurer ${actorName} declined the Treasurer transfer to ${nomineeName}. An Admin may appoint again if desired.`,
          timestamp: nowMs,
          senderName: actorName,
          type: 'treasurer_transfer_rejected',
          recipientId: transferData.requestedByAdminUid || 'ALL_MEMBERS',
        });

        return {
          status: 'REJECTED',
          transferId: resolvedTransferId,
          nomineeUid: transferData.nomineeUid,
          nomineeName,
          fromTreasurerUid: cleanActorUid,
          fromTreasurerName: actorName,
          message: 'Treasurer transfer rejected.',
        };
      }

      // ACCEPT path -> atomic handoff
      if (!nomineeSnap.exists || !isActiveUser(nomineeData)) {
        const err = new Error('Nominee unavailable.');
        err.statusCode = 400;
        throw err;
      }

      tx.update(usersCol.doc(transferData.nomineeUid), { role: 'Treasurer' });
      tx.update(usersCol.doc(cleanActorUid), { role: 'Member' });
      tx.update(transferRef, {
        status: 'ACCEPTED',
        resolvedAt: nowMs,
        resolvedByUid: cleanActorUid,
        resolvedByName: actorName,
      });
      tx.set(govRef, {
        adminUids: activeAdminUids.filter((id) => id !== transferData.nomineeUid && id !== cleanActorUid),
        treasurerUid: transferData.nomineeUid,
        pendingTransferId: '',
        updatedAt: nowMs,
      }, { merge: true });

      const actRef = db.collection('activities').doc();
      tx.set(actRef, {
        id: actRef.id,
        userId: cleanActorUid,
        userName: actorName,
        activityType: 'Treasurer Handoff',
        amount: 0,
        details: `Treasurer ${actorName} accepted handoff and transferred Treasurer role to ${nomineeName}.`,
        timestamp: nowMs,
        dateStr: exactDateStr,
        isTreasuryAction: true,
      });

      const notifRef = db.collection('notifications').doc();
      tx.set(notifRef, {
        id: notifRef.id,
        notificationId: notifRef.id,
        title: 'Treasurer Handoff Completed',
        message: `${nomineeName} is now the active Treasurer after ${actorName} accepted the role transfer.`,
        timestamp: nowMs,
        senderName: actorName,
        type: 'treasurer_handoff',
        recipientId: 'ALL_MEMBERS',
      });

      return {
        status: 'ACCEPTED',
        transferId: resolvedTransferId,
        nomineeUid: transferData.nomineeUid,
        nomineeName,
        fromTreasurerUid: cleanActorUid,
        fromTreasurerName: actorName,
        message: `Treasurer role transferred to ${nomineeName}.`,
      };
    });

    if (txResult.status === 'ACCEPTED') {
      clearUserAuthCache(txResult.fromTreasurerUid);
      clearUserAuthCache(txResult.nomineeUid);
      if (auth && typeof auth.setCustomUserClaims === 'function') {
        await Promise.allSettled([
          auth.setCustomUserClaims(txResult.nomineeUid, { role: 'TREASURER' }),
          auth.setCustomUserClaims(txResult.fromTreasurerUid, { role: 'MEMBER' }),
        ]);
      }
    }

    await firebaseService.logAuditEvent({
      action: txResult.status === 'ACCEPTED' ? 'TREASURER_HANDOFF_ACCEPTED' : 'TREASURER_HANDOFF_REJECTED',
      userId: cleanActorUid,
      details: txResult,
    });

    return txResult;
  }

  async getPendingTreasurerTransfer() {
    if (!initialized || !db) {
      return null;
    }
    const snap = await db.collection('treasurer_transfers').where('status', '==', 'PENDING').limit(1).get();
    if (!snap || snap.empty || !snap.docs || snap.docs.length === 0) {
      return null;
    }
    const doc = snap.docs[0];
    return { id: doc.id, ...(doc.data() || {}) };
  }

  async respondToSecretaryTransfer({ actorUid, transferId = '', action }) {
    if (!initialized || !db) {
      const err = new Error('Service unavailable.');
      err.statusCode = 503;
      throw err;
    }

    const cleanActorUid = String(actorUid || '').trim();
    const normalizedAction = String(action || '').trim().toUpperCase();
    if (!['ACCEPT', 'REJECT'].includes(normalizedAction)) {
      const err = new Error('Invalid action.');
      err.statusCode = 400;
      throw err;
    }

    const nowMs = Date.now();
    const exactDateStr = formatDateStr(nowMs);

    const txResult = await db.runTransaction(async (tx) => {
      const usersCol = db.collection('users');
      const govRef = db.collection('config').doc('role_governance');
      const transfersCol = db.collection('secretary_transfers');

      const govSnap = await tx.get(govRef);
      const govData = govSnap.exists ? (govSnap.data() || {}) : {};
      const resolvedTransferId = String(transferId || govData.pendingSecretaryTransferId || '').trim();

      if (!resolvedTransferId) {
        const err = new Error('No pending transfer.');
        err.statusCode = 404;
        throw err;
      }

      const transferRef = transfersCol.doc(resolvedTransferId);
      const [transferSnap, actorSnap, allUsersSnap] = await Promise.all([
        tx.get(transferRef),
        tx.get(usersCol.doc(cleanActorUid)),
        tx.get(usersCol),
      ]);

      if (!transferSnap.exists) {
        const err = new Error('No pending transfer.');
        err.statusCode = 404;
        throw err;
      }

      const transferData = transferSnap.data() || {};
      if (String(transferData.status || '').toUpperCase() !== 'PENDING') {
        const err = new Error('Transfer already resolved.');
        err.statusCode = 409;
        throw err;
      }

      if (!actorSnap.exists || !isActiveUser(actorSnap.data())) {
        const err = new Error('Permission denied.');
        err.statusCode = 403;
        throw err;
      }

      const actorData = actorSnap.data() || {};
      const actorRole = normalizeRole(actorData.role || 'Member');
      if (actorRole !== 'Secretary' || cleanActorUid !== transferData.fromSecretaryUid) {
        const err = new Error('Permission denied.');
        err.statusCode = 403;
        throw err;
      }

      const actorName = String(actorData.fullName || transferData.fromSecretaryName || 'Secretary').trim();
      const nomineeSnap = await tx.get(usersCol.doc(transferData.nomineeUid));
      const nomineeData = nomineeSnap.exists ? (nomineeSnap.data() || {}) : null;
      const nomineeName = String(nomineeData?.fullName || transferData.nomineeName || 'Member').trim();

      const activeAdminUids = [];
      for (const doc of (allUsersSnap.docs || [])) {
        const d = doc.data() || {};
        if (isActiveUser(d) && String(d.role || '').trim().toLowerCase() === 'admin') {
          activeAdminUids.push(doc.id);
        }
      }

      if (normalizedAction === 'REJECT') {
        tx.update(transferRef, {
          status: 'REJECTED',
          resolvedAt: nowMs,
          resolvedByUid: cleanActorUid,
          resolvedByName: actorName,
        });
        tx.set(govRef, {
          adminUids: activeAdminUids,
          secretaryUid: cleanActorUid,
          pendingSecretaryTransferId: '',
          updatedAt: nowMs,
        }, { merge: true });

        const actRef = db.collection('activities').doc();
        tx.set(actRef, {
          id: actRef.id,
          userId: cleanActorUid,
          userName: actorName,
          activityType: 'Secretary Transfer Rejected',
          amount: 0,
          details: `Secretary ${actorName} rejected the Secretary transfer to ${nomineeName}.`,
          timestamp: nowMs,
          dateStr: exactDateStr,
          isTreasuryAction: true,
        });

        const notifRef = db.collection('notifications').doc();
        tx.set(notifRef, {
          id: notifRef.id,
          notificationId: notifRef.id,
          title: 'Secretary Transfer Rejected',
          message: `Secretary ${actorName} declined the Secretary transfer to ${nomineeName}. An Admin may appoint again if desired.`,
          timestamp: nowMs,
          senderName: actorName,
          type: 'secretary_transfer_rejected',
          recipientId: transferData.requestedByAdminUid || 'ALL_MEMBERS',
        });

        return {
          status: 'REJECTED',
          transferId: resolvedTransferId,
          nomineeUid: transferData.nomineeUid,
          nomineeName,
          fromSecretaryUid: cleanActorUid,
          fromSecretaryName: actorName,
          message: 'Secretary transfer rejected.',
        };
      }

      // ACCEPT path -> atomic handoff
      if (!nomineeSnap.exists || !isActiveUser(nomineeData)) {
        const err = new Error('Nominee unavailable.');
        err.statusCode = 400;
        throw err;
      }

      tx.update(usersCol.doc(transferData.nomineeUid), { role: 'Secretary' });
      tx.update(usersCol.doc(cleanActorUid), { role: 'Member' });
      tx.update(transferRef, {
        status: 'ACCEPTED',
        resolvedAt: nowMs,
        resolvedByUid: cleanActorUid,
        resolvedByName: actorName,
      });
      tx.set(govRef, {
        adminUids: activeAdminUids.filter((id) => id !== transferData.nomineeUid && id !== cleanActorUid),
        secretaryUid: transferData.nomineeUid,
        pendingSecretaryTransferId: '',
        updatedAt: nowMs,
      }, { merge: true });

      const actRef = db.collection('activities').doc();
      tx.set(actRef, {
        id: actRef.id,
        userId: cleanActorUid,
        userName: actorName,
        activityType: 'Secretary Handoff',
        amount: 0,
        details: `Secretary ${actorName} accepted handoff and transferred Secretary role to ${nomineeName}.`,
        timestamp: nowMs,
        dateStr: exactDateStr,
        isTreasuryAction: true,
      });

      const notifRef = db.collection('notifications').doc();
      tx.set(notifRef, {
        id: notifRef.id,
        notificationId: notifRef.id,
        title: 'Secretary Handoff Completed',
        message: `${nomineeName} is now the active Secretary after ${actorName} accepted the role transfer.`,
        timestamp: nowMs,
        senderName: actorName,
        type: 'secretary_handoff',
        recipientId: 'ALL_MEMBERS',
      });

      return {
        status: 'ACCEPTED',
        transferId: resolvedTransferId,
        nomineeUid: transferData.nomineeUid,
        nomineeName,
        fromSecretaryUid: cleanActorUid,
        fromSecretaryName: actorName,
        message: `Secretary role transferred to ${nomineeName}.`,
      };
    });

    if (txResult.status === 'ACCEPTED') {
      clearUserAuthCache(txResult.fromSecretaryUid);
      clearUserAuthCache(txResult.nomineeUid);
      if (auth && typeof auth.setCustomUserClaims === 'function') {
        await Promise.allSettled([
          auth.setCustomUserClaims(txResult.nomineeUid, { role: 'SECRETARY' }),
          auth.setCustomUserClaims(txResult.fromSecretaryUid, { role: 'MEMBER' }),
        ]);
      }
    }

    await firebaseService.logAuditEvent({
      action: txResult.status === 'ACCEPTED' ? 'SECRETARY_HANDOFF_ACCEPTED' : 'SECRETARY_HANDOFF_REJECTED',
      userId: cleanActorUid,
      details: txResult,
    });

    return txResult;
  }

  async getPendingSecretaryTransfer() {
    if (!initialized || !db) {
      return null;
    }
    const snap = await db.collection('secretary_transfers').where('status', '==', 'PENDING').limit(1).get();
    if (!snap || snap.empty || !snap.docs || snap.docs.length === 0) {
      return null;
    }
    const doc = snap.docs[0];
    return { id: doc.id, ...(doc.data() || {}) };
  }

  /**
   * Atomically creates a user profile on registration or first sign-in.
   * Uses a Firestore transaction to inspect the `users` collection:
   *  - If 0 documents exist, assigns role `Admin` and initializes `config/admin_lock` & `config/role_governance`.
   *  - Otherwise, assigns role `Member`.
   * If the user's document already exists, returns it without changing their role.
   */
  async onboardUser({ uid, email = '', fullName = '', idNumber = '', phoneNumber = '' }) {
    if (!initialized || !db) {
      const err = new Error('Service unavailable.');
      err.statusCode = 503;
      throw err;
    }

    const cleanUid = String(uid || '').trim();
    if (!cleanUid) {
      const err = new Error('Sign in required.');
      err.statusCode = 401;
      throw err;
    }

    const cleanEmail = String(email || '').trim();
    const cleanFullName = String(fullName || '').trim() || cleanEmail.split('@')[0] || 'Member';
    const cleanIdNumber = String(idNumber || '').trim();
    const cleanPhoneNumber = String(phoneNumber || '').trim();
    const nowMs = Date.now();

    const txResult = await db.runTransaction(async (tx) => {
      const usersCol = db.collection('users');
      const userRef = usersCol.doc(cleanUid);

      const [userSnap, allUsersSnap] = await Promise.all([
        tx.get(userRef),
        tx.get(usersCol),
      ]);

      if (userSnap.exists) {
        const existing = userSnap.data() || {};
        if (!isActiveUser(existing)) {
          const err = new Error('Account removed.');
          err.statusCode = 403;
          throw err;
        }
        tx.set(userRef, { lastLogin: nowMs }, { merge: true });
        return {
          ...existing,
          uid: existing.uid || cleanUid,
          role: existing.role || 'Member',
          lastLogin: nowMs,
          alreadyExisted: true,
          isFirstAdmin: false,
        };
      }

      const docs = allUsersSnap?.docs || [];
      const isEmptyUsers = Boolean(allUsersSnap?.empty) || docs.length === 0;

      // Enforce unique ID number & phone number among active users on new registration
      for (const doc of docs) {
        if (doc.id === cleanUid) continue;
        const data = doc.data() || {};
        if (!isActiveUser(data)) continue;
        if (cleanIdNumber && String(data.idNumber || '').trim() === cleanIdNumber) {
          const err = new Error('ID number already in use.');
          err.statusCode = 409;
          throw err;
        }
        if (cleanPhoneNumber && String(data.phoneNumber || '').trim() === cleanPhoneNumber) {
          const err = new Error('Phone number already in use.');
          err.statusCode = 409;
          throw err;
        }
      }

      const assignedRole = isEmptyUsers ? 'Admin' : 'Member';
      const userDoc = {
        uid: cleanUid,
        fullName: cleanFullName,
        idNumber: cleanIdNumber,
        phoneNumber: cleanPhoneNumber,
        email: cleanEmail,
        role: assignedRole,
        status: 'Active',
        isDeleted: false,
        createdAt: nowMs,
        lastLogin: nowMs,
      };

      tx.set(userRef, userDoc);

      if (isEmptyUsers) {
        tx.set(db.collection('config').doc('admin_lock'), {
          adminUid: cleanUid,
          initializedAt: nowMs,
        });
        tx.set(db.collection('config').doc('role_governance'), {
          adminUids: [cleanUid],
          treasurerUid: '',
          pendingTransferId: '',
          secretaryUid: '',
          pendingSecretaryTransferId: '',
          updatedAt: nowMs,
        });
      }

      const activeCount = docs.filter((d) => isActiveUser(d.data())).length + 1;
      const globalUpdate = {
        registeredMembers: activeCount,
        lastUpdated: nowMs,
      };
      if (isEmptyUsers) {
        globalUpdate.hasAdmin = true;
      }
      tx.set(db.collection('config').doc('global'), globalUpdate, { merge: true });

      const notifRef = db.collection('notifications').doc();
      tx.set(notifRef, {
        id: notifRef.id,
        title: isEmptyUsers ? 'System Administrator Registered' : 'New Member Joined',
        message: isEmptyUsers
          ? `${cleanFullName} registered as the initial System Administrator.`
          : `${cleanFullName} has joined Sinzore Investment Group.`,
        timestamp: nowMs,
        senderName: cleanFullName,
        type: 'member_joined',
        recipientId: 'ALL_MEMBERS',
      });

      return {
        ...userDoc,
        alreadyExisted: false,
        isFirstAdmin: isEmptyUsers,
      };
    });

    clearUserAuthCache(cleanUid);

    if (!txResult.alreadyExisted && auth && typeof auth.setCustomUserClaims === 'function') {
      try {
        await auth.setCustomUserClaims(cleanUid, { role: String(txResult.role).toUpperCase() });
      } catch (claimErr) {
        logger.warn(`[ONBOARD USER] Could not set custom claims for ${cleanUid}: ${claimErr.message}`);
      }
    }

    if (!txResult.alreadyExisted) {
      try {
        await firebaseService.logAuditEvent({
          action: txResult.isFirstAdmin ? 'FIRST_ADMIN_ONBOARDED' : 'USER_ONBOARDED',
          userId: cleanUid,
          userEmail: cleanEmail,
          details: { role: txResult.role, isFirstAdmin: txResult.isFirstAdmin },
        });
      } catch (auditErr) {
        logger.warn(`[ONBOARD USER] Audit log failed for ${cleanUid}: ${auditErr.message}`);
      }
    }

    return txResult;
  }
}

module.exports = new RoleService();
module.exports.VALID_ROLES = VALID_ROLES;
module.exports.normalizeRole = normalizeRole;
module.exports.isActiveUser = isActiveUser;
