package com.latemeter.data.feed;

import java.util.List;

import com.latemeter.model.VehicleSnapshot;

/** The Target of the Adapter pattern: what the service layer needs, without protobuf. */
public interface RealtimeFeed {

	/**
	 * @return the current position of every vehicle in the network
	 * @throws RealtimeFeedException if the data cannot be downloaded or read
	 */
	List<VehicleSnapshot> fetch();
}
