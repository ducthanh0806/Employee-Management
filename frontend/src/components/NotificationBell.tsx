import { useCallback, useEffect, useRef, useState, type MouseEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiException } from '../api/employeeApi';
import {
  deleteNotification,
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  NOTIFICATIONS_REFRESH_EVENT,
} from '../api/notificationApi';
import { useLanguage } from '../context/LanguageContext';
import type { NotificationItem, NotificationType } from '../types/notification';

function getNotificationBadgeClass(type: NotificationType): string {
  switch (type) {
    case 'MISSING_CHECK_IN':
    case 'MISSING_CHECK_OUT':
    case 'PASSWORD_RESET_REQUEST':
      return 'badge-warning';
    case 'LEAVE_APPROVED':
    case 'PAYROLL_FINALIZED':
      return 'badge-active';
    case 'LEAVE_REJECTED':
      return 'badge-resigned';
    case 'LEAVE_REQUEST_PENDING':
      return 'badge-count';
    case 'CALENDAR_NOTE':
    default:
      return 'badge-muted';
  }
}

export function NotificationBell() {
  const { t } = useLanguage();
  const navigate = useNavigate();
  const containerRef = useRef<HTMLDivElement>(null);

  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [unreadCount, setUnreadCount] = useState(0);
  const [items, setItems] = useState<NotificationItem[]>([]);

  const loadNotifications = useCallback(async () => {
    try {
      const res = await fetchNotifications(30);
      setUnreadCount(res.unreadCount);
      setItems(res.items);
      setError(null);
    } catch (err) {
      setError(err instanceof ApiException ? err.message : t('notifications.loadError'));
    }
  }, [t]);

  useEffect(() => {
    setLoading(true);
    void loadNotifications().finally(() => setLoading(false));

    const handleRefresh = () => {
      void loadNotifications();
    };
    const handleVisibilityChange = () => {
      if (!document.hidden) {
        void loadNotifications();
      }
    };
    window.addEventListener(NOTIFICATIONS_REFRESH_EVENT, handleRefresh);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    const timer = window.setInterval(() => {
      if (!document.hidden) {
        void loadNotifications();
      }
    }, 60000);

    return () => {
      window.removeEventListener(NOTIFICATIONS_REFRESH_EVENT, handleRefresh);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.clearInterval(timer);
    };
  }, [loadNotifications]);

  useEffect(() => {
    if (!open) return;
    const handleOutsideClick = (event: globalThis.MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutsideClick);
    document.addEventListener('keydown', handleEscape);
    return () => {
      document.removeEventListener('mousedown', handleOutsideClick);
      document.removeEventListener('keydown', handleEscape);
    };
  }, [open]);

  const handleToggle = () => {
    const nextOpen = !open;
    setOpen(nextOpen);
    if (nextOpen) {
      void loadNotifications();
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await markAllNotificationsRead();
      setItems((prev) =>
        prev.map((item) => (item.read ? item : { ...item, read: true })),
      );
      setUnreadCount(0);
    } catch {
      // Ignore transient errors
    }
  };

  const handleItemClick = async (item: NotificationItem) => {
    if (!item.read) {
      setItems((prev) =>
        prev.map((x) => (x.id === item.id ? { ...x, read: true } : x)),
      );
      setUnreadCount((prev) => Math.max(0, prev - 1));
      try {
        await markNotificationRead(item.id);
      } catch {
        // Ignore transient read-sync failure
      }
    }
    setOpen(false);
    if (item.type === 'MISSING_CHECK_IN' || item.type === 'MISSING_CHECK_OUT') {
      navigate('/attendance');
    } else if (item.type === 'PASSWORD_RESET_REQUEST') {
      navigate(item.linkUrl || '/password-requests');
    } else if (item.linkUrl) {
      navigate(item.linkUrl);
    }
  };

  const handleDelete = async (e: MouseEvent, item: NotificationItem) => {
    e.stopPropagation();
    try {
      await deleteNotification(item.id);
      setItems((prev) => prev.filter((x) => x.id !== item.id));
      if (!item.read) {
        setUnreadCount((prev) => Math.max(0, prev - 1));
      }
    } catch {
      // Ignore transient delete errors
    }
  };

  const bellAriaLabel =
    unreadCount > 0
      ? t('notifications.bellAriaUnread', { count: unreadCount })
      : t('notifications.title');

  return (
    <div className="notification-bell" ref={containerRef}>
      <button
        type="button"
        className={`btn btn-outlined btn-sm notification-bell-btn ${open ? 'open' : ''}`}
        onClick={handleToggle}
        title={bellAriaLabel}
        aria-label={bellAriaLabel}
        aria-expanded={open}
      >
        <svg
          width="16"
          height="16"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          aria-hidden="true"
        >
          <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
          <path d="M13.73 21a2 2 0 0 1-3.46 0" />
        </svg>
        {unreadCount > 0 && (
          <span className="notification-bell-dot" aria-hidden="true" />
        )}
      </button>

      {open && (
        <div className="notification-popover" role="dialog" aria-label={t('notifications.title')}>
          <div className="notification-popover-header">
            <div className="notification-popover-title-group">
              <strong>{t('notifications.title')}</strong>
              {unreadCount > 0 && (
                <span className="badge badge-count notification-unread-count">
                  {t('notifications.unreadBadge', { count: unreadCount })}
                </span>
              )}
            </div>
            {unreadCount > 0 && (
              <button
                type="button"
                className="link-button notification-mark-all-btn"
                onClick={handleMarkAllRead}
              >
                {t('notifications.markAllRead')}
              </button>
            )}
          </div>

          {error && <div className="notification-popover-error">{error}</div>}

          <div className="notification-list">
            {loading && items.length === 0 ? (
              <div className="notification-empty">{t('common.loading')}</div>
            ) : items.length === 0 ? (
              <div className="notification-empty">{t('notifications.empty')}</div>
            ) : (
              items.map((item) => (
                <div
                  key={item.id}
                  role="button"
                  tabIndex={0}
                  className={`notification-item ${item.read ? 'is-read' : 'is-unread'}`}
                  onClick={() => void handleItemClick(item)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') {
                      e.preventDefault();
                      void handleItemClick(item);
                    }
                  }}
                >
                  <div className="notification-item-top">
                    <span className={`badge ${getNotificationBadgeClass(item.type)}`}>
                      {t(`notifications.type.${item.type}`)}
                    </span>
                    <div className="notification-item-meta">
                      {!item.read && <span className="notification-unread-dot" />}
                      <button
                        type="button"
                        className="notification-delete-btn"
                        title={t('common.delete')}
                        aria-label={t('common.delete')}
                        onClick={(e) => void handleDelete(e, item)}
                      >
                        ×
                      </button>
                    </div>
                  </div>
                  <div className="notification-item-title">{item.title}</div>
                  <div className="notification-item-message">{item.message}</div>
                  <div className="notification-item-time">
                    {item.createdAt ? item.createdAt.replace('T', ' ').slice(0, 16) : ''}
                  </div>
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
}
