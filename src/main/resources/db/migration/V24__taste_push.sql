ALTER TABLE notification_preferences ADD COLUMN taste_push BOOLEAN;
ALTER TABLE vvue_notification MODIFY notification_type VARCHAR(32) NOT NULL;
