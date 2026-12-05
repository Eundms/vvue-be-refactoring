-- Run after the UTC application rollout has created the new audit columns.
-- Earlier VVUE audit fields were written as Seoul wall time. Leave the originals intact.
SET time_zone = '+00:00';
START TRANSACTION;
UPDATE `user` SET created_at_utc = CONVERT_TZ(created_at, '+09:00', '+00:00')
WHERE created_at_utc IS NULL AND created_at IS NOT NULL;
UPDATE `user` SET modified_at_utc = CONVERT_TZ(modified_at, '+09:00', '+00:00')
WHERE modified_at_utc IS NULL AND modified_at IS NOT NULL;
UPDATE `placememory` SET created_at_utc = CONVERT_TZ(created_at, '+09:00', '+00:00')
WHERE created_at_utc IS NULL AND created_at IS NOT NULL;
UPDATE `schedulememory` SET created_at_utc = CONVERT_TZ(created_at, '+09:00', '+00:00')
WHERE created_at_utc IS NULL AND created_at IS NOT NULL;
UPDATE `vvue_notification` SET created_at_utc = CONVERT_TZ(created_at, '+09:00', '+00:00')
WHERE created_at_utc IS NULL AND created_at IS NOT NULL;
COMMIT;
