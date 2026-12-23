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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearningTaskToolTests {

	@Mock
	private LearningTaskService taskService;

	@InjectMocks
	private LearningTaskTool tool;

	@Test
	void delegatesAddTaskToService() {
		when(taskService.addTask("学习 Java"))
				.thenReturn("任务添加成功！任务编号：8，任务名称：学习 Java");

		assertThat(tool.addTask("学习 Java"))
				.isEqualTo("任务添加成功！任务编号：8，任务名称：学习 Java");
		verify(taskService).addTask("学习 Java");
	}

	@Test
	void delegatesListTasksToService() {
		when(taskService.listTasks()).thenReturn("当前没有学习任务");

		assertThat(tool.listTasks())
				.isEqualTo("当前没有学习任务");
		verify(taskService).listTasks();
	}

	@Test
	void delegatesCompleteTaskToService() {
		when(taskService.completeTask(8L)).thenReturn("任务完成成功：学习 Java");

		assertThat(tool.completeTask(8L))
				.isEqualTo("任务完成成功：学习 Java");
		verify(taskService).completeTask(8L);
	}
}
