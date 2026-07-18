# syntax=docker/dockerfile:1.7
# Build a partir da raiz do reactor Maven: docker build -f outbox-relay/Dockerfile -t outbox-relay:local .
# Detalhes em README.md.

########## deps: resolve dependências externas antes de copiar o código ##########
FROM maven:3.9-eclipse-temurin-25-alpine AS deps
WORKDIR /build
COPY pom.xml ./
COPY shared-contracts/pom.xml shared-contracts/pom.xml
COPY outbox-api/pom.xml outbox-api/pom.xml
COPY outbox-relay/pom.xml outbox-relay/pom.xml
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -q -pl outbox-relay -am dependency:go-offline

########## build: compila e empacota o jar ##########
FROM deps AS build
COPY shared-contracts/src shared-contracts/src
COPY outbox-relay/src outbox-relay/src
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -q -pl outbox-relay -am -DskipTests package \
    && cp outbox-relay/target/outbox-relay-*-exec.jar /build/app.jar

########## runtime: JRE mínimo, usuário não-root, flags do Java 25 ##########
FROM eclipse-temurin:25-jre-alpine AS runtime
RUN addgroup -S spring && adduser -S spring -G spring
WORKDIR /app
COPY --from=build --chown=spring:spring /build/app.jar app.jar
USER spring:spring

EXPOSE 8082

ENV JAVA_OPTS="-XX:+UseCompactObjectHeaders -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
