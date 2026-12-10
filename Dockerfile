# ---- build stage: JDK and Maven, thrown away afterwards ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /build

# dependencies first: this layer is reused until pom.xml changes
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline

COPY src src
# tests need Docker (Testcontainers), so they run on the developer machine, not inside the build
RUN ./mvnw -B -q package -DskipTests && cp target/wms-*.jar app.jar

# ---- run stage: only a Java runtime and the jar ----
FROM eclipse-temurin:25-jre
WORKDIR /app
# do not run as root
RUN useradd --system --no-create-home wms
USER wms
COPY --from=build /build/app.jar app.jar
# never run an image with the dev profile: its secret and admin password are public in the repository
ENV SPRING_PROFILES_ACTIVE=docker
EXPOSE 8080
# use at most 75% of the container's memory for the heap
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
