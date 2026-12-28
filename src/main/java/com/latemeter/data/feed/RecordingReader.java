package com.latemeter.data.feed;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** The Adaptee of RecordedFeed: reads one file written by SnapshotRecorder. */
public final class RecordingReader {

	private static final Logger log = LoggerFactory.getLogger(RecordingReader.class);

	private final JsonMapper json = JsonMapper.builder().build();

	/** The demo reads a file more than once (first and last download, replay); one warning is enough. */
	private final Set<String> reportedUnclosed = ConcurrentHashMap.newKeySet();

	/**
	 * A file that was never closed (killed process, empty battery, or still being written) is read
	 * up to its last whole line.
	 *
	 * @throws RealtimeFeedException if the file cannot be read or a line is not a download
	 */
	public List<RecordedDownload> read(Resource file) {
		String text = text(file);
		List<RecordedDownload> downloads = new ArrayList<>();
		// Only whole lines: a line is written together with its line break.
		String[] lines = text.substring(0, text.lastIndexOf('\n') + 1).split("\n");
		for (int i = 0; i < lines.length; i++) {
			if (lines[i].isEmpty()) {
				continue;
			}
			try {
				downloads.add(download(lines[i]));
			}
			catch (JacksonException | IllegalArgumentException e) {
				throw new RealtimeFeedException("Line " + (i + 1) + " of " + file.getFilename() + " is not a download",
						e);
			}
		}
		return downloads;
	}

	private RecordedDownload download(String line) {
		RecordedDownload download = json.readValue(line, RecordedDownload.class);
		// The JSON literal null is read as no object at all.
		if (download == null) {
			throw new IllegalArgumentException("null instead of a download");
		}
		return download;
	}

	/**
	 * Bytes, not a Reader: a Reader asks for more data before it returns a line, and the
	 * missing end of an unclosed gzip file would then throw away the lines already read.
	 */
	private String text(Resource file) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (InputStream in = file.getInputStream()) {
			try (InputStream gzip = new GZIPInputStream(in)) {
				gzip.transferTo(bytes);
			}
			catch (EOFException e) {
				if (reportedUnclosed.add(file.getDescription())) {
					log.warn("{} was not closed properly; {} bytes of it were read", file.getFilename(), bytes.size());
				}
			}
		}
		catch (IOException e) {
			throw new RealtimeFeedException("Cannot read " + file.getFilename(), e);
		}
		return bytes.toString(StandardCharsets.UTF_8);
	}
}
