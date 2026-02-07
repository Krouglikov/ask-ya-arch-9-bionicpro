FROM maven:3.8.6 AS builder

WORKDIR /app
COPY . .

# Сборка приложения
RUN mvn clean package -DskipTests

# Запуск на легковесном JRE-образе
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app
COPY --from=builder /app/target/bionicpro-auth-1.0.0.jar app.jar

EXPOSE 9090

ENTRYPOINT ["java", "-jar", "app.jar"]