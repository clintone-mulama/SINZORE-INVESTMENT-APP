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
  let autoIdCounter = 0;

  function getCollection(name) {
    if (!collections.has(name)) {
      collections.set(name, new Map());
    }
    return collections.get(name);
  }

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
        getCollection(collName).delete(id);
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
              const docs = [];
              for (const [id, data] of getCollection(name).entries()) {
                if (docs.length >= n) break;
                docs.push({ id, exists: true, ref: makeDocRef(name, id), data: () => structuredClone(data) });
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
              const docs = [];
              for (const [id, data] of getCollection(name).entries()) {
                const match = filters.every((f) => {
                  if (f.op === '==') return data[f.field] === f.value;
                  if (f.op === 'in') return Array.isArray(f.value) && f.value.includes(data[f.field]);
                  return false;
                });
                if (match) {
                  docs.push({ id, exists: true, ref: makeDocRef(name, id), data: () => structuredClone(data) });
                }
              }
              return { empty: docs.length === 0, size: docs.length, docs };
            },
          };
          return queryObj;
        },
        async get() {
          const docs = [];
          for (const [id, data] of getCollection(name).entries()) {
            docs.push({ id, exists: true, ref: makeDocRef(name, id), data: () => structuredClone(data) });
          }
          return { empty: docs.length === 0, size: docs.length, docs };
        },
      };
    },
    async runTransaction(fn) {
      let hasWritten = false;
      const pendingOps = [];
      const tx = {
        async get(target) {
          if (hasWritten) {
            throw new Error('Transactions require reads before writes');
          }
          return target.get();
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

function setupRoleGovernanceContext() {
  Object.assign(process.env, TEST_ENV);

  const backendRoot = path.resolve(__dirname, '..');
  for (const key of Object.keys(require.cache)) {
    if (key.startsWith(backendRoot)) {
      delete require.cache[key];
    }
  }

  const mockDb = createInMemoryFirestore();
  const customClaimsLog = new Map();

  const mockAuth = {
    async verifyIdToken(token) {
      const parts = String(token || '').split(':');
      if (parts[0] !== 'token' || !parts[1]) {
        throw new Error('Invalid test token');
      }
      return { uid: parts[1], email: parts[2] || `${parts[1]}@sinzore.org` };
    },
    async setCustomUserClaims(uid, claims) {
      customClaimsLog.set(uid, claims);
    },
  };

  const originalLoad = Module._load;
  const originalResolveFilename = Module._resolveFilename;
  Module._resolveFilename = function patchedResolve(request) {
    if (request === 'dotenv' || request === 'axios') return request;
    return originalResolveFilename.apply(this, arguments);
  };
  Module._load = function patchedLoad(request) {
    if (request === 'dotenv') return { config: () => ({ parsed: {} }) };
    if (request === 'axios') return { get: async () => ({ data: {} }), post: async () => ({ data: {} }) };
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
    const authController = require('../src/controllers/auth.controller');
    return {
      mockDb,
      customClaimsLog,
      authMiddleware,
      authController,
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

async function seedUsers(mockDb) {
  await mockDb.collection('users').doc('admin_1').set({ uid: 'admin_1', fullName: 'Admin One', role: 'Admin', status: 'Active', isDeleted: false });
  await mockDb.collection('users').doc('member_1').set({ uid: 'member_1', fullName: 'Member One', role: 'Member', status: 'Active', isDeleted: false });
  await mockDb.collection('users').doc('member_2').set({ uid: 'member_2', fullName: 'Member Two', role: 'Member', status: 'Active', isDeleted: false });
  await mockDb.collection('users').doc('member_3').set({ uid: 'member_3', fullName: 'Member Three', role: 'Member', status: 'Active', isDeleted: false });
  await mockDb.collection('config').doc('role_governance').set({
    adminUids: ['admin_1'],
    treasurerUid: '',
    pendingTransferId: '',
  });
}

test('Admin rules: non-admin blocked, max 2 admins enforced, self-step-down requires 2nd admin & blocks Treasurer self-assign', async () => {
  const ctx = setupRoleGovernanceContext();
  try {
    await seedUsers(ctx.mockDb);

    // 1. Member cannot call /api/auth/role -> 403
    const resMemberForbidden = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, body: { targetUid: 'member_2', role: 'Admin' } },
      resMemberForbidden
    );
    assert.equal(resMemberForbidden.out.statusCode, 403);

    // 2. Sole Admin cannot step down to Member -> 400 "Assign a second admin before stepping down."
    const resStepDownBlocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'admin_1', role: 'Member' } },
      resStepDownBlocked
    );
    assert.equal(resStepDownBlocked.out.statusCode, 400);
    assert.equal(resStepDownBlocked.out.body.message, 'Assign a second admin before stepping down.');

    // 3. Admin cannot self-assign Treasurer -> 400
    const resSelfTreasurerBlocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'admin_1', role: 'Treasurer' } },
      resSelfTreasurerBlocked
    );
    assert.equal(resSelfTreasurerBlocked.out.statusCode, 400);
    assert.equal(resSelfTreasurerBlocked.out.body.message, 'Admins can only change their own role to Member.');

    // 4. Promote member_1 to 2nd Admin -> 200
    const resPromote2 = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_1', role: 'Admin' } },
      resPromote2
    );
    assert.equal(resPromote2.out.statusCode, 200);
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Admin');

    // 5. Promote member_2 to 3rd Admin -> 400 "Maximum of 2 admins allowed."
    const resPromote3Blocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_2', role: 'Admin' } },
      resPromote3Blocked
    );
    assert.equal(resPromote3Blocked.out.statusCode, 400);
    assert.equal(resPromote3Blocked.out.body.message, 'Maximum of 2 admins allowed.');
    assert.equal((await ctx.mockDb.collection('users').doc('member_2').get()).data().role, 'Member');

    // 6. Now with 2 active Admins, admin_1 steps down to Member -> 200 and loses Admin access immediately
    const resStepDownOk = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'admin_1', role: 'Member' } },
      resStepDownOk
    );
    assert.equal(resStepDownOk.out.statusCode, 200);
    assert.equal((await ctx.mockDb.collection('users').doc('admin_1').get()).data().role, 'Member');

    // 7. Former admin_1 CANNOT promote themselves back or call Admin endpoints -> 403
    const resFormerAdminDenied = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'admin_1', role: 'Admin' } },
      resFormerAdminDenied
    );
    assert.equal(resFormerAdminDenied.out.statusCode, 403);
  } finally {
    ctx.restore();
  }
});

test('Treasurer rules: Case A immediate when 0 treasurers, Case B pending transfer + duplicate guard + sitting Treasurer Reject & Accept atomic handoff', async () => {
  const ctx = setupRoleGovernanceContext();
  try {
    await seedUsers(ctx.mockDb);

    // Case A: 0 active treasurers -> member_1 immediately becomes Treasurer
    const resCaseA = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_1', role: 'Treasurer' } },
      resCaseA
    );
    assert.equal(resCaseA.out.statusCode, 200);
    assert.equal(resCaseA.out.body.data.immediate, true);
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Treasurer');

    // Case B: 1 active treasurer (member_1) -> appointing member_2 creates PENDING transfer, roles do NOT change yet
    const resCaseB = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_2', role: 'Treasurer' } },
      resCaseB
    );
    assert.equal(resCaseB.out.statusCode, 200);
    assert.equal(resCaseB.out.body.data.immediate, false);
    assert.equal(resCaseB.out.body.data.transferCreated, true);
    const transferId = resCaseB.out.body.data.transferId;
    assert.ok(transferId);

    // Roles remain unchanged while pending
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Treasurer');
    assert.equal((await ctx.mockDb.collection('users').doc('member_2').get()).data().role, 'Member');

    // Conflicting duplicate pending transfer blocked -> 409
    const resDupBlocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_3', role: 'Treasurer' } },
      resDupBlocked
    );
    assert.equal(resDupBlocked.out.statusCode, 409);
    assert.equal(resDupBlocked.out.body.message, 'A Treasurer transfer request is already pending.');

    // Regular Member or Admin CANNOT spoof Accept/Reject -> 403
    const resSpoofMember = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToTreasurerTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:member_2:m2@sinzore.org' }, body: { transferId, action: 'ACCEPT' } },
      resSpoofMember
    );
    assert.equal(resSpoofMember.out.statusCode, 403);

    const resSpoofAdmin = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToTreasurerTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { transferId, action: 'ACCEPT' } },
      resSpoofAdmin
    );
    assert.equal(resSpoofAdmin.out.statusCode, 403);

    // Sitting Treasurer REJECTS -> transfer REJECTED, roles unchanged, Admin can re-appoint afterward
    const resReject = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToTreasurerTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, body: { transferId, action: 'REJECT' } },
      resReject
    );
    assert.equal(resReject.out.statusCode, 200);
    assert.equal(resReject.out.body.data.status, 'REJECTED');
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Treasurer');
    assert.equal((await ctx.mockDb.collection('users').doc('member_2').get()).data().role, 'Member');
    assert.equal((await ctx.mockDb.collection('treasurer_transfers').doc(transferId).get()).data().status, 'REJECTED');

    // Admin creates a new pending transfer for member_3 -> allowed after rejection
    const resCaseB2 = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_3', role: 'Treasurer' } },
      resCaseB2
    );
    assert.equal(resCaseB2.out.statusCode, 200);
    const transferId2 = resCaseB2.out.body.data.transferId;

    // Sitting Treasurer ACCEPTS -> atomic swap + Treasury Activity + notification
    const resAccept = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToTreasurerTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, body: { transferId: transferId2, action: 'ACCEPT' } },
      resAccept
    );
    assert.equal(resAccept.out.statusCode, 200);
    assert.equal(resAccept.out.body.data.status, 'ACCEPTED');
    assert.equal((await ctx.mockDb.collection('users').doc('member_3').get()).data().role, 'Treasurer');
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Member');
    assert.equal((await ctx.mockDb.collection('treasurer_transfers').doc(transferId2).get()).data().status, 'ACCEPTED');

    const gov = (await ctx.mockDb.collection('config').doc('role_governance').get()).data();
    assert.equal(gov.treasurerUid, 'member_3');
    assert.equal(gov.pendingTransferId, '');

    const activities = Array.from(ctx.mockDb._dump('activities').values());
    assert.ok(activities.some((a) => a.activityType === 'Treasurer Handoff' && a.isTreasuryAction === true));
    assert.ok(activities.some((a) => a.activityType === 'Treasurer Transfer Rejected' && a.isTreasuryAction === true));
  } finally {
    ctx.restore();
  }
});
