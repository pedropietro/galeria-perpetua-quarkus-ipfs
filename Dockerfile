FROM node:22-bookworm AS node

FROM maven:3.9.11-eclipse-temurin-21 AS build
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules /usr/local/lib/node_modules
RUN ln -sf ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
    && ln -sf ../lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx \
    && node --version && npm --version
WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core libfreetype6 \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY deploy/app/healthcheck.sh /app/healthcheck.sh
COPY --from=build /workspace/target/quarkus-app/ /app/
RUN chmod +x /app/healthcheck.sh
EXPOSE 8080
ENTRYPOINT ["bash", "-c", "mkdir -p /data/h2 /data/ipfs && exec java -jar /app/quarkus-run.jar"]
