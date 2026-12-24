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

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskToolResultTests {
	private final LearningTaskService service = mock(LearningTaskService.class);
	private final LearningTaskTool tool = new LearningTaskTool(service);

	@Test
	void returnsTypedValidationResult() {
		when(service.addTaskResult(null)).thenReturn(TaskToolResult.error(
				TaskToolResult.Code.INVALID_ARGUMENT, "任务名称不能为空", false));
		assertThat(tool.addTaskResult(null).code()).isEqualTo(TaskToolResult.Code.INVALID_ARGUMENT);
	}

	@Test
	void databaseFailureDoesNotLeakExceptionOrClaimSuccess() throws Exception {
		when(service.listTasksResult()).thenThrow(new DataAccessResourceFailureException("secret-jdbc-url"));
		TaskToolResult result = tool.listTasksResult();
		String json = new ObjectMapper().writeValueAsString(result);
		assertThat(json).contains("SYSTEM_ERROR", "\"success\":false").doesNotContain("secret-jdbc-url");
		assertThat(result.retryable()).isFalse();
	}

	@Test
	void onlyTransientReadsAreRetryable() {
		var transientError = new org.springframework.dao.TransientDataAccessResourceException("temporary");
		when(service.listTasksResult()).thenThrow(transientError);
		when(service.addTaskResult("Java", "key")).thenThrow(transientError);
		assertThat(tool.listTasksResult().retryable()).isTrue();
		assertThat(tool.addTaskResult("Java", "key").retryable()).isFalse();
	}

	@Test
	void structuredSuccessIncludesTypedId() throws Exception {
		when(service.completeTaskResult(7L)).thenReturn(TaskToolResult.ok("任务完成成功",
				java.util.Map.of("id", 7L, "completed", true)));
		String json = new ObjectMapper().writeValueAsString(tool.completeTaskResult(7L));
		assertThat(json).contains("\"id\":7", "\"completed\":true");
	}
}
