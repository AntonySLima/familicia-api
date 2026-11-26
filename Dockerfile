# Estágio 1: Build do Frontend (React + Vite)
FROM node:22-alpine AS frontend-build
WORKDIR /frontend
COPY frontend/package*.json ./
RUN npm install --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# Estágio 2: Build do Backend (Spring Boot + Java 21) com o Frontend embutido
FROM eclipse-temurin:21-jdk-alpine AS backend-build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw dependency:go-offline -B
COPY src/ src/
# Substitui o bundle estatico versionado pelo bundle recem-gerado no estágio 1
RUN rm -rf src/main/resources/static && mkdir -p src/main/resources/static
COPY --from=frontend-build /frontend/dist/ src/main/resources/static/
RUN ./mvnw clean package -DskipTests -B

# Estágio 3: Imagem final enxuta de Produção (JRE 21)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=backend-build --chown=app:app /app/target/*.jar app.jar
USER app
# Limita a JVM ao mem_limit do container (ex.: 512 MB no Render / 768 MB na VPS)
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
