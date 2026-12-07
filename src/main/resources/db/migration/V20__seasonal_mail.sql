-- Millisecond instants are UTC. scope_id = 0 identifies a shared occurrence.
CREATE TABLE IF NOT EXISTS event_campaign (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(255) NOT NULL UNIQUE,
  theme_key VARCHAR(255) NOT NULL
);
CREATE TABLE IF NOT EXISTS event_banner (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, campaign_id BIGINT NOT NULL UNIQUE,
  title VARCHAR(255) NOT NULL, FOREIGN KEY (campaign_id) REFERENCES event_campaign(id)
);
CREATE TABLE IF NOT EXISTS event_occurrence (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, campaign_id BIGINT NOT NULL, scope_id BIGINT NOT NULL,
  reference_date DATE NOT NULL, banner_starts_at BIGINT NOT NULL, banner_ends_at BIGINT NOT NULL,
  submission_starts_at BIGINT NOT NULL, submission_ends_at BIGINT NOT NULL, opens_at BIGINT NOT NULL,
  UNIQUE (campaign_id, reference_date, scope_id), FOREIGN KEY (campaign_id) REFERENCES event_campaign(id)
);
CREATE TABLE IF NOT EXISTS event_letter (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, occurrence_id BIGINT NOT NULL, couple_id BIGINT NOT NULL,
  sender_id BIGINT NOT NULL, recipient_id BIGINT NOT NULL, sender_name VARCHAR(255), recipient_name VARCHAR(255),
  body VARCHAR(2000) NOT NULL, sent_at BIGINT NOT NULL, first_opened_at BIGINT,
  UNIQUE (occurrence_id, couple_id, sender_id), INDEX (recipient_id,sent_at,id), INDEX (sender_id,sent_at,id),
  FOREIGN KEY (occurrence_id) REFERENCES event_occurrence(id)
);
ALTER TABLE notification_preferences ADD COLUMN letter_push BOOLEAN;
ALTER TABLE vvue_notification MODIFY notification_type VARCHAR(32) NOT NULL;
