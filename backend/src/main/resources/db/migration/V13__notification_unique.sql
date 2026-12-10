DELETE FROM app_notification
WHERE dedup_key IS NOT NULL
  AND id NOT IN (
      SELECT MIN(id)
      FROM app_notification
      WHERE dedup_key IS NOT NULL
      GROUP BY recipient_user_id, dedup_key
  );

ALTER TABLE app_notification
    ADD CONSTRAINT uk_app_notification_recipient_dedup UNIQUE (recipient_user_id, dedup_key);
