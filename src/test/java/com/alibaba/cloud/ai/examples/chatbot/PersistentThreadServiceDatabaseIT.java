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
import java.util.Set;
import java.util.UUID;

import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.alibaba.cloud.ai.agent.studio.service.ThreadService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "pla.mysql.it", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PersistentThreadServiceDatabaseIT extends IsolatedMysqlSupport {

	@Autowired
	private ThreadService threadService;

	@Autowired
	private AgentThreadMapper threadMapper;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void persistsThreadMetadataAndIsolationInMySql() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String firstThreadId = "mysql-it-first-" + suffix;
		String secondThreadId = "mysql-it-second-" + suffix;
		boolean testDataCreated = false;

		try {
			assertThat(threadService).isInstanceOf(PersistentThreadService.class);

			Thread created = threadService.createThread(
					"SAA", "mysql-it-user", Map.of("subject", "Java"), firstThreadId).block();
			testDataCreated = true;
			assertThat(created).isNotNull();
			assertThat(created.threadId()).isEqualTo(firstThreadId);

			AgentThreadEntity stored = selectIncludingDeleted(firstThreadId);
			assertThat(stored).isNotNull();
			assertThat(stored.getCreatedAt()).isNotNull();
			assertThat(stored.getUpdatedAt()).isNotNull();
			assertThat(objectMapper.readTree(stored.getInitialState()).path("subject").asText())
					.isEqualTo("Java");

			PersistentThreadService recreatedService = new PersistentThreadService(threadMapper, objectMapper);
			assertThat(recreatedService.getThread(
					"SAA", "mysql-it-user", firstThreadId, Optional.empty()).block()).isPresent();
			assertThat(recreatedService.getThread(
					"SAA", "another-user", firstThreadId, Optional.empty()).block()).isEmpty();
			assertThat(recreatedService.getThread(
					"another-app", "mysql-it-user", firstThreadId, Optional.empty()).block()).isEmpty();

			assertThatThrownBy(() -> recreatedService.createThread(
					"another-app", "another-user", null, firstThreadId).block())
					.isInstanceOf(IllegalStateException.class)
					.hasMessage("Thread already exists: " + firstThreadId);

			recreatedService.createThread(
					"SAA", "mysql-it-user", null, secondThreadId).block();
			assertThat(recreatedService.listThreads("SAA", "mysql-it-user").block().threads())
					.extracting(Thread::threadId)
					.containsExactlyInAnyOrder(firstThreadId, secondThreadId);

			recreatedService.deleteThread("SAA", "mysql-it-user", firstThreadId).block();
			assertThat(recreatedService.getThread(
					"SAA", "mysql-it-user", firstThreadId, Optional.empty()).block()).isEmpty();
			AgentThreadEntity deleted = selectIncludingDeleted(firstThreadId);
			assertThat(deleted.isDeleted()).isTrue();
			assertThat(deleted.getDeletedAt()).isNotNull();
		}
		finally {
			if (testDataCreated) {
				threadMapper.delete(Wrappers.<AgentThreadEntity>lambdaQuery()
						.in(AgentThreadEntity::getThreadId, Set.of(firstThreadId, secondThreadId)));
			}
		}
	}

	private AgentThreadEntity selectIncludingDeleted(String threadId) {
		return threadMapper.selectOne(Wrappers.<AgentThreadEntity>lambdaQuery()
				.eq(AgentThreadEntity::getThreadId, threadId));
	}

}
