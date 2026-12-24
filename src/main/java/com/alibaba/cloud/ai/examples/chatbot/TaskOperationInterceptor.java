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

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.springframework.ai.chat.messages.UserMessage;

/** Stable key for one title in one user turn; replayed tool calls use the same key. */
public final class TaskOperationInterceptor extends ToolInterceptor {
	public static final String OPERATION_ID_CONTEXT_KEY = "task_operation_id";
	private final ObjectReader argumentsReader;

	public TaskOperationInterceptor(ObjectMapper mapper) {
		this.argumentsReader = SafeTaskToolCallback.strictArguments(mapper);
	}

	@Override public String getName() { return "task_operation_id"; }

	@Override
	public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
		if (!"add_learning_task".equals(request.getToolName()) || request.getExecutionContext().isEmpty()) {
			return handler.call(request);
		}
		try {
			if (request.getArguments() == null) {
				return handler.call(request);
			}
			JsonNode args = argumentsReader.readValue(request.getArguments());
			if (args == null || !args.path("title").isTextual()) return handler.call(request);
			var execution = request.getExecutionContext().orElseThrow();
			String threadId = execution.threadId().orElse(null);
			if (threadId == null) return handler.call(request);
			Object value = execution.state().value("messages").orElse(List.of());
			long userTurn = value instanceof List<?> messages
					? messages.stream().filter(UserMessage.class::isInstance).count() : 0;
			if (userTurn == 0) {
				return handler.call(request);
			}
			String source = threadId + "\u0000" + userTurn + "\u0000" + args.path("title").asText().trim();
			String operationId = UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
			Map<String, Object> context = new HashMap<>(request.getContext());
			context.put(OPERATION_ID_CONTEXT_KEY, operationId);
			ToolCallRequest withKey = ToolCallRequest.builder(request).context(context)
					.executionContext(execution).build();
			return handler.call(withKey);
		}
		catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
			return handler.call(request);
		}
	}
}
