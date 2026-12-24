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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;
import com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.CreateOption;
import com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.MysqlSaver;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfSystemProperty(named = "pla.mysql.it", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ReliabilityDatabaseIT extends IsolatedMysqlSupport {

	@Autowired private LearningTaskService service;
	@Autowired private LearningTaskMapper mapper;
	@Autowired private MysqlSaver saver;
	@Autowired private DataSource dataSource;
	@Autowired private PlatformTransactionManager transactionManager;

	@Test
	void concurrentAddsReturnOneStoredTask() throws Exception {
		String key = UUID.randomUUID().toString();
		List<TaskToolResult> results = concurrently(() -> service.addTaskResult("Java", key));
		assertThat(results).allMatch(TaskToolResult::success);
		assertThat(results.get(0).data().get("id")).isEqualTo(results.get(1).data().get("id"));
		assertThat(results).extracting(result -> result.data().get("replayed")).containsExactlyInAnyOrder(true, false);
		assertThat(mapper.selectCount(Wrappers.<LearningTask>lambdaQuery()
				.eq(LearningTask::getOperationId, key))).isEqualTo(1);
		assertThat(service.addTaskResult("Different title", key).code()).isEqualTo(TaskToolResult.Code.BUSINESS_ERROR);
	}

	@Autowired
	@org.springframework.beans.factory.annotation.Qualifier("addLearningTask")
	private org.springframework.ai.tool.ToolCallback addCallback;
	@Autowired private com.fasterxml.jackson.databind.ObjectMapper mapperJson;

	@Test
	void toolReplayKeepsSingleRowButNewTurnCreatesDistinctTask() throws Exception {
		String thread = UUID.randomUUID().toString();
		String title = "Tool replay " + thread;
		var first = invokeAdd(thread, title, 1);
		var replay = invokeAdd(thread, title, 1);
		var next = invokeAdd(thread, title, 2);
		assertThat(first.path("success").asBoolean()).isTrue();
		assertThat(replay.path("data").path("replayed").asBoolean()).isTrue();
		assertThat(replay.path("data").path("id")).isEqualTo(first.path("data").path("id"));
		assertThat(next.path("data").path("id").asLong()).isPositive()
				.isNotEqualTo(first.path("data").path("id").asLong());
		assertThat(mapper.selectCount(Wrappers.<LearningTask>lambdaQuery()
				.eq(LearningTask::getTitle, title))).isEqualTo(2);
	}

	private com.fasterxml.jackson.databind.JsonNode invokeAdd(String thread, String title, int turn) throws Exception {
		var arguments = mapperJson.writeValueAsString(Map.of("title", title));
		var messages = java.util.stream.IntStream.range(0, turn)
				.mapToObj(i -> new org.springframework.ai.chat.messages.UserMessage("turn " + i)).toList();
		var state = com.alibaba.cloud.ai.graph.OverAllStateBuilder.builder().withData(Map.of("messages", messages)).build();
		var config = RunnableConfig.builder().threadId(thread).build();
		var context = new com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallExecutionContext(config, state);
		var request = com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest.builder()
				.toolName("add_learning_task").toolCallId(UUID.randomUUID().toString()).arguments(arguments)
				.executionContext(context).build();
		var response = new TaskOperationInterceptor(mapperJson).interceptToolCall(request, req ->
				com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse.of(req.getToolCallId(),
						req.getToolName(), addCallback.call(req.getArguments(),
								new org.springframework.ai.chat.model.ToolContext(req.getContext()))));
		return mapperJson.readTree(response.getResult());
	}

	@Test
	void concurrentCompletionHasOneWinner() throws Exception {
		long id = (Long) service.addTaskResult("Concurrent completion", UUID.randomUUID().toString()).data().get("id");
		List<TaskToolResult> results = concurrently(() -> service.completeTaskResult(id));
		assertThat(results).extracting(TaskToolResult::code)
				.containsExactlyInAnyOrder(TaskToolResult.Code.SUCCESS, TaskToolResult.Code.ALREADY_COMPLETED);
		assertThat(mapper.selectById(id).isCompleted()).isTrue();
	}

	@Test
	void rolledBackWriteCanBeRetried() {
		String key = UUID.randomUUID().toString();
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			assertThat(service.addTaskResult("Rollback", key).success()).isTrue();
			status.setRollbackOnly();
		});
		assertThat(mapper.selectCount(Wrappers.<LearningTask>lambdaQuery()
				.eq(LearningTask::getOperationId, key))).isZero();
		assertThat(service.addTaskResult("Rollback", key).data()).containsEntry("replayed", false);
	}

	@Test
	void newSaverRestoresCheckpointFromIsolatedMysql() throws Exception {
		var config = RunnableConfig.builder().threadId(UUID.randomUUID().toString()).build();
		var checkpoint = Checkpoint.builder().id(UUID.randomUUID().toString()).nodeId("model")
				.nextNodeId("tool").state(Map.of("learning-topic", "Java")).build();
		saver.put(config, checkpoint);
		var recreated = MysqlSaver.builder().dataSource(dataSource).createOption(CreateOption.CREATE_NONE).build();
		assertThat(recreated.get(config)).hasValueSatisfying(value ->
				assertThat(value.getState()).containsEntry("learning-topic", "Java"));
		assertThat(recreated.get(RunnableConfig.builder().threadId(UUID.randomUUID().toString()).build())).isEmpty();
	}

	private static List<TaskToolResult> concurrently(Callable<TaskToolResult> action) throws Exception {
		var pool = Executors.newFixedThreadPool(2);
		var ready = new CountDownLatch(2);
		var start = new CountDownLatch(1);
		Callable<TaskToolResult> run = () -> {
			ready.countDown();
			if (!start.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("Concurrent test did not start");
			}
			return action.call();
		};
		try {
			var a = pool.submit(run);
			var b = pool.submit(run);
			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
		}
		finally {
			pool.shutdownNow();
		}
	}
}
