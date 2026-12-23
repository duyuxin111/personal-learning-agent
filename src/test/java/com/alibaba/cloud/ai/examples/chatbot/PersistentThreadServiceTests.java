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

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.sql.DataSource;

import com.alibaba.cloud.ai.agent.studio.dto.ListThreadsResponse;
import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(PersistentThreadServiceTests.TestConfiguration.class)
class PersistentThreadServiceTests {

	@Autowired
	private PersistentThreadService threadService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void clearThreads() {
		jdbcTemplate.update("DELETE FROM agent_thread_metadata");
	}

	@Test
	void createsAndFindsThreadWithInitialState() {
		Thread created = threadService.createThread(
				"SAA", "user-1", Map.of("course", "Java"), "thread-1").block();

		assertThat(created).isNotNull();
		assertThat(created.threadId()).isEqualTo("thread-1");
		assertThat(created.appName()).isEqualTo("SAA");
		assertThat(created.userId()).isEqualTo("user-1");
		Optional<Thread> found = threadService.getThread(
				"SAA", "user-1", "thread-1", Optional.empty()).block();
		assertThat(found).isPresent();
		assertThat(found.orElseThrow().threadId()).isEqualTo(created.threadId());
		assertThat(found.orElseThrow().appName()).isEqualTo(created.appName());
		assertThat(found.orElseThrow().userId()).isEqualTo(created.userId());
		assertThat(jdbcTemplate.queryForObject(
				"SELECT initial_state FROM agent_thread_metadata WHERE thread_id = 'thread-1'",
				String.class)).contains("Java");
	}

	@Test
	void generatesUuidWhenThreadIdIsMissing() {
		Thread created = threadService.createThread("SAA", "user-1", null, null).block();

		assertThat(created).isNotNull();
		assertThatCodeIsUuid(created.threadId());
	}

	@Test
	void rejectsDuplicateThreadIdGlobally() {
		threadService.createThread("SAA", "user-1", null, "shared-id").block();

		assertThatThrownBy(() -> threadService
				.createThread("another-app", "another-user", null, "shared-id")
				.block())
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Thread already exists: shared-id");
	}

	@Test
	void listsOnlyThreadsInRequestedAppAndUserScope() {
		threadService.createThread("SAA", "user-1", null, "thread-a").block();
		threadService.createThread("SAA", "user-2", null, "thread-b").block();
		threadService.createThread("other-app", "user-1", null, "thread-c").block();

		ListThreadsResponse response = threadService.listThreads("SAA", "user-1").block();

		assertThat(response).isNotNull();
		assertThat(response.threads())
				.extracting(Thread::threadId)
				.containsExactly("thread-a");
	}

	@Test
	void doesNotExposeThreadThroughAnotherScope() {
		threadService.createThread("SAA", "user-1", null, "private-thread").block();

		assertThat(threadService.getThread(
				"SAA", "user-2", "private-thread", Optional.empty()).block()).isEmpty();
		assertThat(threadService.getThread(
				"other-app", "user-1", "private-thread", Optional.empty()).block()).isEmpty();
	}

	@Test
	void softDeletesThreadIdempotentlyAndPreventsReuse() {
		threadService.createThread("SAA", "user-1", null, "deleted-thread").block();

		threadService.deleteThread("SAA", "user-1", "deleted-thread").block();
		threadService.deleteThread("SAA", "user-1", "deleted-thread").block();

		assertThat(threadService.getThread(
				"SAA", "user-1", "deleted-thread", Optional.empty()).block()).isEmpty();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT is_deleted FROM agent_thread_metadata WHERE thread_id = 'deleted-thread'",
				Boolean.class)).isTrue();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT deleted_at FROM agent_thread_metadata WHERE thread_id = 'deleted-thread'",
				Object.class)).isNotNull();
		assertThatThrownBy(() -> threadService
				.createThread("SAA", "user-1", null, "deleted-thread")
				.block())
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Thread already exists: deleted-thread");
	}

	@Test
	void wrongScopeCannotDeleteThread() {
		threadService.createThread("SAA", "user-1", null, "protected-thread").block();

		threadService.deleteThread("SAA", "user-2", "protected-thread").block();
		threadService.deleteThread("other-app", "user-1", "protected-thread").block();

		assertThat(threadService.getThread(
				"SAA", "user-1", "protected-thread", Optional.empty()).block()).isPresent();
	}

	private void assertThatCodeIsUuid(String value) {
		assertThat(UUID.fromString(value).toString()).isEqualTo(value);
	}

	@Configuration(proxyBeanMethods = false)
	@MapperScan(basePackageClasses = AgentThreadMapper.class)
	@Import(PersistentThreadService.class)
	static class TestConfiguration {

		@Bean
		DataSource dataSource() {
			DriverManagerDataSource dataSource = new DriverManagerDataSource();
			dataSource.setDriverClassName("org.h2.Driver");
			dataSource.setUrl("jdbc:h2:mem:persistent-thread-service;MODE=MySQL;DB_CLOSE_DELAY=-1");
			dataSource.setUsername("sa");

			new JdbcTemplate(dataSource).execute("""
					CREATE TABLE agent_thread_metadata (
						id BIGINT AUTO_INCREMENT PRIMARY KEY,
						thread_id VARCHAR(255) NOT NULL,
						app_name VARCHAR(255) NOT NULL,
						user_id VARCHAR(255) NOT NULL,
						initial_state JSON,
						is_deleted TINYINT(1) NOT NULL DEFAULT 0,
						created_at TIMESTAMP(6) NOT NULL,
						updated_at TIMESTAMP(6) NOT NULL,
						deleted_at TIMESTAMP(6),
						CONSTRAINT uk_agent_thread_metadata_thread_id UNIQUE (thread_id)
					)
					""");
			return dataSource;
		}

		@Bean
		SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
			MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
			factoryBean.setDataSource(dataSource);
			return factoryBean.getObject();
		}

		@Bean
		JdbcTemplate jdbcTemplate(DataSource dataSource) {
			return new JdbcTemplate(dataSource);
		}

		@Bean
		ObjectMapper objectMapper() {
			return new ObjectMapper();
		}

	}

}
