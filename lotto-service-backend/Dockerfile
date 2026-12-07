FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /app
COPY gradlew build.gradle settings.gradle ./
COPY gradle ./gradle
COPY src/main ./src/main
RUN sed -i 's/\r$//' gradlew && sh ./gradlew --no-daemon bootJar -x test

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system lotto && useradd --system --gid lotto lotto
COPY --from=build /app/build/libs/*.jar app.jar
ENV JAVA_TOOL_OPTIONS=-Xmx768m
USER lotto
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
