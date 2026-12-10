const test = require('node:test');
const assert = require('node:assert/strict');
const Module = require('node:module');
const path = require('node:path');

// Test-only dummy secrets (NOT real credentials)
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
  FIREBASE_CLIENT_EMAIL: 'test-firebase-admin@example.iam.gserviceaccount.com',
  FIREBASE_PRIVATE_KEY: 'test_prod_firebase_private_key_only',
};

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
                  return {
                    empty: res.docs.slice(0, n).length === 0,
                    size: res.docs.slice(0, n).length,
                    docs: res.docs.slice(0, n),
                  };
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
    async runTransaction(fn) {
      let hasWritten = false;
      const pendingOps = [];
      const tx = {
        async get(docRef) {
          if (hasWritten) {
            throw new Error('Firestore transactions require all reads to be executed before all writes.');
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

function setupTestContext() {
  Object.assign(process.env, TEST_ENV);

  // Clear backend module cache so env/daraja/services pick up fresh mocks
  const backendRoot = path.resolve(__dirname, '..');
  for (const key of Object.keys(require.cache)) {
    if (key.startsWith(backendRoot)) {
      delete require.cache[key];
    }
  }

  const mockDb = createInMemoryFirestore();
  const axiosCalls = { gets: [], posts: [] };
  let nextPostHandler = null;

  const mockAxios = {
    async get(url, config) {
      axiosCalls.gets.push({ url, config });
      return {
        data: {
          access_token: 'mock_oauth_token_secret_value',
          expires_in: '3599',
        },
      };
    },
    async post(url, payload, config) {
      axiosCalls.posts.push({ url, payload, config });
      if (nextPostHandler) {
        return nextPostHandler(url, payload, config);
      }
      if (url.includes('/mpesa/stkpush/v1/processrequest')) {
        return {
          data: {
            MerchantRequestID: 'MR_PROD_1001',
            CheckoutRequestID: 'ws_CO_PROD_1001',
            ResponseCode: '0',
            ResponseDescription: 'Success. Request accepted for processing',
            CustomerMessage: 'Success. Request accepted for processing',
          },
        };
      }
      if (url.includes('/mpesa/stkpushquery/v1/query')) {
        return {
          data: {
            ResponseCode: '0',
            ResponseDescription: 'The service request has been accepted successfully',
            MerchantRequestID: 'MR_PROD_1001',
            CheckoutRequestID: 'ws_CO_PROD_1001',
            ResultCode: '0',
            ResultDesc: 'The service request is processed successfully.',
          },
        };
      }
      throw new Error(`Unexpected POST URL: ${url}`);
    },
  };

  const originalLoad = Module._load;
  const originalResolveFilename = Module._resolveFilename;
  Module._resolveFilename = function patchedResolve(request, parent, isMain, options) {
    if (request === 'dotenv' || request === 'axios') {
      return request;
    }
    return originalResolveFilename.apply(this, arguments);
  };
  Module._load = function patchedLoad(request, parent, isMain) {
    if (request === 'dotenv') {
      return { config: () => ({ parsed: {} }) };
    }
    if (request === 'axios') {
      return mockAxios;
    }
    if (request === '../firebase/admin' || request.endsWith('/firebase/admin')) {
      return {
        db: mockDb,
        auth: { verifyIdToken: async () => ({ uid: 'user_1', email: 'member@sinzore.org' }) },
        initialized: true,
        Timestamp: { now: () => ({ _seconds: Math.floor(Date.now() / 1000) }) },
      };
    }
    return originalLoad.apply(this, arguments);
  };

  try {
    const env = require('../src/config/env');
    const darajaClient = require('../src/mpesa/daraja');
    const financialService = require('../src/services/financial.service');
    const mpesaService = require('../src/services/mpesa.service');
    const mpesaController = require('../src/controllers/mpesa.controller');
    return {
      env,
      darajaClient,
      financialService,
      mpesaService,
      mpesaController,
      mockDb,
      axiosCalls,
      setPostHandler(fn) {
        nextPostHandler = fn;
      },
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

test('Production endpoints, shortcode 4243179, password format, and STK push payload', async () => {
  const ctx = setupTestContext();
  try {
    assert.equal(ctx.env.mpesa.environment, 'production');
    assert.equal(ctx.env.mpesa.developmentMode, false);
    assert.equal(ctx.env.mpesa.shortcode, '4243179');
    assert.equal(ctx.env.mpesa.partyB, '3497247');
    assert.equal(ctx.env.mpesa.transactionType, 'CustomerBuyGoodsOnline');
    assert.equal(ctx.darajaClient.endpoints.oauth, 'https://api.safaricom.co.ke/oauth/v1/generate?grant_type=client_credentials');
    assert.equal(ctx.darajaClient.endpoints.stkPush, 'https://api.safaricom.co.ke/mpesa/stkpush/v1/processrequest');
    assert.equal(ctx.darajaClient.endpoints.stkPushQuery, 'https://api.safaricom.co.ke/mpesa/stkpushquery/v1/query');

    const res = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 1,
      accountReference: 'SinzoreFund',
      transactionDesc: 'Contribution',
      userId: 'member_001',
      memberName: 'Jane Doe',
      type: 'CONTRIBUTION',
    });

    assert.equal(res.success, true);
    assert.equal(res.isDevMode, false);
    assert.equal(res.checkoutRequestId, 'ws_CO_PROD_1001');
    assert.equal(res.merchantRequestId, 'MR_PROD_1001');

    // Verify no secrets leak in API response
    const serialized = JSON.stringify(res);
    assert.ok(!serialized.includes(TEST_ENV.MP_CONSUMER_KEY));
    assert.ok(!serialized.includes(TEST_ENV.MP_CONSUMER_SECRET));
    assert.ok(!serialized.includes(TEST_ENV.MP_PASSKEY));
    assert.ok(!serialized.includes('mock_oauth_token_secret_value'));

    assert.equal(ctx.axiosCalls.gets.length, 1);
    assert.equal(ctx.axiosCalls.gets[0].url, 'https://api.safaricom.co.ke/oauth/v1/generate?grant_type=client_credentials');

    assert.equal(ctx.axiosCalls.posts.length, 1);
    const stkPost = ctx.axiosCalls.posts[0];
    assert.equal(stkPost.url, 'https://api.safaricom.co.ke/mpesa/stkpush/v1/processrequest');
    assert.equal(stkPost.payload.BusinessShortCode, '4243179');
    assert.equal(stkPost.payload.PartyB, '3497247');
    assert.equal(stkPost.payload.TransactionType, 'CustomerBuyGoodsOnline');
    assert.equal(stkPost.payload.Amount, 1);
    assert.equal(stkPost.payload.PartyA, '254712345678');
    assert.equal(stkPost.payload.PhoneNumber, '254712345678');
    assert.equal(stkPost.payload.CallBackURL, 'https://sinzore-backend-v2.onrender.com/api/mpesa/callback');
    assert.match(stkPost.payload.Timestamp, /^\d{14}$/);

    const decodedPassword = Buffer.from(stkPost.payload.Password, 'base64').toString('utf8');
    assert.equal(decodedPassword, `4243179${TEST_ENV.MP_PASSKEY}${stkPost.payload.Timestamp}`);

    // Verify STK query also uses BusinessShortCode 4243179 consistently
    const queryPayload = await ctx.darajaClient.queryStkPushStatus({ checkoutRequestId: 'ws_CO_PROD_1001' });
    assert.equal(queryPayload.ResultCode, '0');
    const queryPost = ctx.axiosCalls.posts[1];
    assert.equal(queryPost.url, 'https://api.safaricom.co.ke/mpesa/stkpushquery/v1/query');
    assert.equal(queryPost.payload.BusinessShortCode, '4243179');
    const decodedQueryPass = Buffer.from(queryPost.payload.Password, 'base64').toString('utf8');
    assert.equal(decodedQueryPass, `4243179${TEST_ENV.MP_PASSKEY}${queryPost.payload.Timestamp}`);
  } finally {
    ctx.restore();
  }
});

test('STK callback updates contribution once and rejects duplicate callback + STK query races', async () => {
  const ctx = setupTestContext();
  try {
    const stkRes = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 500,
      userId: 'member_002',
      memberName: 'John Kamau',
      type: 'CONTRIBUTION',
    });

    const callbackPayload = {
      Body: {
        stkCallback: {
          MerchantRequestID: stkRes.merchantRequestId,
          CheckoutRequestID: stkRes.checkoutRequestId,
          ResultCode: 0,
          ResultDesc: 'The service request is processed successfully.',
          CallbackMetadata: {
            Item: [
              { Name: 'Amount', Value: 500 },
              { Name: 'MpesaReceiptNumber', Value: 'UAK9988776' },
              { Name: 'TransactionDate', Value: 20261202101500 },
              { Name: 'PhoneNumber', Value: 254712345678 },
            ],
          },
        },
      },
    };

    const cb1 = await ctx.mpesaService.processStkCallback(callbackPayload);
    assert.equal(cb1.success, true);
    assert.equal(cb1.status, 'SUCCESS');
    assert.equal(cb1.mpesaReceiptNumber, 'UAK9988776');

    const configDoc = ctx.mockDb._dump('config').get('global');
    assert.equal(configDoc.totalBalance, 500);
    assert.equal(configDoc.totalContributions, 500);
    assert.equal(ctx.mockDb._dump('contributions').size, 1);

    // Duplicate callback replay
    const cb2 = await ctx.mpesaService.processStkCallback(callbackPayload);
    assert.equal(cb2.alreadyProcessed, true);
    assert.equal(ctx.mockDb._dump('config').get('global').totalBalance, 500);
    assert.equal(ctx.mockDb._dump('contributions').size, 1);

    // STK Query after callback is already processed must NOT double-credit or call Safaricom
    const postsBeforeQuery = ctx.axiosCalls.posts.length;
    const queryAfterCb = await ctx.mpesaService.queryStkPushStatus({
      checkoutRequestId: stkRes.checkoutRequestId,
      transactionId: stkRes.transactionId,
    });
    assert.equal(queryAfterCb.isCompleted, true);
    assert.equal(queryAfterCb.isSuccessful, true);
    assert.equal(queryAfterCb.mpesaReceiptNumber, 'UAK9988776');
    assert.equal(ctx.axiosCalls.posts.length, postsBeforeQuery);
    assert.equal(ctx.mockDb._dump('config').get('global').totalBalance, 500);
  } finally {
    ctx.restore();
  }
});

test('STK Query fallback finalizes payment cleanly and later callback does not double-credit', async () => {
  const ctx = setupTestContext();
  try {
    const stkRes = await ctx.mpesaService.processStkPush({
      phoneNumber: '0722000111',
      amount: 1000,
      userId: 'member_003',
      memberName: 'Mary Wanjiku',
      type: 'CONTRIBUTION',
    });

    // First query: Safaricom returns 500.001.1001 ("still being processed")
    ctx.setPostHandler(async (url) => {
      if (url.includes('/mpesa/stkpushquery/v1/query')) {
        const err = new Error('Request failed with status code 500');
        err.response = {
          status: 500,
          data: {
            requestId: 'req_pending_1',
            errorCode: '500.001.1001',
            errorMessage: 'The transaction is being processed',
          },
        };
        throw err;
      }
      throw new Error(`Unexpected URL ${url}`);
    });

    const pendingRes = await ctx.mpesaService.queryStkPushStatus({
      checkoutRequestId: stkRes.checkoutRequestId,
      transactionId: stkRes.transactionId,
    });
    assert.equal(pendingRes.isCompleted, false);
    assert.equal(pendingRes.status, 'PENDING');
    assert.equal(ctx.mockDb._dump('contributions').size, 0);

    // Second query: Safaricom returns ResultCode 0
    ctx.setPostHandler(null);
    const confirmedQuery = await ctx.mpesaService.queryStkPushStatus({
      checkoutRequestId: stkRes.checkoutRequestId,
      transactionId: stkRes.transactionId,
    });
    assert.equal(confirmedQuery.isCompleted, true);
    assert.equal(confirmedQuery.isSuccessful, true);
    assert.equal(ctx.mockDb._dump('config').get('global').totalBalance, 1000);
    assert.equal(ctx.mockDb._dump('contributions').size, 1);

    // Delayed callback arrives afterwards -> must NOT double-credit!
    const delayedCb = await ctx.mpesaService.processStkCallback({
      Body: {
        stkCallback: {
          MerchantRequestID: stkRes.merchantRequestId,
          CheckoutRequestID: stkRes.checkoutRequestId,
          ResultCode: 0,
          ResultDesc: 'The service request is processed successfully.',
          CallbackMetadata: {
            Item: [
              { Name: 'Amount', Value: 1000 },
              { Name: 'MpesaReceiptNumber', Value: 'UAL5554443' },
            ],
          },
        },
      },
    });
    assert.equal(delayedCb.alreadyProcessed, true);
    assert.equal(ctx.mockDb._dump('config').get('global').totalBalance, 1000);
    assert.equal(ctx.mockDb._dump('contributions').size, 1);
  } finally {
    ctx.restore();
  }
});

test('Cancelled (1032), timed-out (1037), and failed (2001) transactions do not alter balances', async () => {
  const ctx = setupTestContext();
  try {
    const cases = [
      { code: 1032, desc: 'Request cancelled by user', expectedStatus: 'CANCELLED', checkout: 'ws_CO_CANC' },
      { code: 1037, desc: 'DS timeout user cannot be reached', expectedStatus: 'TIMEOUT', checkout: 'ws_CO_TOUT' },
      { code: 2001, desc: 'The initiator information is invalid.', expectedStatus: 'FAILED', checkout: 'ws_CO_FAIL' },
    ];

    for (const c of cases) {
      ctx.setPostHandler(async (url) => {
        if (url.includes('/mpesa/stkpush/v1/processrequest')) {
          return {
            data: {
              MerchantRequestID: `MR_${c.code}`,
              CheckoutRequestID: c.checkout,
              ResponseCode: '0',
              ResponseDescription: 'Accepted',
              CustomerMessage: 'Accepted',
            },
          };
        }
        throw new Error(`Unexpected URL ${url}`);
      });

      const stkRes = await ctx.mpesaService.processStkPush({
        phoneNumber: '0712345678',
        amount: 250,
        userId: 'member_004',
        memberName: 'Peter Ochieng',
        type: 'CONTRIBUTION',
      });

      const cbRes = await ctx.mpesaService.processStkCallback({
        Body: {
          stkCallback: {
            MerchantRequestID: stkRes.merchantRequestId,
            CheckoutRequestID: stkRes.checkoutRequestId,
            ResultCode: c.code,
            ResultDesc: c.desc,
          },
        },
      });

      assert.equal(cbRes.success, false);
      assert.equal(cbRes.status, c.expectedStatus);
    }

    assert.equal(ctx.mockDb._dump('config').get('global'), undefined);
    assert.equal(ctx.mockDb._dump('contributions').size, 0);
  } finally {
    ctx.restore();
  }
});

test('Loan repayment STK callback updates loan balance, clears loan on full payment, and protects against duplicates', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.mockDb.collection('config').doc('global').set({
      totalBalance: 5000,
      activeLoans: 1100,
      totalContributions: 6000,
      totalExpectedBalance: 6100,
    });
    await ctx.mockDb.collection('loans').doc('LOAN_1').set({
      loanId: 'LOAN_1',
      memberId: 'member_005',
      memberName: 'Alice Mutua',
      principalAmount: 1000,
      totalRepayment: 1100,
      balanceRemaining: 1100,
      status: 'Approved',
      repayments: [],
    });

    const stkRes = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 1100,
      userId: 'member_005',
      memberName: 'Alice Mutua',
      type: 'REPAYMENT',
      loanId: 'LOAN_1',
    });

    const cb = await ctx.mpesaService.processStkCallback({
      Body: {
        stkCallback: {
          MerchantRequestID: stkRes.merchantRequestId,
          CheckoutRequestID: stkRes.checkoutRequestId,
          ResultCode: 0,
          ResultDesc: 'The service request is processed successfully.',
          CallbackMetadata: {
            Item: [
              { Name: 'Amount', Value: 1100 },
              { Name: 'MpesaReceiptNumber', Value: 'UAM7778889' },
            ],
          },
        },
      },
    });

    assert.equal(cb.success, true);
    const updatedLoan = (await ctx.mockDb.collection('loans').doc('LOAN_1').get()).data();
    assert.equal(updatedLoan.status, 'CLEARED');
    assert.equal(updatedLoan.balanceRemaining, 0);
    assert.equal(updatedLoan.remainingPrincipal, 0);
    assert.equal(updatedLoan.remainingProfit, 0);
    assert.equal(updatedLoan.remainingInterest, 0);
    assert.equal(updatedLoan.repayments.length, 1);
    assert.equal(updatedLoan.repayments[0].receiptNumber, 'UAM7778889');

    const updatedConfig = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const updatedSummary = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(updatedConfig.totalBalance, 6100);
    assert.equal(updatedSummary.availableTreasuryCash, 6100);
    assert.equal(updatedConfig.activeLoans, 0);
  } finally {
    ctx.restore();
  }
});

test('MpesaController initiateStkPush, queryStkStatus, and handleStkCallback HTTP handlers return clean responses without credential leaks', async () => {
  const ctx = setupTestContext();
  try {
    const makeRes = () => {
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
    };

    const res1 = makeRes();
    await ctx.mpesaController.initiateStkPush(
      {
        body: { phoneNumber: '0712345678', amount: 1, type: 'CONTRIBUTION' },
        user: { uid: 'user_ctrl_1', fullName: 'Controller Tester' },
      },
      res1,
      (err) => { throw err; }
    );
    assert.equal(res1.out.statusCode, 200);
    assert.equal(res1.out.body.success, true);
    assert.equal(res1.out.body.data.checkoutRequestId, 'ws_CO_PROD_1001');

    const resCb = makeRes();
    await ctx.mpesaController.handleStkCallback(
      {
        body: {
          Body: {
            stkCallback: {
              MerchantRequestID: res1.out.body.data.merchantRequestId,
              CheckoutRequestID: res1.out.body.data.checkoutRequestId,
              ResultCode: 0,
              ResultDesc: 'The service request is processed successfully.',
              CallbackMetadata: {
                Item: [
                  { Name: 'Amount', Value: 1 },
                  { Name: 'MpesaReceiptNumber', Value: 'CTRL0001' },
                ],
              },
            },
          },
        },
      },
      resCb,
      (err) => { throw err; }
    );
    assert.equal(resCb.out.statusCode, 200);
    assert.equal(resCb.out.body.ResultCode, 0);

    const resQ = makeRes();
    await ctx.mpesaController.queryStkStatus(
      {
        body: {
          checkoutRequestId: res1.out.body.data.checkoutRequestId,
          transactionId: res1.out.body.data.transactionId,
        },
      },
      resQ,
      (err) => { throw err; }
    );
    assert.equal(resQ.out.statusCode, 200);
    assert.equal(resQ.out.body.success, true);
    assert.equal(resQ.out.body.data.isCompleted, true);
    assert.equal(resQ.out.body.data.isSuccessful, true);
    assert.equal(resQ.out.body.data.mpesaReceiptNumber, 'CTRL0001');

    const allJson = JSON.stringify([res1.out, resCb.out, resQ.out]);
    assert.ok(!allJson.includes(TEST_ENV.MP_CONSUMER_KEY));
    assert.ok(!allJson.includes(TEST_ENV.MP_CONSUMER_SECRET));
    assert.ok(!allJson.includes(TEST_ENV.MP_PASSKEY));
    assert.ok(!allJson.includes('mock_oauth_token_secret_value'));
  } finally {
    ctx.restore();
  }
});

test('Loan approval immediately disburses from treasury, updates ledger/config, and blocks duplicate approvals', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.mockDb.collection('config').doc('global').set({
      totalBalance: 10000,
      activeLoans: 0,
      totalExpectedBalance: 10000,
      numActiveLoans: 0,
      numPendingLoans: 1,
    });
    await ctx.mockDb.collection('summary').doc('statistics').set({
      availableTreasuryCash: 10000,
      outstandingLoans: 0,
      totalLoansDisbursed: 0,
      pendingLoans: 1,
      approvedLoans: 0,
    });
    await ctx.mockDb.collection('loans').doc('LOAN_APPROVE_1').set({
      id: 'LOAN_APPROVE_1',
      memberId: 'member_100',
      memberName: 'Brian Kiprop',
      principalAmount: 3000,
      totalRepayment: 3300,
      status: 'PENDING',
    });

    const approveRes = await ctx.financialService.approveLoan({
      loanId: 'LOAN_APPROVE_1',
      performedBy: 'Treasurer Jane',
    });

    assert.equal(approveRes.success, true);
    assert.equal(approveRes.status, 'APPROVED');
    assert.equal(approveRes.isDisbursed, true);
    assert.equal(approveRes.disbursementFee, 27);
    assert.equal(approveRes.totalDeductedFromTreasury, 3027);
    assert.equal(approveRes.treasuryBalanceBefore, 10000);
    assert.equal(approveRes.treasuryBalanceAfter, 6973);

    const updatedLoan = (await ctx.mockDb.collection('loans').doc('LOAN_APPROVE_1').get()).data();
    assert.equal(updatedLoan.status, 'APPROVED');
    assert.equal(updatedLoan.isDisbursed, true);
    assert.equal(updatedLoan.disbursementFee, 27);
    assert.equal(updatedLoan.totalRepayment, 3327);
    assert.equal(updatedLoan.balanceRemaining, 3327);

    const updatedConfig = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(updatedConfig.totalBalance, 6973);
    assert.equal(updatedConfig.activeLoans, 3327);
    assert.equal(updatedConfig.numActiveLoans, 1);
    assert.equal(updatedConfig.numPendingLoans, 0);

    assert.equal(ctx.mockDb._dump('ledger').size, 1);

    // Second approval attempt must fail idempotently without deducting treasury balance again
    await assert.rejects(
      () => ctx.financialService.approveLoan({ loanId: 'LOAN_APPROVE_1', performedBy: 'Treasurer Jane' }),
      (err) => err.statusCode === 409 && /already been processed/i.test(err.message)
    );
    assert.equal((await ctx.mockDb.collection('config').doc('global').get()).data().totalBalance, 6973);
    assert.equal(ctx.mockDb._dump('ledger').size, 1);
  } finally {
    ctx.restore();
  }
});

test('Daraja getAccessToken coalesces concurrent OAuth calls and reuses cached token', async () => {
  const ctx = setupTestContext();
  try {
    const [t1, t2, t3] = await Promise.all([
      ctx.darajaClient.getAccessToken('REQ1'),
      ctx.darajaClient.getAccessToken('REQ2'),
      ctx.darajaClient.getAccessToken('REQ3'),
    ]);
    assert.equal(t1, 'mock_oauth_token_secret_value');
    assert.equal(t2, t1);
    assert.equal(t3, t1);
    assert.equal(ctx.axiosCalls.gets.length, 1);

    // Subsequent call reuses cached token
    const t4 = await ctx.darajaClient.getAccessToken('REQ4');
    assert.equal(t4, t1);
    assert.equal(ctx.axiosCalls.gets.length, 1);
  } finally {
    ctx.restore();
  }
});

test('All financial transitions synchronize authoritative config/global.totalBalance with summary/statistics', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.financialService.initializeTreasuryBalance({ amount: 10000, performedBy: 'Admin' });
    let cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    let sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 10000);
    assert.equal(sum.availableTreasuryCash, 10000);

    await ctx.financialService.recordContribution({
      memberId: 'm1',
      memberName: 'Member One',
      amount: 2500,
      receiptNumber: 'RCT_SYNC_1',
    });
    cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 12500);
    assert.equal(sum.availableTreasuryCash, 12500);

    const loanApp = await ctx.financialService.applyLoan({
      memberId: 'm1',
      memberName: 'Member One',
      principalAmount: 4000,
    });
    assert.equal(loanApp.profitAmount, 400);
    assert.equal(loanApp.disbursementFee, 29);
    assert.equal(loanApp.totalRepayment, 4429);

    await ctx.financialService.approveLoan({ loanId: loanApp.loanId, performedBy: 'Treasurer' });
    cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 8471);
    assert.equal(sum.availableTreasuryCash, 8471);

    await ctx.financialService.recordManualLoan({
      memberId: 'm2',
      memberName: 'Member Two',
      principalAmount: 1500,
      performedBy: 'Treasurer',
    });
    cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 6959);
    assert.equal(sum.availableTreasuryCash, 6959);

    await ctx.financialService.manualTreasuryAdjustment({
      amount: 500,
      type: 'CREDIT',
      reason: 'Bank interest',
      performedBy: 'Treasurer',
    });
    cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 7459);
    assert.equal(sum.availableTreasuryCash, 7459);

    await ctx.financialService.recordLoanRepayment({
      loanId: loanApp.loanId,
      memberId: 'm1',
      memberName: 'Member One',
      amount: 4429,
      receiptNumber: 'RCT_REPAY_FULL_1',
    });
    cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 11888);
    assert.equal(sum.availableTreasuryCash, 11888);
  } finally {
    ctx.restore();
  }
});

test('Partial repayment and Clear Full Loan settle remainingPrincipal, remainingProfit, and balanceRemaining cleanly to 0', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.mockDb.collection('config').doc('global').set({
      totalBalance: 5000,
      activeLoans: 0,
      numActiveLoans: 0,
      numPendingLoans: 0,
      totalExpectedBalance: 5000,
    });
    await ctx.mockDb.collection('summary').doc('statistics').set({
      availableTreasuryCash: 5000,
      outstandingLoans: 0,
      pendingLoans: 0,
      approvedLoans: 0,
      clearedLoans: 0,
    });

    const app = await ctx.financialService.applyLoan({
      memberId: 'm_clear',
      memberName: 'Grace Njeri',
      principalAmount: 1000,
    });
    await ctx.financialService.approveLoan({
      loanId: app.loanId,
      performedBy: 'Treasurer',
    });

    // Step 1: Partial repayment of 300 (covers 100 profit + 7 fee + 193 principal -> 807 principal + 0 profit + 0 fee remaining)
    const partial = await ctx.financialService.recordLoanRepayment({
      loanId: app.loanId,
      memberId: 'm_clear',
      memberName: 'Grace Njeri',
      amount: 300,
      receiptNumber: 'PARTIAL_001',
    });
    assert.equal(partial.isLoanCleared, false);
    assert.equal(partial.remainingProfit, 0);
    assert.equal(partial.remainingFee, 0);
    assert.equal(partial.remainingPrincipal, 807);
    assert.equal(partial.balanceRemaining, 807);

    // Step 2: Clear remaining full loan (807) via M-Pesa STK callback
    const stkRes = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 807,
      userId: 'm_clear',
      memberName: 'Grace Njeri',
      type: 'REPAYMENT',
      loanId: app.loanId,
    });

    const cb = await ctx.mpesaService.processStkCallback({
      Body: {
        stkCallback: {
          MerchantRequestID: stkRes.merchantRequestId,
          CheckoutRequestID: stkRes.checkoutRequestId,
          ResultCode: 0,
          ResultDesc: 'The service request is processed successfully.',
          CallbackMetadata: {
            Item: [
              { Name: 'Amount', Value: 807 },
              { Name: 'MpesaReceiptNumber', Value: 'FULL_CLR_002' },
            ],
          },
        },
      },
    });
    assert.equal(cb.success, true);

    const loanDoc = (await ctx.mockDb.collection('loans').doc(app.loanId).get()).data();
    assert.equal(loanDoc.status, 'CLEARED');
    assert.equal(loanDoc.remainingPrincipal, 0);
    assert.equal(loanDoc.remainingProfit, 0);
    assert.equal(loanDoc.remainingInterest, 0);
    assert.equal(loanDoc.remainingFee, 0);
    assert.equal(loanDoc.balanceRemaining, 0);

    const cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    // 5000 - 1007 disbursed (1000 principal + 7 fee) + 300 partial + 807 clearance = 5100
    assert.equal(cfg.totalBalance, 5100);
    assert.equal(sum.availableTreasuryCash, 5100);
    assert.equal(cfg.activeLoans, 0);
    assert.equal(cfg.numActiveLoans, 0);
  } finally {
    ctx.restore();
  }
});

test('Decimal STK Push amounts are rounded UP (Math.ceil) to nearest whole shilling and non-positive rejected', async () => {
  const ctx = setupTestContext();
  try {
    // 1. Decimal contribution 100.25 -> 101
    const res1 = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 100.25,
      userId: 'user_ceil_1',
      memberName: 'Ceil Tester',
      type: 'CONTRIBUTION',
    });
    assert.equal(res1.success, true);
    const post1 = ctx.axiosCalls.posts.find((p) => p.url.includes('/mpesa/stkpush/v1/processrequest'));
    assert.equal(post1.payload.Amount, 101);

    // 2. Decimal repayment 500.01 -> 501
    ctx.axiosCalls.posts.length = 0;
    const res2 = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 500.01,
      userId: 'user_ceil_1',
      memberName: 'Ceil Tester',
      type: 'REPAYMENT',
      loanId: 'LOAN_TEST_CEIL',
    });
    assert.equal(res2.success, true);
    const post2 = ctx.axiosCalls.posts.find((p) => p.url.includes('/mpesa/stkpush/v1/processrequest'));
    assert.equal(post2.payload.Amount, 501);

    // 3. Small decimal 1.1 -> 2
    ctx.axiosCalls.posts.length = 0;
    const res3 = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 1.1,
      userId: 'user_ceil_1',
      memberName: 'Ceil Tester',
      type: 'CONTRIBUTION',
    });
    assert.equal(res3.success, true);
    const post3 = ctx.axiosCalls.posts.find((p) => p.url.includes('/mpesa/stkpush/v1/processrequest'));
    assert.equal(post3.payload.Amount, 2);

    // 4. Non-positive amount rejected
    await assert.rejects(async () => {
      await ctx.mpesaService.processStkPush({
        phoneNumber: '0712345678',
        amount: 0,
        userId: 'user_ceil_1',
      });
    }, /amount of at least KES 1/);

    await assert.rejects(async () => {
      await ctx.mpesaService.processStkPush({
        phoneNumber: '0712345678',
        amount: -50,
        userId: 'user_ceil_1',
      });
    }, /amount of at least KES 1/);
  } finally {
    ctx.restore();
  }
});

test('Loan denial creates activity log, notifications record with reason and amount, and leaves totalBalance untouched', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.financialService.initializeTreasuryBalance({ amount: 15000, performedBy: 'Admin' });

    const loanRef = ctx.mockDb.collection('loans').doc('LOAN_DENY_TEST');
    await loanRef.set({
      loanId: 'LOAN_DENY_TEST',
      applicantId: 'applicant_deny_01',
      applicantName: 'David Omondi',
      amount: 4500,
      principalAmount: 4500,
      interestRate: 0.1,
      interestAmount: 450,
      totalRepayment: 4950,
      status: 'PENDING',
    });

    const initCfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(initCfg.totalBalance, 15000);

    const denyRes = await ctx.financialService.denyLoan({
      loanId: 'LOAN_DENY_TEST',
      reason: 'Low savings balance relative to requested amount',
      performedBy: 'Treasurer Mary',
    });
    assert.equal(denyRes.success, true);
    assert.equal(denyRes.status, 'DENIED');

    const updatedLoan = (await loanRef.get()).data();
    assert.equal(updatedLoan.status, 'DENIED');
    assert.equal(updatedLoan.denialReason, 'Low savings balance relative to requested amount');
    assert.equal(updatedLoan.deniedReason, 'Low savings balance relative to requested amount');
    assert.equal(updatedLoan.deniedBy, 'Treasurer Mary');

    // Verify treasury balance was NOT modified
    const cfgAfter = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(cfgAfter.totalBalance, 15000);

    // Verify notifications collection
    const notifs = [];
    const notifDocs = await ctx.mockDb.collection('notifications').get();
    for (const d of notifDocs.docs) {
      notifs.push(d.data());
    }
    assert.equal(notifs.length, 1);
    assert.equal(notifs[0].title, 'Loan Request Rejected');
    assert.match(notifs[0].message, /Treasurer Mary rejected the loan request of KES 4,500\.00 for David Omondi/);
    assert.match(notifs[0].message, /Low savings balance relative to requested amount/);
    assert.equal(notifs[0].type, 'loan_decision');
    assert.equal(notifs[0].senderName, 'Treasurer Mary');

    // Verify activities collection
    const activities = [];
    const actDocs = await ctx.mockDb.collection('activities').get();
    for (const d of actDocs.docs) {
      activities.push(d.data());
    }
    assert.equal(activities.length, 1);
    assert.equal(activities[0].activityType, 'Loan Denial');
    assert.equal(activities[0].amount, 4500);
    assert.match(activities[0].details, /Low savings balance relative to requested amount/);
  } finally {
    ctx.restore();
  }
});

test('Pooled multi-loan repayment settles oldest active loan first (FIFO) and carries overflow to next loan', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.mockDb.collection('config').doc('global').set({
      totalBalance: 8500,
      activeLoans: 1650,
      numActiveLoans: 2,
      numPendingLoans: 0,
      totalExpectedBalance: 10150,
    });
    await ctx.mockDb.collection('summary').doc('statistics').set({
      availableTreasuryCash: 8500,
      outstandingLoans: 1650,
      pendingLoans: 0,
      approvedLoans: 2,
      clearedLoans: 0,
    });

    // Loan 1 (oldest): 500 principal -> 550 total repayable (50 profit + 500 principal)
    await ctx.mockDb.collection('loans').doc('LOAN_FIFO_1').set({
      loanId: 'LOAN_FIFO_1',
      applicantId: 'm_fifo',
      applicantName: 'Faith Wanjiku',
      amount: 500,
      principalAmount: 500,
      interestRate: 0.1,
      profitAmount: 50,
      interestAmount: 50,
      totalRepayment: 550,
      remainingPrincipal: 500,
      remainingProfit: 50,
      remainingInterest: 50,
      balanceRemaining: 550,
      status: 'APPROVED',
      createdAt: 1000,
    });

    // Loan 2 (newer): 1000 principal -> 1100 total repayable (100 profit + 1000 principal)
    await ctx.mockDb.collection('loans').doc('LOAN_FIFO_2').set({
      loanId: 'LOAN_FIFO_2',
      memberId: 'm_fifo',
      applicantName: 'Faith Wanjiku',
      amount: 1000,
      principalAmount: 1000,
      interestRate: 0.1,
      profitAmount: 100,
      interestAmount: 100,
      totalRepayment: 1100,
      remainingPrincipal: 1000,
      remainingProfit: 100,
      remainingInterest: 100,
      balanceRemaining: 1100,
      status: 'APPROVED',
      createdAt: 2000,
    });

    // Treasury after disbursing 500 + 1000 = 8500; activeLoans = 550 + 1100 = 1650
    let cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    assert.equal(cfg.totalBalance, 8500);
    assert.equal(cfg.activeLoans, 1650);
    assert.equal(cfg.numActiveLoans, 2);

    // Member pays 700 via pooled STK Push
    const stkRes = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 700,
      userId: 'm_fifo',
      memberName: 'Faith Wanjiku',
      type: 'REPAYMENT',
      loanId: 'POOLED',
    });

    const cb = await ctx.mpesaService.processStkCallback({
      Body: {
        stkCallback: {
          MerchantRequestID: stkRes.merchantRequestId,
          CheckoutRequestID: stkRes.checkoutRequestId,
          ResultCode: 0,
          ResultDesc: 'The service request is processed successfully.',
          CallbackMetadata: {
            Item: [
              { Name: 'Amount', Value: 700 },
              { Name: 'MpesaReceiptNumber', Value: 'FIFO_OVF_001' },
            ],
          },
        },
      },
    });
    assert.equal(cb.success, true);

    // Loan 1 (550 due) must be CLEARED; overflow 150 must reduce Loan 2 (100 profit + 50 principal -> 950 due)
    const loan1After = (await ctx.mockDb.collection('loans').doc('LOAN_FIFO_1').get()).data();
    const loan2After = (await ctx.mockDb.collection('loans').doc('LOAN_FIFO_2').get()).data();

    assert.equal(loan1After.status, 'CLEARED');
    assert.equal(loan1After.remainingPrincipal, 0);
    assert.equal(loan1After.remainingProfit, 0);
    assert.equal(loan1After.balanceRemaining, 0);

    assert.equal(loan2After.status, 'APPROVED');
    assert.equal(loan2After.remainingProfit, 0);
    assert.equal(loan2After.remainingPrincipal, 950);
    assert.equal(loan2After.balanceRemaining, 950);

    cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 9200);
    assert.equal(sum.availableTreasuryCash, 9200);
    assert.equal(cfg.activeLoans, 950);
    assert.equal(sum.outstandingLoans, 950);
    assert.equal(cfg.numActiveLoans, 1);

    const profile = (await ctx.mockDb.collection('member_profiles').doc('m_fifo').get()).data();
    assert.equal(profile.activeLoanId, 'LOAN_FIFO_2');
  } finally {
    ctx.restore();
  }
});

test('Pooled Clear All Loans with fractional cents rounds UP via Math.ceil and clears all active loans cleanly', async () => {
  const ctx = setupTestContext();
  try {
    await ctx.mockDb.collection('config').doc('global').set({
      totalBalance: 5000,
      activeLoans: 300.50,
      numActiveLoans: 2,
      numPendingLoans: 0,
      totalExpectedBalance: 5300.50,
    });
    await ctx.mockDb.collection('summary').doc('statistics').set({
      availableTreasuryCash: 5000,
      outstandingLoans: 300.50,
      pendingLoans: 0,
      approvedLoans: 2,
      clearedLoans: 0,
    });

    await ctx.mockDb.collection('loans').doc('LOAN_CENT_1').set({
      loanId: 'LOAN_CENT_1',
      applicantId: 'm_cents',
      applicantName: 'Peter Kamau',
      amount: 200,
      principalAmount: 200,
      profitAmount: 20,
      totalRepayment: 220,
      remainingPrincipal: 90.25,
      remainingProfit: 10.0,
      remainingInterest: 10.0,
      balanceRemaining: 100.25,
      status: 'APPROVED',
      createdAt: 1000,
    });

    await ctx.mockDb.collection('loans').doc('LOAN_CENT_2').set({
      loanId: 'LOAN_CENT_2',
      memberId: 'm_cents',
      applicantName: 'Peter Kamau',
      amount: 300,
      principalAmount: 300,
      profitAmount: 30,
      totalRepayment: 330,
      remainingPrincipal: 180.25,
      remainingProfit: 20.0,
      remainingInterest: 20.0,
      balanceRemaining: 200.25,
      status: 'APPROVED',
      createdAt: 2000,
    });

    // Pooled balance = 100.25 + 200.25 = 300.50 -> Math.ceil = 301
    const stkRes = await ctx.mpesaService.processStkPush({
      phoneNumber: '0712345678',
      amount: 300.50,
      userId: 'm_cents',
      memberName: 'Peter Kamau',
      type: 'REPAYMENT',
      loanId: 'POOLED',
    });
    const post = ctx.axiosCalls.posts.find((p) => p.url.includes('/mpesa/stkpush/v1/processrequest'));
    assert.equal(post.payload.Amount, 301);

    const cb = await ctx.mpesaService.processStkCallback({
      Body: {
        stkCallback: {
          MerchantRequestID: stkRes.merchantRequestId,
          CheckoutRequestID: stkRes.checkoutRequestId,
          ResultCode: 0,
          ResultDesc: 'The service request is processed successfully.',
          CallbackMetadata: {
            Item: [
              { Name: 'Amount', Value: 301 },
              { Name: 'MpesaReceiptNumber', Value: 'FIFO_CEIL_002' },
            ],
          },
        },
      },
    });
    assert.equal(cb.success, true);

    const l1 = (await ctx.mockDb.collection('loans').doc('LOAN_CENT_1').get()).data();
    const l2 = (await ctx.mockDb.collection('loans').doc('LOAN_CENT_2').get()).data();
    assert.equal(l1.status, 'CLEARED');
    assert.equal(l1.balanceRemaining, 0);
    assert.equal(l2.status, 'CLEARED');
    assert.equal(l2.balanceRemaining, 0);

    const cfg = (await ctx.mockDb.collection('config').doc('global').get()).data();
    const sum = (await ctx.mockDb.collection('summary').doc('statistics').get()).data();
    assert.equal(cfg.totalBalance, 5301);
    assert.equal(sum.availableTreasuryCash, 5301);
    assert.equal(cfg.activeLoans, 0);
    assert.equal(sum.outstandingLoans, 0);
    assert.equal(cfg.numActiveLoans, 0);

    const profile = (await ctx.mockDb.collection('member_profiles').doc('m_cents').get()).data();
    assert.equal(profile.activeLoanId, null);
  } finally {
    ctx.restore();
  }
});


