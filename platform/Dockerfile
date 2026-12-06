# Build from repo root:  docker build -f platform/Dockerfile -t vitalink/platform .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY platform/pom.xml platform/
COPY device-simulator/pom.xml device-simulator/
RUN mvn -q -pl platform -am dependency:go-offline
COPY platform platform
RUN mvn -q -pl platform -am package -DskipTests && \
    java -Djarmode=tools -jar platform/target/vitalink-platform-*.jar extract --layers --launcher --destination /extracted

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER app
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseZGC -XX:+ZGenerational"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
