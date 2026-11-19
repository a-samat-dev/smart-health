FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
ARG SERVICE=sh-api-gateway
WORKDIR /build
COPY ${SERVICE}/pom.xml ./pom.xml
COPY ${SERVICE}/src ./src
RUN mvn -B -DskipTests package && cp target/${SERVICE}-1.0.0.jar /build/app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/app.jar app.jar
USER 10001
ENTRYPOINT ["java", "-jar", "app.jar"]
