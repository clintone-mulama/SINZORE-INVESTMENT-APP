const path = require('path');
require('dotenv').config({ path: path.join(__dirname, '../../.env') });

const nodeEnv = process.env.NODE_ENV || 'development';
const mpesaEnvironment = (
  process.env.MP_ENVIRONMENT || (nodeEnv === 'production' ? 'production' : 'sandbox')
).toLowerCase();

/**
 * Environment configuration reader and validator.
 */
const env = {
  // Server Config
  port: parseInt(process.env.PORT || process.env.BACKEND_PORT || '5000', 10),
  nodeEnv,
  apiBaseUrl: process.env.API_BASE_URL || 'http://localhost:5000',

  // Firebase Config
  firebase: {
    projectId: process.env.FIREBASE_PROJECT_ID || 'sinzore-investment',
    clientEmail: process.env.FIREBASE_CLIENT_EMAIL || '',
    privateKey: (process.env.FIREBASE_PRIVATE_KEY || '').replace(/\\n/g, '\n'),
    databaseUrl: process.env.FIREBASE_DATABASE_URL || 'https://sinzore-investment.firebaseio.com',
  },

  // Safaricom Daraja M-Pesa Credentials (strictly loaded from environment variables)
  mpesa: {
    developmentMode:
      process.env.MP_DEV_MODE !== undefined
        ? process.env.MP_DEV_MODE === 'true'
        : (nodeEnv !== 'production' && mpesaEnvironment !== 'production'),
    environment: mpesaEnvironment, // production | sandbox
    consumerKey: (process.env.MP_CONSUMER_KEY || '').trim(),
    consumerSecret: (process.env.MP_CONSUMER_SECRET || '').trim(),
    shortcode: (process.env.MP_SHORTCODE || '').trim(),
    partyB: (process.env.MP_PARTY_B || process.env.MP_SHORTCODE || '').trim(),
    transactionType: (process.env.MP_TRANSACTION_TYPE || 'CustomerPayBillOnline').trim(),
    passkey: (process.env.MP_PASSKEY || '').trim(),
    initiatorName: (process.env.MP_INITIATOR_NAME || '').trim(),
    securityCredential: (process.env.MP_SECURITY_CREDENTIAL || '').trim(),
    callbackUrl: (process.env.MP_CALLBACK_URL || '').trim(),
  },

  // Security & Logging
  corsOrigin: process.env.CORS_ORIGIN || '*',
  logLevel: process.env.LOG_LEVEL || 'info',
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
  if (missingVars.length > 0) {
    console.warn(`[ENV WARNING] Production Daraja mode enabled with missing environment variables: ${missingVars.join(', ')}`);
  }
}

module.exports = env;
