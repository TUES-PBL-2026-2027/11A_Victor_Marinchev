package com.latemeter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * The rules of the Docker, CI and Kubernetes files that a mistake would break quietly: the collected
 * data, the password, the user the application runs as, what is published and who collects. Reads
 * the files of the project.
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
			for (String secretOrJunk : List.of(".env", ".git", "target", "recordings", "src/test", ".jar", "demo")) {
				assertFalse(rule.contains(secretOrJunk), rule + " lets " + secretOrJunk + " into the image");
			}
		}
		// The last matching rule wins: the demo recording goes out again after src/main/ came in.
		assertTrue(rules.indexOf("src/main/resources/demo/") > rules.indexOf("!src/main/"),
				"the 12 MB demo recording stays out of the image");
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

	@Test
	void deploysOnlyFromMainAfterTheImageOnTheLocalRunner() throws IOException {
		Map<String, Object> jobs = map(yaml(".github/workflows/ci.yml").get("jobs"));
		Map<String, Object> deploy = map(jobs.get("deploy"));
		List<Map<String, Object>> steps = list(deploy.get("steps")).stream().map(DeploymentFilesTest::map).toList();
		List<String> scripts = steps.stream().map(step -> String.valueOf(step.get("run"))).toList();

		assertEquals("image", deploy.get("needs"), "the image of this commit must be published first");
		// Pull requests never reach the runner on this machine.
		assertEquals("github.event_name == 'push' && github.ref == 'refs/heads/main'", deploy.get("if"));
		assertEquals(List.of("self-hosted", "latemeter-k8s"), deploy.get("runs-on"));
		assertEquals("k8s-local", deploy.get("environment"));
		assertEquals("powershell", map(map(deploy.get("defaults")).get("run")).get("shell"));
		assertTrue(scripts.contains("kubectl --context docker-desktop apply -k k8s"));
		for (String deployment : List.of("latemeter-web", "latemeter-collector")) {
			assertTrue(scripts.stream().anyMatch(script -> script.contains("rollout status deployment/" + deployment)), deployment);
		}
		assertTrue(steps.stream().anyMatch(step -> "always()".equals(step.get("if"))
				&& String.valueOf(step.get("run")).startsWith("Remove-Item") && String.valueOf(step.get("run")).contains("secret.env")),
				"the password file is removed even after a failure");
		// The step that sets the SHA replaces exactly this line.
		assertEquals(1, lines("k8s/kustomization.yaml").stream().filter("newTag: latest"::equals).count());
		// And the change cause of the revision, so that rollout history names the commit.
		assertEquals(1, lines("k8s/kustomization.yaml").stream()
				.filter(line -> line.startsWith("kubernetes.io/change-cause: ")).count());
		assertTrue(scripts.stream().anyMatch(script -> script.contains("change-cause")
				&& script.contains("$env:GITHUB_SHA")), "a step writes the commit as the change cause");
		// A secret only through env: written into a script, it would end up in the script file.
		for (Map.Entry<String, Object> job : jobs.entrySet()) {
			for (Object step : list(map(job.getValue()).get("steps"))) {
				assertFalse(String.valueOf(map(step).get("run")).contains("secrets."), job.getKey() + ": " + map(step).get("name"));
			}
		}
	}

	@Test
	void kubernetesTakesEveryFileAndThePasswordOnlyFromTheIgnoredFile() throws IOException {
		Map<String, Object> kustomization = yaml("k8s/kustomization.yaml");
		List<String> manifests;
		try (var files = Files.list(Path.of("k8s"))) {
			manifests = files.map(file -> file.getFileName().toString())
					.filter(name -> name.endsWith(".yaml") && !name.equals("kustomization.yaml"))
					.sorted().toList();
		}
		Map<String, Object> secret = map(list(kustomization.get("secretGenerator")).getFirst());

		assertEquals(manifests, list(kustomization.get("resources")).stream().map(String::valueOf).sorted().toList(),
				"a file left out of the kustomization is never applied");
		assertEquals("latemeter-db", secret.get("name"));
		assertEquals(List.of("secret.env"), secret.get("envs"));
		assertTrue(lines(".gitignore").contains("/k8s/secret.env"));
		assertTrue(Files.exists(Path.of("k8s/secret.env.example")));
		kubernetes().forEach(resource -> assertNotEquals("Secret", resource.get("kind"), "a Secret in Git: " + resource));
	}

	@Test
	void theChangeCauseIsOnTheDeploymentsAndNotOnTheirPods() throws IOException {
		Map<String, Object> patch = map(list(yaml("k8s/kustomization.yaml").get("patches")).getFirst());
		String operations = String.valueOf(patch.get("patch"));

		// A StatefulSet would get it too without the kind, and a pod template would restart its pods.
		assertEquals(Map.of("kind", "Deployment"), patch.get("target"));
		assertTrue(operations.contains("path: /metadata/annotations"), operations);
		assertFalse(operations.contains("template"), operations);
	}

	@Test
	void everyPasswordInTheClusterComesFromTheSecret() throws IOException {
		for (Map<String, Object> workload : workloads()) {
			for (Map<String, Object> container : containers(workload)) {
				for (Object variable : list(container.getOrDefault("env", List.of()))) {
					Map<String, Object> env = map(variable);
					if (String.valueOf(env.get("name")).contains("PASSWORD")) {
						assertFalse(env.containsKey("value"), name(workload) + " writes " + env.get("name"));
						assertEquals("latemeter-db", map(map(env.get("valueFrom")).get("secretKeyRef")).get("name"));
					}
				}
			}
		}
		map(resource("ConfigMap", "latemeter-config").get("data")).keySet()
				.forEach(key -> assertFalse(key.contains("PASSWORD"), key));
	}

	@Test
	void applicationPodsPullThePrivateImageAndRunAsANormalUser() throws IOException {
		for (String deployment : List.of("latemeter-web", "latemeter-collector")) {
			Map<String, Object> pod = podSpec(resource("Deployment", deployment));
			Map<String, Object> app = containers(resource("Deployment", deployment)).stream()
					.filter(container -> "latemeter".equals(container.get("name"))).findFirst().orElseThrow();

			// The package in GHCR is private; the Secret is created by hand, outside the repository.
			assertEquals(List.of(Map.of("name", "ghcr-pull")), pod.get("imagePullSecrets"), deployment);
			// Without a tag: the kustomization sets it, and CI sets the commit SHA there.
			assertEquals("ghcr.io/tues-pbl-2026-2027/11a_victor_marinchev", app.get("image"), deployment);
			assertEquals(true, map(pod.get("securityContext")).get("runAsNonRoot"), deployment);
			assertEquals(false, pod.get("enableServiceLinks"), deployment + ": POSTGRES_PORT=tcp://... from the Service");
			assertEquals("/actuator/health/readiness", map(map(app.get("readinessProbe")).get("httpGet")).get("path"));
			assertEquals("/actuator/health/liveness", map(map(app.get("livenessProbe")).get("httpGet")).get("path"));
		}
		assertEquals("ghcr.io/tues-pbl-2026-2027/11a_victor_marinchev",
				map(list(yaml("k8s/kustomization.yaml").get("images")).getFirst()).get("name"));
	}

	@Test
	void webPodsAreReplacedOneByOneAndOnlyOneCollects() throws IOException {
		Map<String, Object> web = map(resource("Deployment", "latemeter-web").get("spec"));
		Map<String, Object> collector = map(resource("Deployment", "latemeter-collector").get("spec"));

		assertEquals(2, web.get("replicas"));
		assertEquals("RollingUpdate", map(web.get("strategy")).get("type"));
		assertEquals(0, map(map(web.get("strategy")).get("rollingUpdate")).get("maxUnavailable"),
				"an old pod stops only when a new one is ready");
		assertEquals("false", collectionEnabled("latemeter-web"));
		// Two collectors would store every arrival twice; Recreate stops the old one first.
		assertEquals(1, collector.get("replicas"));
		assertEquals("Recreate", map(collector.get("strategy")).get("type"));
		assertEquals("true", collectionEnabled("latemeter-collector"));
	}

	@Test
	void databaseKeepsItsDataOnAPersistentVolumeAndOnlyThePageIsOpen() throws IOException {
		Map<String, Object> postgres = resource("StatefulSet", "postgres");
		Map<String, Object> container = containers(postgres).getFirst();
		Map<String, Object> claim = resource("PersistentVolumeClaim", "postgres-data");
		Map<String, Object> volume = resource("PersistentVolume", String.valueOf(map(claim.get("spec")).get("volumeName")));
		Map<String, Object> web = map(resource("Service", "latemeter-web").get("spec"));

		assertEquals("postgres:17", container.get("image"));
		assertEquals(List.of(Map.of("name", "data", "mountPath", "/var/lib/postgresql/data")), container.get("volumeMounts"));
		assertEquals(List.of(Map.of("name", "data", "persistentVolumeClaim", Map.of("claimName", "postgres-data"))),
				podSpec(postgres).get("volumes"));
		assertEquals("Retain", map(volume.get("spec")).get("persistentVolumeReclaimPolicy"), "deleting the claim keeps the data");
		assertEquals("ClusterIP", map(resource("Service", "postgres").get("spec")).get("type"));
		assertEquals("postgres", map(resource("ConfigMap", "latemeter-config").get("data")).get("POSTGRES_HOST"));
		assertEquals("NodePort", web.get("type"));
		assertEquals(30080, map(list(web.get("ports")).getFirst()).get("nodePort"));
		assertEquals(map(map(resource("Deployment", "latemeter-web").get("spec")).get("selector")).get("matchLabels"),
				web.get("selector"));
	}

	private static String collectionEnabled(String deployment) throws IOException {
		return containers(resource("Deployment", deployment)).stream()
				.flatMap(container -> list(container.getOrDefault("env", List.of())).stream())
				.map(DeploymentFilesTest::map)
				.filter(env -> "LATEMETER_COLLECTION_ENABLED".equals(env.get("name")))
				.map(env -> String.valueOf(env.get("value")))
				.findFirst().orElseThrow();
	}

	/** Every resource of the kustomization, from all its files. */
	private static List<Map<String, Object>> kubernetes() throws IOException {
		List<Map<String, Object>> resources = new ArrayList<>();
		for (Object file : list(yaml("k8s/kustomization.yaml").get("resources"))) {
			for (Object document : new Yaml().loadAll(Files.readString(Path.of("k8s", file.toString()), StandardCharsets.UTF_8))) {
				resources.add(map(document));
			}
		}
		return resources;
	}

	private static Map<String, Object> resource(String kind, String name) throws IOException {
		return kubernetes().stream()
				.filter(resource -> kind.equals(resource.get("kind")) && name.equals(name(resource)))
				.findFirst().orElseThrow(() -> new AssertionError("no " + kind + " " + name));
	}

	private static List<Map<String, Object>> workloads() throws IOException {
		return kubernetes().stream()
				.filter(resource -> List.of("Deployment", "StatefulSet").contains(resource.get("kind"))).toList();
	}

	private static Map<String, Object> podSpec(Map<String, Object> workload) {
		return map(map(map(workload.get("spec")).get("template")).get("spec"));
	}

	/** The init containers too: they get settings like the others. */
	private static List<Map<String, Object>> containers(Map<String, Object> workload) {
		Map<String, Object> pod = podSpec(workload);
		return Stream.concat(list(pod.get("containers")).stream(),
				list(pod.getOrDefault("initContainers", List.of())).stream()).map(DeploymentFilesTest::map).toList();
	}

	private static String name(Map<String, Object> resource) {
		return String.valueOf(map(resource.get("metadata")).get("name"));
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
