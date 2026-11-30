# Build from the server/ directory:  docker build -t lumen-torbox-proxy .
# Run:  docker run -d --env-file .env -p 8787:8787 lumen-torbox-proxy
FROM gradle:8.11.1-jdk17 AS build
WORKDIR /src
COPY settings.gradle.kts build.gradle.kts ./
COPY src ./src
RUN gradle --no-daemon installDist -x test

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/build/install/lumen-torbox-proxy /app
RUN useradd --system --uid 10001 lumen
USER lumen
EXPOSE 8787
ENTRYPOINT ["/app/bin/lumen-torbox-proxy"]
