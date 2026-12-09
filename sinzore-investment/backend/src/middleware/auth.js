const { auth, db, initialized } = require('../firebase/admin');
const { errorResponse } = require('../utils/response');
const logger = require('../utils/logger');

// Auth profile metadata cache (5m fresh, 15m stale-while-revalidate — never caches financial balances)
const USER_AUTH_CACHE_TTL_MS = 5 * 60 * 1000;
const USER_AUTH_STALE_TTL_MS = 15 * 60 * 1000;
const USER_AUTH_CACHE_MAX_SIZE = 500;
const userAuthCache = new Map();
const userProfileRefreshInFlight = new Set();

function clearUserAuthCache(uid = null) {
  if (uid) {
    userAuthCache.delete(uid);
  } else {
    userAuthCache.clear();
  }
}

function storeCachedUserProfile(uid, profile, fallbackRole = 'MEMBER') {
  if (userAuthCache.size >= USER_AUTH_CACHE_MAX_SIZE) {
    const oldestKey = userAuthCache.keys().next().value;
    if (oldestKey) userAuthCache.delete(oldestKey);
  }
  const now = Date.now();
  userAuthCache.set(uid, {
    profile: {
      status: profile.status || 'ACTIVE',
      isDeleted: Boolean(profile.isDeleted),
      role: profile.role || fallbackRole,
      fullName: profile.fullName || '',
      phoneNumber: profile.phoneNumber || '',
    },
    expiresAt: now + USER_AUTH_CACHE_TTL_MS,
    staleUntil: now + USER_AUTH_STALE_TTL_MS,
  });
}

function isBlockedProfile(profile) {
  if (!profile) return false;
  if (profile.isDeleted === true) return true;
  const status = String(profile.status || '').toUpperCase();
  return status === 'DISABLED' || status === 'REMOVED' || status === 'DELETED';
}

function refreshUserProfileInBackground(uid, fallbackRole = 'MEMBER') {
  if (!db || userProfileRefreshInFlight.has(uid)) return;
  userProfileRefreshInFlight.add(uid);
  db.collection('users')
    .doc(uid)
    .get()
    .then((userDoc) => {
      if (userDoc.exists) {
        storeCachedUserProfile(uid, userDoc.data() || {}, fallbackRole);
      }
    })
    .catch(() => {})
    .finally(() => {
      userProfileRefreshInFlight.delete(uid);
    });
}

/**
 * Best-effort non-blocking cache warm-up during /api/health?warmup=1
 */
function warmUserAuthFromHeader(authHeader) {
  if (!initialized || !auth || !authHeader || !authHeader.startsWith('Bearer ')) return;
  const token = authHeader.split('Bearer ')[1]?.trim();
  if (!token || token === 'DEV_MOCK_TOKEN') return;

  auth.verifyIdToken(token)
    .then((decodedToken) => {
      const uid = decodedToken?.uid;
      if (!uid) return;
      const existing = userAuthCache.get(uid);
      if (!existing || existing.expiresAt <= Date.now()) {
        refreshUserProfileInBackground(uid, (decodedToken.role || 'MEMBER').toUpperCase());
      }
    })
    .catch(() => {});
}

/**
 * Middleware to verify Firebase ID Token in Authorization header
 * and load user's Firestore profile and role.
 */
async function verifyToken(req, res, next) {
  try {
    const authHeader = req.headers.authorization;
    if (!authHeader || !authHeader.startsWith('Bearer ')) {
      return errorResponse(res, 'Unauthorized: Missing or invalid authorization header', 401);
    }

    const token = authHeader.split('Bearer ')[1].trim();
    if (!token) {
      return errorResponse(res, 'Unauthorized: Empty bearer token provided', 401);
    }

    // Development mock token check if Firebase Admin is not fully authenticated
    if (process.env.NODE_ENV === 'development' && token === 'DEV_MOCK_TOKEN') {
      logger.info('[AUTH MIDDLEWARE] Development mock token accepted');
      req.user = {
        uid: 'dev_user_123',
        email: 'admin@sinzore.org',
        role: 'ADMIN',
        fullName: 'Dev Admin',
        status: 'ACTIVE',
      };
      return next();
    }

    if (!initialized || !auth) {
      if (process.env.NODE_ENV === 'development') {
        // Development fallback if Firebase Admin SDK is unconfigured
        logger.warn('[AUTH MIDDLEWARE] Firebase Admin SDK uninitialized. Accepting request in dev mode.');
        req.user = {
          uid: 'dev_user_123',
          email: 'dev@sinzore.org',
          role: 'ADMIN',
          fullName: 'Dev User',
          status: 'ACTIVE',
        };
        return next();
      }
      logger.error('[AUTH MIDDLEWARE] Firebase Admin SDK uninitialized outside development mode');
      return errorResponse(res, 'Service Unavailable: Authentication service not configured', 503);
    }

    // 1. Verify Firebase ID Token
    let decodedToken;
    try {
      decodedToken = await auth.verifyIdToken(token);
    } catch (tokenError) {
      logger.error(`[AUTH MIDDLEWARE] Token verification failed: ${tokenError.message}`);
      return errorResponse(res, 'Unauthorized: Invalid or expired authentication token', 401);
    }

    const uid = decodedToken.uid;
    const email = decodedToken.email || '';

    // 2. Load User Profile metadata from cache or Firestore (`users` collection)
    let userRole = (decodedToken.role || 'MEMBER').toUpperCase();
    let userProfile = null;
    const now = Date.now();
    const cachedEntry = userAuthCache.get(uid);

    if (cachedEntry && cachedEntry.expiresAt > now) {
      userProfile = cachedEntry.profile;
      if (isBlockedProfile(userProfile)) {
        logger.warn(`[AUTH MIDDLEWARE] Access blocked for removed/disabled user: ${uid}`);
        return errorResponse(res, 'Forbidden: User account has been removed or disabled', 403);
      }
      if (userProfile?.role) {
        userRole = userProfile.role.toUpperCase();
      }
    } else if (
      cachedEntry &&
      cachedEntry.staleUntil > now &&
      !isBlockedProfile(cachedEntry.profile)
    ) {
      // Stale-while-revalidate: serve immediately without blocking STK Push, refresh in background
      userProfile = cachedEntry.profile;
      if (userProfile?.role) {
        userRole = userProfile.role.toUpperCase();
      }
      refreshUserProfileInBackground(uid, userRole);
    } else if (db) {
      try {
        const userDoc = await db.collection('users').doc(uid).get();
        if (userDoc.exists) {
          userProfile = userDoc.data();
          storeCachedUserProfile(uid, userProfile, userRole);

          // Reject users whose account is removed or disabled
          if (isBlockedProfile(userProfile)) {
            logger.warn(`[AUTH MIDDLEWARE] Access blocked for removed/disabled user: ${uid}`);
            return errorResponse(res, 'Forbidden: User account has been removed or disabled', 403);
          }

          if (userProfile.role) {
            userRole = userProfile.role.toUpperCase();
          }
        } else {
          logger.warn(`[AUTH MIDDLEWARE] Firestore profile missing for user: ${uid}`);
        }
      } catch (dbError) {
        logger.warn(`[AUTH MIDDLEWARE] Could not read user profile from Firestore: ${dbError.message}`);
      }
    }

    // 3. Attach verified user info to request object
    req.user = {
      uid,
      email,
      role: userRole,
      fullName: userProfile?.fullName || decodedToken.name || email.split('@')[0] || 'Member',
      phoneNumber: userProfile?.phoneNumber || decodedToken.phone_number || '',
      profile: userProfile,
      decodedToken,
    };

    return next();
  } catch (error) {
    logger.error(`[AUTH MIDDLEWARE] Unexpected authentication error: ${error.message}`);
    return errorResponse(res, 'Unauthorized: Authentication processing error', 401);
  }
}

/**
 * Middleware to enforce role-based access control (e.g. MEMBER, TREASURER, ADMIN)
 */
function requireRole(allowedRoles = []) {
  return async (req, res, next) => {
    if (!req.user) {
      return errorResponse(res, 'Unauthorized: User authentication required', 401);
    }

    if (initialized && db && req.user.uid && req.user.uid !== 'dev_user_123') {
      try {
        const freshDoc = await db.collection('users').doc(req.user.uid).get();
        if (freshDoc.exists) {
          const freshProfile = freshDoc.data() || {};
          storeCachedUserProfile(req.user.uid, freshProfile, req.user.role || 'MEMBER');
          if (isBlockedProfile(freshProfile)) {
            logger.warn(`[AUTH MIDDLEWARE] Access blocked for removed/disabled user: ${req.user.uid}`);
            return errorResponse(res, 'Forbidden: User account has been removed or disabled', 403);
          }
          if (freshProfile.role) {
            req.user.role = String(freshProfile.role).trim().toUpperCase();
            req.user.profile = freshProfile;
          }
        }
      } catch (dbError) {
        logger.warn(`[AUTH MIDDLEWARE] Role refresh check failed for ${req.user.uid}: ${dbError.message}`);
      }
    }

    const roles = Array.isArray(allowedRoles)
      ? allowedRoles.map(r => String(r).toUpperCase())
      : [String(allowedRoles).toUpperCase()];

    const userRole = String(req.user.role || 'MEMBER').toUpperCase();

    // ADMIN always bypasses role checks
    if (roles.includes('*') || roles.includes(userRole) || userRole === 'ADMIN') {
      return next();
    }

    logger.warn(`[AUTH MIDDLEWARE] Access denied for user ${req.user.uid} (${userRole}). Required: ${roles.join(', ')}`);
    return errorResponse(res, `Forbidden: Insufficient permissions. Required role: ${roles.join(' or ')}`, 403);
  };
}

/**
 * Shortcut helper for Admin and Treasurer access
 */
const requireAdmin = requireRole(['ADMIN', 'TREASURER', 'SECRETARY', 'CHAIRMAN']);
const requireStrictAdmin = requireRole(['ADMIN']);

module.exports = {
  verifyToken,
  requireRole,
  requireAdmin,
  requireStrictAdmin,
  clearUserAuthCache,
  warmUserAuthFromHeader,
};
