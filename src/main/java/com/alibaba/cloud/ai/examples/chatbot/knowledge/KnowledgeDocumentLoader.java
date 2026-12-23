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
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

/**
 * Reads one Markdown file at a time from an application controlled directory.
 * The directory must be writable only by trusted users.
 */
public final class KnowledgeDocumentLoader {

	private final Path root;

	private final int maxBytes;

	public KnowledgeDocumentLoader(Path root, int maxBytes) throws IOException {
		Objects.requireNonNull(root, "Knowledge document directory is required");
		if (maxBytes <= 0 || maxBytes == Integer.MAX_VALUE) {
			throw new IllegalArgumentException("Knowledge document byte limit must be positive and below Integer.MAX_VALUE");
		}
		this.root = root.toRealPath();
		if (!Files.isDirectory(this.root)) {
			throw new IllegalArgumentException("Knowledge document root must be an existing directory");
		}
		this.maxBytes = maxBytes;
	}

	/**
	 * @param relativeName a Markdown path relative to the configured directory
	 * @return one document preserving the original text and line endings
	 * @throws IllegalArgumentException if the requested path is invalid or outside the directory
	 * @throws IOException if the file is missing, unreadable, empty, oversized or invalid UTF-8
	 */
	public Document load(String relativeName) throws IOException {
		Path relativePath = parseRelativePath(relativeName);
		Path file;
		try {
			file = root.resolve(relativePath).toRealPath();
		}
		catch (NoSuchFileException ex) {
			throw new IOException("Knowledge document does not exist: " + relativePath, ex);
		}
		catch (IOException ex) {
			throw new IOException("Unable to resolve knowledge document: " + relativePath, ex);
		}
		if (!file.startsWith(root)) {
			throw new IllegalArgumentException("Knowledge document resolves outside the configured directory");
		}
		requireMarkdown(file);

		byte[] bytes = readBytes(file, relativePath);
		validateUtf8(bytes, relativePath);

		String filename = file.getFileName().toString();
		Resource resource = new ByteArrayResource(bytes) {
			@Override
			public String getFilename() {
				return filename;
			}
		};
		TextReader reader = new TextReader(resource);
		reader.setCharset(StandardCharsets.UTF_8);
		Document parsed = reader.get().get(0);
		String content = parsed.getText();
		String withoutBom = content.startsWith("\uFEFF") ? content.substring(1) : content;
		if (withoutBom.isBlank()) {
			throw new IOException("Knowledge document is empty or blank: " + relativePath);
		}

		String source = root.relativize(file).toString().replace('\\', '/');
		String documentId = UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
		return Document.builder()
			.id(documentId)
			.text(content)
			.metadata(parsed.getMetadata())
			.metadata("source", source)
			.metadata("filename", filename)
			.metadata("document_id", documentId)
			.build();
	}

	private Path parseRelativePath(String name) {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("A relative Markdown path is required");
		}
		String portableName = name.replace('\\', '/');
		if (portableName.startsWith("/") || portableName.contains(":")) {
			throw new IllegalArgumentException("Absolute paths and resource URLs are not allowed");
		}
		Path path;
		try {
			path = root.getFileSystem().getPath(portableName);
		}
		catch (InvalidPathException ex) {
			throw new IllegalArgumentException("Invalid Markdown path", ex);
		}
		for (Path part : path) {
			if (part.toString().equals("..") || part.toString().equals(".")) {
				throw new IllegalArgumentException("Relative path must not contain '.' or '..' segments");
			}
		}
		requireMarkdown(path);
		return path;
	}

	private static void requireMarkdown(Path path) {
		String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
		if (!name.endsWith(".md") && !name.endsWith(".markdown")) {
			throw new IllegalArgumentException("Knowledge document must have a .md or .markdown extension");
		}
	}

	private byte[] readBytes(Path file, Path relativePath) throws IOException {
		byte[] bytes;
		try {
			BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class,
					LinkOption.NOFOLLOW_LINKS);
			if (!attributes.isRegularFile()) {
				throw new IOException("Knowledge document is not a regular file: " + relativePath);
			}
			if (attributes.size() > maxBytes) {
				throw tooLarge(relativePath);
			}
			try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
				bytes = input.readNBytes(maxBytes + 1);
			}
		}
		catch (NoSuchFileException ex) {
			throw new IOException("Knowledge document no longer exists: " + relativePath, ex);
		}
		if (bytes.length > maxBytes) {
			throw tooLarge(relativePath);
		}
		return bytes;
	}

	private IOException tooLarge(Path path) {
		return new IOException("Knowledge document exceeds the " + maxBytes + " byte limit: " + path);
	}

	private static void validateUtf8(byte[] bytes, Path path) throws IOException {
		try {
			StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
		}
		catch (CharacterCodingException ex) {
			throw new IOException("Knowledge document is not valid UTF-8: " + path, ex);
		}
	}
}
