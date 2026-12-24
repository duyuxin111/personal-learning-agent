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

import java.util.Optional;

import com.alibaba.cloud.ai.agent.studio.dto.AgentRunRequest;
import com.alibaba.cloud.ai.agent.studio.dto.Thread;
import com.alibaba.cloud.ai.agent.studio.service.ThreadService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentRunScopeAdviceTests {
	private final ThreadService threads = mock(ThreadService.class);
	private final AgentRunScopeAdvice advice = new AgentRunScopeAdvice(threads, "user-001");

	@Test
	void rejectsAnotherUserEvenWithKnownThreadId() {
		AgentRunRequest request = request("other-user", "known-thread");
		assertThatThrownBy(() -> advice.afterBodyRead(request, null, null, null, null))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void rejectsThreadOutsideCurrentScope() {
		when(threads.getThread(eq("research_agent"), eq("user-001"), eq("other-thread"), any()))
				.thenReturn(Mono.just(Optional.empty()));
		assertThatThrownBy(() -> advice.afterBodyRead(request("user-001", "other-thread"),
				null, null, null, null)).isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void acceptsOwnedThread() {
		when(threads.getThread(eq("research_agent"), eq("user-001"), eq("own-thread"), any()))
				.thenReturn(Mono.just(Optional.of(Thread.builder("own-thread").build())));
		AgentRunRequest request = request("user-001", "own-thread");
		assertThat(advice.afterBodyRead(request, null, null, null, null)).isSameAs(request);
	}

	@Test
	void normalizesThreadAliasToStoredIdentifier() {
		when(threads.getThread(eq("research_agent"), eq("user-001"), eq("OWN-THREAD"), any()))
				.thenReturn(Mono.just(Optional.of(Thread.builder("own-thread").build())));
		AgentRunRequest request = request("user-001", "OWN-THREAD");
		advice.afterBodyRead(request, null, null, null, null);
		assertThat(request.threadId).isEqualTo("own-thread");
	}

	private AgentRunRequest request(String userId, String threadId) {
		AgentRunRequest request = new AgentRunRequest();
		request.appName = "research_agent";
		request.userId = userId;
		request.threadId = threadId;
		return request;
	}
}
