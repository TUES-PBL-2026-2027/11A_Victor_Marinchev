package com.latemeter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * The rules of the Docker and CI files that a mistake would break quietly: the collected data, the
 * password, the user the application runs as, and what is published. Reads the files of the project.
 */
class DeploymentFilesTest {

	@Test
	void imageIsBuiltInTwoStagesFromOfficialImagesAndRunsAsANormalUser() throws IOException {
		List<String> lines = lines("Dockerfile");
		List<String> stages = lines.stream().filter(line -> line.startsWith("FROM ")).toList();

		assertEquals(2, stages.size(), "a build stage and a run stage: " + stages);
		assertTrue(stages.getFirst().endsWith(" AS build"), stages.getFirst());
		stages.forEach(stage -> assertTrue(stage.startsWith("FROM eclipse-temurin:21-"), stage));
		// The last USER after the last FROM decides who runs the application.
		List<String> runStage = lines.subList(lines.indexOf(stages.getLast()), lines.size());
		String user = runStage.stream().filter(line -> line.startsWith("USER ")).reduce((a, b) -> b).orElse("USER root");
		assertNotEquals("USER root", user);
		assertNotEquals("USER 0", user);
		assertTrue(runStage.stream().anyMatch(line -> line.startsWith("ENTRYPOINT [")),
				"exec form, so that java is PID 1 and gets the stop signal");
	}

	@Test
	void buildContextLeavesOutEverythingNotNeeded() throws IOException {
		List<String> rules = lines(".dockerignore").stream()
				.filter(line -> !line.isBlank() && !line.startsWith("#"))
				.toList();

		assertEquals("*", rules.getFirst(), "everything out, then only what the build needs");
		for (String rule : rules.stream().filter(line -> line.startsWith("!")).toList()) {
			for (String secretOrJunk : List.of(".env", ".git", "target", "recordings", "src/test", ".jar")) {
				assertFalse(rule.contains(secretOrJunk), rule + " lets " + secretOrJunk + " into the image");
			}
		}
	}

	@Test
	void composeKeepsTheCollectedDataAndThePasswordOutOfTheFile() throws IOException {
		Map<String, Object> compose = yaml("compose.yaml");
		Map<String, Object> services = map(compose.get("services"));
		Map<String, Object> postgres = map(services.get("postgres"));
		Map<String, Object> app = map(services.get("app"));

		assertEquals("postgres:17", postgres.get("image"));
		// Renaming the volume would start an empty database next to the collected one.
		assertTrue(map(compose.get("volumes")).containsKey("latemeter-data"));
		assertTrue(list(postgres.get("volumes")).contains("latemeter-data:/var/lib/postgresql/data"));
		for (Map.Entry<String, Object> service : services.entrySet()) {
			// A fixed name would stop a second copy of the stack (docker compose -p ...).
			assertFalse(map(service.getValue()).containsKey("container_name"), service.getKey());
			Object password = map(map(service.getValue()).get("environment")).get("POSTGRES_PASSWORD");
			assertTrue(String.valueOf(password).startsWith("${POSTGRES_PASSWORD"),
					service.getKey() + " must take the password from .env");
		}
		assertEquals("postgres", map(app.get("environment")).get("POSTGRES_HOST"));
	}

	@Test
	void appAndDatabaseShareTheirOwnNetwork() throws IOException {
		Map<String, Object> compose = yaml("compose.yaml");
		Map<String, Object> services = map(compose.get("services"));
		List<Object> appNetworks = list(map(services.get("app")).get("networks"));
		List<Object> databaseNetworks = list(map(services.get("postgres")).get("networks"));

		assertFalse(appNetworks.isEmpty());
		assertEquals(appNetworks, databaseNetworks);
		appNetworks.forEach(network -> assertTrue(map(compose.get("networks")).containsKey(network), network + ""));
	}

	@Test
	void ciTestsWithTheDatabaseAndPublishesOnlyFromMainWithTheCommitTag() throws IOException {
		Map<String, Object> workflow = yaml(".github/workflows/ci.yml");
		Map<String, Object> jobs = map(workflow.get("jobs"));
		Map<String, Object> image = map(jobs.get("image"));
		Map<String, Object> build = list(image.get("steps")).stream().map(DeploymentFilesTest::map)
				.filter(step -> String.valueOf(step.get("uses")).startsWith("docker/build-push-action@"))
				.findFirst().orElseThrow();
		Map<String, Object> buildInputs = map(build.get("with"));

		assertTrue(list(map(jobs.get("build-test")).get("steps")).stream().map(DeploymentFilesTest::map)
				.anyMatch(step -> "./mvnw -B verify -Pit".equals(step.get("run"))), "unit and integration tests");
		assertEquals("build-test", image.get("needs"), "no image from code that failed its tests");
		assertEquals("${{ github.event_name == 'push' && github.ref == 'refs/heads/main' }}",
				map(image.get("env")).get("PUBLISH"));
		assertEquals("${{ env.PUBLISH == 'true' }}", buildInputs.get("push"));
		assertTrue(String.valueOf(buildInputs.get("tags")).contains("${{ env.IMAGE }}:${{ github.sha }}"));
		// Only the image job may write packages; the rest of the workflow only reads the code.
		assertEquals(Map.of("contents", "read"), workflow.get("permissions"));
		assertEquals(Map.of("contents", "read", "packages", "write"), image.get("permissions"));
		assertFalse(map(jobs.get("build-test")).containsKey("permissions"));
	}

	private static List<String> lines(String file) throws IOException {
		return Files.readAllLines(Path.of(file), StandardCharsets.UTF_8).stream().map(String::strip).toList();
	}

	private static Map<String, Object> yaml(String file) throws IOException {
		return new Yaml().load(Files.readString(Path.of(file), StandardCharsets.UTF_8));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> list(Object value) {
		return (List<Object>) value;
	}
}
