UPDATE app_notification
SET type = 'LEAVE_REJECTED'
WHERE type = 'LEAVE_APPROVED'
  AND dedup_key LIKE 'LEAVE_REJECTED:%';
