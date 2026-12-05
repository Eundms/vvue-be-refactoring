CREATE TABLE schedule_occurrence (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  married_id BIGINT NOT NULL,
  source_schedule_id BIGINT NOT NULL,
  series_id BIGINT NULL,
  original_date DATE NOT NULL,
  visit_date DATE NOT NULL,
  stops JSON NULL,
  UNIQUE KEY uq_visit_origin (married_id, source_schedule_id, original_date),
  KEY ix_visit_date (married_id, visit_date),
  FOREIGN KEY (series_id) REFERENCES schedule(id) ON DELETE SET NULL
);

ALTER TABLE schedulememory ADD COLUMN occurrence_id BIGINT NULL,
  ADD UNIQUE KEY uq_memory_occurrence (occurrence_id),
  ADD CONSTRAINT fk_memory_occurrence FOREIGN KEY (occurrence_id) REFERENCES schedule_occurrence(id);

-- Keep legacy writers compatible during a rolling deployment.
DELIMITER //
CREATE TRIGGER memory_attach_occurrence BEFORE INSERT ON schedulememory FOR EACH ROW
BEGIN
  IF NEW.occurrence_id IS NULL THEN
    INSERT INTO schedule_occurrence(married_id, source_schedule_id, series_id, original_date, visit_date)
      SELECT NEW.married_id, NEW.schedule_id, s.id, NEW.schedule_date, NEW.schedule_date
      FROM (SELECT 1) seed LEFT JOIN schedule s ON s.id=NEW.schedule_id AND s.married_id=NEW.married_id
      ON DUPLICATE KEY UPDATE id=schedule_occurrence.id;
    SET NEW.occurrence_id = (SELECT id FROM schedule_occurrence WHERE married_id=NEW.married_id
      AND source_schedule_id=NEW.schedule_id AND original_date=NEW.schedule_date);
  END IF;
END//
DELIMITER ;

CREATE TRIGGER plan_create_occurrence AFTER INSERT ON schedule_visit_plan FOR EACH ROW
  INSERT INTO schedule_occurrence(married_id, source_schedule_id, series_id, original_date, visit_date, stops)
  SELECT married_id, id, id, NEW.visit_date, NEW.visit_date, NEW.stops FROM schedule WHERE id=NEW.schedule_id
  ON DUPLICATE KEY UPDATE stops=NEW.stops;

CREATE TRIGGER plan_update_occurrence AFTER UPDATE ON schedule_visit_plan FOR EACH ROW
  UPDATE schedule_occurrence SET stops=NEW.stops WHERE series_id=NEW.schedule_id AND original_date=NEW.visit_date;

START TRANSACTION;
INSERT INTO schedule_occurrence(married_id, source_schedule_id, series_id, original_date, visit_date, stops)
  SELECT s.married_id, s.id, s.id, p.visit_date, p.visit_date, p.stops
  FROM schedule_visit_plan p JOIN schedule s ON s.id=p.schedule_id
  ON DUPLICATE KEY UPDATE id=schedule_occurrence.id;

INSERT INTO schedule_occurrence(married_id, source_schedule_id, series_id, original_date, visit_date)
  SELECT m.married_id, m.schedule_id, s.id, m.schedule_date, m.schedule_date
  FROM schedulememory m LEFT JOIN schedule s ON s.id=m.schedule_id AND s.married_id=m.married_id
  ON DUPLICATE KEY UPDATE id=schedule_occurrence.id;

UPDATE schedulememory m JOIN schedule_occurrence o ON o.married_id=m.married_id
  AND o.source_schedule_id=m.schedule_id AND o.original_date=m.schedule_date
  SET m.occurrence_id=o.id WHERE m.occurrence_id IS NULL;
COMMIT;
ALTER TABLE schedulememory MODIFY occurrence_id BIGINT NOT NULL;
