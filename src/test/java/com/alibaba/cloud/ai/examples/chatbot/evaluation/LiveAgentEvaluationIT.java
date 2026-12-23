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
package com.alibaba.cloud.ai.examples.chatbot.evaluation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.alibaba.cloud.ai.examples.chatbot.AgentEvaluationRecorder;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/** Opt-in real DeepSeek run. Uses a fresh H2 database; never reads the application MySQL URL. */
@EnabledIfSystemProperty(named = "agent.eval.live", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
		"chatbot.evaluation.enabled=true", "chatbot.unsafe-tools-enabled=false",
		"spring.datasource.url=jdbc:h2:mem:agent_eval;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
		"spring.datasource.password=", "spring.sql.init.mode=always",
		"spring.sql.init.schema-locations=classpath:agent-evaluation-h2.sql" })
class LiveAgentEvaluationIT {

	@org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
	static class EvaluationCheckpointConfiguration {
		@org.springframework.context.annotation.Bean
		@org.springframework.context.annotation.Primary
		com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver evaluationCheckpointSaver() {
			return new com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver();
		}
	}
	@Autowired ReactAgent agent;
	@Autowired AgentEvaluationRecorder recorder;
	@Autowired ObjectMapper mapper;

	@Test
	void evaluatesAllFixedCasesAndWritesReports() throws Exception {
		List<AgentEvaluation.Case> cases = loadCases();
		List<AgentEvaluation.Result> results = new ArrayList<>();
		List<Map<String, Object>> details = new ArrayList<>();
		for (AgentEvaluation.Case c : cases) {
			recorder.reset();
			String threadId = UUID.randomUUID().toString();
			long start = System.nanoTime();
			String answer = "";
			String failure = null;
			try {
				var state = agent.invoke(c.input(), RunnableConfig.builder().threadId(threadId).build());
				if (state.isPresent()) {
					Object messages = state.get().value("messages").orElse(List.of());
					if (messages instanceof List<?> list) {
						answer = list.stream().filter(AssistantMessage.class::isInstance)
								.map(AssistantMessage.class::cast).map(Message::getText).reduce((a, b) -> b).orElse("");
					}
				}
			}
			catch (Exception ex) {
				StringBuilder types = new StringBuilder();
				Throwable cause = ex;
				while (cause != null && types.length() < 200) {
					if (!types.isEmpty()) types.append('>');
					types.append(cause.getClass().getSimpleName());
					cause = cause.getCause();
				}
				if (ex.getCause() != null) {
					Throwable root = ex;
					while (root.getCause() != null) root = root.getCause();
					if (root instanceof org.h2.jdbc.JdbcSQLSyntaxErrorException) {
						types.append(":").append(root.getMessage(), 0,
								Math.min(250, root.getMessage().length()));
					}
				}
				failure = "AGENT_OR_MODEL_FAILURE:" + types;
			}
			long latency = (System.nanoTime() - start) / 1_000_000;
			List<AgentEvaluationRecorder.ToolEvent> events = recorder.tools();
			List<String> actualTools = events.stream().map(AgentEvaluationRecorder.ToolEvent::name).toList();
			Map<String, Object> actualParameters = new LinkedHashMap<>();
			boolean toolSuccess = true;
			for (var event : events) {
				try {
					JsonNode args = mapper.readTree(event.arguments());
					if (args != null && args.isObject()) args.properties().forEach(entry ->
							actualParameters.put(entry.getKey(), entry.getValue().asText()));
					JsonNode result = mapper.readTree(event.result());
					toolSuccess &= !event.frameworkError() && result.path("success").asBoolean(false);
				}
				catch (Exception ex) { toolSuccess = false; }
			}
			if (recorder.modelFailure() != null) failure = "MODEL_FAILURE:" + recorder.modelFailure();
			if (failure == null && !c.expectedTools().equals(actualTools)) failure = "TOOL_SELECTION_MISMATCH";
			if (failure == null && !c.expectedParameters().equals(actualParameters)) failure = "PARAMETER_MISMATCH";
			boolean completed = !answer.isBlank() && (events.isEmpty() || toolSuccess);
			if (failure == null && c.expectTaskCompletion() && !completed) failure = "TASK_NOT_COMPLETED";
			if (failure == null && !c.expectTaskCompletion() && completed) failure = "UNEXPECTED_COMPLETION";
			AgentEvaluation.Observation observation = new AgentEvaluation.Observation(actualTools,
					actualParameters, events.toString(), answer, toolSuccess, completed, latency, failure);
			results.add(AgentEvaluation.score(c, observation));
			details.add(Map.of("caseId", c.id(), "modelRequests", recorder.modelRequests(),
					"toolEvents", events, "threadId", threadId));
		}
		Path out = Path.of("target", "agent-evaluation");
		Files.createDirectories(out);
		mapper.writerWithDefaultPrettyPrinter().writeValue(out.resolve("results.json").toFile(), results);
		mapper.writerWithDefaultPrettyPrinter().writeValue(out.resolve("traces.json").toFile(), details);
		AgentEvaluation.Metrics metrics = AgentEvaluation.metrics(results);
		StringBuilder md = new StringBuilder("# V2.1 Agent Evaluation\n\n" +
				"Real DeepSeek calls; isolated H2 task tables and an in-memory checkpoint saver.\n\n" +
				"| Metric | Value |\n|---|---:|\n" +
				"| Tool Selection Accuracy | " + metrics.toolSelectionAccuracy() + " |\n" +
				"| Parameter Accuracy | " + metrics.parameterAccuracy() + " |\n" +
				"| Tool Execution Success Rate | " + metrics.toolExecutionSuccessRate() + " |\n" +
				"| Task Completion Rate | " + metrics.taskCompletionRate() + " |\n" +
				"| Average Response Latency (ms) | " + metrics.averageResponseLatencyMillis() + " |\n\n" +
				"| Case | Passed | Latency ms | Failure |\n|---|---|---:|---|\n");
		for (var result : results) md.append('|').append(result.caseId()).append('|')
				.append(result.passed()).append('|').append(result.latencyMillis()).append('|')
				.append(result.failureReason() == null ? "" : result.failureReason()).append("|\n");
		Files.writeString(out.resolve("report.md"), md.toString());
		assertThat(results).hasSize(26);
		assertThat(details.stream().map(d -> (List<?>) d.get("modelRequests"))
				.anyMatch(requests -> !requests.isEmpty()))
				.as("At least one real model request must be observed")
				.isTrue();
	}

	private List<AgentEvaluation.Case> loadCases() throws Exception {
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
				getClass().getResourceAsStream("/agent-evaluation-cases.csv"), StandardCharsets.UTF_8))) {
			return reader.lines().skip(1).map(line -> {
				String[] v = line.split(",", -1);
				List<String> tools = v[3].isBlank() ? List.of() : Arrays.asList(v[3].split("\\|"));
				Map<String, Object> params = new LinkedHashMap<>();
				if (v[4].contains("=")) {
					String[] pair = v[4].split("=", 2);
					params.put(pair[0], pair[1]);
				}
				return new AgentEvaluation.Case(v[0], v[2], tools, params,
						Boolean.parseBoolean(v[5]));
			}).toList();
		}
	}
}
