# Pinned base image (Temurin JDK 17, Ubuntu 22.04). The project has NO third-party dependencies,
# so the only moving part is this tag: the build is the JDK's javac and nothing else.
FROM eclipse-temurin:17.0.13_11-jdk-jammy
WORKDIR /app
COPY . .
RUN sh scripts/build.sh
CMD ["sh", "scripts/run.sh"]
