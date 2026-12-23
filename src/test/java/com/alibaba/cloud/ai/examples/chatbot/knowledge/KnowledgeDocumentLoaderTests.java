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
package com.alibaba.cloud.ai.examples.chatbot.knowledge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.document.Document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class KnowledgeDocumentLoaderTests {

	@TempDir
	Path workspace;

	private Path root;

	private KnowledgeDocumentLoader loader;

	@BeforeEach
	void createKnowledgeDirectory() throws IOException {
		root = Files.createDirectory(workspace.resolve("knowledge"));
		loader = new KnowledgeDocumentLoader(root, 1024);
	}

	@Test
	void preservesChineseMarkdownAndJavaCode() throws IOException {
		String markdown = """
				# Java 学习笔记

				下面是一个 Java 示例。

				```java
				class Demo {
				    String text = "你好";
				}
				```
				""";
		Files.writeString(root.resolve("示例.md"), markdown);

		assertThat(loader.load("示例.md").getText()).isEqualTo(markdown);
	}

	@Test
	void preservesWindowsLineEndingsIncludingTheFinalNewline() throws IOException {
		String markdown = "# 标题\r\n\r\n正文\r\n";
		Files.writeString(root.resolve("windows.markdown"), markdown);

		assertThat(loader.load("windows.markdown").getText()).isEqualTo(markdown);
	}

	@Test
	void usesStableDocumentIdAndDirectoryRelativeMetadata() throws IOException {
		Path javaNotes = Files.createDirectory(root.resolve("java"));
		Path file = javaNotes.resolve("notes.md");
		Files.writeString(file, "# Stream");
		Files.writeString(root.resolve("notes.md"), "# Stream");

		Document first = loader.load("java/notes.md");
		Document repeated = new KnowledgeDocumentLoader(root, 1024).load("java\\notes.md");
		assertThat(repeated.getId()).isEqualTo(first.getId());
		assertThat(loader.load("notes.md").getId()).isNotEqualTo(first.getId());
		assertThat(first.getMetadata())
			.containsEntry("source", "java/notes.md")
			.containsEntry("filename", "notes.md")
			.containsEntry("document_id", first.getId())
			.containsEntry("charset", "UTF-8");
		Files.writeString(file, "# Stream 更新");
		assertThat(loader.load("java/notes.md").getId()).isEqualTo(first.getId());
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " \r\n\t", "\uFEFF\r\n" })
	void rejectsEmptyOrBlankMarkdown(String content) throws IOException {
		Files.writeString(root.resolve("empty.md"), content);

		assertThatThrownBy(() -> loader.load("empty.md"))
			.isInstanceOf(IOException.class)
			.hasMessageContaining("empty or blank");
	}

	@Test
	void reportsMissingFile() {
		assertThatThrownBy(() -> loader.load("missing.md"))
			.isInstanceOf(IOException.class)
			.hasMessageContaining("does not exist");
	}

	@ParameterizedTest
	@ValueSource(strings = { "../outside.md", "..\\outside.md", "java/../inside.md",
			"/outside.md", "C:outside.md", "C:\\outside.md", "\\\\host\\share\\outside.md",
			"file:outside.md", "notes.txt", "" })
	void rejectsInvalidPaths(String path) {
		assertThatThrownBy(() -> loader.load(path)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejectsAnExistingAbsolutePath() throws IOException {
		Path outside = Files.writeString(workspace.resolve("outside.md"), "# outside");

		assertThatThrownBy(() -> loader.load(outside.toString()))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejectsLinkPointingOutsideTheKnowledgeDirectory() throws IOException {
		Path outside = Files.writeString(workspace.resolve("outside.md"), "# outside");
		try {
			Files.createSymbolicLink(root.resolve("linked.md"), outside);
		}
		catch (UnsupportedOperationException | IOException ex) {
			assumeTrue(false, "The test environment does not permit symbolic links");
		}

		assertThatThrownBy(() -> loader.load("linked.md"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("outside");
	}

	@Test
	void rejectsDirectoryWithMarkdownExtension() throws IOException {
		Files.createDirectory(root.resolve("directory.md"));

		assertThatThrownBy(() -> loader.load("directory.md"))
			.isInstanceOf(IOException.class)
			.hasMessageContaining("not a regular file");
	}

	@Test
	void enforcesSizeLimitInBytes() throws IOException {
		String markdown = "# 标题";
		Files.writeString(root.resolve("size.md"), markdown);
		int size = markdown.getBytes(StandardCharsets.UTF_8).length;

		assertThat(new KnowledgeDocumentLoader(root, size).load("size.md").getText()).isEqualTo(markdown);
		KnowledgeDocumentLoader smallerLoader = new KnowledgeDocumentLoader(root, size - 1);
		assertThatThrownBy(() -> smallerLoader.load("size.md"))
			.isInstanceOf(IOException.class)
			.hasMessageContaining("byte limit");
	}

	@Test
	void rejectsMalformedUtf8() throws IOException {
		Files.write(root.resolve("invalid.md"), new byte[] { (byte) 0xC3, 0x28 });

		assertThatThrownBy(() -> loader.load("invalid.md"))
			.isInstanceOf(IOException.class)
			.hasMessageContaining("not valid UTF-8");
	}
}
