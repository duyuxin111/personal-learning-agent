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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.alibaba.cloud.ai.agent.studio.dto.ListThreadsResponse;
import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.alibaba.cloud.ai.agent.studio.service.ThreadService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Primary
@Service
public class PersistentThreadService implements ThreadService {

	private static final int MAX_IDENTIFIER_LENGTH = 255;

	private final AgentThreadMapper threadMapper;

	private final ObjectMapper objectMapper;

	public PersistentThreadService(AgentThreadMapper threadMapper, ObjectMapper objectMapper) {
		this.threadMapper = threadMapper;
		this.objectMapper = objectMapper;
	}

	@Override
	public Mono<Optional<Thread>> getThread(String appName, String userId, String threadId,
			Optional<Map<String, Object>> state) {
		return Mono.fromCallable(() -> {
			validateScope(appName, userId);
			validateRequiredIdentifier("threadId", threadId);
			AgentThreadEntity entity = threadMapper.selectOne(
					Wrappers.<AgentThreadEntity>lambdaQuery()
							.eq(AgentThreadEntity::getAppName, appName)
							.eq(AgentThreadEntity::getUserId, userId)
							.eq(AgentThreadEntity::getThreadId, threadId)
							.eq(AgentThreadEntity::isDeleted, false));
			return Optional.ofNullable(entity).map(this::toThread);
		});
	}

	@Override
	public Mono<ListThreadsResponse> listThreads(String appName, String userId) {
		return Mono.fromCallable(() -> {
			validateScope(appName, userId);
			List<Thread> threads = threadMapper.selectList(
					Wrappers.<AgentThreadEntity>lambdaQuery()
							.eq(AgentThreadEntity::getAppName, appName)
							.eq(AgentThreadEntity::getUserId, userId)
							.eq(AgentThreadEntity::isDeleted, false)
							.orderByDesc(AgentThreadEntity::getCreatedAt)
							.orderByDesc(AgentThreadEntity::getId))
					.stream()
					.map(this::toThread)
					.toList();
			return ListThreadsResponse.of(threads);
		});
	}

	@Override
	public Mono<Thread> createThread(String appName, String userId, Map<String, Object> initialState,
			String threadId) {
		return Mono.fromCallable(() -> {
			validateScope(appName, userId);
			String finalThreadId = threadId == null || threadId.isBlank()
					? UUID.randomUUID().toString()
					: threadId;
			validateRequiredIdentifier("threadId", finalThreadId);

			LocalDateTime now = LocalDateTime.now();
			AgentThreadEntity entity = new AgentThreadEntity();
			entity.setThreadId(finalThreadId);
			entity.setAppName(appName);
			entity.setUserId(userId);
			entity.setInitialState(serializeInitialState(initialState));
			entity.setDeleted(false);
			entity.setCreatedAt(now);
			entity.setUpdatedAt(now);

			try {
				if (threadMapper.insert(entity) != 1) {
					throw new IllegalStateException("Unable to create thread: " + finalThreadId);
				}
			}
			catch (DuplicateKeyException ex) {
				throw new IllegalStateException("Thread already exists: " + finalThreadId, ex);
			}
			return toThread(entity);
		});
	}

	@Override
	public Mono<Void> deleteThread(String appName, String userId, String threadId) {
		return Mono.fromRunnable(() -> {
			validateScope(appName, userId);
			validateRequiredIdentifier("threadId", threadId);
			LocalDateTime now = LocalDateTime.now();
			threadMapper.update(null,
					Wrappers.<AgentThreadEntity>lambdaUpdate()
							.eq(AgentThreadEntity::getAppName, appName)
							.eq(AgentThreadEntity::getUserId, userId)
							.eq(AgentThreadEntity::getThreadId, threadId)
							.eq(AgentThreadEntity::isDeleted, false)
							.set(AgentThreadEntity::isDeleted, true)
							.set(AgentThreadEntity::getDeletedAt, now)
							.set(AgentThreadEntity::getUpdatedAt, now));
		});
	}

	private Thread toThread(AgentThreadEntity entity) {
		return Thread.builder(entity.getThreadId())
				.appName(entity.getAppName())
				.userId(entity.getUserId())
				.build();
	}

	private String serializeInitialState(Map<String, Object> initialState) {
		if (initialState == null || initialState.isEmpty()) {
			return null;
		}
		try {
			return objectMapper.writeValueAsString(initialState);
		}
		catch (JsonProcessingException ex) {
			throw new IllegalArgumentException("Initial thread state cannot be serialized", ex);
		}
	}

	private void validateScope(String appName, String userId) {
		validateRequiredIdentifier("appName", appName);
		validateRequiredIdentifier("userId", userId);
	}

	private void validateRequiredIdentifier(String name, String value) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " cannot be null or blank");
		}
		if (value.length() > MAX_IDENTIFIER_LENGTH) {
			throw new IllegalArgumentException(name + " cannot exceed " + MAX_IDENTIFIER_LENGTH + " characters");
		}
	}

}
