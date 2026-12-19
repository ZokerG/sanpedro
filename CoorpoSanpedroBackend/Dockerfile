# ---- Stage 1: Build ----
# El .jar no depende de la arquitectura: se compila en la nativa de quien construye (rápido) y solo el runtime va a la de destino
FROM --platform=$BUILDPLATFORM eclipse-temurin:17-jdk-jammy AS builder

WORKDIR /app

# Copiar archivos de dependencias primero (cache layer)
COPY mvnw pom.xml ./
COPY .mvn .mvn

# Descargar dependencias sin compilar el código fuente
RUN ./mvnw dependency:go-offline -B

# Copiar fuente y compilar
COPY src ./src
RUN ./mvnw package -DskipTests -B

# ---- Stage 2: Runtime ----
FROM eclipse-temurin:17-jre-jammy AS runtime

WORKDIR /app

# Hora de Colombia: los registros y las horas que no pasan por el reloj de la app salen en hora local
ENV TZ=America/Bogota
# Memoria de la JVM: ajustable desde el .env (p. ej. -Xmx768m en una instancia de 2 GB)
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -Duser.timezone=America/Bogota"

# Usuario no-root por seguridad
RUN groupadd -r spring && useradd -r -g spring spring

# Copiar JAR desde stage de build
COPY --from=builder /app/target/*.jar app.jar

RUN chown spring:spring app.jar

USER spring

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
