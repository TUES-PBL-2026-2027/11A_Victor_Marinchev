# LateMeter: build the JAR in one stage, run it in a smaller one as a non-root user.
#   docker build -t latemeter .
# The tests are not run here: CI runs them before it builds the image.

# --- Build: JDK + Maven Wrapper; this stage is thrown away. ---
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

# The dependencies first: this layer is rebuilt only when pom.xml changes, not with every source change.
COPY mvnw pom.xml ./
COPY .mvn/wrapper/maven-wrapper.properties .mvn/wrapper/
RUN sh ./mvnw -B -q dependency:go-offline

COPY src/main/ src/main/
RUN sh ./mvnw -B -q package -DskipTests \
    && mv target/latemeter-*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# --- Run: JRE only, no Maven, no sources. ---
FROM eclipse-temurin:21-jre-noble

RUN groupadd --system --gid 10001 latemeter \
    && useradd --system --uid 10001 --gid latemeter --no-create-home --shell /usr/sbin/nologin latemeter

WORKDIR /app
# From the least to the most often changed, so that an update of the code replaces only the last layer.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER 10001
EXPOSE 8080

# Docker Compose shows it as the health of the container; Kubernetes uses its own probes instead.
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=3 \
    CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1

# Without a limit the JVM takes a quarter of the container's memory for the heap; 75% leaves room
# for the rest of the JVM. The time zone is set by main(), so no TZ is needed.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
