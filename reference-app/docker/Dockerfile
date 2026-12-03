# Imagem genérica dos componentes. O jar é gerado antes por ./gradlew bootJar.
FROM eclipse-temurin:21-jre
ARG JAR
COPY ${JAR} /app/app.jar
ENV TZ=UTC
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
