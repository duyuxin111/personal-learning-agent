-- Compatible with the GRAPH_THREAD and GRAPH_CHECKPOINT DDL in
-- spring-ai-alibaba-graph-core 1.1.2.2 MysqlSaver.
-- Run manually against a new learning_agent database before starting the app.
-- Existing tables and their data are left untouched.

CREATE TABLE IF NOT EXISTS GRAPH_THREAD (
    thread_id VARCHAR(36) PRIMARY KEY,
    thread_name VARCHAR(255),
    is_released BOOLEAN DEFAULT FALSE NOT NULL,
    UNIQUE KEY IDX_GRAPH_THREAD_NAME_RELEASED (thread_name, is_released)
);

CREATE TABLE IF NOT EXISTS GRAPH_CHECKPOINT (
    checkpoint_id VARCHAR(36) PRIMARY KEY,
    thread_id VARCHAR(36) NOT NULL,
    node_id VARCHAR(255),
    next_node_id VARCHAR(255),
    state_data JSON NOT NULL,
    saved_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT GRAPH_FK_THREAD
        FOREIGN KEY (thread_id)
        REFERENCES GRAPH_THREAD (thread_id)
        ON DELETE CASCADE
);
