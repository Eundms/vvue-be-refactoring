CREATE TABLE IF NOT EXISTS map_place_link (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  married_id BIGINT NOT NULL,
  source_id BIGINT NOT NULL,
  kakao_id BIGINT NOT NULL,
  name VARCHAR(150) NOT NULL,
  address VARCHAR(500),
  longitude DECIMAL(20,17) NOT NULL,
  latitude DECIMAL(20,17) NOT NULL,
  UNIQUE KEY uq_map_link_source (married_id,source_id),
  FOREIGN KEY (married_id) REFERENCES married(id) ON DELETE CASCADE,
  FOREIGN KEY (source_id) REFERENCES place(id) ON DELETE CASCADE
);
