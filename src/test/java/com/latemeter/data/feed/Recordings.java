package com.latemeter.data.feed;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import tools.jackson.databind.json.JsonMapper;

/** Reads what the record profile wrote, for the tests. */
public final class Recordings {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private Recordings() {
	}

	/** The lines of a gzip file, and whether it ended properly (false for a file that was never closed). */
	public record Lines(List<String> lines, boolean complete) {
	}

	/**
	 * Reads bytes, not characters: a Reader asks the stream for more before it returns a line,
	 * and an unclosed gzip file then throws away the lines already read.
	 */
	public static Lines lines(Path file) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		boolean complete;
		try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
			try {
				in.transferTo(bytes);
				complete = true;
			}
			catch (EOFException e) {
				complete = false;
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		String text = bytes.toString(StandardCharsets.UTF_8);
		// Only whole lines: each one ends with a line break.
		List<String> lines = text.isEmpty() ? List.of()
				: List.of(text.substring(0, text.lastIndexOf('\n') + 1).split("\n"));
		return new Lines(lines.stream().filter(line -> !line.isEmpty()).toList(), complete);
	}

	public static List<RecordedDownload> downloads(Path file) {
		return lines(file).lines().stream().map(line -> JSON.readValue(line, RecordedDownload.class)).toList();
	}

	/** @return the files in name order, which is also the order in time */
	public static List<Path> files(Path folder, String prefix) {
		if (!Files.isDirectory(folder)) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(folder)) {
			return files.filter(file -> file.getFileName().toString().startsWith(prefix)).sorted().toList();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
