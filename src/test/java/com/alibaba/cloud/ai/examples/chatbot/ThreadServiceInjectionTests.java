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

import com.alibaba.cloud.ai.agent.studio.controller.GraphThreadController;
import com.alibaba.cloud.ai.agent.studio.controller.ThreadController;
import com.alibaba.cloud.ai.agent.studio.loader.GraphLoader;
import com.alibaba.cloud.ai.agent.studio.service.ThreadService;
import com.alibaba.cloud.ai.agent.studio.service.ThreadServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@SpringJUnitConfig(ThreadServiceInjectionTests.TestConfiguration.class)
class ThreadServiceInjectionTests {

	@Autowired
	private ThreadService threadService;

	@Autowired
	private ThreadController threadController;

	@Autowired
	private GraphThreadController graphThreadController;

	@Test
	void persistentServiceIsPrimaryThreadService() {
		assertThat(threadService).isInstanceOf(PersistentThreadService.class);
	}

	@Test
	void studioControllersUsePersistentService() {
		assertThat(ReflectionTestUtils.getField(threadController, "threadService"))
				.isSameAs(threadService);
		assertThat(ReflectionTestUtils.getField(graphThreadController, "threadService"))
				.isSameAs(threadService);
	}

	@Configuration(proxyBeanMethods = false)
	@Import({
			PersistentThreadService.class,
			ThreadServiceImpl.class,
			ThreadController.class,
			GraphThreadController.class
	})
	static class TestConfiguration {

		@Bean
		AgentThreadMapper agentThreadMapper() {
			return mock(AgentThreadMapper.class);
		}

		@Bean
		ObjectMapper objectMapper() {
			return new ObjectMapper();
		}

		@Bean
		GraphLoader graphLoader() {
			return mock(GraphLoader.class);
		}

	}

}
