-- Additive rollout. Legacy JSON is retained for reconciliation. Writers running
-- the previous release are mirrored until they have drained.
ALTER TABLE schedule_occurrence
  ADD COLUMN stop_mode ENUM('INHERIT','CUSTOM') NOT NULL DEFAULT 'INHERIT',
  ADD COLUMN status ENUM('ACTIVE','CANCELLED') NOT NULL DEFAULT 'ACTIVE';

CREATE TABLE schedule_stop (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  schedule_id BIGINT NOT NULL,
  stop_position INT NOT NULL,
  name VARCHAR(120) NOT NULL,
  address VARCHAR(500), memo VARCHAR(500), kakao_place_id VARCHAR(20),
  lat DOUBLE, lng DOUBLE,
  UNIQUE KEY uq_schedule_stop_position (schedule_id, stop_position),
  FOREIGN KEY (schedule_id) REFERENCES schedule(id) ON DELETE CASCADE
);

CREATE TABLE occurrence_stop (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  occurrence_id BIGINT NOT NULL,
  stop_position INT NOT NULL,
  name VARCHAR(120) NOT NULL,
  address VARCHAR(500), memo VARCHAR(500), kakao_place_id VARCHAR(20),
  lat DOUBLE, lng DOUBLE,
  UNIQUE KEY uq_occurrence_stop_position (occurrence_id, stop_position),
  FOREIGN KEY (occurrence_id) REFERENCES schedule_occurrence(id) ON DELETE CASCADE
);

DELIMITER //
CREATE TRIGGER legacy_schedule_stop_insert AFTER INSERT ON schedule FOR EACH ROW
BEGIN
  IF (NEW.planned_stops IS NOT NULL OR NEW.planned_places IS NOT NULL) THEN
    INSERT INTO schedule_stop (schedule_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
      SELECT NEW.id, j.n-1, j.name, j.address, j.memo, j.kakao_place_id, j.lat, j.lng
    FROM JSON_TABLE(COALESCE(NEW.planned_stops, JSON_ARRAY()), '$[*]' COLUMNS (
      n FOR ORDINALITY, name VARCHAR(120) PATH '$.name' ERROR ON ERROR,
      address VARCHAR(500) PATH '$.address', memo VARCHAR(500) PATH '$.memo',
      kakao_place_id VARCHAR(20) PATH '$.kakaoPlaceId', lat DOUBLE PATH '$.lat', lng DOUBLE PATH '$.lng')) j;
    IF NEW.planned_stops IS NULL THEN
      INSERT INTO schedule_stop(schedule_id,stop_position,name)
        SELECT NEW.id,j.n-1,j.name FROM JSON_TABLE(COALESCE(NEW.planned_places, JSON_ARRAY()),'$[*]' COLUMNS (
          n FOR ORDINALITY, name VARCHAR(120) PATH '$' ERROR ON ERROR)) j;
    END IF;
  END IF;
END//
CREATE TRIGGER legacy_schedule_stop_update AFTER UPDATE ON schedule FOR EACH ROW
BEGIN
  IF (NOT (NEW.planned_stops <=> OLD.planned_stops) OR NOT (NEW.planned_places <=> OLD.planned_places)) THEN
    DELETE FROM schedule_stop WHERE schedule_id=NEW.id;
    INSERT INTO schedule_stop (schedule_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
      SELECT NEW.id, j.n-1, j.name, j.address, j.memo, j.kakao_place_id, j.lat, j.lng
    FROM JSON_TABLE(COALESCE(NEW.planned_stops, JSON_ARRAY()), '$[*]' COLUMNS (
      n FOR ORDINALITY, name VARCHAR(120) PATH '$.name' ERROR ON ERROR,
      address VARCHAR(500) PATH '$.address', memo VARCHAR(500) PATH '$.memo',
      kakao_place_id VARCHAR(20) PATH '$.kakaoPlaceId', lat DOUBLE PATH '$.lat', lng DOUBLE PATH '$.lng')) j;
    IF NEW.planned_stops IS NULL THEN
      INSERT INTO schedule_stop(schedule_id,stop_position,name)
        SELECT NEW.id,j.n-1,j.name FROM JSON_TABLE(COALESCE(NEW.planned_places, JSON_ARRAY()),'$[*]' COLUMNS (
          n FOR ORDINALITY, name VARCHAR(120) PATH '$' ERROR ON ERROR)) j;
    END IF;
  END IF;
END//
CREATE TRIGGER legacy_visit_mode_insert BEFORE INSERT ON schedule_occurrence FOR EACH ROW
BEGIN
  IF NEW.stops IS NOT NULL THEN SET NEW.stop_mode='CUSTOM'; END IF;
END//
CREATE TRIGGER legacy_visit_mode_update BEFORE UPDATE ON schedule_occurrence FOR EACH ROW
BEGIN
  IF NOT (NEW.stops <=> OLD.stops) THEN
    SET NEW.stop_mode=IF(NEW.stops IS NULL,'INHERIT','CUSTOM');
  END IF;
END//
CREATE TRIGGER legacy_occurrence_stop_insert AFTER INSERT ON schedule_occurrence FOR EACH ROW
BEGIN
  IF NEW.stops IS NOT NULL THEN
    INSERT INTO occurrence_stop (occurrence_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
      SELECT NEW.id, j.n-1, j.name, j.address, j.memo, j.kakao_place_id, j.lat, j.lng
    FROM JSON_TABLE(COALESCE(NEW.stops, JSON_ARRAY()), '$[*]' COLUMNS (
      n FOR ORDINALITY, name VARCHAR(120) PATH '$.name' ERROR ON ERROR,
      address VARCHAR(500) PATH '$.address', memo VARCHAR(500) PATH '$.memo',
      kakao_place_id VARCHAR(20) PATH '$.kakaoPlaceId', lat DOUBLE PATH '$.lat', lng DOUBLE PATH '$.lng')) j;
  END IF;
END//
CREATE TRIGGER legacy_occurrence_stop_update AFTER UPDATE ON schedule_occurrence FOR EACH ROW
BEGIN
  IF NOT (NEW.stops <=> OLD.stops) THEN
    DELETE FROM occurrence_stop WHERE occurrence_id=NEW.id;
    INSERT INTO occurrence_stop (occurrence_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
      SELECT NEW.id, j.n-1, j.name, j.address, j.memo, j.kakao_place_id, j.lat, j.lng
    FROM JSON_TABLE(COALESCE(NEW.stops, JSON_ARRAY()), '$[*]' COLUMNS (
      n FOR ORDINALITY, name VARCHAR(120) PATH '$.name' ERROR ON ERROR,
      address VARCHAR(500) PATH '$.address', memo VARCHAR(500) PATH '$.memo',
      kakao_place_id VARCHAR(20) PATH '$.kakaoPlaceId', lat DOUBLE PATH '$.lat', lng DOUBLE PATH '$.lng')) j;
  END IF;
END//
DELIMITER ;

START TRANSACTION;
-- Lock the source rows before rebuilding the projection from their current values.
SELECT id FROM schedule ORDER BY id FOR UPDATE;
SELECT id FROM schedule_occurrence ORDER BY id FOR UPDATE;
INSERT INTO schedule_occurrence(married_id,source_schedule_id,series_id,original_date,visit_date)
  SELECT married_id,id,id,schedule_date,schedule_date FROM schedule WHERE repeat_cycle='NONREPEAT'
  ON DUPLICATE KEY UPDATE id=schedule_occurrence.id;
DELETE FROM schedule_stop;
DELETE FROM occurrence_stop;
INSERT INTO schedule_stop(schedule_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
  SELECT p.id, j.n-1, j.name, j.address, j.memo, j.kakao_place_id, j.lat, j.lng
    FROM schedule p JOIN JSON_TABLE(COALESCE(p.planned_stops, JSON_ARRAY()), '$[*]' COLUMNS (
      n FOR ORDINALITY, name VARCHAR(120) PATH '$.name' ERROR ON ERROR,
      address VARCHAR(500) PATH '$.address', memo VARCHAR(500) PATH '$.memo',
      kakao_place_id VARCHAR(20) PATH '$.kakaoPlaceId', lat DOUBLE PATH '$.lat', lng DOUBLE PATH '$.lng')) j ON TRUE;
INSERT INTO occurrence_stop(occurrence_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
  SELECT p.id, j.n-1, j.name, j.address, j.memo, j.kakao_place_id, j.lat, j.lng
    FROM schedule_occurrence p JOIN JSON_TABLE(COALESCE(p.stops, JSON_ARRAY()), '$[*]' COLUMNS (
      n FOR ORDINALITY, name VARCHAR(120) PATH '$.name' ERROR ON ERROR,
      address VARCHAR(500) PATH '$.address', memo VARCHAR(500) PATH '$.memo',
      kakao_place_id VARCHAR(20) PATH '$.kakaoPlaceId', lat DOUBLE PATH '$.lat', lng DOUBLE PATH '$.lng')) j ON TRUE;
INSERT INTO schedule_stop(schedule_id,stop_position,name)
  SELECT s.id,j.n-1,j.name FROM schedule s JOIN JSON_TABLE(COALESCE(s.planned_places, JSON_ARRAY()),'$[*]' COLUMNS (
    n FOR ORDINALITY, name VARCHAR(120) PATH '$' ERROR ON ERROR)) j ON TRUE
  WHERE s.planned_stops IS NULL;
UPDATE schedule_occurrence SET stop_mode=IF(stops IS NULL,'INHERIT','CUSTOM'),
  status=IF(series_id IS NULL,'CANCELLED','ACTIVE');
COMMIT;
