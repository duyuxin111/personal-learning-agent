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

import java.util.UUID;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "pla.mysql.it", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class LearningTaskDatabaseIT extends IsolatedMysqlSupport {

	@Autowired
	private LearningTaskMapper taskMapper;

	@Autowired
	private LearningTaskService taskService;

	@Test
	void persistsAndUpdatesTaskInMySql() {
		String title = "数据库集成测试-" + UUID.randomUUID();
		Long taskId = null;

		try {
			assertThat(taskService.addTask(title)).contains("任务添加成功");
			LearningTask saved = taskMapper.selectOne(
					Wrappers.<LearningTask>lambdaQuery().eq(LearningTask::getTitle, title));
			assertThat(saved).isNotNull();
			taskId = saved.getId();
			assertThat(saved.isCompleted()).isFalse();
			assertThat(saved.getCreatedAt()).isNotNull();
			assertThat(saved.getUpdatedAt()).isNotNull();

			assertThat(taskService.listTasks()).contains(title);
			assertThat(taskService.completeTask(taskId)).isEqualTo("任务完成成功：" + title);

			LearningTask reloaded = taskMapper.selectById(taskId);
			assertThat(reloaded.isCompleted()).isTrue();
			assertThat(reloaded.getUpdatedAt()).isNotNull();
		}
		finally {
			if (taskId != null) {
				taskMapper.deleteById(taskId);
			}
		}
	}
}
