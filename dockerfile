FROM eclipse-temurin:25-jre@sha256:dfc3c9a1ed9f76349636383b3d207457dbf79738a392d6318a02a4f893931658

RUN mkdir -p /app
COPY dist/*.jar /app/service.jar
ENTRYPOINT ["java", "-jar", "/app/service.jar"]