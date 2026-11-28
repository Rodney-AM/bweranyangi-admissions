# Bweranyangi website + admissions - production image for Google Cloud Run.
# Built in the cloud by deploy\deploy.bat (Cloud Build), so nothing needs to be installed locally except gcloud.

# ---------- 1. Build: server + optimised web portal ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
# Windows checkouts can have CRLF line endings, which break the Linux wrapper script
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew --no-daemon --console=plain \
      -Dorg.gradle.jvmargs="-Xmx2g -Dfile.encoding=UTF-8" -Pkotlin.daemon.jvmargs=-Xmx2g \
      -Pbweras.portalMode=production \
      :server:installDist

# ---------- 2. Run: small Java 21 runtime ----------
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/server/build/install/server /app
# Fast start-up and modest memory for a single small instance
ENV JAVA_OPTS="-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=75 -Xss512k -Dfile.encoding=UTF-8"
# Uploaded files (result slips, gallery, news photos, backups) live on the Cloud Storage bucket mounted at /data
ENV BWERAS_DATA_DIR=/data/files
ENV PORT=8080
EXPOSE 8080
CMD ["/app/bin/server"]
