/*
 * Copyright 2025-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.cloud.ai.examples.chatbot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SafeTaskToolCallbackTests {
	private final ObjectMapper mapper = new ObjectMapper();
	private final LearningTaskTool tool = mock(LearningTaskTool.class);
	private final ChatbotAgent config = new ChatbotAgent();

	@Test
	void malformedIdReturnsStructuredArgumentError() throws Exception {
		ToolCallback callback = config.completeLearningTask(tool, mapper);
		JsonNode result = mapper.readTree(callback.call("{\"id\":\"not-a-number\"}"));
		assertThat(result.path("success").asBoolean()).isFalse();
		assertThat(result.path("code").asText()).isEqualTo("INVALID_ARGUMENT");
		verifyNoInteractions(tool);
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {
			"{\"id\":7,\"id\":8}", "{\"id\":7} {}", "{\"id\":7,\"extra\":true}" })
	void rejectsAmbiguousArgumentsBeforeDispatch(String input) throws Exception {
		ToolCallback callback = config.completeLearningTask(tool, mapper);
		assertThat(mapper.readTree(callback.call(input)).path("code").asText())
				.isEqualTo("INVALID_ARGUMENT");
		verifyNoInteractions(tool);
	}

	@Test
	void preventsAgentWriteWithoutOperationId() throws Exception {
		ToolCallback callback = config.addLearningTask(tool, mapper);
		var context = new org.springframework.ai.chat.model.ToolContext(java.util.Map.of());
		assertThat(mapper.readTree(callback.call("{\"title\":\"Java\"}", context)).path("code").asText())
				.isEqualTo("SYSTEM_ERROR");
		verifyNoInteractions(tool);
	}

	@Test
	void validArgumentProducesStructuredResult() throws Exception {
		when(tool.completeTaskResult(7L)).thenReturn(TaskToolResult.ok("完成", java.util.Map.of("id", 7L)));
		ToolCallback callback = config.completeLearningTask(tool, mapper);
		JsonNode result = mapper.readTree(callback.call("{\"id\":7}"));
		assertThat(result.path("success").asBoolean()).isTrue();
		assertThat(result.path("data").path("id").asLong()).isEqualTo(7L);
	}
}
