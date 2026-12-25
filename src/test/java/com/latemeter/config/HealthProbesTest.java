package com.latemeter.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

/**
 * Kubernetes asks these two addresses whether a pod is alive and ready; outside Kubernetes too,
 * so that they can be tried locally. Nothing else of the Actuator may be open. Runs the web part
 * only, with the real application.yml and no database.
 */
class HealthProbesTest {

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
	@ValueSource(strings = { "/actuator/health/liveness", "/actuator/health/readiness" })
	void probesAnswerUp(String path) throws IOException, InterruptedException {
		HttpResponse<String> response = get(path);

		assertEquals(200, response.statusCode());
		assertTrue(response.body().contains("\"UP\""), response.body());
	}

	@ParameterizedTest
	@ValueSource(strings = { "/actuator/env", "/actuator/configprops", "/actuator/beans", "/actuator/loggers" })
	void otherEndpointsAreClosed(String path) throws IOException, InterruptedException {
		assertEquals(404, get(path).statusCode());
	}

	private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
		return HTTP.send(HttpRequest.newBuilder(URI.create(base + path)).build(), HttpResponse.BodyHandlers.ofString());
	}
}
