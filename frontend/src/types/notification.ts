export type NotificationType =
  | 'MISSING_CHECK_IN'
  | 'MISSING_CHECK_OUT'
  | 'LEAVE_APPROVED'
  | 'LEAVE_REJECTED'
  | 'LEAVE_REQUEST_PENDING'
  | 'CALENDAR_NOTE'
  | 'PAYROLL_FINALIZED'
  | 'PASSWORD_RESET_REQUEST';

export interface NotificationItem {
  id: number;
  type: NotificationType;
  title: string;
  message: string;
  linkUrl: string | null;
  read: boolean;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationListResponse {
  unreadCount: number;
  items: NotificationItem[];
}
