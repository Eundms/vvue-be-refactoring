-- Replace Hibernate's legacy one-to-one author keys without changing stored memories.
-- Preserve the user foreign key and one contribution per author per shared memory.
SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
  AND table_name='placememory' AND index_name='idx_place_memory_author'), 'SELECT 1',
  'ALTER TABLE placememory ADD INDEX idx_place_memory_author (user_id)');
PREPARE ddl FROM @sql;
EXECUTE ddl;
DEALLOCATE PREPARE ddl;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
  AND table_name='usermemory' AND index_name='uk_memory_author'), 'SELECT 1',
  'ALTER TABLE usermemory ADD UNIQUE INDEX uk_memory_author (schedule_memory_id, user_id)');
PREPARE ddl FROM @sql;
EXECUTE ddl;
DEALLOCATE PREPARE ddl;

SET @sql = COALESCE((SELECT CONCAT('ALTER TABLE placememory DROP INDEX `', index_name, '`')
  FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='placememory'
  AND non_unique=0 GROUP BY index_name HAVING COUNT(*)=1 AND MAX(column_name)='user_id'), 'SELECT 1');
PREPARE ddl FROM @sql;
EXECUTE ddl;
DEALLOCATE PREPARE ddl;

SET @sql = COALESCE((SELECT CONCAT('ALTER TABLE usermemory DROP INDEX `', index_name, '`')
  FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='usermemory'
  AND non_unique=0 GROUP BY index_name HAVING COUNT(*)=1 AND MAX(column_name)='user_id'), 'SELECT 1');
PREPARE ddl FROM @sql;
EXECUTE ddl;
DEALLOCATE PREPARE ddl;
