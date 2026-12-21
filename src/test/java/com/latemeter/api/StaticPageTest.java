package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The page must work without internet, so every file it loads is part of the program, and
 * every library copied into vendor/ keeps its license beside it.
 */
class StaticPageTest {

	private static final Pattern REFERENCE = Pattern.compile("(?:src|href)=\"([^\"]+)\"");

	/** The libraries in vendor/ and their license files. */
	private static final List<List<String>> VENDOR = List.of(
			List.of("vendor/chart.umd.min.js", "vendor/chart.js-LICENSE.txt"),
			List.of("vendor/leaflet.js", "vendor/leaflet-LICENSE.txt"),
			List.of("vendor/leaflet.css", "vendor/leaflet-LICENSE.txt"));

	@Test
	void everyLocalFileThePageLoadsExists() throws IOException {
		Set<String> local = new TreeSet<>();
		Matcher matcher = REFERENCE.matcher(read("static/index.html"));
		while (matcher.find()) {
			String target = matcher.group(1);
			if (!target.startsWith("http")) {
				local.add(target);
			}
		}
		assertFalse(local.isEmpty());
		for (String target : local) {
			assertNotNull(resource("static/" + target), "index.html refers to a missing file: " + target);
		}
	}

	@Test
	void everyLibraryIsLoadedAndHasItsLicense() throws IOException {
		String page = read("static/index.html");
		for (List<String> library : VENDOR) {
			assertTrue(page.contains("\"" + library.get(0) + "\""), "index.html does not load " + library.get(0));
			assertTrue(page.contains("\"" + library.get(1) + "\""), "the footer does not link " + library.get(1));
			assertNotNull(resource("static/" + library.get(1)), "missing license: " + library.get(1));
		}
	}

	/** The road colours of the street tiles look like delay colours, so they start grey. */
	@Test
	void theStreetMapIsGreyUntilThePassengerChoosesColour() throws IOException {
		assertTrue(read("static/index.html").contains("name=\"map-background\" value=\"grey\" checked"),
				"the grey map is not the checked option");
		// The page also falls back to the first one when nothing (or something unknown) is remembered.
		assertTrue(read("static/app.js").contains("MAP_BACKGROUNDS = [\"grey\", \"colour\"]"),
				"grey is not the first background in app.js");
		assertTrue(read("static/styles.css").contains(".map-box.grey-tiles .leaflet-tile-pane"),
				"the grey filter does not target only the tiles");
	}

	private static URL resource(String path) {
		return StaticPageTest.class.getClassLoader().getResource(path);
	}

	private static String read(String path) throws IOException {
		try (InputStream in = StaticPageTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(in, path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
