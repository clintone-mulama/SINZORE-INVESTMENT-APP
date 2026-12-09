const { successResponse, errorResponse } = require('../utils/response');
const notificationService = require('../services/notification.service');

class NotificationsController {
  /**
   * Get user notifications
   */
  async getUserNotifications(req, res, next) {
    try {
      const userId = req.user.uid;
      const role = req.user.role || 'MEMBER';
      const { limit } = req.query;

      const notifications = await notificationService.getUserNotifications({
        userId,
        role,
        limit,
      });

      return successResponse(res, notifications, 'Notifications retrieved');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Get unread count
   */
  async getUnreadCount(req, res, next) {
    try {
      const userId = req.user.uid;
      const role = req.user.role || 'MEMBER';

      const unreadCount = await notificationService.getUnreadCount({ userId, role });
      return successResponse(res, { unreadCount }, 'Unread count retrieved');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Mark single notification as read
   */
  async markAsRead(req, res, next) {
    try {
      const { id } = req.params;
      const result = await notificationService.markAsRead(id);
      return successResponse(res, result, 'Notification marked as read');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Mark all notifications as read
   */
  async markAllAsRead(req, res, next) {
    try {
      const userId = req.user.uid;
      const role = req.user.role || 'MEMBER';

      const result = await notificationService.markAllAsRead({ userId, role });
      return successResponse(res, result, 'All notifications marked as read');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Update an announcement notification (Strict Admin only)
   */
  async updateNotification(req, res, next) {
    try {
      const { id } = req.params;
      const { title, message } = req.body || {};
      const cleanTitle = typeof title === 'string' ? title.trim() : '';
      const cleanMessage = typeof message === 'string' ? message.trim() : '';

      if (!id || (!cleanTitle && !cleanMessage)) {
        return errorResponse(res, 'Announcement ID and non-empty title or message are required', 400);
      }

      const userRole = String(req.user?.role || 'MEMBER').toUpperCase();
      if (userRole !== 'ADMIN') {
        return errorResponse(res, 'Forbidden: Only Administrators can edit announcements', 403);
      }

      const existing = await notificationService.getNotificationById(id);
      if (!existing) {
        return errorResponse(res, 'Notification not found', 404);
      }

      if (String(existing.type || '').toLowerCase() !== 'announcement') {
        return errorResponse(res, 'System-generated notifications cannot be edited or deleted', 403);
      }

      const updated = await notificationService.updateNotification(id, {
        title: cleanTitle,
        message: cleanMessage,
        updatedBy: req.user?.uid,
      });

      const firebaseService = require('../services/firebase.service');
      await firebaseService.logAuditEvent({
        action: 'UPDATE_ANNOUNCEMENT',
        userId: req.user?.uid,
        userEmail: req.user?.email,
        details: { notificationId: id, title: updated.title },
      });

      return successResponse(res, updated, 'Announcement updated');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Delete an announcement notification permanently (Strict Admin only; system notifications are immutable)
   */
  async deleteNotification(req, res, next) {
    try {
      const { id } = req.params;
      if (!id || !String(id).trim()) {
        return errorResponse(res, 'Notification ID is required', 400);
      }

      const userRole = String(req.user?.role || 'MEMBER').toUpperCase();
      if (userRole !== 'ADMIN') {
        return errorResponse(res, 'Forbidden: Only Administrators can delete announcements', 403);
      }

      const existing = await notificationService.getNotificationById(id);
      if (!existing) {
        return errorResponse(res, 'Notification not found', 404);
      }

      if (String(existing.type || '').toLowerCase() !== 'announcement') {
        return errorResponse(res, 'System-generated notifications cannot be edited or deleted', 403);
      }

      const result = await notificationService.deleteNotification(id);

      const firebaseService = require('../services/firebase.service');
      await firebaseService.logAuditEvent({
        action: 'DELETE_ANNOUNCEMENT',
        userId: req.user?.uid,
        userEmail: req.user?.email,
        details: { notificationId: id, type: existing.type },
      });

      return successResponse(res, result, 'Announcement deleted');
    } catch (error) {
      next(error);
    }
  }

  /**
   * Broadcast notification (Admin / Treasurer)
   */
  async broadcastNotification(req, res, next) {
    try {
      const { recipientRole, title, message, type, metadata } = req.body;
      if (!title || !message) {
        return errorResponse(res, 'Title and message are required for broadcast', 400);
      }

      const result = await notificationService.broadcastNotification({
        recipientRole: recipientRole || 'ALL_MEMBERS',
        title,
        message,
        type: type || 'SYSTEM_ALERT',
        metadata,
      });

      return successResponse(res, result, 'Broadcast notification sent');
    } catch (error) {
      next(error);
    }
  }
}

module.exports = new NotificationsController();
