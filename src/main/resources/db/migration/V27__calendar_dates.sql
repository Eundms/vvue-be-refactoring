CREATE TABLE IF NOT EXISTS cycle_setting (
  owner_id BIGINT PRIMARY KEY,
  revision BIGINT NOT NULL,
  interval_days INT NOT NULL,
  duration_days INT NOT NULL,
  auto_interval BOOLEAN NOT NULL,
  auto_duration BOOLEAN NOT NULL,
  FOREIGN KEY (owner_id) REFERENCES user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS cycle_record (
  owner_id BIGINT NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE,
  PRIMARY KEY (owner_id, start_date),
  CHECK (end_date IS NULL OR end_date >= start_date),
  FOREIGN KEY (owner_id) REFERENCES cycle_setting(owner_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS cycle_sharing (
  owner_id BIGINT PRIMARY KEY,
  link_id BIGINT NOT NULL,
  confirmed BOOLEAN NOT NULL,
  share_actual BOOLEAN NOT NULL,
  share_periods BOOLEAN NOT NULL,
  share_ovulation BOOLEAN NOT NULL,
  share_fertile BOOLEAN NOT NULL,
  held_anchor DATE,
  held_interval INT,
  held_duration INT,
  held_variable BOOLEAN,
  hold_through DATE,
  FOREIGN KEY (owner_id) REFERENCES cycle_setting(owner_id) ON DELETE CASCADE
);
