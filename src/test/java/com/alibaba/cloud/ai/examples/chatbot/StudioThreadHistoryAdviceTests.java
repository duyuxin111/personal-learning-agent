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

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.serializer.AgentInstructionMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudioThreadHistoryAdviceTests {

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test
	void exposesCheckpointMessagesInStudioShape() {
		BaseCheckpointSaver saver = mock(BaseCheckpointSaver.class);
		Checkpoint checkpoint = Checkpoint.builder()
				.state(Map.of("messages", List.of(new AgentInstructionMessage("内部提示词"),
						new UserMessage("学习 Java"), new AssistantMessage("从基础开始"))))
				.nodeId("agent")
				.nextNodeId("END")
				.build();
		when(saver.get(any(RunnableConfig.class))).thenReturn(Optional.of(checkpoint));

		Thread thread = Thread.builder("thread-1").appName("research_agent").userId("user-1").build();
		Object response = new StudioThreadHistoryAdvice(saver)
				.beforeBodyWrite(thread, null, null, null, null, null);
		JsonNode json = objectMapper.valueToTree(response);

		assertThat(json.path("thread_id").asText()).isEqualTo("thread-1");
		assertThat(json.path("values").path("messages")).hasSize(2);
		assertThat(json.path("values").path("messages").get(0).path("messageType").asText()).isEqualTo("user");
		assertThat(json.path("values").path("messages").get(1).path("content").asText())
				.isEqualTo("从基础开始");
	}

	@Test
	void returnsEmptyHistoryForThreadWithoutCheckpoint() {
		BaseCheckpointSaver saver = mock(BaseCheckpointSaver.class);
		when(saver.get(any(RunnableConfig.class))).thenReturn(Optional.empty());

		Thread thread = Thread.builder("new-thread").appName("research_agent").userId("user-1").build();
		Object response = new StudioThreadHistoryAdvice(saver)
				.beforeBodyWrite(thread, null, null, null, null, null);

		assertThat(objectMapper.valueToTree(response).path("values").path("messages")).isEmpty();
	}

	@Test
	void leavesStudioThreadListUnchanged() {
		BaseCheckpointSaver checkpointSaver = mock(BaseCheckpointSaver.class);
		Thread thread = Thread.builder("thread-1").appName("research_agent").userId("user-1").build();
		List<Thread> threads = List.of(thread);

		Object response = new StudioThreadHistoryAdvice(checkpointSaver)
				.beforeBodyWrite(threads, null, null, null, null, null);

		assertThat(response).isSameAs(threads);
	}

}
