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

test('Secretary rules: immediate when 0 secretaries, pending transfer + duplicate guard + sitting Secretary Reject & Accept swap, Admin cannot self-assign Secretary', async () => {
  const ctx = setupRoleGovernanceContext();
  try {
    await seedUsers(ctx.mockDb);

    // Admin cannot self-assign Secretary -> 400
    const resSelfSecretary = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'admin_1', role: 'Secretary' } },
      resSelfSecretary
    );
    assert.equal(resSelfSecretary.out.statusCode, 400);
    assert.equal(resSelfSecretary.out.body.message, 'Admins can only change their own role to Member.');

    // Case A: 0 active secretaries -> member_1 immediately becomes Secretary
    const resCaseA = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_1', role: 'Secretary' } },
      resCaseA
    );
    assert.equal(resCaseA.out.statusCode, 200);
    assert.equal(resCaseA.out.body.data.immediate, true);
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Secretary');

    // Secretary is blocked from strict admin & treasury staff endpoints
    const resSecRoleBlocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, body: { targetUid: 'member_2', role: 'Treasurer' } },
      resSecRoleBlocked
    );
    assert.equal(resSecRoleBlocked.out.statusCode, 403);

    const resSecTreasuryBlocked = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireTreasuryStaff, (req, res) => res.status(200).json({ ok: true })],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' } },
      resSecTreasuryBlocked
    );
    assert.equal(resSecTreasuryBlocked.out.statusCode, 403);

    // Case B: 1 active secretary -> appointing member_2 creates PENDING transfer
    const resCaseB = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_2', role: 'Secretary' } },
      resCaseB
    );
    assert.equal(resCaseB.out.statusCode, 200);
    assert.equal(resCaseB.out.body.data.immediate, false);
    assert.equal(resCaseB.out.body.data.transferCreated, true);
    const transferId = resCaseB.out.body.data.transferId;
    assert.ok(transferId);

    // Duplicate pending Secretary transfer blocked -> 409
    const resDup = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_3', role: 'Secretary' } },
      resDup
    );
    assert.equal(resDup.out.statusCode, 409);
    assert.equal(resDup.out.body.message, 'A Secretary transfer request is already pending.');

    // Admin/Member cannot spoof Accept/Reject -> 403
    const resSpoofAdmin = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToSecretaryTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { transferId, action: 'ACCEPT' } },
      resSpoofAdmin
    );
    assert.equal(resSpoofAdmin.out.statusCode, 403);

    // Sitting Secretary rejects -> roles unchanged
    const resReject = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToSecretaryTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, body: { transferId, action: 'REJECT' } },
      resReject
    );
    assert.equal(resReject.out.statusCode, 200);
    assert.equal(resReject.out.body.data.status, 'REJECTED');
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Secretary');
    assert.equal((await ctx.mockDb.collection('users').doc('member_2').get()).data().role, 'Member');

    // New transfer -> Accept atomic swap
    const resCaseB2 = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireStrictAdmin, (req, res, next) => ctx.authController.updateUserRole(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, body: { targetUid: 'member_3', role: 'Secretary' } },
      resCaseB2
    );
    const transferId2 = resCaseB2.out.body.data.transferId;

    const resAccept = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => ctx.authController.respondToSecretaryTransfer(req, res, next)],
      { headers: { authorization: 'Bearer token:member_1:m1@sinzore.org' }, body: { transferId: transferId2, action: 'ACCEPT' } },
      resAccept
    );
    assert.equal(resAccept.out.statusCode, 200);
    assert.equal(resAccept.out.body.data.status, 'ACCEPTED');
    assert.equal((await ctx.mockDb.collection('users').doc('member_3').get()).data().role, 'Secretary');
    assert.equal((await ctx.mockDb.collection('users').doc('member_1').get()).data().role, 'Member');

    const gov = (await ctx.mockDb.collection('config').doc('role_governance').get()).data();
    assert.equal(gov.secretaryUid, 'member_3');
    assert.equal(gov.pendingSecretaryTransferId, '');

    const activities = Array.from(ctx.mockDb._dump('activities').values());
    assert.ok(activities.some((a) => a.activityType === 'Secretary Handoff' && a.isTreasuryAction === true));
    assert.ok(activities.some((a) => a.activityType === 'Secretary Transfer Rejected' && a.isTreasuryAction === true));
  } finally {
    ctx.restore();
  }
});

test('Secretary announcements: Secretary can only edit/delete own announcements while Admin manages all', async () => {
  const ctx = setupRoleGovernanceContext();
  try {
    await seedUsers(ctx.mockDb);
    await ctx.mockDb.collection('users').doc('sec_1').set({ uid: 'sec_1', fullName: 'Jane Sec', role: 'Secretary', status: 'Active', isDeleted: false });
    await ctx.mockDb.collection('notifications').doc('ann_admin').set({
      id: 'ann_admin',
      title: 'Admin Notice',
      message: 'From admin',
      type: 'announcement',
      createdBy: 'admin_1',
      authorId: 'admin_1',
    });
    await ctx.mockDb.collection('notifications').doc('ann_sec').set({
      id: 'ann_sec',
      title: 'Sec Notice',
      message: 'From secretary',
      type: 'announcement',
      createdBy: 'sec_1',
      authorId: 'sec_1',
    });

    const notificationsController = require('../src/controllers/notifications.controller');

    // Secretary CANNOT delete Admin's announcement
    const resDelAdmin = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireAdminOrSecretary, (req, res, next) => notificationsController.deleteNotification(req, res, next)],
      { headers: { authorization: 'Bearer token:sec_1:sec@sinzore.org' }, params: { id: 'ann_admin' } },
      resDelAdmin
    );
    assert.equal(resDelAdmin.out.statusCode, 403);

    // Secretary CAN edit and delete own announcement
    const resEditOwn = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireAdminOrSecretary, (req, res, next) => notificationsController.updateNotification(req, res, next)],
      { headers: { authorization: 'Bearer token:sec_1:sec@sinzore.org' }, params: { id: 'ann_sec' }, body: { title: 'Updated Sec Notice', message: 'Updated body' } },
      resEditOwn
    );
    assert.equal(resEditOwn.out.statusCode, 200);

    const resDelOwn = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireAdminOrSecretary, (req, res, next) => notificationsController.deleteNotification(req, res, next)],
      { headers: { authorization: 'Bearer token:sec_1:sec@sinzore.org' }, params: { id: 'ann_sec' } },
      resDelOwn
    );
    assert.equal(resDelOwn.out.statusCode, 200);

    // Admin CAN delete any announcement
    const resAdminDel = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, ctx.authMiddleware.requireAdminOrSecretary, (req, res, next) => notificationsController.deleteNotification(req, res, next)],
      { headers: { authorization: 'Bearer token:admin_1:a1@sinzore.org' }, params: { id: 'ann_admin' } },
      resAdminDel
    );
    assert.equal(resAdminDel.out.statusCode, 200);
  } finally {
    ctx.restore();
  }
});

test('Monthly loan reminder job runs on 1st of month (EAT), skips zero/cleared/pending/removed, and deduplicates per user/month', async () => {
  const ctx = setupRoleGovernanceContext();
  try {
    await ctx.mockDb.collection('users').doc('u_active').set({ uid: 'u_active', fullName: 'Mary Njeri', role: 'Member', status: 'Active', isDeleted: false });
    await ctx.mockDb.collection('users').doc('u_cleared').set({ uid: 'u_cleared', fullName: 'Paul Ochieng', role: 'Member', status: 'Active', isDeleted: false });
    await ctx.mockDb.collection('users').doc('u_pending').set({ uid: 'u_pending', fullName: 'Grace Wambui', role: 'Member', status: 'Active', isDeleted: false });
    await ctx.mockDb.collection('users').doc('u_removed').set({ uid: 'u_removed', fullName: 'Old Member', role: 'Member', status: 'REMOVED', isDeleted: true });

    await ctx.mockDb.collection('loans').doc('l1').set({ applicantId: 'u_active', status: 'APPROVED', balanceRemaining: 5279 });
    await ctx.mockDb.collection('loans').doc('l2').set({ applicantId: 'u_cleared', status: 'CLEARED', balanceRemaining: 0 });
    await ctx.mockDb.collection('loans').doc('l3').set({ applicantId: 'u_pending', status: 'PENDING', balanceRemaining: 4000 });
    await ctx.mockDb.collection('loans').doc('l4').set({ applicantId: 'u_removed', status: 'APPROVED', balanceRemaining: 2000 });

    const jobsService = require('../src/services/jobs.service');

    // Non-1st day in EAT (2027-01-02 09:00 EAT = 06:00 UTC) -> skipped
    const skipRes = await jobsService.processMonthlyLoanReminders({ now: new Date('2027-01-02T06:00:00Z') });
    assert.equal(skipRes.skipped, true);
    assert.equal(skipRes.reason, 'NOT_FIRST_OF_MONTH');
    assert.equal(ctx.mockDb._dump('notifications').size, 0);

    // 1st day in EAT via UTC boundary (2026-12-31 22:00 UTC = 2027-01-01 01:00 EAT) -> sends ONLY to u_active
    const run1 = await jobsService.processMonthlyLoanReminders({ now: new Date('2026-12-31T22:00:00Z') });
    assert.equal(run1.skipped, false);
    assert.equal(run1.monthKey, '2027-01');
    assert.equal(run1.sentCount, 1);

    const notifs = Array.from(ctx.mockDb._dump('notifications').values());
    assert.equal(notifs.length, 1);
    assert.equal(notifs[0].recipientId, 'u_active');
    assert.equal(notifs[0].type, 'loan_reminder');
    assert.equal(notifs[0].title, 'Loan Reminder');
    assert.equal(
      notifs[0].message,
      'Hello Mary, you currently have an active loan balance of KES 5,279. Whenever you can, please consider making even a small installment to help keep the family strong and moving forward. Thank you!'
    );

    const uActive = (await ctx.mockDb.collection('users').doc('u_active').get()).data();
    assert.equal(uActive.lastLoanReminderMonth, '2027-01');

    // Re-running on same month (even forced) deduplicates via lastLoanReminderMonth
    const run2 = await jobsService.processMonthlyLoanReminders({ now: new Date('2027-01-01T10:00:00Z'), force: true });
    assert.equal(run2.sentCount, 0);
    assert.equal(ctx.mockDb._dump('notifications').size, 1);
  } finally {
    ctx.restore();
  }
});

test('onboardUser assigns Admin when users collection is empty, Member thereafter, enforces uniqueness, and preserves existing roles', async () => {
  const ctx = setupRoleGovernanceContext();
  try {
    const authController = require('../src/controllers/auth.controller');

    // 1. Very first user in empty users collection -> Admin (HTTP 201)
    const resFirst = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => authController.onboardUser(req, res, next)],
      {
        headers: { authorization: 'Bearer token:u_first:first@sinzore.org' },
        body: { fullName: 'First Founder', idNumber: '11111111', phoneNumber: '+254700000001' },
      },
      resFirst
    );
    assert.equal(resFirst.out.statusCode, 201);
    assert.equal(resFirst.out.body.data.role, 'Admin');
    assert.equal(resFirst.out.body.data.isFirstAdmin, true);
    assert.equal(resFirst.out.body.data.alreadyExisted, false);
    assert.equal(ctx.customClaimsLog.get('u_first')?.role, 'ADMIN');

    const adminLock = (await ctx.mockDb.collection('config').doc('admin_lock').get()).data();
    assert.equal(adminLock.adminUid, 'u_first');
    const gov = (await ctx.mockDb.collection('config').doc('role_governance').get()).data();
    assert.deepEqual(gov.adminUids, ['u_first']);
    const globalCfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(globalCfg.hasAdmin, true);
    assert.equal(globalCfg.registeredMembers, 1);
    const notifsAfterFirst = Array.from(ctx.mockDb._dump('notifications').values());
    assert.equal(notifsAfterFirst.length, 1);
    assert.equal(notifsAfterFirst[0].type, 'member_joined');
    assert.equal(notifsAfterFirst[0].recipientId, 'ALL_MEMBERS');

    // 2. Second user -> Member (HTTP 201)
    const resSecond = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => authController.onboardUser(req, res, next)],
      {
        headers: { authorization: 'Bearer token:u_second:second@sinzore.org' },
        body: { fullName: 'Second Member', idNumber: '22222222', phoneNumber: '+254700000002' },
      },
      resSecond
    );
    assert.equal(resSecond.out.statusCode, 201);
    assert.equal(resSecond.out.body.data.role, 'Member');
    assert.equal(resSecond.out.body.data.isFirstAdmin, false);
    assert.equal(resSecond.out.body.data.alreadyExisted, false);
    assert.equal(ctx.customClaimsLog.get('u_second')?.role, 'MEMBER');

    const globalAfterSecond = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(globalAfterSecond.registeredMembers, 2);

    // 3. Duplicate active ID number -> 409
    const resDupId = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => authController.onboardUser(req, res, next)],
      {
        headers: { authorization: 'Bearer token:u_dup_id:dupid@sinzore.org' },
        body: { fullName: 'Dup Id', idNumber: '22222222', phoneNumber: '+254700000099' },
      },
      resDupId
    );
    assert.equal(resDupId.out.statusCode, 409);

    // 4. Duplicate active phone number -> 409
    const resDupPhone = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => authController.onboardUser(req, res, next)],
      {
        headers: { authorization: 'Bearer token:u_dup_phone:dupphone@sinzore.org' },
        body: { fullName: 'Dup Phone', idNumber: '99999999', phoneNumber: '+254700000002' },
      },
      resDupPhone
    );
    assert.equal(resDupPhone.out.statusCode, 409);

    // 5. Re-onboarding existing Admin -> HTTP 200, alreadyExisted: true, role preserved
    const resExisting = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => authController.onboardUser(req, res, next)],
      {
        headers: { authorization: 'Bearer token:u_first:first@sinzore.org' },
        body: { fullName: 'Ignored Name' },
      },
      resExisting
    );
    assert.equal(resExisting.out.statusCode, 200);
    assert.equal(resExisting.out.body.data.role, 'Admin');
    assert.equal(resExisting.out.body.data.alreadyExisted, true);
    assert.equal(resExisting.out.body.data.isFirstAdmin, false);

    // 6. Removed user -> HTTP 403
    await ctx.mockDb.collection('users').doc('u_removed').set({
      uid: 'u_removed',
      fullName: 'Removed Member',
      role: 'Member',
      status: 'REMOVED',
      isDeleted: true,
    });
    const resRemoved = makeRes();
    await runMiddlewareChain(
      [ctx.authMiddleware.verifyToken, (req, res, next) => authController.onboardUser(req, res, next)],
      {
        headers: { authorization: 'Bearer token:u_removed:removed@sinzore.org' },
        body: {},
      },
      resRemoved
    );
    assert.equal(resRemoved.out.statusCode, 403);
  } finally {
    ctx.restore();
  }
});

