CREATE TABLE schedule_visit_plan (
  schedule_id BIGINT NOT NULL,
  visit_date VARCHAR(10) NOT NULL,
  stops JSON NOT NULL,
  PRIMARY KEY (schedule_id, visit_date),
  FOREIGN KEY (schedule_id) REFERENCES schedule(id) ON DELETE CASCADE
);
