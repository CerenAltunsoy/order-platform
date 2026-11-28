# --- 1. aşama: derleme ---
# Multi-stage build: Maven ve JDK sadece derleme imajında kalır, son imaj küçük olur.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Önce sadece pom.xml'i kopyalayıp bağımlılıkları indiriyoruz. Kod değişip pom değişmediğinde
# bu katman Docker cache'inden gelir ve build çok hızlanır.
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# --- 2. aşama: çalışma ---
FROM eclipse-temurin:21-jre
WORKDIR /app
# Root olmayan kullanıcıyla çalıştır (güvenlik)
RUN useradd --system --uid 1001 spring
USER spring
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8081
# MaxRAMPercentage: JVM heap'i container'ın memory limitine göre ayarlanır (sabit -Xmx yerine)
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
