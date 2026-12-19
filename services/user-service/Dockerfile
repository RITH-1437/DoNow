# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S donow && adduser -S donow -G donow
COPY --from=build /app/target/*.jar app.jar
RUN chown -R donow:donow /app
USER donow

EXPOSE 1439

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
