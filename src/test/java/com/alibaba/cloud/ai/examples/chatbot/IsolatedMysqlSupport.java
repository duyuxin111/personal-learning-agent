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

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

abstract class IsolatedMysqlSupport {

	@DynamicPropertySource
	static void configureTestDataSource(DynamicPropertyRegistry properties) {
		String url = required("PLA_TEST_MYSQL_URL");
		if (!url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]{1,5}/pla_it_[a-f0-9]{12}")) {
			throw new IllegalArgumentException("Tests require an isolated local pla_it_<12 hex digits> schema");
		}
		String user = required("PLA_TEST_MYSQL_USERNAME");
		if (!user.equals("pla_it")) {
			throw new IllegalArgumentException("Tests require the dedicated pla_it account");
		}
		String password = required("PLA_TEST_MYSQL_PASSWORD");
		properties.add("spring.datasource.url", () -> url);
		properties.add("spring.datasource.username", () -> user);
		properties.add("spring.datasource.password", () -> password);
		properties.add("spring.ai.openai.api-key", () -> "local-test-placeholder");
	}
	
	private static String required(String key) {
		String value = System.getenv(key);
		if (value == null || value.isBlank()) {
			throw new IllegalStateException("Missing test environment variable " + key);
		}
		return value;
	}
}
