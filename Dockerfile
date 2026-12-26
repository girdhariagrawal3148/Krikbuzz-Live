FROM node:24-bookworm-slim AS frontend
WORKDIR /build
COPY package.json package-lock.json ./
# Skip the optional local AI installation. Render uses the hosted model.
RUN npm ci --ignore-scripts --no-audit --no-fund
COPY index.html vite.config.js ./
COPY public/ public/
COPY web/ web/
RUN npm run build

FROM maven:3-eclipse-temurin-25-noble AS backend
WORKDIR /build
COPY pom.xml ./
COPY src/ src/
COPY --from=frontend /build/dist/static/ dist/static/
RUN mvn -B -ntp package && test -s target/classes/static/index.html

FROM eclipse-temurin:25-jre-noble
WORKDIR /app
COPY --from=backend /build/target/krikbuzz-*.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app/app.jar"]
