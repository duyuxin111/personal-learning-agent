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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KnowledgeDocumentSplitterTests {

	private static final Encoding ENCODING = Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

	@Test
	void splitsPlainTextWithoutAddingOverlap() {
		Document original = document("alpha beta gamma delta epsilon zeta");

		List<Document> chunks = new KnowledgeDocumentSplitter(3).split(original);

		assertThat(chunks).extracting(Document::getText).containsExactly("alpha beta gamma", "delta epsilon z", "eta");
		assertCoveredInOrder(original.getText(), chunks, 3);
	}

	@Test
	void retainsLongMarkdownInOrderAndKeepsItsShortTail() {
		String text = "# Java notes\n\n" + "Sentence about streams and iterators.\n".repeat(160) + "Z";
		List<Document> chunks = new KnowledgeDocumentSplitter().split(document(text));

		assertThat(chunks.size()).isGreaterThan(1);
		assertThat(chunks.get(0).getText()).startsWith("# Java notes");
		assertThat(chunks.get(chunks.size() - 1).getText()).endsWith("Z");
		assertCoveredInOrder(text, chunks, KnowledgeDocumentSplitter.DEFAULT_CHUNK_SIZE_TOKENS);
	}

	@Test
	void retainsChineseAndEmojiAcrossSmallTokenWindows() {
		String text = "中文标题\n复习异常处理、集合与并发。🙂 火箭🚀与生僻字𠮷。\n".repeat(8);
		List<Document> chunks = new KnowledgeDocumentSplitter(7).split(document(text));

		assertThat(chunks.size()).isGreaterThan(1);
		assertThat(chunks).noneMatch(chunk -> chunk.getText().contains("\uFFFD"));
		assertCoveredInOrder(text, chunks, 7);
	}

	@Test
	void retriesOnAnActualLossySpringAiUnicodeBoundary() {
		String text = "🙂🙂";
		var springSplitter = TokenTextSplitter.builder().withChunkSize(3)
			.withMinChunkLengthToEmbed(0).withKeepSeparator(true).build();
		var springChunks = springSplitter.split(new Document(text));
		assertThat(springChunks.stream().map(Document::getText).toList()).isNotEqualTo(List.of("🙂", "🙂"));

		assertThat(new KnowledgeDocumentSplitter(3).split(document(text)))
			.extracting(Document::getText).containsExactly("🙂", "🙂");
	}

	@Test
	void preservesJavaCodeContentEvenWhenTheFrameworkSplitsInsideTheFence() {
		String text = "# Demo\r\n\r\n```java\r\n"
				+ "    System.out.println(\"learn Java\");\r\n".repeat(12) + "```";
		List<Document> chunks = new KnowledgeDocumentSplitter(28).split(document(text));

		assertThat(chunks.size()).isGreaterThan(2);
		assertThat(chunks).anySatisfy(chunk -> {
			assertThat(chunk.getText()).contains("System.out.println");
			assertThat(chunk.getText()).doesNotContain("```");
		});
		assertCoveredInOrder(text, chunks, 28);
	}

	@Test
	void keepsOneCharacterDocument() {
		assertThat(new KnowledgeDocumentSplitter().split(document("学")))
			.extracting(Document::getText).containsExactly("学");
	}

	@Test
	void preservesLoaderMetadataAndAssignsStableChunkIds(@TempDir Path directory) throws IOException {
		Files.writeString(directory.resolve("notes.md"), "alpha beta gamma delta epsilon zeta");
		Document original = new KnowledgeDocumentLoader(directory, 1024).load("notes.md");
		Map<String, Object> metadataBeforeSplit = Map.copyOf(original.getMetadata());
		KnowledgeDocumentSplitter splitter = new KnowledgeDocumentSplitter(3);
		List<Document> chunks = splitter.split(original);

		assertThat(chunks).extracting(Document::getId).doesNotHaveDuplicates()
			.doesNotContain(original.getId())
			.containsExactlyElementsOf(splitter.split(original).stream().map(Document::getId).toList());
		for (int index = 0; index < chunks.size(); index++) {
			Document chunk = chunks.get(index);
			assertThat(chunk.getMetadata()).containsAllEntriesOf(metadataBeforeSplit)
				.containsEntry("document_id", original.getId())
				.containsEntry("chunk_index", index)
				.containsEntry("chunk_id", chunk.getId())
				.containsEntry("total_chunks", chunks.size());
		}
		assertThat(original.getMetadata()).isEqualTo(metadataBeforeSplit);
	}

	@Test
	void changesEditedChunkIdsButRetainsMatchingTextAtTheSameIndex() {
		KnowledgeDocumentSplitter splitter = new KnowledgeDocumentSplitter(3);
		List<Document> before = splitter.split(document("alpha beta gamma delta epsilon zeta"));
		List<Document> after = splitter.split(document("alpha beta gamma delta epsilon theta"));

		assertThat(after.get(0).getId()).isEqualTo(before.get(0).getId());
		assertThat(after.get(1).getId()).isNotEqualTo(before.get(1).getId());
	}

	@Test
	void distinguishesEqualChunkTextsAtDifferentIndices() {
		List<Document> chunks = new KnowledgeDocumentSplitter(1).split(document("alpha alpha alpha"));

		assertThat(chunks).extracting(Document::getText).containsExactly("alpha", "alpha", "alpha");
		assertThat(chunks).extracting(Document::getId).doesNotHaveDuplicates();
	}

	@Test
	void rejectsMissingProvenanceOrAnImpossibleTokenBudget() {
		assertThatThrownBy(() -> new KnowledgeDocumentSplitter().split(new Document("Missing metadata")))
			.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("document_id");
		assertThatThrownBy(() -> new KnowledgeDocumentSplitter(1).split(document("🙂")))
			.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("token limit");
	}

	private static Document document(String text) {
		return Document.builder().id("original-document").text(text)
			.metadata(Map.of("document_id", "original-document", "source", "java/notes.md",
					"filename", "notes.md", "charset", "UTF-8"))
			.build();
	}

	private static void assertCoveredInOrder(String original, List<Document> chunks, int maxTokens) {
		String body = original.replaceAll("\\s+", "");
		String joined = String.join("", chunks.stream().map(Document::getText).toList()).replaceAll("\\s+", "");
		assertThat(joined).isEqualTo(body);
		for (Document chunk : chunks) {
			assertThat(ENCODING.countTokens(chunk.getText())).isBetween(1, maxTokens);
		}
	}
}
