FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/researchpulse-0.1.0.jar /app/researchpulse.jar
ENTRYPOINT ["java","-jar","/app/researchpulse.jar"]
