-- Apply before enabling the new API. NULL owner = shared, NULL start = all day.
-- Existing records and legacy inserts retain their original meaning.
ALTER TABLE schedule
  ADD COLUMN personal_owner_id BIGINT NULL,
  ADD COLUMN start_time TIME NULL,
  ADD COLUMN end_time TIME NULL,
  ALGORITHM=INSTANT;
