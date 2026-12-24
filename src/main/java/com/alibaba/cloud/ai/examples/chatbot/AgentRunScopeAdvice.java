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

import java.lang.reflect.Type;
import java.util.Optional;

import com.alibaba.cloud.ai.agent.studio.controller.ExecutionController;
import com.alibaba.cloud.ai.agent.studio.dto.AgentRunRequest;
import com.alibaba.cloud.ai.agent.studio.dto.AgentResumeRequest;
import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.alibaba.cloud.ai.agent.studio.service.ThreadService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import org.springframework.web.server.ResponseStatusException;

/** Guard checkpoint access before Studio calls Agent.stream. This is a single-user demo boundary. */
@ControllerAdvice(assignableTypes = ExecutionController.class)
public class AgentRunScopeAdvice extends RequestBodyAdviceAdapter {
	private final ThreadService threadService;
	private final String localUserId;

	public AgentRunScopeAdvice(ThreadService threadService,
			@Value("${chatbot.local-user-id:user-001}") String localUserId) {
		this.threadService = threadService;
		this.localUserId = localUserId;
	}

	@Override
	public boolean supports(MethodParameter methodParameter, Type targetType,
			Class<? extends HttpMessageConverter<?>> converterType) {
		return targetType == AgentRunRequest.class || targetType == AgentResumeRequest.class;
	}

	@Override
	public Object afterBodyRead(Object body, HttpInputMessage inputMessage, MethodParameter parameter,
			Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
		String appName;
		String userId;
		String threadId;
		if (body instanceof AgentRunRequest request) {
			appName = request.appName;
			userId = request.userId;
			threadId = request.threadId;
		}
		else if (body instanceof AgentResumeRequest request) {
			appName = request.appName;
			userId = request.userId;
			threadId = request.threadId;
		}
		else return body;
		if (!localUserId.equals(userId) || appName == null || threadId == null || threadId.isBlank()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "会话不可访问");
		}
		try {
			Thread canonical = threadService.getThread(appName, userId, threadId, Optional.empty())
					.blockOptional().flatMap(value -> value)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "会话不可访问"));
			// MySQL collations can match multiple spellings of the same thread ID.
			// The graph and operation key must use the stored spelling.
			if (body instanceof AgentRunRequest request) {
				request.threadId = canonical.threadId();
			}
			else if (body instanceof AgentResumeRequest request) {
				request.threadId = canonical.threadId();
			}
		}
		catch (IllegalArgumentException ex) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "会话不可访问");
		}
		return body;
	}
}
