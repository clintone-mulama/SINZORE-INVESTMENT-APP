const { successResponse, errorResponse } = require('../utils/response');
const adminService = require('../services/admin.service');

class AdminController {
  /**
   * Permanently wipe all app data and reset counters to zero (Strict Admin only)
   */
  async wipeAllData(req, res, next) {
    try {
      if (process.env.ENABLE_DEV_TOOLS !== 'true') {
        return res.status(403).json({ error: 'Disabled in production' });
      }
      const confirmation = String(req.body?.confirmation || '').trim().toUpperCase();
      if (confirmation !== 'WIPE') {
        return errorResponse(res, 'Confirmation required.', 400);
      }

      const preserveCurrentAdmin = req.body?.preserveCurrentAdmin !== false;
      const result = await adminService.wipeAllAppData({
        adminUser: req.user,
        preserveCurrentAdmin,
      });

      return successResponse(res, result, 'App data wiped.');
    } catch (error) {
      if (error.statusCode) {
        return errorResponse(res, error.message, error.statusCode);
      }
      next(error);
    }
  }
}

module.exports = new AdminController();
