# One Dockerfile for all three apps. Pick the app with --build-arg MODULE=api|worker|web
# (docker compose does this for you).

# ---- build stage ----
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
ARG MODULE

# Copy poms first so dependency downloads are cached between code changes.
COPY pom.xml .
COPY parser/pom.xml parser/
COPY common/pom.xml common/
COPY api/pom.xml api/
COPY worker/pom.xml worker/
COPY web/pom.xml web/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${MODULE} -am dependency:go-offline || true

COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${MODULE} -am package -DskipTests \
 && cp ${MODULE}/target/${MODULE}-*.jar /app.jar

# ---- runtime stage ----
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 app
USER 10001
WORKDIR /app
COPY --from=build /app.jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
