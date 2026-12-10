const { errorResponse } = require('../utils/response');
const logger = require('../utils/logger');

/**
 * Global error handler middleware for Express
 */
function errorHandler(err, req, res, next) {
  const statusCode = err.statusCode || err.status || 500;
  const message = err.message || 'Something went wrong.';

  logger.error(`[SERVER ERROR] ${req.method} ${req.path} - ${statusCode} - ${message}`, {
    stack: err.stack,
    body: req.body,
  });

  return errorResponse(
    res,
    statusCode >= 500 ? 'Something went wrong.' : message,
    statusCode,
    null
  );
}

/**
 * Handler for 404 Not Found routes
 */
function notFoundHandler(req, res) {
  return errorResponse(res, 'Not found.', 404);
}

module.exports = {
  errorHandler,
  notFoundHandler,
};
