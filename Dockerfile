FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY invoice-core invoice-core
COPY invoice-web invoice-web
RUN mvn -B clean package -DskipTests
FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends libreoffice-calc fonts-liberation fonts-dejavu fonts-noto-cjk fontconfig && rm -rf /var/lib/apt/lists/* \
 && groupadd -g 10001 invoice && useradd -m -u 10001 -g 10001 invoice && mkdir -p /app /data && chown -R invoice:invoice /app /data
WORKDIR /app
COPY --from=build /src/invoice-web/target/pdf_invoice.jar /app/pdf_invoice.jar
USER 10001:10001
ENV SERVER_ADDRESS=0.0.0.0 INVOICE_DATA_DIR=/data LIBREOFFICE_PATH=/usr/bin/libreoffice TZ=Europe/Berlin
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=50","-jar","/app/pdf_invoice.jar"]
