package com.latemeter.data.feed;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.time.Duration;

import org.springframework.core.io.Resource;

import com.google.transit.realtime.GtfsRealtime.FeedMessage;

/** The Adaptee of the Adapter pattern: downloads and decodes the protobuf message. */
public final class GtfsRealtimeClient {

	// Short, because the next download comes in seconds and replaces a lost one.
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

	private final Resource location;

	public GtfsRealtimeClient(Resource location) {
		this.location = location;
	}

	/** @throws IOException also when the answer is empty or is not a GTFS Realtime message */
	public FeedMessage download() throws IOException {
		URLConnection connection = location.getURL().openConnection();
		connection.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
		connection.setReadTimeout((int) READ_TIMEOUT.toMillis());
		try (InputStream in = connection.getInputStream()) {
			return FeedMessage.parseFrom(in);
		}
	}
}
