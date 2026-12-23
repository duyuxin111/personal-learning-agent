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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.alibaba.cloud.ai.agent.studio.controller.ThreadController;
import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.alibaba.cloud.ai.agent.studio.dto.messages.MessageDTO;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.serializer.AgentInstructionMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Adds checkpoint messages to Studio's thread JSON without changing its dependency DTO. */
@ControllerAdvice(assignableTypes = ThreadController.class)
public class StudioThreadHistoryAdvice implements ResponseBodyAdvice<Object> {

	private final BaseCheckpointSaver checkpointSaver;

	public StudioThreadHistoryAdvice(BaseCheckpointSaver checkpointSaver) {
		this.checkpointSaver = checkpointSaver;
	}

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return ThreadController.class.isAssignableFrom(returnType.getContainingClass());
	}

	@Override
	public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
			Class<? extends HttpMessageConverter<?>> selectedConverterType, ServerHttpRequest request,
			ServerHttpResponse response) {
		if (body instanceof Thread thread) {
			return toResponse(thread);
		}
		return body;
	}

	private Map<String, Object> toResponse(Thread thread) {
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("thread_id", thread.threadId());
		result.put("appName", thread.appName());
		result.put("userId", thread.userId());
		result.put("values", Map.of("messages", checkpointMessages(thread.threadId())));
		return result;
	}

	private List<MessageDTO> checkpointMessages(String threadId) {
		return checkpointSaver.get(RunnableConfig.builder().threadId(threadId).build())
				.map(checkpoint -> checkpoint.getState().get("messages"))
				.filter(List.class::isInstance)
				.map(List.class::cast)
				.map(messages -> {
					List<MessageDTO> result = new ArrayList<>();
					for (Object item : messages) {
						if (item instanceof Message message && !(message instanceof AgentInstructionMessage)
								&& (message instanceof UserMessage || message instanceof AssistantMessage
										|| message instanceof ToolResponseMessage)) {
							MessageDTO dto = MessageDTO.MessageDTOFactory.fromMessage(message);
							if (dto != null) {
								result.add(dto);
							}
						}
					}
					return result;
				})
				.orElseGet(List::of);
	}

}
