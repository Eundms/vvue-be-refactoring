ALTER TABLE notification_preferences ADD activity_mask INT;
ALTER TABLE vvue_notification ADD activity_group VARCHAR(255), ADD INDEX ix_peer_activity(receiver_id,activity_group,created_at);
