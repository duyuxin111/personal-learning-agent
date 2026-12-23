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

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningTaskService {

	private final LearningTaskMapper taskMapper;

	public LearningTaskService(LearningTaskMapper taskMapper) {
		this.taskMapper = taskMapper;
	}

	@Transactional
	public String addTask(String title) {
		TaskToolResult result = addTaskResult(title);
		if (!result.success()) return result.message();
		return "任务添加成功！任务编号：" + result.data().get("id") + "，任务名称：" + result.data().get("title");
	}

	@Transactional
	public TaskToolResult addTaskResult(String title) {
		return addTaskResult(title, null);
	}

	@Transactional
	public TaskToolResult addTaskResult(String title, String operationId) {
		if (title == null || title.trim().isEmpty()) {
			return TaskToolResult.error(TaskToolResult.Code.INVALID_ARGUMENT, "任务名称不能为空", false);
		}
		if (title.trim().length() > 255) {
			return TaskToolResult.error(TaskToolResult.Code.INVALID_ARGUMENT, "任务名称不能超过255个字符", false);
		}

		String normalizedTitle = title.trim();
		if (operationId != null && !operationId.isBlank()) {
			LearningTask existing = taskMapper.selectOne(Wrappers.<LearningTask>lambdaQuery()
					.eq(LearningTask::getOperationId, operationId));
			if (existing != null) return existingOperation(existing, normalizedTitle);
		}
		LocalDateTime now = LocalDateTime.now();
		LearningTask task = new LearningTask(null, normalizedTitle, false, now, now);
		task.setOperationId(operationId);
		int insertedRows;
		try { insertedRows = taskMapper.insert(task); }
		catch (DuplicateKeyException ex) {
			if (operationId == null) throw ex;
			LearningTask existing = taskMapper.selectOne(Wrappers.<LearningTask>lambdaQuery()
						.eq(LearningTask::getOperationId, operationId).last("FOR SHARE"));
			if (existing == null) throw ex;
			return existingOperation(existing, normalizedTitle);
		}
		if (insertedRows != 1 || task.getId() == null) {
			throw new IllegalStateException("学习任务保存失败");
		}

		return TaskToolResult.ok("任务添加成功", Map.of("id", task.getId(), "title", normalizedTitle,
				"completed", false, "replayed", false));
	}

	private TaskToolResult existingOperation(LearningTask existing, String title) {
		if (!existing.getTitle().equals(title)) {
			return TaskToolResult.error(TaskToolResult.Code.BUSINESS_ERROR,
					"同一操作标识对应不同任务名称，请创建新操作", false);
		}
		return TaskToolResult.ok("重复调用已返回原有任务", Map.of("id", existing.getId(),
				"title", existing.getTitle(), "completed", existing.isCompleted(), "replayed", true));
	}

	@Transactional(readOnly = true)
	public String listTasks() {
		List<LearningTask> tasks = taskMapper.selectList(
				Wrappers.<LearningTask>lambdaQuery().orderByAsc(LearningTask::getId));
		if (tasks.isEmpty()) return "当前没有学习任务";
		StringBuilder output = new StringBuilder();
		for (LearningTask task : tasks) {
			output.append("任务编号：").append(task.getId()).append("，任务名称：")
					.append(task.getTitle()).append("，状态：")
					.append(task.isCompleted() ? "已完成" : "待完成").append('\n');
		}
		return output.toString();
	}

	@Transactional(readOnly = true)
	public TaskToolResult listTasksResult() {
		List<LearningTask> tasks = taskMapper.selectList(
				Wrappers.<LearningTask>lambdaQuery().orderByAsc(LearningTask::getId));
		List<Map<String, Object>> values = tasks.stream().map(task -> Map.<String, Object>of(
				"id", task.getId(), "title", task.getTitle(), "completed", task.isCompleted())).toList();
		return TaskToolResult.ok(tasks.isEmpty() ? "当前没有学习任务" : "查询成功",
				Map.of("tasks", values, "empty", tasks.isEmpty()));
	}

	@Transactional
	public String completeTask(Long id) {
		TaskToolResult result = completeTaskResult(id);
		if (!result.success()) return result.message();
		return "任务完成成功：" + result.data().get("title");
	}

	@Transactional
	public TaskToolResult completeTaskResult(Long id) {
		if (id == null || id <= 0) {
			return TaskToolResult.error(TaskToolResult.Code.INVALID_ARGUMENT, "任务编号无效", false);
		}

		LearningTask task = taskMapper.selectById(id);
		if (task == null) {
			return TaskToolResult.error(TaskToolResult.Code.NOT_FOUND, "未找到编号为 " + id + " 的任务", false);
		}
		if (task.isCompleted()) {
			return TaskToolResult.error(TaskToolResult.Code.ALREADY_COMPLETED, "该任务已经完成，无需重复操作", false);
		}

		int changed = taskMapper.update(null, Wrappers.<LearningTask>lambdaUpdate()
				.eq(LearningTask::getId, id)
				.eq(LearningTask::isCompleted, false)
				.set(LearningTask::isCompleted, true)
				.set(LearningTask::getUpdatedAt, LocalDateTime.now()));
		if (changed == 0) {
			LearningTask current = taskMapper.selectOne(Wrappers.<LearningTask>lambdaQuery()
					.eq(LearningTask::getId, id).last("FOR SHARE"));
			if (current == null) {
				return TaskToolResult.error(TaskToolResult.Code.NOT_FOUND, "未找到编号为 " + id + " 的任务", false);
			}
			if (current.isCompleted()) {
				return TaskToolResult.error(TaskToolResult.Code.ALREADY_COMPLETED, "该任务已经完成，无需重复操作", false);
			}
			throw new IllegalStateException("学习任务状态更新失败");
		}
		return TaskToolResult.ok("任务完成成功", Map.of("id", id, "title", task.getTitle(), "completed", true));
	}
}
