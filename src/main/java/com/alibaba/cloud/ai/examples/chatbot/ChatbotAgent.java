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

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.hook.shelltool.ShellToolAgentHook;
import com.alibaba.cloud.ai.graph.agent.tools.ShellTool;
import com.alibaba.cloud.ai.graph.agent.extension.tools.filesystem.ReadFileTool;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import java.util.function.Function;
import java.util.function.Supplier;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.springframework.beans.factory.annotation.Value;
import java.util.ArrayList;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;


@Configuration
public class ChatbotAgent {

	private static final String INSTRUCTION = """
        你是一个名为 SAA 的 AI 智能学习助手。

        你可以回答用户的学习问题，并帮助用户管理学习任务。

        当用户要求添加学习任务时，调用 add_learning_task。
        当用户要求查询学习任务时，调用 list_learning_tasks。
        当用户要求完成学习任务时，调用 complete_learning_task。

        必须根据工具的真实返回结果回答用户，
		不得虚构任务编号、任务状态或工具执行结果。

		凡是涉及学习任务数据的新增、查询、修改和完成操作，
		必须调用对应的 Java 工具。

		不得仅通过自然语言回复声称业务操作已经完成。

		只有在工具执行成功并返回真实结果后，
		才能向用户确认操作成功。

        如果用户没有提供必要参数，应询问用户。

        工具结果是 JSON。success=false 时不得声称操作成功；请根据 code 和 message 解释失败。
        SYSTEM_ERROR 的操作结果可能未知，不得自动重试新增任务，应请用户核查任务列表。

        默认使用中文回答。
        """;


	@Bean
	public ReactAgent chatbotReactAgent(
			@Qualifier("openAiChatModel") ChatModel chatModel,
			@Qualifier("executeShellCommand") ToolCallback executeShellCommand,
			@Qualifier("executePythonCode") ToolCallback executePythonCode,
			@Qualifier("viewTextFile") ToolCallback viewTextFile,
			@Qualifier("addLearningTask") ToolCallback addLearningTask,
			@Qualifier("listLearningTasks") ToolCallback listLearningTasks,
			@Qualifier("completeLearningTask") ToolCallback completeLearningTask,
			BaseCheckpointSaver checkpointSaver,
			ObjectMapper objectMapper,
			AgentEvaluationRecorder evaluationRecorder,
			@Value("${chatbot.evaluation.enabled:false}") boolean evaluationEnabled,
			@Value("${chatbot.unsafe-tools-enabled:false}") boolean unsafeToolsEnabled) {
		List<ToolCallback> availableTools = new ArrayList<>(List.of(addLearningTask, listLearningTasks,
				completeLearningTask));
		if (unsafeToolsEnabled) availableTools.addAll(List.of(executeShellCommand, executePythonCode, viewTextFile));

		com.alibaba.cloud.ai.graph.agent.Builder builder = ReactAgent.builder()
				.name("SAA")
				.model(chatModel)
				.instruction(INSTRUCTION)
				.enableLogging(true)
				.saver(checkpointSaver)
				.tools(availableTools.toArray(ToolCallback[]::new));
		if (evaluationEnabled) builder.interceptors(new TaskOperationInterceptor(objectMapper),
				evaluationRecorder.modelInterceptor(), evaluationRecorder.toolInterceptor());
		else builder.interceptors(new TaskOperationInterceptor(objectMapper));
		if (unsafeToolsEnabled) builder.hooks(ShellToolAgentHook.builder()
				.shellToolName(executeShellCommand.getToolDefinition().name()).build());
		return builder.build();
	}

	@Bean
	public AgentEvaluationRecorder agentEvaluationRecorder() { return new AgentEvaluationRecorder(); }

	// Tool: execute_shell_command
	@Bean
	public ToolCallback executeShellCommand() {
		// Use ShellTool with a temporary workspace directory
		String workspaceRoot = System.getProperty("java.io.tmpdir") + File.separator + "agent-workspace";
		return ShellTool.builder(workspaceRoot)
				.withName("execute_shell_command")
				.withDescription("Execute a shell command inside a persistent session. Before running a command, " +
						"confirm the working directory is correct (e.g., inspect with `ls` or `pwd`) and ensure " +
						"any parent directories exist. Prefer absolute paths and quote paths containing spaces, " +
						"such as `cd \"/path/with spaces\"`. Chain multiple commands with `&&` or `;` instead of " +
						"embedding newlines. Avoid unnecessary `cd` usage unless explicitly required so the " +
						"session remains stable. Outputs may be truncated when they become very large, and long " +
						"running commands will be terminated once their configured timeout elapses.")
				.build();
	}

	// Tool: execute_python_code
	@Bean
	public ToolCallback executePythonCode() {
		return FunctionToolCallback.builder("execute_python_code", new PythonTool())
				.description(PythonTool.DESCRIPTION)
				.inputType(PythonTool.PythonRequest.class)
				.build();
	}

	// Tool: view_text_file
	@Bean
	public ToolCallback viewTextFile() {
		// Create a custom wrapper to match the original tool name
		ReadFileTool readFileTool = new ReadFileTool();
		return FunctionToolCallback.builder("view_text_file", readFileTool)
				.description("View the contents of a text file. The file_path parameter must be an absolute path. " +
						"You can specify offset and limit to read specific portions of the file. " +
						"By default, reads up to 500 lines starting from the beginning of the file.")
				.inputType(ReadFileTool.ReadFileRequest.class)
				.build();
	}

	// 添加任务的请求参数
	public record AddTaskRequest(
			@JsonProperty(required = true)
			@JsonPropertyDescription("学习任务名称，例如：复习 Java Stream") String title) {
	}

	// 完成任务的请求参数
	public record CompleteTaskRequest(
			@JsonProperty(required = true)
			@JsonPropertyDescription("要完成的学习任务编号，必须是正整数") Long id) {
	}

	// 工具1：添加学习任务
	@Bean
	public ToolCallback addLearningTask(LearningTaskTool tool, ObjectMapper objectMapper) {

		Function<AddTaskRequest, String> function =
				request -> json(objectMapper, tool.addTaskResult(request == null ? null : request.title()));

		return new SafeTaskToolCallback(FunctionToolCallback
				.builder("add_learning_task", function)
				.description("添加一个新的学习任务，参数 title 为任务名称")
				.inputType(AddTaskRequest.class)
				.build(), objectMapper, tool);
	}

	// 工具2：查询学习任务
	@Bean
	public ToolCallback listLearningTasks(LearningTaskTool tool, ObjectMapper objectMapper) {

		Supplier<String> function = () -> json(objectMapper, tool.listTasksResult());

		return new SafeTaskToolCallback(FunctionToolCallback
				.builder("list_learning_tasks", function)
				.description("查询当前所有学习任务，包括任务编号、名称和完成状态")
				.build(), objectMapper);
	}

	// 工具3：完成学习任务
	@Bean
	public ToolCallback completeLearningTask(LearningTaskTool tool, ObjectMapper objectMapper) {

		Function<CompleteTaskRequest, String> function =
				request -> json(objectMapper, tool.completeTaskResult(request == null ? null : request.id()));

		return new SafeTaskToolCallback(FunctionToolCallback
				.builder("complete_learning_task", function)
				.description("根据任务编号 id 将指定学习任务标记为已完成")
				.inputType(CompleteTaskRequest.class)
				.build(), objectMapper);
	}

	private static String json(ObjectMapper mapper, TaskToolResult result) {
		try { return mapper.writeValueAsString(result); }
		catch (JsonProcessingException ex) { throw new IllegalStateException("Cannot serialize task result", ex); }
	}





}

