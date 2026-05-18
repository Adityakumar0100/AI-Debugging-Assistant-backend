# ============================================================
# DebugMind AI — Dockerfile
# Java 21 + Maven + Spring Boot
# For deployment on Render / Railway / any Docker host
# ============================================================

# ── STAGE 1: BUILD ───────────────────────────────────────────
# Use official Maven image with Java 21 to build the JAR
FROM maven:3.9.6-eclipse-temurin-21 AS builder

# Set working directory inside container
WORKDIR /app

# ── Copy pom.xml first (Docker layer caching trick) ──────────
# This means Maven dependencies are only re-downloaded
# when pom.xml changes — not on every code change
COPY pom.xml .

# Download all dependencies (cached as a separate layer)
RUN mvn dependency:go-offline -B

# ── Copy the rest of the source code ─────────────────────────
COPY src ./src

# ── Build the JAR (skip tests for faster builds) ─────────────
RUN mvn clean package -DskipTests -B

# ── STAGE 2: RUN ─────────────────────────────────────────────
# Use a smaller JRE-only image to run the JAR
# This keeps the final image small (~200MB vs ~500MB)
FROM eclipse-temurin:21-jre-jammy

# Set working directory
WORKDIR /app

# Create upload directory for temporary file storage
RUN mkdir -p /tmp/debugmind-uploads

# ── Copy only the built JAR from Stage 1 ─────────────────────
COPY --from=builder /app/target/debugmind-backend-1.0.0.jar app.jar

# ── Expose port 8080 ─────────────────────────────────────────
EXPOSE 8080

# ── JVM tuning for container environments ────────────────────
# -XX:+UseContainerSupport    → respect Docker memory limits
# -XX:MaxRAMPercentage=75.0   → use 75% of container RAM for heap
# -Djava.security.egd=...     → faster startup (avoids entropy wait)
ENV JAVA_OPTS="-XX:+UseContainerSupport \
               -XX:MaxRAMPercentage=75.0 \
               -Djava.security.egd=file:/dev/./urandom"

# ── Start the application ────────────────────────────────────
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]