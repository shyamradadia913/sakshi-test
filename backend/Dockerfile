FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:25-jre
COPY --from=build /src/target/app.jar /app.jar
USER 10001
HEALTHCHECK --interval=10s --start-period=30s --retries=10 CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8081' || exit 1
ENTRYPOINT ["java","-jar","/app.jar"]
