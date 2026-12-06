FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY platform/pom.xml platform/
COPY device-simulator device-simulator
RUN mvn -q -pl device-simulator -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
COPY --from=build /src/device-simulator/target/vitalink-device-simulator-*.jar /app/simulator.jar
ENTRYPOINT ["java", "-jar", "/app/simulator.jar"]
