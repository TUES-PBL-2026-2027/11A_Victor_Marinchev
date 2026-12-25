package com.latemeter.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * A path under /api/ that the API does not have gets our error code, as every other API error.
 * Spring answers such a path only through the whole web stack, so the web part runs here, without
 * the controllers and without a database.
 */
class UnknownApiPathTest {

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private static ConfigurableApplicationContext web;
	private static String base;

	@BeforeAll
	static void start() {
		web = new SpringApplicationBuilder(StaticFilesCachingTest.WebOnly.class, ApiExceptionHandler.class)
				.properties("server.port=0", "spring.main.banner-mode=off")
				.run();
		base = "http://localhost:" + web.getEnvironment().getProperty("local.server.port");
	}

	@AfterAll
	static void stop() {
		web.close();
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api", "/api/nope", "/api/lines/TRAM/20/nope" })
	void unknownApiPathIsNotFoundWithOurCode(String path) throws IOException, InterruptedException {
		HttpResponse<String> response = get(path);

		assertEquals(404, response.statusCode());
		assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
		assertEquals("{\"code\":\"UNKNOWN_PATH\",\"parameter\":null}", response.body());
	}

	@Test
	void missingFileOutsideTheApiKeepsTheUsualNotFound() throws IOException, InterruptedException {
		HttpResponse<String> response = get("/nope.html");

		assertEquals(404, response.statusCode());
		assertFalse(response.body().contains("UNKNOWN_PATH"));
	}

	@Test
	void thePageIsStillServed() throws IOException, InterruptedException {
		assertEquals(200, get("/").statusCode());
	}

	private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
		return HTTP.send(HttpRequest.newBuilder(URI.create(base + path)).build(), HttpResponse.BodyHandlers.ofString());
	}
}
