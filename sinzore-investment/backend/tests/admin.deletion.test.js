const test = require('node:test');
const assert = require('node:assert/strict');
const Module = require('node:module');
const path = require('node:path');

const DELETE_SENTINEL = Symbol('FieldValue.delete');

function applyPatchWithSentinels(target, patch) {
  const next = { ...target };
  for (const [k, v] of Object.entries(patch || {})) {
    if (v === DELETE_SENTINEL) {
      delete next[k];
    } else {
      next[k] = structuredClone(v);
    }
  }
  return next;
}

function createInMemoryFirestore() {
  const collections = new Map();

  function getCollection(name) {
    if (!collections.has(name)) {
      collections.set(name, new Map());
    }
    return collections.get(name);
  }

  let autoIdCounter = 0;

  function makeDocRef(collName, docId) {
    const id = docId || `AUTO_${++autoIdCounter}`;
    return {
      id,
      _collName: collName,
      path: `${collName}/${id}`,
      async get() {
        const store = getCollection(collName);
        const exists = store.has(id);
        const data = exists ? structuredClone(store.get(id)) : undefined;
        return {
          id,
          exists,
          ref: this,
          data: () => (data ? structuredClone(data) : undefined),
        };
      },
      async set(val, opts = {}) {
        const store = getCollection(collName);
        if (opts.merge && store.has(id)) {
          store.set(id, applyPatchWithSentinels(store.get(id), val));
        } else {
          store.set(id, applyPatchWithSentinels({}, val));
        }
      },
      async update(val) {
        const store = getCollection(collName);
        if (!store.has(id)) {
          throw new Error(`Document ${collName}/${id} does not exist`);
        }
        store.set(id, applyPatchWithSentinels(store.get(id), val));
      },
      async delete() {
        const store = getCollection(collName);
        store.delete(id);
      },
    };
  }

  const db = {
    collection(name) {
      return {
        doc(id) {
          return makeDocRef(name, id);
        },
        async add(data) {
          const ref = makeDocRef(name);
          await ref.set(data);
          return ref;
        },
        limit(n) {
          return {
            async get() {
              const store = getCollection(name);
              const docs = [];
              for (const [id, data] of store.entries()) {
                if (docs.length >= n) break;
                docs.push({
                  id,
                  exists: true,
                  ref: makeDocRef(name, id),
                  data: () => structuredClone(data),
                });
              }
              return { empty: docs.length === 0, size: docs.length, docs };
            },
          };
        },
        where(field, op, value) {
          const filters = [{ field, op, value }];
          const queryObj = {
            where(f2, o2, v2) {
              filters.push({ field: f2, op: o2, value: v2 });
              return queryObj;
            },
            limit(n) {
              return {
                async get() {
                  const res = await queryObj.get();
                  const sliced = res.docs.slice(0, n);
                  return { empty: sliced.length === 0, size: sliced.length, docs: sliced };
                },
              };
            },
            async get() {
              const store = getCollection(name);
              const docs = [];
              for (const [id, data] of store.entries()) {
                const match = filters.every((f) => {
                  if (f.op === '==') return data[f.field] === f.value;
                  if (f.op === 'in') return Array.isArray(f.value) && f.value.includes(data[f.field]);
                  return false;
                });
                if (match) {
                  docs.push({
                    id,
                    exists: true,
                    ref: makeDocRef(name, id),
                    data: () => structuredClone(data),
                  });
                }
              }
              return { empty: docs.length === 0, size: docs.length, docs };
            },
          };
          return queryObj;
        },
        async get() {
          const store = getCollection(name);
          const docs = [];
          for (const [id, data] of store.entries()) {
            docs.push({
              id,
              exists: true,
              ref: makeDocRef(name, id),
              data: () => structuredClone(data),
            });
          }
          return { empty: docs.length === 0, size: docs.length, docs };
        },
      };
    },
    batch() {
      const ops = [];
      return {
        set(docRef, data, opts = {}) {
          ops.push(() => docRef.set(data, opts));
        },
        update(docRef, data) {
          ops.push(() => docRef.update(data));
        },
        delete(docRef) {
          ops.push(() => docRef.delete());
        },
        async commit() {
          for (const op of ops) {
            await op();
          }
        },
      };
    },
    async runTransaction(fn) {
      let hasWritten = false;
      const pendingOps = [];
      const tx = {
        async get(docRef) {
          if (hasWritten) {
            throw new Error('Transactions require reads before writes');
          }
          return docRef.get();
        },
        set(docRef, data, opts = {}) {
          hasWritten = true;
          pendingOps.push(() => docRef.set(data, opts));
        },
        update(docRef, data) {
          hasWritten = true;
          pendingOps.push(() => docRef.update(data));
        },
      };
      const result = await fn(tx);
      for (const op of pendingOps) {
        await op();
      }
      return result;
    },
    _dump(collName) {
      return getCollection(collName);
    },
  };

  return db;
}

function makeRes() {
  const out = { statusCode: 200, body: null };
  return {
    out,
    status(code) {
      out.statusCode = code;
      return this;
    },
    json(payload) {
      out.body = payload;
      return this;
    },
  };
}

async function runMiddlewareChain(middlewares, req, res) {
  let idx = 0;
  async function dispatch() {
    const mw = middlewares[idx++];
    if (!mw) return;
    let nextPromise = null;
    await mw(req, res, (err) => {
      nextPromise = err ? Promise.reject(err) : dispatch();
      return nextPromise;
    });
    if (nextPromise) {
      await nextPromise;
    }
  }
  await dispatch();
}

const TEST_ENV = {
  NODE_ENV: 'production',
  MP_ENVIRONMENT: 'production',
  MP_DEV_MODE: 'false',
  MP_SHORTCODE: '4243179',
  MP_PARTY_B: '3497247',
  MP_TRANSACTION_TYPE: 'CustomerBuyGoodsOnline',
  MP_CONSUMER_KEY: 'test_prod_consumer_key_only',
  MP_CONSUMER_SECRET: 'test_prod_consumer_secret_only',
  MP_PASSKEY: 'test_prod_passkey_only',
  MP_CALLBACK_URL: 'https://sinzore-backend-v2.onrender.com/api/mpesa/callback',
  FIREBASE_CLIENT_EMAIL: 'test@example.iam.gserviceaccount.com',
  FIREBASE_PRIVATE_KEY: 'test_key',
};

function setupAdminDeletionTestContext() {
  Object.assign(process.env, TEST_ENV);

  const backendRoot = path.resolve(__dirname, '..');
  for (const key of Object.keys(require.cache)) {
    if (key.startsWith(backendRoot)) {
      delete require.cache[key];
    }
  }

  const mockDb = createInMemoryFirestore();
  const authUsers = new Map();

  const mockAuth = {
    async verifyIdToken(token) {
      // Token format in tests: "token:<uid>:<email>"
      const parts = String(token || '').split(':');
      if (parts[0] !== 'token' || !parts[1]) {
        throw new Error('Invalid test token');
      }
      return { uid: parts[1], email: parts[2] || `${parts[1]}@sinzore.org` };
    },
    async deleteUser(uid) {
      if (!authUsers.has(uid)) {
        const err = new Error('User not found');
        err.code = 'auth/user-not-found';
        throw err;
      }
      authUsers.delete(uid);
    },
    async deleteUsers(uids) {
      let successCount = 0;
      for (const uid of uids) {
        if (authUsers.delete(uid)) successCount += 1;
      }
      return { successCount, failureCount: 0, errors: [] };
    },
    async listUsers(maxResults = 1000) {
      return {
        users: Array.from(authUsers.values()).slice(0, maxResults),
        pageToken: undefined,
      };
    },
  };

  const originalLoad = Module._load;
  const originalResolveFilename = Module._resolveFilename;
  Module._resolveFilename = function patchedResolve(request, parent, isMain, options) {
    if (request === 'dotenv' || request === 'axios') return request;
    return originalResolveFilename.apply(this, arguments);
  };
  Module._load = function patchedLoad(request, parent, isMain) {
    if (request === 'dotenv') {
      return { config: () => ({ parsed: {} }) };
    }
    if (request === 'axios') {
      return { get: async () => ({ data: {} }), post: async () => ({ data: {} }) };
    }
    if (request === '../firebase/admin' || request.endsWith('/firebase/admin')) {
      return {
        db: mockDb,
        auth: mockAuth,
        initialized: true,
        FieldValue: { delete: () => DELETE_SENTINEL },
        Timestamp: { now: () => ({ _seconds: Math.floor(Date.now() / 1000) }) },
      };
    }
    return originalLoad.apply(this, arguments);
  };

  try {
    const authMiddleware = require('../src/middleware/auth');
    const notificationsController = require('../src/controllers/notifications.controller');
    const authController = require('../src/controllers/auth.controller');
    const adminController = require('../src/controllers/admin.controller');
    const jobsService = require('../src/services/jobs.service');
    return {
      mockDb,
      authUsers,
      authMiddleware,
      notificationsController,
      authController,
      adminController,
      jobsService,
      restore() {
        Module._load = originalLoad;
        Module._resolveFilename = originalResolveFilename;
      },
    };
  } catch (err) {
    Module._load = originalLoad;
    Module._resolveFilename = originalResolveFilename;
    throw err;
  }
}

test('Notifications: system-generated notifications are immutable; only Admin announcements can be edited or deleted', async () => {
  const ctx = setupAdminDeletionTestContext();
  try {
    await ctx.mockDb.collection('users').doc('admin_1').set({ uid: 'admin_1', fullName: 'Admin One', role: 'Admin', status: 'Active' });
    await ctx.mockDb.collection('users').doc('treasurer_1').set({ uid: 'treasurer_1', fullName: 'Treasurer One', role: 'Treasurer', status: 'Active' });
    await ctx.mockDb.collection('users').doc('member_1').set({ uid: 'member_1', fullName: 'Member One', role: 'Member', status: 'Active' });

    await ctx.mockDb.collection('notifications').doc('NOTIF_SYS').set({
      notificationId: 'NOTIF_SYS',
      recipientId: 'member_1',
      title: 'Personal Alert',
      message: 'Your loan was reviewed',
      type: 'LOAN_APPROVED',
    });
    await ctx.mockDb.collection('notifications').doc('NOTIF_BCAST').set({
      notificationId: 'NOTIF_BCAST',
      recipientId: 'ALL_MEMBERS',
      title: 'Initial Notice',
      message: 'Meeting at 4pm',
      type: 'announcement',
    });

    // 1. Even Admin CANNOT edit a system-generated notification -> 403
    const resSysEdit = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.updateNotification(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        params: { id: 'NOTIF_SYS' },
        body: { title: 'Tampered', message: 'Should fail' },
      },
      resSysEdit
    );
    assert.equal(resSysEdit.out.statusCode, 403);
    assert.equal((await ctx.mockDb.collection('notifications').doc('NOTIF_SYS').get()).data().title, 'Personal Alert');

    // 2. Even Admin or owner CANNOT delete a system-generated notification -> 403
    const resAdminSysDelete = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.deleteNotification(req, res, next),
      ],
      { headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' }, params: { id: 'NOTIF_SYS' } },
      resAdminSysDelete
    );
    assert.equal(resAdminSysDelete.out.statusCode, 403);
    assert.equal((await ctx.mockDb.collection('notifications').doc('NOTIF_SYS').get()).exists, true);

    const resOwnerSysDelete = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.deleteNotification(req, res, next),
      ],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, params: { id: 'NOTIF_SYS' } },
      resOwnerSysDelete
    );
    assert.equal(resOwnerSysDelete.out.statusCode, 403);
    assert.equal((await ctx.mockDb.collection('notifications').doc('NOTIF_SYS').get()).exists, true);

    // 3. Member & Treasurer cannot update or delete announcements -> 403
    const resMemberEdit = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.updateNotification(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' },
        params: { id: 'NOTIF_BCAST' },
        body: { title: 'Hacked', message: 'No' },
      },
      resMemberEdit
    );
    assert.equal(resMemberEdit.out.statusCode, 403);

    const resTreasDelete = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.deleteNotification(req, res, next),
      ],
      { headers: { authorization: 'Bearer token:treasurer_1:treas@sinzore.org' }, params: { id: 'NOTIF_BCAST' } },
      resTreasDelete
    );
    assert.equal(resTreasDelete.out.statusCode, 403);

    // 4. Admin can update broadcast announcement -> Firestore doc reflects edit fields
    const resAdminEdit = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.updateNotification(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        params: { id: 'NOTIF_BCAST' },
        body: { title: 'Updated Notice', message: 'Meeting moved to 5pm' },
      },
      resAdminEdit
    );
    assert.equal(resAdminEdit.out.statusCode, 200);
    const updatedBcast = (await ctx.mockDb.collection('notifications').doc('NOTIF_BCAST').get()).data();
    assert.equal(updatedBcast.title, 'Updated Notice');
    assert.equal(updatedBcast.message, 'Meeting moved to 5pm');
    assert.equal(updatedBcast.edited, true);

    // 5. Admin deletes announcement -> permanently removed, while system notification remains
    const resAdminDelete = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.deleteNotification(req, res, next),
      ],
      { headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' }, params: { id: 'NOTIF_BCAST' } },
      resAdminDelete
    );
    assert.equal(resAdminDelete.out.statusCode, 200);
    assert.equal((await ctx.mockDb.collection('notifications').doc('NOTIF_BCAST').get()).exists, false);
    assert.equal((await ctx.mockDb.collection('notifications').doc('NOTIF_SYS').get()).exists, true);
  } finally {
    ctx.restore();
  }
});

test('Dev role switcher: requireStrictAdmin sees immediate Firestore role change even when auth cache is warm', async () => {
  const ctx = setupAdminDeletionTestContext();
  try {
    await ctx.mockDb.collection('users').doc('dev_user').set({
      uid: 'dev_user',
      fullName: 'Dev Tester',
      role: 'Member',
      status: 'Active',
    });
    await ctx.mockDb.collection('notifications').doc('ANN_1').set({
      notificationId: 'ANN_1',
      title: 'Test Notice',
      message: 'Body',
      type: 'announcement',
    });

    // Warm auth cache while role is Member
    const resWarm = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken],
      { headers: { authorization: 'Bearer token:dev_user:dev@sinzore.org' } },
      resWarm
    );
    assert.equal(resWarm.out.statusCode, 200);

    // Switch role in Firestore directly (simulating DevelopmentRoleSwitcherDialog)
    await ctx.mockDb.collection('users').doc('dev_user').update({ role: 'Admin' });

    // Strict admin endpoint immediately sees the updated Admin role
    const resEdit = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.updateNotification(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:dev_user:dev@sinzore.org' },
        params: { id: 'ANN_1' },
        body: { title: 'Updated by Dev', message: 'Works immediately' },
      },
      resEdit
    );
    assert.equal(resEdit.out.statusCode, 200);

    // Switch back to Member in Firestore -> immediately denied (403)
    await ctx.mockDb.collection('users').doc('dev_user').update({ role: 'Member' });
    const resDenied = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.notificationsController.deleteNotification(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:dev_user:dev@sinzore.org' },
        params: { id: 'ANN_1' },
      },
      resDenied
    );
    assert.equal(resDenied.out.statusCode, 403);
  } finally {
    ctx.restore();
  }
});

test('User removal: strict Admin only, deletes Auth user, wipes PII, retains fullName + isDeleted, updates member count, blocks immediate re-use', async () => {
  const ctx = setupAdminDeletionTestContext();
  try {
    ctx.authUsers.set('admin_1', { uid: 'admin_1', email: 'admin@sinzore.org' });
    ctx.authUsers.set('treasurer_1', { uid: 'treasurer_1', email: 'treas@sinzore.org' });
    ctx.authUsers.set('member_rem', { uid: 'member_rem', email: 'former@sinzore.org' });

    await ctx.mockDb.collection('users').doc('admin_1').set({ uid: 'admin_1', fullName: 'Admin One', role: 'Admin', status: 'Active' });
    await ctx.mockDb.collection('users').doc('treasurer_1').set({ uid: 'treasurer_1', fullName: 'Treasurer One', role: 'Treasurer', status: 'Active' });
    await ctx.mockDb.collection('users').doc('member_rem').set({
      uid: 'member_rem',
      fullName: 'Alice Wambui',
      email: 'former@sinzore.org',
      phone: '254712345678',
      phoneNumber: '254712345678',
      idNumber: '12345678',
      fcmToken: 'fcm_tok_123',
      role: 'Member',
      status: 'Active',
      isDeleted: false,
    });
    await ctx.mockDb.collection('member_profiles').doc('member_rem').set({
      memberName: 'Alice Wambui',
      fullName: 'Alice Wambui',
      email: 'former@sinzore.org',
      phoneNumber: '254712345678',
      idNumber: '12345678',
    });

    // Warm auth cache for member_rem before deletion to verify cache invalidation
    const resWarm = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken],
      { headers: { authorization: 'Bearer token:member_rem:former@sinzore.org' } },
      resWarm
    );
    assert.equal(resWarm.out.statusCode, 200);

    // 1. Treasurer is NOT allowed to remove users (strict Admin only) -> 403
    const resTreasDeny = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.authController.removeUser(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:treasurer_1:treas@sinzore.org' },
        body: { targetUid: 'member_rem' },
      },
      resTreasDeny
    );
    assert.equal(resTreasDeny.out.statusCode, 403);
    assert.equal(ctx.authUsers.has('member_rem'), true);

    // 2. Admin removes member_rem -> 200
    const resAdminRemove = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.authController.removeUser(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        body: { targetUid: 'member_rem' },
      },
      resAdminRemove
    );
    assert.equal(resAdminRemove.out.statusCode, 200);
    assert.equal(resAdminRemove.out.body.data.authDeleted, true);
    assert.equal(resAdminRemove.out.body.data.activeMembersCount, 2);

    // Firebase Auth user is gone
    assert.equal(ctx.authUsers.has('member_rem'), false);

    // Firestore PII fields are completely deleted while fullName + isDeleted remain
    const remUserDoc = (await ctx.mockDb.collection('users').doc('member_rem').get()).data();
    assert.equal(remUserDoc.fullName, 'Alice Wambui');
    assert.equal(remUserDoc.isDeleted, true);
    assert.equal(remUserDoc.status, 'REMOVED');
    assert.equal('email' in remUserDoc, false);
    assert.equal('phone' in remUserDoc, false);
    assert.equal('phoneNumber' in remUserDoc, false);
    assert.equal('idNumber' in remUserDoc, false);
    assert.equal('fcmToken' in remUserDoc, false);

    const remProfileDoc = (await ctx.mockDb.collection('member_profiles').doc('member_rem').get()).data();
    assert.equal(remProfileDoc.fullName, 'Alice Wambui');
    assert.equal(remProfileDoc.isDeleted, true);
    assert.equal(remProfileDoc.status, 'REMOVED');
    assert.equal('email' in remProfileDoc, false);
    assert.equal('phoneNumber' in remProfileDoc, false);
    assert.equal('idNumber' in remProfileDoc, false);

    // config/global & summary/statistics updated excluding removed user
    const cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.registeredMembers, 2);
    assert.equal(sum.totalMembers, 2);

    // Background statistics reconciliation job also excludes removed user
    await ctx.jobsService.verifyStatisticsJob();
    const sumAfterJob = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(sumAfterJob.totalMembers, 2);

    // Stale token for member_rem is blocked immediately with 403
    const resBlocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken],
      { headers: { authorization: 'Bearer token:member_rem:former@sinzore.org' } },
      resBlocked
    );
    assert.equal(resBlocked.out.statusCode, 403);
  } finally {
    ctx.restore();
  }
});

test('Full app data wipe: strict Admin + confirmation required, chunks >500 docs, wipes non-admin Auth users, resets to 0.00, manages admin_lock', async () => {
  const ctx = setupAdminDeletionTestContext();
  const prevEnableDevTools = process.env.ENABLE_DEV_TOOLS;
  try {
    delete process.env.ENABLE_DEV_TOOLS;
    ctx.authUsers.set('admin_1', { uid: 'admin_1', email: 'admin@sinzore.org' });
    ctx.authUsers.set('treasurer_1', { uid: 'treasurer_1', email: 'treas@sinzore.org' });
    ctx.authUsers.set('member_1', { uid: 'member_1', email: 'm1@sinzore.org' });

    await ctx.mockDb.collection('users').doc('admin_1').set({
      uid: 'admin_1',
      fullName: 'Chief Admin',
      email: 'admin@sinzore.org',
      phoneNumber: '254700000001',
      role: 'Admin',
      status: 'Active',
    });
    await ctx.mockDb.collection('users').doc('treasurer_1').set({
      uid: 'treasurer_1',
      fullName: 'Treasurer One',
      role: 'Treasurer',
      status: 'Active',
    });
    await ctx.mockDb.collection('users').doc('member_1').set({
      uid: 'member_1',
      fullName: 'Member One',
      role: 'Member',
      status: 'Active',
    });
    await ctx.mockDb.collection('config').doc('global').set({
      totalBalance: 95000,
      activeLoans: 12000,
      registeredMembers: 3,
    });

    // Seed 520 ledger docs to verify >500 batch chunking (BATCH_LIMIT = 450)
    for (let i = 0; i < 520; i += 1) {
      await ctx.mockDb.collection('ledger').doc(`LD_${i}`).set({
        ledgerId: `LD_${i}`,
        amount: 100,
      });
    }
    assert.equal(ctx.mockDb._dump('ledger').size, 520);

    // 0. Disabled in production when ENABLE_DEV_TOOLS !== 'true' -> 403
    const resProdBlocked = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.adminController.wipeAllData(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        body: { confirmation: 'WIPE' },
      },
      resProdBlocked
    );
    assert.equal(resProdBlocked.out.statusCode, 403);
    assert.equal(resProdBlocked.out.body.error, 'Disabled in production');
    assert.equal(ctx.mockDb._dump('ledger').size, 520);

    process.env.ENABLE_DEV_TOOLS = 'true';

    // 1. Treasurer denied -> 403
    const resTreas = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.adminController.wipeAllData(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:treasurer_1:treas@sinzore.org' },
        body: { confirmation: 'WIPE' },
      },
      resTreas
    );
    assert.equal(resTreas.out.statusCode, 403);
    assert.equal(ctx.mockDb._dump('ledger').size, 520);

    // 2. Admin without "WIPE" confirmation -> 400
    const resBadConfirm = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.adminController.wipeAllData(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        body: { confirmation: 'RESET' },
      },
      resBadConfirm
    );
    assert.equal(resBadConfirm.out.statusCode, 400);
    assert.equal(ctx.mockDb._dump('ledger').size, 520);

    // 3. Admin with confirmation: "WIPE" -> wipes everything >500 docs & non-admin auth users
    const resWipe = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.adminController.wipeAllData(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        body: { confirmation: 'WIPE', preserveCurrentAdmin: true },
      },
      resWipe
    );
    assert.equal(resWipe.out.statusCode, 200);
    assert.equal(resWipe.out.body.data.collectionCounts.ledger, 520);
    assert.equal(resWipe.out.body.data.deletedAuthUsers, 2);

    // Verify collections emptied and counters reset to 0.00
    assert.equal(ctx.mockDb._dump('ledger').size, 0);
    assert.equal(ctx.mockDb._dump('users').size, 1);
    const adminDoc = (await ctx.mockDb.collection('users').doc('admin_1').get()).data();
    assert.equal(adminDoc.fullName, 'Chief Admin');
    assert.equal(adminDoc.role, 'Admin');
    assert.equal(adminDoc.isDeleted, false);
    assert.equal((await ctx.mockDb.collection('config').doc('admin_lock').get()).exists, true);

    assert.equal(ctx.authUsers.has('admin_1'), true);
    assert.equal(ctx.authUsers.has('treasurer_1'), false);
    assert.equal(ctx.authUsers.has('member_1'), false);

    const cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 0);
    assert.equal(cfg.activeLoans, 0);
    assert.equal(cfg.registeredMembers, 1);
    assert.equal(cfg.hasAdmin, true);
    assert.equal(sum.availableTreasuryCash, 0);
    assert.equal(sum.totalMembers, 1);

    // 4. Wipe without preserving admin clears users and admin_lock so next registrant becomes Admin
    const resFullZeroWipe = makeRes();
    await runMiddlewareChain(
      [
        ctx.authMiddleware.verifyToken,
        ctx.authMiddleware.requireStrictAdmin,
        (req, res, next) => ctx.adminController.wipeAllData(req, res, next),
      ],
      {
        headers: { authorization: 'Bearer token:admin_1:admin@sinzore.org' },
        body: { confirmation: 'WIPE', preserveCurrentAdmin: false },
      },
      resFullZeroWipe
    );
    assert.equal(resFullZeroWipe.out.statusCode, 200);
    assert.equal(ctx.mockDb._dump('users').size, 0);
    assert.equal((await ctx.mockDb.collection('config').doc('admin_lock').get()).exists, false);
    const cfgZero = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(cfgZero.hasAdmin, false);
    assert.equal(cfgZero.registeredMembers, 0);
  } finally {
    if (prevEnableDevTools === undefined) {
      delete process.env.ENABLE_DEV_TOOLS;
    } else {
      process.env.ENABLE_DEV_TOOLS = prevEnableDevTools;
    }
    ctx.restore();
  }
});
