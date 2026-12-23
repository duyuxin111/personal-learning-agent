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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

/** Splits a Markdown document into ordered, non-overlapping chunks. */
public final class KnowledgeDocumentSplitter {

	public static final int DEFAULT_CHUNK_SIZE_TOKENS = 400;

	private static final int MIN_PUNCTUATION_INDEX = 80;

	private static final int MAX_SPLITTER_ITERATIONS = 10_000;

	private static final Encoding ENCODING = Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

	private final int chunkSizeTokens;

	private final TokenTextSplitter splitter;

	public KnowledgeDocumentSplitter() {
		this(DEFAULT_CHUNK_SIZE_TOKENS);
	}

	public KnowledgeDocumentSplitter(int chunkSizeTokens) {
		if (chunkSizeTokens <= 0) {
			throw new IllegalArgumentException("Chunk size in tokens must be positive");
		}
		this.chunkSizeTokens = chunkSizeTokens;
		this.splitter = TokenTextSplitter.builder()
			.withChunkSize(chunkSizeTokens)
			.withMinChunkSizeChars(MIN_PUNCTUATION_INDEX)
			.withMinChunkLengthToEmbed(0)
			.withMaxNumChunks(MAX_SPLITTER_ITERATIONS)
			.withKeepSeparator(true)
			.build();
	}

	public List<Document> split(Document original) {
		Objects.requireNonNull(original, "Knowledge document is required");
		Object id = original.getMetadata().get("document_id");
		if (!(id instanceof String documentId) || documentId.isBlank()) {
			throw new IllegalArgumentException("Knowledge document requires document_id metadata");
		}
		for (String key : List.of("source", "filename", "charset")) {
			if (!(original.getMetadata().get(key) instanceof String value) || value.isBlank()) {
				throw new IllegalArgumentException("Knowledge document requires " + key + " metadata");
			}
		}

		String text = original.getText();
		if (text == null || text.isBlank()) {
			throw new IllegalArgumentException("Knowledge document text must not be blank");
		}

		List<String> pieces = new ArrayList<>();
		splitPreservingContent(text, pieces);
		List<Document> chunks = new ArrayList<>(pieces.size());
		for (int index = 0; index < pieces.size(); index++) {
			String piece = pieces.get(index);
			String identity = documentId + "\u0000" + index + "\u0000" + piece;
			String chunkId = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
			Document chunk = Document.builder()
				.id(chunkId)
				.text(piece)
				.metadata(new HashMap<>(original.getMetadata()))
				.metadata("parent_document_id", original.getId())
				.metadata("chunk_index", index)
				.metadata("chunk_id", chunkId)
				.metadata("total_chunks", pieces.size())
				.build();
			chunk.setContentFormatter(original.getContentFormatter());
			chunks.add(chunk);
		}
		return List.copyOf(chunks);
	}

	private void splitPreservingContent(String text, List<String> pieces) {
		if (text.isBlank()) {
			return;
		}
		List<String> candidates = splitWithSpringAi(text);
		if (coversSourceInOrder(text, candidates)) {
			pieces.addAll(candidates);
			return;
		}

		// A token window can end within a Unicode character. Retry from the original
		// text at a code point boundary so a damaged chunk is never emitted.
		int codePoints = text.codePointCount(0, text.length());
		if (codePoints == 1) {
			throw new IllegalArgumentException("Chunk token limit is too small for one source character");
		}
		int midpoint = text.offsetByCodePoints(0, codePoints / 2);
		if (text.charAt(midpoint - 1) == '\r' && text.charAt(midpoint) == '\n') {
			midpoint++;
		}
		splitPreservingContent(text.substring(0, midpoint), pieces);
		splitPreservingContent(text.substring(midpoint), pieces);
	}

	private List<String> splitWithSpringAi(String text) {
		try {
			return splitter.split(new Document(text)).stream().map(Document::getText).toList();
		}
		catch (IndexOutOfBoundsException | IllegalArgumentException ex) {
			// 1.1.2 advances by re-encoding the decoded window. Invalid UTF-8 at
			// a window boundary can make that token count exceed the remaining tokens.
			return List.of();
		}
	}

	private boolean coversSourceInOrder(String source, List<String> chunks) {
		if (chunks.isEmpty()) {
			return false;
		}
		int cursor = 0;
		for (String chunk : chunks) {
			while (cursor < source.length() && Character.isWhitespace(source.charAt(cursor))
					&& !source.startsWith(chunk, cursor)) {
				cursor++;
			}
			if (chunk.isBlank() || !source.startsWith(chunk, cursor)
					|| ENCODING.countTokens(chunk) > chunkSizeTokens) {
				return false;
			}
			cursor += chunk.length();
		}
		return source.substring(cursor).isBlank();
	}
}
