CREATE TABLE IF NOT EXISTS push_device (
  id VARCHAR(64) PRIMARY KEY, user_id BIGINT NOT NULL, endpoint VARCHAR(2048) NOT NULL,
  public_key VARCHAR(100) NOT NULL, auth VARCHAR(32) NOT NULL, INDEX (user_id)
);
CREATE TABLE IF NOT EXISTS push_delivery (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, device_id VARCHAR(64) NOT NULL, notification_id BIGINT NOT NULL,
  attempts INT NOT NULL, available_at DATETIME(6) NOT NULL, INDEX (available_at),
  FOREIGN KEY (device_id) REFERENCES push_device(id) ON DELETE CASCADE
);
