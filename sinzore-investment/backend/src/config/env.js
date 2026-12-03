const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '../../.env') });

function cleanEnv(value, fallback = '') {
  const raw = value !== undefined && value !== null ? String(value).trim() : '';
  const unquoted = raw.replace(/^(['"])(.*)\1$/, '$2').trim();
  return unquoted || fallback;
}

const nodeEnv = cleanEnv(process.env.NODE_ENV, 'development');
const mpesaEnvironment = cleanEnv(
  process.env.MP_ENVIRONMENT,
  nodeEnv === 'production' ? 'production' : 'sandbox'
).toLowerCase();

const firebaseProjectId = cleanEnv(process.env.FIREBASE_PROJECT_ID, 'investment-platform-e1133');
const mpesaShortcode = cleanEnv(process.env.MP_SHORTCODE);
const mpesaPartyB = cleanEnv(process.env.MP_PARTY_B) || mpesaShortcode;
const mpesaTransactionType = cleanEnv(process.env.MP_TRANSACTION_TYPE, 'CustomerBuyGoodsOnline');

/**
 * Environment configuration reader and validator.
 */
const env = {
  // Server Config
  port: parseInt(cleanEnv(process.env.PORT || process.env.BACKEND_PORT, '5000'), 10),
  nodeEnv,
  apiBaseUrl: cleanEnv(
    process.env.API_BASE_URL,
    nodeEnv === 'production' ? 'https://sinzore-backend-v2.onrender.com' : 'http://localhost:5000'
  ),

  // Firebase Config
  firebase: {
    projectId: firebaseProjectId,
    clientEmail: cleanEnv(process.env.FIREBASE_CLIENT_EMAIL),
    privateKey: cleanEnv(process.env.FIREBASE_PRIVATE_KEY).replace(/\\n/g, '\n'),
    databaseUrl: cleanEnv(process.env.FIREBASE_DATABASE_URL, `https://${firebaseProjectId}.firebaseio.com`),
  },

  // Safaricom Daraja M-Pesa Credentials (strictly loaded from environment variables)
  mpesa: {
    developmentMode:
      process.env.MP_DEV_MODE !== undefined
        ? cleanEnv(process.env.MP_DEV_MODE).toLowerCase() === 'true'
        : (nodeEnv !== 'production' && mpesaEnvironment !== 'production'),
    environment: mpesaEnvironment, // production | sandbox
    consumerKey: cleanEnv(process.env.MP_CONSUMER_KEY),
    consumerSecret: cleanEnv(process.env.MP_CONSUMER_SECRET),
    shortcode: mpesaShortcode,
    partyB: mpesaPartyB,
    transactionType: mpesaTransactionType,
    passkey: cleanEnv(process.env.MP_PASSKEY),
    initiatorName: cleanEnv(process.env.MP_INITIATOR_NAME),
    securityCredential: cleanEnv(process.env.MP_SECURITY_CREDENTIAL),
    callbackUrl: cleanEnv(process.env.MP_CALLBACK_URL),
  },

  // Security & Logging
  corsOrigin: cleanEnv(process.env.CORS_ORIGIN, '*'),
  logLevel: cleanEnv(process.env.LOG_LEVEL, 'info'),
};

// Startup validation (logs only missing variable names, never secret values)
const isProd = env.nodeEnv === 'production' || env.mpesa.environment === 'production';
if (isProd && !env.mpesa.developmentMode) {
  const missingVars = [];
  if (!env.mpesa.consumerKey) missingVars.push('MP_CONSUMER_KEY');
  if (!env.mpesa.consumerSecret) missingVars.push('MP_CONSUMER_SECRET');
  if (!env.mpesa.shortcode) missingVars.push('MP_SHORTCODE');
  if (!env.mpesa.passkey) missingVars.push('MP_PASSKEY');
  if (!env.mpesa.callbackUrl) missingVars.push('MP_CALLBACK_URL');
  if (env.mpesa.transactionType === 'CustomerBuyGoodsOnline' && !cleanEnv(process.env.MP_PARTY_B)) {
    missingVars.push('MP_PARTY_B');
  }
  if (missingVars.length > 0) {
    console.warn(`[ENV WARNING] Production Daraja mode enabled with missing environment variables: ${missingVars.join(', ')}`);
  }
}

if (env.nodeEnv === 'production') {
  const missingFirebaseVars = [];
  if (!env.firebase.clientEmail) missingFirebaseVars.push('FIREBASE_CLIENT_EMAIL');
  if (!env.firebase.privateKey) missingFirebaseVars.push('FIREBASE_PRIVATE_KEY');
  if (missingFirebaseVars.length > 0) {
    console.warn(`[ENV WARNING] Production Firebase Admin SDK missing variables: ${missingFirebaseVars.join(', ')}`);
  }
}

module.exports = env;
