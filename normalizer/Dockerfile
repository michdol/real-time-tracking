FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# bash is needed by sbt-native-packager's generated launcher script in /app/bin/
RUN apk add --no-cache bash && \
    addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --chown=appuser:appgroup normalizer/target/universal/stage /app

USER appuser

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

ENTRYPOINT ["/app/bin/normalizer"]
