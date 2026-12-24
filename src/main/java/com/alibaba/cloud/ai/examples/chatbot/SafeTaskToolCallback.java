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

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/** Converts malformed model arguments to an explicit failure without exposing raw input or exceptions. */
public final class SafeTaskToolCallback implements ToolCallback {
	private static final Logger log = LoggerFactory.getLogger(SafeTaskToolCallback.class);
	private final ToolCallback delegate;
	private final ObjectMapper mapper;
	private final ObjectReader argumentsReader;
	private final LearningTaskTool taskTool;

	public SafeTaskToolCallback(ToolCallback delegate, ObjectMapper mapper) {
		this(delegate, mapper, null);
	}

	public SafeTaskToolCallback(ToolCallback delegate, ObjectMapper mapper, LearningTaskTool taskTool) {
		this.delegate = delegate;
		this.mapper = mapper;
		this.argumentsReader = strictArguments(mapper);
		this.taskTool = taskTool;
	}

	@Override public ToolDefinition getToolDefinition() { return delegate.getToolDefinition(); }
	@Override public ToolMetadata getToolMetadata() { return delegate.getToolMetadata(); }
	@Override public String call(String input) { return safe(input, null, () -> delegate.call(input)); }
	@Override public String call(String input, ToolContext context) {
		return safe(input, context, () -> delegate.call(input, context));
	}

	static ObjectReader strictArguments(ObjectMapper mapper) {
		return mapper.readerFor(JsonNode.class)
				.with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
				.with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
	}

	private String safe(String input, ToolContext context, java.util.function.Supplier<String> action) {
		JsonNode arguments;
		try {
			arguments = input == null ? null : argumentsReader.readValue(input);
		}
		catch (JsonProcessingException ex) {
			return invalidArguments();
		}
		String name = getToolDefinition().name();
		if (arguments == null || !arguments.isObject() || switch (name) {
			case "add_learning_task" -> arguments.size() != 1 || !arguments.path("title").isTextual();
			case "complete_learning_task" -> arguments.size() != 1 || !arguments.path("id").isIntegralNumber()
					|| !arguments.path("id").canConvertToLong();
			case "list_learning_tasks" -> !arguments.isEmpty();
			default -> false;
		}) {
			return invalidArguments();
		}
		try {
			if (taskTool != null && "add_learning_task".equals(name)) {
				Object key = context == null ? null
						: context.getContext().get(TaskOperationInterceptor.OPERATION_ID_CONTEXT_KEY);
				String operationId = key instanceof String value && !value.isBlank() ? value : null;
				if (context != null && operationId == null) {
					log.warn("task_tool operation={} missing_operation_id", name);
					return json(TaskToolResult.error(TaskToolResult.Code.SYSTEM_ERROR,
							"缺少操作标识，任务未写入", false));
				}
				return json(taskTool.addTaskResult(arguments.path("title").asText(), operationId));
			}
			return action.get();
		}
		catch (RuntimeException ex) {
			log.error("task_tool operation={} callback_failure type={}", name, ex.getClass().getSimpleName());
			return json(TaskToolResult.error(TaskToolResult.Code.SYSTEM_ERROR,
					"操作未确认成功，请核查任务状态后再决定是否重试", false));
		}
	}

	private String invalidArguments() {
		return json(TaskToolResult.error(TaskToolResult.Code.INVALID_ARGUMENT,
				"工具参数缺失或类型错误，请核对参数后重试", false));
	}

	private String json(TaskToolResult result) {
		try { return mapper.writeValueAsString(result); }
		catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
			throw new IllegalStateException("Cannot serialize tool result", ex);
		}
	}
}
