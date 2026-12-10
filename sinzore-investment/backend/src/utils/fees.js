const MIN_BUY_GOODS_AMOUNT = 1;
const MAX_BUY_GOODS_AMOUNT = 250000;

/**
 * Safaricom Buy Goods (Business Till) to Mobile Number transfer tariff bands (KES).
 */
const BUY_GOODS_TO_MOBILE_TARIFFS = Object.freeze([
  Object.freeze({ min: 1, max: 100, fee: 0 }),
  Object.freeze({ min: 101, max: 500, fee: 4 }),
  Object.freeze({ min: 501, max: 1000, fee: 7 }),
  Object.freeze({ min: 1001, max: 1500, fee: 12 }),
  Object.freeze({ min: 1501, max: 2500, fee: 17 }),
  Object.freeze({ min: 2501, max: 3500, fee: 27 }),
  Object.freeze({ min: 3501, max: 5000, fee: 29 }),
  Object.freeze({ min: 5001, max: 7500, fee: 39 }),
  Object.freeze({ min: 7501, max: 10000, fee: 45 }),
  Object.freeze({ min: 10001, max: 15000, fee: 50 }),
  Object.freeze({ min: 15001, max: 20000, fee: 53 }),
  Object.freeze({ min: 20001, max: 250000, fee: 54 }),
]);

function createFeeValidationError(message) {
  const err = new Error(message);
  err.statusCode = 400;
  return err;
}

/**
 * Normalizes a numeric KES amount to whole shillings for tariff band lookup.
 * Rounding rule: half-up to nearest whole shilling via Math.round(amount).
 */
function normalizeKesAmount(amount) {
  if (amount === null || amount === undefined || (typeof amount === 'string' && amount.trim() === '')) {
    throw createFeeValidationError('Amount is required for Buy Goods fee calculation.');
  }
  const numericAmount = Number(amount);
  if (!Number.isFinite(numericAmount) || numericAmount <= 0) {
    throw createFeeValidationError('Amount must be a finite number greater than zero.');
  }
  const normalizedAmount = Math.round(numericAmount);
  if (normalizedAmount < MIN_BUY_GOODS_AMOUNT) {
    throw createFeeValidationError(`Amount must normalize to at least KES ${MIN_BUY_GOODS_AMOUNT}.`);
  }
  if (normalizedAmount > MAX_BUY_GOODS_AMOUNT) {
    throw createFeeValidationError(
      `Amount exceeds the maximum Buy Goods to Mobile limit of KES ${MAX_BUY_GOODS_AMOUNT.toLocaleString('en-KE')}.`
    );
  }
  return normalizedAmount;
}

/**
 * Calculates the Safaricom Buy Goods (Business Till) to Mobile Number disbursement fee in KES.
 *
 * Rounding rule: Decimal amounts are normalized via Math.round(amount) (half-up to nearest whole KES)
 * prior to tariff band lookup. Rejects NaN, non-finite values, <= 0, normalized < 1, or normalized > 250,000.
 *
 * @param {number|string} amount Loan principal / transfer amount in KES
 * @returns {number} Fee in KES
 */
function calculateBuyGoodsToMobileFee(amount) {
  const normalizedAmount = normalizeKesAmount(amount);
  const band = BUY_GOODS_TO_MOBILE_TARIFFS.find(
    (entry) => normalizedAmount >= entry.min && normalizedAmount <= entry.max
  );
  if (!band) {
    throw createFeeValidationError(
      `No Buy Goods to Mobile tariff band defined for KES ${normalizedAmount}.`
    );
  }
  return band.fee;
}

module.exports = {
  MIN_BUY_GOODS_AMOUNT,
  MAX_BUY_GOODS_AMOUNT,
  BUY_GOODS_TO_MOBILE_TARIFFS,
  normalizeKesAmount,
  calculateBuyGoodsToMobileFee,
};
