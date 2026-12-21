package com.latemeter.data.feed;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;

import org.springframework.core.io.Resource;

/** The GTFS ZIP at a web address or in a local file; Resource makes them look the same. */
public final class GtfsZipScheduleSource implements ScheduleSource {

	// Without timeouts, a server that stops answering would block the import forever.
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

	private final Resource location;

	public GtfsZipScheduleSource(Resource location) {
		this.location = location;
	}

	@Override
	public Schedule open() {
		try {
			return openCopy();
		}
		catch (IOException e) {
			throw new InvalidScheduleException("Cannot open the GTFS ZIP from " + location, e);
		}
	}

	/** Saves the ZIP as it is, e.g. to keep a copy for the demo. */
	public void downloadTo(Path target) {
		try {
			download(target);
		}
		catch (IOException e) {
			throw new InvalidScheduleException("Cannot download the GTFS ZIP from " + location, e);
		}
	}

	private Schedule openCopy() throws IOException {
		Path copy = Files.createTempFile("latemeter-gtfs-", ".zip");
		try {
			download(copy);
			return new GtfsZipSchedule(copy);
		}
		catch (IOException e) {
			Files.deleteIfExists(copy);
			throw e;
		}
	}

	private void download(Path target) throws IOException {
		URLConnection connection = location.getURL().openConnection();
		connection.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
		connection.setReadTimeout((int) READ_TIMEOUT.toMillis());
		try (InputStream in = connection.getInputStream()) {
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
