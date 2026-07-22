# syntax=docker/dockerfile:1.7

FROM maven:3.9-eclipse-temurin-25-alpine AS deps
WORKDIR /build
COPY pom.xml ./
COPY payment-gateway-simulator/pom.xml payment-gateway-simulator/pom.xml
COPY payment-client/pom.xml payment-client/pom.xml
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -q -pl payment-gateway-simulator -am dependency:go-offline

FROM deps AS build
COPY payment-gateway-simulator/src payment-gateway-simulator/src
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -q -pl payment-gateway-simulator -am -DskipTests package \
    && cp payment-gateway-simulator/target/payment-gateway-simulator-*-exec.jar /build/app.jar

FROM eclipse-temurin:25-jre-alpine AS runtime
RUN addgroup -S spring && adduser -S spring -G spring
WORKDIR /app
COPY --from=build --chown=spring:spring /build/app.jar app.jar
USER spring:spring

EXPOSE 9091

ENV JAVA_OPTS="-XX:+UseCompactObjectHeaders -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
