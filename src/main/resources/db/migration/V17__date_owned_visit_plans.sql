-- Run with schedule writers drained. The marker and all backfill writes commit together.
-- V16 source tables are retained as a read-only migration baseline.
CREATE TABLE IF NOT EXISTS schedule_rule (
  schedule_id BIGINT NOT NULL, rule_position INT NOT NULL,
  effective_from DATE NOT NULL, effective_until DATE,
  frequency ENUM('MONTHLY','YEARLY','NONREPEAT') NOT NULL,
  PRIMARY KEY(schedule_id,rule_position),
  FOREIGN KEY(schedule_id) REFERENCES schedule(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS visit_stop (
  occurrence_id BIGINT NOT NULL, stop_position INT NOT NULL,
  name VARCHAR(120) NOT NULL, address VARCHAR(500), memo VARCHAR(500),
  kakao_place_id VARCHAR(20), lat DOUBLE, lng DOUBLE,
  PRIMARY KEY(occurrence_id,stop_position),
  FOREIGN KEY(occurrence_id) REFERENCES schedule_occurrence(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS vvue_schema_migration (
  version_number INT PRIMARY KEY, applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
START TRANSACTION;
-- A second execution fails before changing any data.
INSERT INTO vvue_schema_migration(version_number) VALUES (17);
INSERT INTO schedule_rule(schedule_id,rule_position,effective_from,effective_until,frequency)
  SELECT id,0,schedule_date,repeat_through,repeat_cycle FROM schedule
  WHERE repeat_cycle IN ('MONTHLY','YEARLY') AND (repeat_through IS NULL OR repeat_through>=schedule_date);
INSERT INTO schedule_occurrence(married_id,source_schedule_id,series_id,original_date,visit_date)
  SELECT s.married_id,s.id,s.id,s.schedule_date,s.schedule_date FROM schedule s
  WHERE NOT EXISTS(SELECT 1 FROM schedule_occurrence o WHERE o.series_id=s.id AND o.visit_date=s.schedule_date)
  ON DUPLICATE KEY UPDATE id=schedule_occurrence.id;
-- Keep explicitly empty plans empty, and keep each author's original place data untouched.
INSERT INTO visit_stop(occurrence_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
  SELECT o.id,t.stop_position,t.name,t.address,t.memo,t.kakao_place_id,t.lat,t.lng
  FROM schedule_occurrence o JOIN occurrence_stop t ON t.occurrence_id=o.id WHERE o.stop_mode='CUSTOM';
INSERT INTO visit_stop(occurrence_id,stop_position,name,address,memo,kakao_place_id,lat,lng)
  SELECT o.id,t.stop_position,t.name,t.address,t.memo,t.kakao_place_id,t.lat,t.lng
  FROM schedule_occurrence o JOIN schedule s ON s.id=o.series_id JOIN schedule_stop t ON t.schedule_id=s.id
  WHERE o.stop_mode='INHERIT' AND (o.visit_date=s.schedule_date OR
    o.visit_date<=DATE(UTC_TIMESTAMP()+INTERVAL 9 HOUR) OR
    EXISTS(SELECT 1 FROM schedulememory m WHERE m.occurrence_id=o.id));
CREATE TEMPORARY TABLE expected_plan AS
SELECT o.id AS occurrence_id,t.stop_position,t.name,t.address,t.memo,t.kakao_place_id,t.lat,t.lng
FROM schedule_occurrence o JOIN occurrence_stop t ON t.occurrence_id=o.id WHERE o.stop_mode='CUSTOM'
UNION ALL
SELECT o.id,t.stop_position,t.name,t.address,t.memo,t.kakao_place_id,t.lat,t.lng
FROM schedule_occurrence o JOIN schedule s ON o.series_id=s.id JOIN schedule_stop t ON t.schedule_id=s.id
WHERE o.stop_mode='INHERIT' AND (o.visit_date=s.schedule_date OR o.visit_date<=DATE(UTC_TIMESTAMP()+INTERVAL 9 HOUR) OR EXISTS(SELECT 1 FROM schedulememory m WHERE m.occurrence_id=o.id));
SELECT (SELECT COUNT(*) FROM expected_plan) expected_stops,(SELECT COUNT(*) FROM visit_stop) stored_stops;
CREATE TEMPORARY TABLE migration_assertion (valid TINYINT CHECK(valid=1));
INSERT INTO migration_assertion VALUES ((SELECT COUNT(*) FROM expected_plan)=(SELECT COUNT(*) FROM visit_stop));
INSERT INTO migration_assertion SELECT NOT EXISTS(SELECT 1 FROM expected_plan e LEFT JOIN visit_stop v ON v.occurrence_id=e.occurrence_id AND v.stop_position=e.stop_position WHERE v.occurrence_id IS NULL OR NOT ((BINARY e.name <=> BINARY v.name) AND (BINARY e.address <=> BINARY v.address) AND (BINARY e.memo <=> BINARY v.memo) AND (e.kakao_place_id <=> v.kakao_place_id) AND (e.lat <=> v.lat) AND (e.lng <=> v.lng)));
INSERT INTO migration_assertion SELECT NOT EXISTS(SELECT 1 FROM schedule s LEFT JOIN schedule_occurrence o ON o.series_id=s.id AND o.visit_date=s.schedule_date WHERE o.id IS NULL);
INSERT INTO migration_assertion SELECT NOT EXISTS(SELECT 1 FROM schedulememory m LEFT JOIN schedule_occurrence o ON m.occurrence_id=o.id WHERE o.id IS NULL);
INSERT INTO migration_assertion SELECT NOT EXISTS(SELECT 1 FROM schedule s LEFT JOIN schedule_rule r ON s.id=r.schedule_id AND r.rule_position=0 WHERE s.repeat_cycle<>'NONREPEAT' AND (s.repeat_through IS NULL OR s.repeat_through>=s.schedule_date) AND (r.schedule_id IS NULL OR NOT (r.effective_until <=> s.repeat_through) OR r.effective_from<>s.schedule_date OR r.frequency<>s.repeat_cycle));
DROP TEMPORARY TABLE migration_assertion, expected_plan;
COMMIT;
