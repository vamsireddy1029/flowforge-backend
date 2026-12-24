# ---- build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q clean package -DskipTests

# ---- run ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# JAVA_OPTS can be set per host (e.g. on a 512 MB free instance: -Xmx320m -XX:+UseSerialGC)
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=65 $JAVA_OPTS -jar app.jar"]
