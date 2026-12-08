# ── Stage 1: build the processor JAR ───────────────────────────────────────
# First run takes several minutes: javacv-platform downloads ~700 MB of native
# binaries. Subsequent builds are fast because Maven's local repository is
# in the layer cache.
FROM maven:3.9-eclipse-temurin-21 AS jar-builder
WORKDIR /build
COPY processor/ processor/
RUN mvn -f processor/pom.xml -B -DskipTests package
# YuNet face model (not committed to the repo; checked against a SHA-256 hash).
RUN bash processor/scripts/download-models.sh

# ── Stage 2: runtime ────────────────────────────────────────────────────────
# eclipse-temurin:21-jre-jammy = Java 21 JRE on Ubuntu 22.04 LTS
FROM eclipse-temurin:21-jre-jammy

# Install Node.js 22 (LTS), ffmpeg (which includes ffprobe) and GTK 2 (OpenCV's natives need it).
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl ffmpeg libgtk2.0-0 \
 && curl -fsSL https://deb.nodesource.com/setup_22.x | bash - \
 && apt-get install -y --no-install-recommends nodejs \
 && apt-get clean \
 && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Install server production dependencies first (cached layer).
COPY server/package*.json server/
RUN npm ci --prefix server --omit=dev

# Copy server source (node_modules excluded via .dockerignore).
COPY server/ server/

# Copy the assembled JAR from stage 1.
COPY --from=jar-builder /build/processor/target/videoprocessor.jar \
     processor/target/videoprocessor.jar
COPY --from=jar-builder /build/processor/models processor/models

# Copy the pre-built frontend.
# Before running `docker build`, build the frontend and copy its output here:
#   cd ../centroid-finder-frontend && npm run build
#   cp -r dist ../centroid-finder/frontend-dist
COPY frontend-dist/ frontend-dist/

# Create data directories. Mount these as volumes in production so data
# survives container restarts.
RUN mkdir -p videos results jobs

# Run as uid 1000, the user Hugging Face Spaces uses for Docker containers, so
# the server can write uploads, results and job files into the data folders.
# The check keeps the build working if the base image already has uid 1000.
RUN (id -u 1000 >/dev/null 2>&1 || useradd --uid 1000 --create-home app) \
 && chown -R 1000:1000 videos results jobs
USER 1000

EXPOSE 3000

# NODE_ENV=production marks the session cookie Secure (requires HTTPS).
# Remove it or set to 'development' when testing over plain HTTP.
ENV NODE_ENV=production

CMD ["node", "server/index.js"]
