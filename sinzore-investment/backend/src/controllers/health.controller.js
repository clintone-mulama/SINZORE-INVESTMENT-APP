const { successResponse } = require('../utils/response');
const healthService = require('../services/health.service');
const darajaClient = require('../mpesa/daraja');
const { warmUserAuthFromHeader } = require('../middleware/auth');

class HealthController {
  /**
   * Comprehensive System Health Endpoint (supports ?warmup=1 fast non-blocking pre-warm)
   */
  async getSystemHealth(req, res, next) {
    try {
      const warmupFlag = String(req.query?.warmup || '').toLowerCase();
      if (warmupFlag === '1' || warmupFlag === 'true') {
        const isTokenFresh =
          Boolean(darajaClient.accessToken) &&
          Date.now() < darajaClient.tokenExpiresAt - 300000;
        if (!isTokenFresh) {
          darajaClient.warmAccessToken().catch(() => {});
        }
        if (req.headers?.authorization) {
          warmUserAuthFromHeader(req.headers.authorization);
        }
        return successResponse(
          res,
          {
            serverStatus: 'WARM',
            darajaTokenCached: Boolean(darajaClient.accessToken),
          },
          'Warm-up acknowledged'
        );
      }

      const status = await healthService.getSystemHealthStatus();
      return successResponse(res, status, 'System health evaluation completed');
    } catch (error) {
      next(error);
    }
  }
}

module.exports = new HealthController();
