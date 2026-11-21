# --- Étape 1 : compilation avec Maven ---
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
# Les dépendances sont téléchargées d'abord : cette couche reste en cache tant que pom.xml ne change pas.
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package

# --- Étape 2 : image d'exécution légère (JRE seul, sans Maven ni code source) ---
FROM eclipse-temurin:17-jre
WORKDIR /app
# Le service ne tourne pas en root (principe du moindre privilège).
RUN useradd --system --no-create-home spring
USER spring
COPY --from=build /app/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
