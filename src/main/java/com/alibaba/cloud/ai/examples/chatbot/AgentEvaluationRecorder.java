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

import java.util.ArrayList;
import java.util.List;

import com.alibaba.cloud.ai.graph.agent.interceptor.ModelCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ModelInterceptor;
import com.alibaba.cloud.ai.graph.agent.interceptor.ModelRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ModelResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;

/** Active only in the opt-in evaluation run. One sequential case is recorded at a time. */
public final class AgentEvaluationRecorder {
	public record ToolEvent(String name, String arguments, String result, boolean frameworkError) { }
	private final List<String> modelRequests = new ArrayList<>();
	private final List<ToolEvent> tools = new ArrayList<>();
	private String modelFailure;

	public synchronized void reset() {
		modelRequests.clear();
		tools.clear();
		modelFailure = null;
	}

	public synchronized List<String> modelRequests() { return List.copyOf(modelRequests); }
	public synchronized List<ToolEvent> tools() { return List.copyOf(tools); }
	public synchronized String modelFailure() { return modelFailure; }

	public ModelInterceptor modelInterceptor() {
		return new ModelInterceptor() {
			@Override public String getName() { return "evaluation_model_trace"; }
			@Override public ModelResponse interceptModel(ModelRequest request, ModelCallHandler handler) {
				synchronized (AgentEvaluationRecorder.this) {
					modelRequests.add(request.getMessages().stream()
							.map(message -> message.getMessageType() + ":" + message.getText()).toList().toString());
				}
				try { return handler.call(request); }
				catch (RuntimeException ex) {
					synchronized (AgentEvaluationRecorder.this) { modelFailure = ex.getClass().getSimpleName(); }
					throw ex;
				}
			}
		};
	}

	public ToolInterceptor toolInterceptor() {
		return new ToolInterceptor() {
			@Override public String getName() { return "evaluation_tool_trace"; }
			@Override public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
				ToolCallResponse response = handler.call(request);
				synchronized (AgentEvaluationRecorder.this) {
					tools.add(new ToolEvent(request.getToolName(), request.getArguments(),
							response.getResult(), response.isError()));
				}
				return response;
			}
		};
	}
}
