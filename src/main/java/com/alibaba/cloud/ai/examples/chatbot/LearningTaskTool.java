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

import org.springframework.stereotype.Component;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.function.Supplier;

@Component
public class LearningTaskTool {
	private static final Logger log = LoggerFactory.getLogger(LearningTaskTool.class);

	private final LearningTaskService taskService;

	public LearningTaskTool(LearningTaskService taskService) {
		this.taskService = taskService;
	}

	public String addTask(String title) {
		return taskService.addTask(title);
	}

	public String listTasks() {
		return taskService.listTasks();
	}

	public String completeTask(Long id) {
		return taskService.completeTask(id);
	}

	public TaskToolResult addTaskResult(String title) {
		return execute("add_learning_task", () -> taskService.addTaskResult(title));
	}

	public TaskToolResult addTaskResult(String title, String operationId) {
		return execute("add_learning_task", () -> taskService.addTaskResult(title, operationId));
	}

	public TaskToolResult listTasksResult() {
		return execute("list_learning_tasks", taskService::listTasksResult);
	}

	public TaskToolResult completeTaskResult(Long id) {
		return execute("complete_learning_task", () -> taskService.completeTaskResult(id));
	}

	private TaskToolResult execute(String operation, Supplier<TaskToolResult> action) {
		try {
			TaskToolResult result = action.get();
			log.info("task_tool operation={} code={} success={}", operation, result.code(), result.success());
			return result;
		}
		catch (DataAccessException ex) {
			log.error("task_tool operation={} database_failure type={}", operation, ex.getClass().getSimpleName());
			return TaskToolResult.error(TaskToolResult.Code.SYSTEM_ERROR,
					"数据库暂时不可用，操作未确认成功，请稍后核查",
					"list_learning_tasks".equals(operation) && ex instanceof TransientDataAccessException);
		}
		catch (RuntimeException ex) {
			log.error("task_tool operation={} system_failure type={}", operation, ex.getClass().getSimpleName());
			return TaskToolResult.error(TaskToolResult.Code.SYSTEM_ERROR, "操作未确认成功，请稍后核查", false);
		}
	}
}
