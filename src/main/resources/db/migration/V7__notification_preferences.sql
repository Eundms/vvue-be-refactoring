CREATE TABLE notification_preferences (
  user_id BIGINT PRIMARY KEY,
  reminder_mask INT NOT NULL DEFAULT 130
);
