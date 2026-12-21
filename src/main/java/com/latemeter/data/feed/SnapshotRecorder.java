package com.latemeter.data.feed;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.zip.GZIPOutputStream;

import com.latemeter.model.ServiceTime;

import tools.jackson.databind.json.JsonMapper;

/**
 * Writes downloads as JSON lines into gzip files, a new file every hour and after every
 * restart: snapshots-2026-12-22T14-05-12.jsonl.gz. Every line is flushed, so a file can be
 * read up to its last line even if the program is killed; close() also writes the gzip ending.
 */
public final class SnapshotRecorder implements Closeable {

	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss");

	private final Path directory;
	private final JsonMapper json = JsonMapper.builder().build();

	private Writer writer;
	private Path file;
	private ZonedDateTime fileHour;
	private boolean closed;

	public SnapshotRecorder(Path directory) {
		this.directory = directory;
	}

	/** Ignored after close(): a round may still finish while the program is stopping. */
	public synchronized void write(RecordedDownload download) {
		if (closed) {
			return;
		}
		ZonedDateTime time = download.downloadedAt().atZone(ServiceTime.SOFIA);
		ZonedDateTime hour = time.truncatedTo(ChronoUnit.HOURS);
		try {
			if (writer == null || !hour.equals(fileHour)) {
				closeFile();
				openFile(time);
				fileHour = hour;
			}
			writer.write(json.writeValueAsString(download));
			writer.write('\n');
			// With syncFlush, this pushes the compressed line to the file now, not at close().
			writer.flush();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot write to " + file, e);
		}
	}

	/** @return null before the first download */
	public synchronized Path currentFile() {
		return file;
	}

	@Override
	public synchronized void close() {
		closed = true;
		try {
			closeFile();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot close " + file, e);
		}
	}

	private void openFile(ZonedDateTime time) throws IOException {
		Files.createDirectories(directory);
		file = directory.resolve("snapshots-" + time.format(FILE_TIME) + ".jsonl.gz");
		// CREATE_NEW: a recording is never overwritten.
		writer = new BufferedWriter(new OutputStreamWriter(
				new GZIPOutputStream(Files.newOutputStream(file, StandardOpenOption.CREATE_NEW), true),
				StandardCharsets.UTF_8));
	}

	private void closeFile() throws IOException {
		if (writer != null) {
			Writer open = writer;
			writer = null;
			open.close();
		}
	}
}
