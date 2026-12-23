-- Apply manually to a dedicated test database first. Existing rows retain NULL.
-- MySQL permits multiple NULL values in a unique index, preserving V1 direct writes.
ALTER TABLE learning_task ADD COLUMN operation_id VARCHAR(64) NULL;
CREATE UNIQUE INDEX ux_learning_task_operation_id ON learning_task (operation_id);
