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

import java.util.List;
import java.util.Map;

/** Evaluation contract. A runner must supply observed traces; expectations alone are never scored. */
public final class AgentEvaluation {
	private AgentEvaluation() { }

	public record Case(String id, String input, List<String> expectedTools,
			Map<String, Object> expectedParameters, boolean expectTaskCompletion) { }

	public record Observation(List<String> actualTools, Map<String, Object> actualParameters,
			String toolResult, String finalAnswer, boolean toolSucceeded,
			boolean taskCompleted, long latencyMillis, String failureReason) { }

	public record Result(String caseId, String input, List<String> expectedTools,
			List<String> actualTools, Map<String, Object> expectedParameters,
			Map<String, Object> actualParameters, String toolResult, String finalAnswer,
			boolean selectionCorrect, boolean parametersCorrect, boolean toolSucceeded,
			boolean expectedCompletion, boolean taskCompleted, boolean passed, long latencyMillis,
			String failureReason) { }

	public static Result score(Case c, Observation o) {
		boolean selection = c.expectedTools().equals(o.actualTools());
		boolean parameters = c.expectedParameters().equals(o.actualParameters());
		boolean completion = c.expectTaskCompletion() == o.taskCompleted();
		return new Result(c.id(), c.input(), c.expectedTools(), o.actualTools(),
				c.expectedParameters(), o.actualParameters(), o.toolResult(), o.finalAnswer(),
				selection, parameters, o.toolSucceeded(), c.expectTaskCompletion(), o.taskCompleted(),
				selection && parameters && completion && o.failureReason() == null,
				o.latencyMillis(), o.failureReason());
	}

	public record Metrics(double toolSelectionAccuracy, double parameterAccuracy,
			double toolExecutionSuccessRate, double taskCompletionRate, double averageResponseLatencyMillis) { }

	public static Metrics metrics(List<Result> results) {
		if (results.isEmpty()) return new Metrics(0, 0, 0, 0, 0);
		long toolCases = results.stream().filter(r -> !r.expectedTools().isEmpty()).count();
		long selected = results.stream().filter(Result::selectionCorrect).count();
		long parameters = results.stream().filter(r -> !r.expectedTools().isEmpty() && r.parametersCorrect()).count();
		long succeeded = results.stream().filter(r -> !r.actualTools().isEmpty() && r.toolSucceeded()).count();
		long executed = results.stream().filter(r -> !r.actualTools().isEmpty()).count();
		long completed = results.stream().filter(r -> r.expectedCompletion() && r.taskCompleted()).count();
		long expectedCompletion = results.stream().filter(Result::expectedCompletion).count();
		return new Metrics((double) selected / results.size(),
				toolCases == 0 ? 0 : (double) parameters / toolCases,
				executed == 0 ? 0 : (double) succeeded / executed,
				expectedCompletion == 0 ? 0 : (double) completed / expectedCompletion,
				results.stream().mapToLong(Result::latencyMillis).average().orElse(0));
	}
}
