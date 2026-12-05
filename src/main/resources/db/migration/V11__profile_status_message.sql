-- Existing installations may already have the column from Hibernate's schema update.
SET @ddl = IF(EXISTS (
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'user' AND column_name = 'status_message'
), 'SELECT 1', 'ALTER TABLE `user` ADD COLUMN status_message VARCHAR(80) NULL');
PREPARE profile_status_ddl FROM @ddl;
EXECUTE profile_status_ddl;
DEALLOCATE PREPARE profile_status_ddl;
