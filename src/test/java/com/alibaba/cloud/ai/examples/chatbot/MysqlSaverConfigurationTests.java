/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.cloud.ai.examples.chatbot;

import javax.sql.DataSource;

import com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.MysqlSaver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig({ MysqlSaverConfiguration.class, MysqlSaverConfigurationTests.TestDatabaseConfiguration.class })
class MysqlSaverConfigurationTests {

	@Autowired
	private MysqlSaver mysqlSaver;

	@Autowired
	private DataSource dataSource;

	@Test
	void createsMysqlSaverBean() {
		assertThat(mysqlSaver).isNotNull();
	}

	@Test
	void keepsExistingGraphTables() {
		JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

		assertThat(tableCount(jdbcTemplate, "GRAPH_THREAD")).isEqualTo(1);
		assertThat(tableCount(jdbcTemplate, "GRAPH_CHECKPOINT")).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM INFORMATION_SCHEMA.INDEXES WHERE INDEX_NAME = 'IDX_GRAPH_THREAD_NAME_RELEASED'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE CONSTRAINT_NAME = 'GRAPH_FK_THREAD'",
				Integer.class)).isEqualTo(1);
	}

	@Test
	void keepsExistingLearningTaskData() {
		JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

		assertThat(tableCount(jdbcTemplate, "LEARNING_TASK")).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT title FROM learning_task WHERE id = 42", String.class))
				.isEqualTo("existing learning task");
	}

	private int tableCount(JdbcTemplate jdbcTemplate, String tableName) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = ?",
				Integer.class,
				tableName);
	}

	@Configuration(proxyBeanMethods = false)
	static class TestDatabaseConfiguration {

		@Bean
		DataSource dataSource() {
			DriverManagerDataSource dataSource = new DriverManagerDataSource();
			dataSource.setDriverClassName("org.h2.Driver");
			dataSource.setUrl("jdbc:h2:mem:mysql-saver-test;MODE=MySQL;DB_CLOSE_DELAY=-1");
			dataSource.setUsername("sa");

			JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
			jdbcTemplate.execute("""
					CREATE TABLE IF NOT EXISTS GRAPH_THREAD (
						thread_id VARCHAR(36) PRIMARY KEY,
						thread_name VARCHAR(255),
						is_released BOOLEAN DEFAULT FALSE NOT NULL
					)
					""");
			jdbcTemplate.execute("""
					CREATE TABLE IF NOT EXISTS GRAPH_CHECKPOINT (
						checkpoint_id VARCHAR(36) PRIMARY KEY,
						thread_id VARCHAR(36) NOT NULL,
						node_id VARCHAR(255),
						next_node_id VARCHAR(255),
						state_data JSON NOT NULL,
						saved_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

						CONSTRAINT GRAPH_FK_THREAD
							FOREIGN KEY(thread_id)
							REFERENCES GRAPH_THREAD(thread_id)
							ON DELETE CASCADE
					)
					""");
			jdbcTemplate.execute("""
					CREATE UNIQUE INDEX IDX_GRAPH_THREAD_NAME_RELEASED
						ON GRAPH_THREAD(thread_name, is_released)
					""");
			jdbcTemplate.execute("""
					CREATE TABLE learning_task (
						id BIGINT PRIMARY KEY,
						title VARCHAR(255) NOT NULL,
						operation_id VARCHAR(64)
					)
					""");
			jdbcTemplate.update(
					"INSERT INTO learning_task (id, title) VALUES (?, ?)",
					42L,
					"existing learning task");
			return dataSource;
		}

	}

}
