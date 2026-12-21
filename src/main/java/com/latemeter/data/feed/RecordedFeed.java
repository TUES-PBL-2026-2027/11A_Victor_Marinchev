package com.latemeter.data.feed;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.springframework.core.io.Resource;

import com.latemeter.model.VehicleSnapshot;

/**
 * The second Adapter behind RealtimeFeed: every fetch() returns the next download of a
 * recording instead of downloading. The service layer cannot tell the difference.
 * Files are read one at a time, so a recording of several days does not fill the memory.
 */
public final class RecordedFeed implements RealtimeFeed {

	private final RecordingReader reader;
	private final List<Resource> files;

	private int nextFile;
	private Deque<RecordedDownload> current = new ArrayDeque<>();

	/** @param files in the order they were written */
	public RecordedFeed(RecordingReader reader, List<Resource> files) {
		this.reader = reader;
		this.files = List.copyOf(files);
	}

	/** @throws RealtimeFeedException after the last download, or if a file cannot be read */
	@Override
	public synchronized List<VehicleSnapshot> fetch() {
		if (!hasNext()) {
			throw new RealtimeFeedException("The recording has ended", null);
		}
		return current.removeFirst().vehicles();
	}

	public synchronized boolean hasNext() {
		while (current.isEmpty() && nextFile < files.size()) {
			current = new ArrayDeque<>(reader.read(files.get(nextFile++)));
		}
		return !current.isEmpty();
	}

	/**
	 * The demo's "now": the day of the last download is "today", so the default period of the
	 * page ends with the recording, even if it started the evening before.
	 *
	 * @throws IllegalStateException if the recording has no downloads at all
	 */
	public Instant lastDownloadAt() {
		for (int i = files.size() - 1; i >= 0; i--) {
			List<RecordedDownload> downloads = reader.read(files.get(i));
			if (!downloads.isEmpty()) {
				return downloads.getLast().downloadedAt();
			}
		}
		throw new IllegalStateException("The recording has no downloads");
	}

	/** @throws IllegalStateException if the recording has no downloads at all */
	public Instant firstDownloadAt() {
		for (Resource file : files) {
			List<RecordedDownload> downloads = reader.read(file);
			if (!downloads.isEmpty()) {
				return downloads.getFirst().downloadedAt();
			}
		}
		throw new IllegalStateException("The recording has no downloads");
	}
}
