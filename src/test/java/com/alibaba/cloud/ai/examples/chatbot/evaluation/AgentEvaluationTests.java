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
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AgentEvaluationTests {
	@Test
	void fixedCaseCatalogCoversRequiredCategories() throws Exception {
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(
				getClass().getResourceAsStream("/agent-evaluation-cases.csv"), StandardCharsets.UTF_8))) {
			List<String> lines = reader.lines().skip(1).toList();
			assertThat(lines).hasSizeBetween(20, 30);
			assertThat(lines.stream().map(line -> line.split(",", -1)[0]).distinct()).hasSize(lines.size());
			assertThat(lines).anyMatch(s -> s.contains(",checkpoint,"))
					.anyMatch(s -> s.contains(",database_error,"))
					.anyMatch(s -> s.contains(",wrong_tool,"));
		}
	}

	@Test
	void scoresObservedFailuresSeparately() {
		AgentEvaluation.Case c = new AgentEvaluation.Case("E03", "查询任务", List.of("list_learning_tasks"),
				Map.of(), true);
		AgentEvaluation.Observation o = new AgentEvaluation.Observation(List.of(), Map.of(), "", "没有任务",
				false, false, 120, "模型未选择工具");
		AgentEvaluation.Result result = AgentEvaluation.score(c, o);
		assertThat(result.selectionCorrect()).isFalse();
		assertThat(result.passed()).isFalse();
		assertThat(result.failureReason()).isEqualTo("模型未选择工具");
		assertThat(AgentEvaluation.metrics(List.of(result)).toolSelectionAccuracy()).isZero();
		assertThat(AgentEvaluation.metrics(List.of(result)).averageResponseLatencyMillis()).isEqualTo(120);
	}
}
