const test = require('node:test');
const assert = require('node:assert/strict');
const Module = require('node:module');
const path = require('node:path');

const {
  calculateBuyGoodsToMobileFee,
  normalizeKesAmount,
  BUY_GOODS_TO_MOBILE_TARIFFS,
} = require('../src/utils/fees');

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
    const id = docId || `AUTO_FEE_${++autoIdCounter}`;
    return {
      id,
      path: `${collName}/${id}`,
      async get() {
        const store = getCollection(collName);
        const exists = store.has(id);
        const data = exists ? structuredClone(store.get(id)) : undefined;
        return { id, exists, ref: this, data: () => (data ? structuredClone(data) : undefined) };
      },
      async set(val, opts = {}) {
        const store = getCollection(collName);
        if (opts.merge && store.has(id)) {
          store.set(id, { ...store.get(id), ...structuredClone(val) });
        } else {
          store.set(id, structuredClone(val));
        }
      },
      async update(val) {
        const store = getCollection(collName);
        if (!store.has(id)) {
          throw new Error(`Document ${collName}/${id} does not exist`);
        }
        store.set(id, { ...store.get(id), ...structuredClone(val) });
      },
    };
  }

  return {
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
                  docs.push({ id, exists: true, ref: makeDocRef(name, id), data: () => structuredClone(data) });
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
        async get(docRef) {
          if (hasWritten) {
            throw new Error('Firestore transactions require all reads before all writes.');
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
}

function setupFinancialContext() {
  Object.assign(process.env, {
    NODE_ENV: 'production',
    MP_ENVIRONMENT: 'production',
    MP_DEV_MODE: 'false',
    MP_SHORTCODE: '4243179',
    MP_PARTY_B: '3497247',
    MP_TRANSACTION_TYPE: 'CustomerBuyGoodsOnline',
    MP_CONSUMER_KEY: 'test_key',
    MP_CONSUMER_SECRET: 'test_secret',
    MP_PASSKEY: 'test_passkey',
    MP_CALLBACK_URL: 'https://example.com/api/mpesa/callback',
    FIREBASE_CLIENT_EMAIL: 'test-firebase-admin@example.iam.gserviceaccount.com',
    FIREBASE_PRIVATE_KEY: 'test_firebase_private_key_only',
  });

  const backendRoot = path.resolve(__dirname, '..');
  for (const key of Object.keys(require.cache)) {
    if (key.startsWith(backendRoot)) {
      delete require.cache[key];
    }
  }

  const mockDb = createInMemoryFirestore();
  const originalLoad = Module._load;
  const originalResolveFilename = Module._resolveFilename;
  Module._resolveFilename = function patchedResolve(request) {
    if (request === 'dotenv') return request;
    return originalResolveFilename.apply(this, arguments);
  };
  Module._load = function patchedLoad(request) {
    if (request === 'dotenv') return { config: () => ({ parsed: {} }) };
    if (request === '../firebase/admin' || request.endsWith('/firebase/admin')) {
      return {
        db: mockDb,
        auth: { verifyIdToken: async () => ({ uid: 'admin_1' }) },
        initialized: true,
        Timestamp: { now: () => ({ _seconds: Math.floor(Date.now() / 1000) }) },
      };
    }
    return originalLoad.apply(this, arguments);
  };

  try {
    const financialService = require('../src/services/financial.service');
    const integrityService = require('../src/services/integrity.service');
    const loansController = require('../src/controllers/loans.controller');
    return {
      mockDb,
      financialService,
      integrityService,
      loansController,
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

test('calculateBuyGoodsToMobileFee matches every Safaricom Buy Goods to Mobile tariff boundary exactly', () => {
  const expectedBands = [
    [1, 100, 0],
    [101, 500, 4],
    [501, 1000, 7],
    [1001, 1500, 12],
    [1501, 2500, 17],
    [2501, 3500, 27],
    [3501, 5000, 29],
    [5001, 7500, 39],
    [7501, 10000, 45],
    [10001, 15000, 50],
    [15001, 20000, 53],
    [20001, 250000, 54],
  ];

  assert.equal(BUY_GOODS_TO_MOBILE_TARIFFS.length, expectedBands.length);

  for (const [min, max, expectedFee] of expectedBands) {
    assert.equal(calculateBuyGoodsToMobileFee(min), expectedFee, `Min boundary ${min}`);
    assert.equal(calculateBuyGoodsToMobileFee(max), expectedFee, `Max boundary ${max}`);
    const mid = Math.floor((min + max) / 2);
    assert.equal(calculateBuyGoodsToMobileFee(mid), expectedFee, `Midpoint ${mid}`);
  }
});

test('calculateBuyGoodsToMobileFee handles half-up whole-KES rounding and rejects invalid inputs', () => {
  // Rounding rules
  assert.equal(normalizeKesAmount(0.5), 1);
  assert.equal(calculateBuyGoodsToMobileFee(0.5), 0);
  assert.equal(calculateBuyGoodsToMobileFee(100.49), 0);
  assert.equal(calculateBuyGoodsToMobileFee(100.5), 4);
  assert.equal(calculateBuyGoodsToMobileFee(500.49), 4);
  assert.equal(calculateBuyGoodsToMobileFee(500.5), 7);
  assert.equal(calculateBuyGoodsToMobileFee(250000.4), 54);
  assert.equal(calculateBuyGoodsToMobileFee('3500.6'), 29);

  // Invalid values
  for (const bad of [0, 0.49, -1, -500, NaN, Infinity, -Infinity, null, undefined, '', '   ', 'abc', 250000.5, 250001]) {
    assert.throws(
      () => calculateBuyGoodsToMobileFee(bad),
      (err) => err && err.statusCode === 400,
      `Expected 400 validation error for input: ${String(bad)}`
    );
  }
});

test('Loan application and queued approval reject cleanly when treasury < principal + fee with exact short message', async () => {
  const ctx = setupFinancialContext();
  try {
    // 5000 loan has fee 29 -> totalRequired = 5029
    await ctx.financialService.initializeTreasuryBalance({ amount: 5000, performedBy: 'Admin' });

    // 1. Direct loan application must be blocked when treasury (5000) < principal + fee (5029)
    await assert.rejects(
      () => ctx.financialService.applyLoan({
        memberId: 'm_guard',
        memberName: 'Faith Wanjiku',
        principalAmount: 5000,
      }),
      (err) => err.statusCode === 400 && err.message === 'Insufficient balance for loan plus transaction.'
    );
    assert.equal(ctx.mockDb._dump('loans').size, 0);
    assert.equal((await ctx.mockDb.collection('config').doc('global').get()).data().totalBalance, 5000);

    // 2. Queued loan application succeeds when treasury is 6000 (>= 5029), then becomes underfunded after a debit
    await ctx.financialService.manualTreasuryAdjustment({
      amount: 1000,
      type: 'CREDIT',
      reason: 'Liquidity buffer',
      performedBy: 'Admin',
    });

    const app = await ctx.financialService.applyLoan({
      memberId: 'm_guard',
      memberName: 'Faith Wanjiku',
      principalAmount: 5000,
    });
    assert.equal(app.disbursementFee, 29);
    assert.equal(app.profitAmount, 500); // 10% on 5000 only, zero interest on 29 fee
    assert.equal(app.totalRepayment, 5529); // 5000 + 500 + 29

    // Another disbursement/debit lowers treasury to 5000 (covers principal 5000, fails 5029)
    await ctx.financialService.manualTreasuryAdjustment({
      amount: 1000,
      type: 'DEBIT',
      reason: 'Prior disbursement',
      performedBy: 'Admin',
    });

    // Approval must still check treasury balance and fail with exact short message
    await assert.rejects(
      () => ctx.financialService.approveLoan({ loanId: app.loanId, performedBy: 'Treasurer' }),
      (err) => err.statusCode === 400 && err.message === 'Insufficient balance for loan plus transaction.'
    );

    const cfgAfterReject = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sumAfterReject = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    const loanAfterReject = (await ctx.mockDb.collection('loans').doc(app.loanId).get()).data();
    assert.equal(cfgAfterReject.totalBalance, 5000);
    assert.equal(sumAfterReject.availableTreasuryCash, 5000);
    assert.equal(loanAfterReject.status, 'PENDING');
    assert.equal(ctx.mockDb._dump('ledger').size, 3); // Init + Credit + Debit; zero LOAN_DISBURSAL entries

    // Top up treasury by exact 29 so treasury == 5029 (exact principal + fee)
    await ctx.financialService.manualTreasuryAdjustment({
      amount: 29,
      type: 'CREDIT',
      reason: 'Fee top-up',
      performedBy: 'Admin',
    });

    const approved = await ctx.financialService.approveLoan({ loanId: app.loanId, performedBy: 'Treasurer' });
    assert.equal(approved.disbursementFee, 29);
    assert.equal(approved.totalDeductedFromTreasury, 5029);
    assert.equal(approved.treasuryBalanceBefore, 5029);
    assert.equal(approved.treasuryBalanceAfter, 0);

    const cfgAfterApprove = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sumAfterApprove = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfgAfterApprove.totalBalance, 0);
    assert.equal(sumAfterApprove.availableTreasuryCash, 0);
    assert.equal(cfgAfterApprove.activeLoans, 5529);
  } finally {
    ctx.restore();
  }
});

test('Loan interest is strictly 10% on principal only, totalInterestEarned excludes fee, and treasury integrity reconciles', async () => {
  const ctx = setupFinancialContext();
  try {
    await ctx.financialService.initializeTreasuryBalance({ amount: 50000, performedBy: 'Admin' });
    await ctx.financialService.recordContribution({
      memberId: 'm_1',
      memberName: 'John Kamau',
      amount: 10000,
      receiptNumber: 'CONTRIB_1',
    });

    // Principal 12,000 -> fee = 50 (10,001..15,000 band), interest = 1,200 (10% of 12,000 ONLY)
    const manual = await ctx.financialService.recordManualLoan({
      memberId: 'm_1',
      memberName: 'John Kamau',
      principalAmount: 12000,
      performedBy: 'Treasurer',
    });
    assert.equal(manual.disbursementFee, 50);
    assert.equal(manual.profitAmount, 1200);
    assert.equal(manual.totalDeductedFromTreasury, 12050);
    assert.equal(manual.totalRepayment, 13250); // 12,000 + 1,200 + 50
    assert.equal(manual.treasuryBalanceAfter, 47950); // 60,000 - 12,050

    // Partial repayment 1230: fee-first allocation covers 50 fee + 1180 profit -> 0 fee, 20 profit, 12000 principal remaining
    const partial = await ctx.financialService.recordLoanRepayment({
      loanId: manual.loanId,
      memberId: 'm_1',
      memberName: 'John Kamau',
      amount: 1230,
      receiptNumber: 'REPAY_PART_1',
    });
    assert.equal(partial.feePaid, 50);
    assert.equal(partial.profitPaid, 1180);
    assert.equal(partial.principalPaid, 0);
    assert.equal(partial.remainingFee, 0);
    assert.equal(partial.remainingProfit, 20);
    assert.equal(partial.remainingPrincipal, 12000);
    assert.equal(partial.balanceRemaining, 12020);

    let sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(sum.totalInterestEarned, 1180); // Fee (50) is NOT counted as earned interest

    // Pay off the remaining 12020 via recordLoanRepayment (20 remaining profit + 12000 remaining principal)
    const payoff = await ctx.financialService.recordLoanRepayment({
      loanId: manual.loanId,
      memberId: 'm_1',
      memberName: 'John Kamau',
      amount: 12020,
      receiptNumber: 'REPAY_CLR_1',
    });
    assert.equal(payoff.isLoanCleared, true);
    assert.equal(payoff.feePaid, 0);
    assert.equal(payoff.profitPaid, 20);
    assert.equal(payoff.principalPaid, 12000);

    const loanDoc = (await ctx.mockDb.collection('loans').doc(manual.loanId).get()).data();
    assert.equal(loanDoc.status, 'CLEARED');
    assert.equal(loanDoc.remainingPrincipal, 0);
    assert.equal(loanDoc.remainingProfit, 0);
    assert.equal(loanDoc.remainingFee, 0);
    assert.equal(loanDoc.balanceRemaining, 0);

    sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(sum.totalInterestEarned, 1200);

    // 60000 - 12050 + 13250 = 61200; integrity check must balance cleanly
    const cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(cfg.totalBalance, 61200);
    const audit = await ctx.integrityService.verifyTreasuryIntegrity({ performedBy: 'System', autoRepair: false });
    assert.equal(audit.isBalanced, true);
    assert.equal(audit.recalculatedBalance, 61200);
    assert.equal(audit.discrepancy, 0);
  } finally {
    ctx.restore();
  }
});

test('Loans controller rejects out-of-range principal (> 250,000 or < 1) with HTTP 400', async () => {
  const ctx = setupFinancialContext();
  try {
    await ctx.financialService.initializeTreasuryBalance({ amount: 500000, performedBy: 'Admin' });

    const makeRes = () => ({
      statusCode: 200,
      body: null,
      status(code) {
        this.statusCode = code;
        return this;
      },
      json(payload) {
        this.body = payload;
        return this;
      },
    });

    const reqHigh = {
      body: { memberId: 'm1', memberName: 'Alice', principalAmount: 250001 },
      user: { uid: 'm1', name: 'Alice', role: 'Member' },
    };
    const resHigh = makeRes();
    await ctx.loansController.applyLoan(reqHigh, resHigh);
    assert.equal(resHigh.statusCode, 400);
    assert.match(resHigh.body.message, /250,000/);

    const reqLow = {
      body: { memberId: 'm1', memberName: 'Alice', principalAmount: 0.4, performedBy: 'Treasurer' },
      user: { uid: 't1', name: 'Treasurer', role: 'Treasurer' },
    };
    const resLow = makeRes();
    await ctx.loansController.recordManualLoan(reqLow, resLow);
    assert.equal(resLow.statusCode, 400);
  } finally {
    ctx.restore();
  }
});
