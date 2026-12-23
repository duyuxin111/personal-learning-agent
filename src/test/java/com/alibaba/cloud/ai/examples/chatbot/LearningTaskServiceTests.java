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

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearningTaskServiceTests {

	@Mock
	private LearningTaskMapper taskMapper;

	private LearningTaskService taskService;

	@BeforeEach
	void setUp() {
		taskService = new LearningTaskService(taskMapper);
	}

	@Test
	void addsTaskAndUsesDatabaseGeneratedId() {
		when(taskMapper.insert(any(LearningTask.class))).thenAnswer(invocation -> {
			LearningTask task = invocation.getArgument(0);
			task.setId(12L);
			return 1;
		});

		assertThat(taskService.addTask("  学习 Java  "))
				.isEqualTo("任务添加成功！任务编号：12，任务名称：学习 Java");

		ArgumentCaptor<LearningTask> captor = ArgumentCaptor.forClass(LearningTask.class);
		verify(taskMapper).insert(captor.capture());
		LearningTask saved = captor.getValue();
		assertThat(saved.getTitle()).isEqualTo("学习 Java");
		assertThat(saved.isCompleted()).isFalse();
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getUpdatedAt()).isNotNull();
	}

	@Test
	void rejectsInvalidTitlesWithoutCallingMapper() {
		assertThat(taskService.addTask(null)).isEqualTo("任务名称不能为空");
		assertThat(taskService.addTask("")).isEqualTo("任务名称不能为空");
		assertThat(taskService.addTask("   ")).isEqualTo("任务名称不能为空");
		verifyNoInteractions(taskMapper);
	}

	@Test
	void listsTasksInExistingProtocol() {
		LocalDateTime now = LocalDateTime.now();
		when(taskMapper.selectList(any())).thenReturn(List.of(
				new LearningTask(1L, "学习 Java", false, now, now),
				new LearningTask(2L, "学习 Redis", true, now, now)));

		assertThat(taskService.listTasks())
				.contains("任务编号：1，任务名称：学习 Java，状态：待完成")
				.contains("任务编号：2，任务名称：学习 Redis，状态：已完成");
	}

	@Test
	void listsEmptyTasks() {
		when(taskMapper.selectList(any())).thenReturn(List.of());
		assertThat(taskService.listTasks()).isEqualTo("当前没有学习任务");
	}

	@Test
	void completesTask() {
		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "learning-task-test"),
				LearningTask.class);
		LocalDateTime before = LocalDateTime.now().minusMinutes(1);
		LearningTask task = new LearningTask(7L, "学习 MyBatis-Plus", false, before, before);
		when(taskMapper.selectById(7L)).thenReturn(task);
		when(taskMapper.update(org.mockito.ArgumentMatchers.isNull(), any())).thenReturn(1);

		assertThat(taskService.completeTask(7L))
				.isEqualTo("任务完成成功：学习 MyBatis-Plus");
		verify(taskMapper).update(org.mockito.ArgumentMatchers.isNull(), any());
	}

	@Test
	void rejectsInvalidIdsWithoutCallingMapper() {
		assertThat(taskService.completeTask(null)).isEqualTo("任务编号无效");
		assertThat(taskService.completeTask(0L)).isEqualTo("任务编号无效");
		assertThat(taskService.completeTask(-1L)).isEqualTo("任务编号无效");
		verifyNoInteractions(taskMapper);
	}

	@Test
	void rejectsMissingTask() {
		when(taskMapper.selectById(999L)).thenReturn(null);
		assertThat(taskService.completeTask(999L))
				.isEqualTo("未找到编号为 999 的任务");
		verify(taskMapper, never()).update(org.mockito.ArgumentMatchers.isNull(), any());
	}

	@Test
	void rejectsRepeatedCompletion() {
		LocalDateTime now = LocalDateTime.now();
		LearningTask task = new LearningTask(5L, "复习 Java", true, now, now);
		when(taskMapper.selectById(5L)).thenReturn(task);

		assertThat(taskService.completeTask(5L))
				.isEqualTo("该任务已经完成，无需重复操作");
		verify(taskMapper, never()).update(org.mockito.ArgumentMatchers.isNull(), any());
	}
}

