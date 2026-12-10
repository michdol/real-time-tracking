FROM sbtscala/scala-sbt:eclipse-temurin-21.0.5_11_1.10.7_3.6.3 AS builder

WORKDIR /app

COPY build.sbt ./
COPY project ./project
RUN sbt update

COPY src ./src
RUN sbt "set assembly / test := {}" assembly

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser

COPY --from=builder /app/target/scala-3.6.3/normalizer.jar /app/normalizer.jar

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/normalizer.jar"]
