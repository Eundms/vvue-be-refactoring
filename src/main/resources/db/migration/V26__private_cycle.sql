CREATE TABLE private_cycle (
  owner_id BIGINT PRIMARY KEY,
  revision BIGINT NOT NULL,
  payload LONGTEXT NOT NULL,
  FOREIGN KEY (owner_id) REFERENCES user(id) ON DELETE CASCADE
);
