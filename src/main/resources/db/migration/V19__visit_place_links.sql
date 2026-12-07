CREATE TABLE IF NOT EXISTS visit_place_link (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  memory_id BIGINT NOT NULL,
  source_id BIGINT NOT NULL,
  kakao_id BIGINT,
  name VARCHAR(150),
  address VARCHAR(500),
  longitude DECIMAL(20,17),
  latitude DECIMAL(20,17),
  UNIQUE KEY uq_visit_place_link (memory_id,source_id),
  FOREIGN KEY (memory_id) REFERENCES schedulememory(id) ON DELETE CASCADE,
  FOREIGN KEY (source_id) REFERENCES place(id) ON DELETE CASCADE
);
