package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

/**
 * A new version of the page must reach the browser at once: the files in the jar all carry
 * the same date, so a cache keyed on it never noticed an update. Runs the web part only,
 * with the real application.yml and no database.
 */
class StaticFilesCachingTest {

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private static ConfigurableApplicationContext web;
	private static String base;

	@Configuration
	@EnableAutoConfiguration(excludeName = {
			"org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
			"org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration" })
	static class WebOnly {
	}

	@BeforeAll
	static void start() {
		web = new SpringApplicationBuilder(WebOnly.class)
				.properties("server.port=0", "spring.main.banner-mode=off")
				.run();
		base = "http://localhost:" + web.getEnvironment().getProperty("local.server.port");
	}

	@AfterAll
	static void stop() {
		web.close();
	}

	@ParameterizedTest
	@ValueSource(strings = { "/", "/index.html", "/app.js", "/i18n.js", "/styles.css", "/vendor/leaflet.js" })
	void theBrowserMustAskForEveryFileAgain(String path) throws IOException, InterruptedException {
		HttpResponse<Void> response = get(path, null);

		assertEquals(200, response.statusCode());
		assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-cache"),
				path + " has no Cache-Control: no-cache");
		assertTrue(response.headers().firstValue("Last-Modified").isEmpty(), path + " still sends Last-Modified");
	}

	@ParameterizedTest
	@ValueSource(strings = { "/", "/app.js" })
	void aDateFromTheBrowserNeverHidesANewVersion(String path) throws IOException, InterruptedException {
		// Later than any file: a server that compares dates would answer 304 Not Modified.
		String tomorrow = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC).plusDays(1));

		assertEquals(200, get(path, tomorrow).statusCode());
	}

	private static HttpResponse<Void> get(String path, String ifModifiedSince)
			throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path));
		if (ifModifiedSince != null) {
			request.header("If-Modified-Since", ifModifiedSince);
		}
		return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding());
	}
}
