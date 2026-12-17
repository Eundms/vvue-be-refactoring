ALTER TABLE married ADD COLUMN home_photo_since DATETIME(6) NULL;
CREATE TABLE home_photo_period (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  married_id BIGINT NOT NULL,
  picture_id BIGINT NOT NULL,
  started_at DATETIME(6) NULL,
  ended_at DATETIME(6) NOT NULL,
  INDEX ix_home_period (married_id, id),
  FOREIGN KEY (married_id) REFERENCES married(id) ON DELETE CASCADE,
  FOREIGN KEY (picture_id) REFERENCES picture(id)
);
