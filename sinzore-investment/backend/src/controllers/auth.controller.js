const { successResponse, errorResponse } = require('../utils/response');
const { auth, db, FieldValue, Timestamp, initialized } = require('../firebase/admin');
const firebaseService = require('../services/firebase.service');
const roleService = require('../services/role.service');
const { clearUserAuthCache } = require('../middleware/auth');
const logger = require('../utils/logger');

/**
 * Controller for Auth verification & User Profile Management
 */
class AuthController {
  /**
   * Verify token and return user identity
   */
  async verifyAuth(req, res, next) {
    try {
      const user = req.user;
      return successResponse(res, {
        uid: user.uid,
        email: user.email,
        role: user.role || 'MEMBER',
        verified: true,
      }, 'Authentication verified successfully');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Create user profile on registration or first sign-in.
   * Assigns Admin when the Firestore `users` collection has 0 documents, otherwise Member.
   */
  async onboardUser(req, res, next) {
    try {
      const { fullName, idNumber, phoneNumber } = req.body || {};
      const profile = await roleService.onboardUser({
        uid: req.user.uid,
        email: req.user.email || req.user.decodedToken?.email || '',
        fullName: fullName || req.user.decodedToken?.name || req.user.fullName || '',
        idNumber: idNumber || '',
        phoneNumber: phoneNumber || req.user.decodedToken?.phone_number || req.user.phoneNumber || '',
      });

      return successResponse(
        res,
        profile,
        profile.alreadyExisted ? 'User profile retrieved' : 'User onboarded successfully',
        profile.alreadyExisted ? 200 : 201
      );
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }

  /**
   * Get authenticated user profile
   */
  async getProfile(req, res, next) {
    try {
      const uid = req.user.uid;
      let profile = {
        uid,
        email: req.user.email,
        fullName: 'Sinzore Member',
        role: req.user.role || 'MEMBER',
        status: 'ACTIVE',
      };

      if (initialized && auth) {
        try {
          const userRecord = await auth.getUser(uid);
          profile = {
            ...profile,
            fullName: userRecord.displayName || profile.fullName,
            phoneNumber: userRecord.phoneNumber || '',
            customClaims: userRecord.customClaims || {},
          };
        } catch (e) {
          logger.warn(`Could not fetch extended profile for ${uid}: ${e.message}`);
        }
      }

      return successResponse(res, profile, 'User profile retrieved');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Update user role (Strict Admin only) enforcing max-2 Admins,
   * Admin self-step-down guard, max-1 Treasurer, and Treasurer transfer handoff.
   */
  async updateUserRole(req, res, next) {
    try {
      const { targetUid, role } = req.body || {};
      if (!targetUid || !role) {
        return errorResponse(res, 'Missing required fields.', 400);
      }

      const result = await roleService.updateUserRole({
        actorUid: req.user.uid,
        targetUid,
        role,
      });

      return successResponse(res, result, result.message || 'User role updated successfully');
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }

  /**
   * Retrieve the currently pending Treasurer transfer request (if any).
   */
  async getPendingTreasurerTransfer(req, res, next) {
    try {
      const transfer = await roleService.getPendingTreasurerTransfer();
      return successResponse(res, transfer, transfer ? 'Pending Treasurer transfer found' : 'No pending Treasurer transfer');
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }

  /**
   * Accept or reject a pending Treasurer transfer request (sitting Treasurer only).
   */
  async respondToTreasurerTransfer(req, res, next) {
    try {
      const transferId = String(req.params?.transferId || req.body?.transferId || '').trim();
      const action = String(req.body?.action || '').trim().toUpperCase();
      if (!action) {
        return errorResponse(res, 'Action required.', 400);
      }

      const result = await roleService.respondToTreasurerTransfer({
        actorUid: req.user.uid,
        transferId,
        action,
      });

      return successResponse(res, result, result.message || 'Treasurer transfer response recorded');
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }

  /**
   * Retrieve the currently pending Secretary transfer request (if any).
   */
  async getPendingSecretaryTransfer(req, res, next) {
    try {
      const transfer = await roleService.getPendingSecretaryTransfer();
      return successResponse(res, transfer, transfer ? 'Pending Secretary transfer found' : 'No pending Secretary transfer');
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }

  /**
   * Accept or reject a pending Secretary transfer request (sitting Secretary only).
   */
  async respondToSecretaryTransfer(req, res, next) {
    try {
      const transferId = String(req.params?.transferId || req.body?.transferId || '').trim();
      const action = String(req.body?.action || '').trim().toUpperCase();
      if (!action) {
        return errorResponse(res, 'Action required.', 400);
      }

      const result = await roleService.respondToSecretaryTransfer({
        actorUid: req.user.uid,
        transferId,
        action,
      });

      return successResponse(res, result, result.message || 'Secretary transfer response recorded');
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }

  /**
   * Permanently remove a user (Strict Admin only):
   * 1. Deletes Firebase Authentication account so email/phone/ID can re-register later.
   * 2. Wipes email, phone, phoneNumber, idNumber, FCM tokens from users & member_profiles.
   * 3. Retains fullName with isDeleted: true and status: "REMOVED" for historical record attribution.
   * 4. Recalculates active member count and clears auth cache.
   */
  async removeUser(req, res, next) {
    try {
      const targetUid = String(req.params?.uid || req.body?.targetUid || '').trim();
      if (!targetUid) {
        return errorResponse(res, 'Member required.', 400);
      }

      if (targetUid === req.user.uid) {
        return errorResponse(res, 'Cannot remove yourself.', 400);
      }

      if (!initialized || !db) {
        return errorResponse(res, 'Service unavailable.', 503);
      }

      const userRef = db.collection('users').doc(targetUid);
      const profileRef = db.collection('member_profiles').doc(targetUid);
      const [userSnap, profileSnap] = await Promise.all([userRef.get(), profileRef.get()]);

      const userData = userSnap.exists ? (userSnap.data() || {}) : null;
      const profileData = profileSnap.exists ? (profileSnap.data() || {}) : null;

      if (!userData && !profileData && !auth) {
        return errorResponse(res, 'Member not found.', 404);
      }

      const preservedName = String(
        userData?.fullName || userData?.name || profileData?.memberName || profileData?.fullName || 'Former Member'
      ).trim() || 'Former Member';

      // Delete from Firebase Auth first so re-registration with same email/phone/ID works
      let authDeleted = false;
      if (auth) {
        try {
          await auth.deleteUser(targetUid);
          authDeleted = true;
        } catch (authError) {
          const errorCode = authError?.code || authError?.errorInfo?.code || '';
          if (errorCode === 'auth/user-not-found') {
            authDeleted = false;
          } else {
            throw authError;
          }
        }
      }

      const deleteSentinel = FieldValue && typeof FieldValue.delete === 'function'
        ? FieldValue.delete()
        : undefined;

      const deletedAtValue = Timestamp ? Timestamp.now() : Date.now();
      const userUpdate = {
        uid: targetUid,
        fullName: preservedName,
        role: userData?.role || 'Member',
        status: 'REMOVED',
        isDeleted: true,
        deletedAt: deletedAtValue,
        deletedBy: req.user.uid,
      };

      const piiFields = [
        'email',
        'phone',
        'phoneNumber',
        'idNumber',
        'fcmToken',
        'notificationToken',
        'lastLogin',
        'lastProfileUpdate',
      ];
      if (deleteSentinel !== undefined) {
        for (const field of piiFields) {
          userUpdate[field] = deleteSentinel;
        }
      }

      await userRef.set(userUpdate, { merge: true });

      if (profileSnap.exists) {
        const profileUpdate = {
          memberName: preservedName,
          fullName: preservedName,
          status: 'REMOVED',
          isDeleted: true,
          deletedAt: deletedAtValue,
          deletedBy: req.user.uid,
        };
        if (deleteSentinel !== undefined) {
          for (const field of ['email', 'phone', 'phoneNumber', 'idNumber']) {
            profileUpdate[field] = deleteSentinel;
          }
        }
        await profileRef.set(profileUpdate, { merge: true });
      }

      clearUserAuthCache(targetUid);

      // Recompute active members count and role governance index excluding removed/deleted users
      let activeCount = 0;
      const activeAdminUids = [];
      let activeTreasurerUid = '';
      let activeSecretaryUid = '';
      const usersSnap = await db.collection('users').get();
      for (const doc of usersSnap.docs) {
        const data = doc.data() || {};
        const status = String(data.status || 'ACTIVE').toUpperCase();
        if (data.isDeleted !== true && status !== 'REMOVED' && status !== 'DELETED' && status !== 'DISABLED') {
          activeCount += 1;
          const r = String(data.role || '').trim().toLowerCase();
          if (r === 'admin') activeAdminUids.push(doc.id);
          if (r === 'treasurer' && !activeTreasurerUid) activeTreasurerUid = doc.id;
          if (r === 'secretary' && !activeSecretaryUid) activeSecretaryUid = doc.id;
        }
      }

      await Promise.all([
        db.collection('config').doc('global').set({
          registeredMembers: activeCount,
          lastUpdated: Date.now(),
        }, { merge: true }),
        db.collection('config').doc('role_governance').set({
          adminUids: activeAdminUids,
          treasurerUid: activeTreasurerUid,
          secretaryUid: activeSecretaryUid,
          updatedAt: Date.now(),
        }, { merge: true }),
        db.collection('summary').doc('statistics').set({
          totalMembers: activeCount,
          updatedAt: deletedAtValue,
        }, { merge: true }),
      ]);

      await firebaseService.logAuditEvent({
        action: 'REMOVE_USER',
        userId: req.user.uid,
        userEmail: req.user.email,
        details: { targetUid, preservedName, authDeleted, activeMembersCount: activeCount },
      });

      return successResponse(res, {
        targetUid,
        fullName: preservedName,
        status: 'REMOVED',
        isDeleted: true,
        authDeleted,
        activeMembersCount: activeCount,
      }, 'Member removed.');
    } catch (error) {
      next(error);
    }
  }
}

module.exports = new AuthController();
