FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn package -DskipTests -B

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates tar gzip \
    && curl -fsSL "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-linux-x86-64-universal.tar.gz" -o /tmp/stockfish.tar.gz \
    && mkdir -p /tmp/sf /usr/share/licenses/stockfish \
    && tar -xzf /tmp/stockfish.tar.gz -C /tmp/sf \
    && mv /tmp/sf/stockfish/stockfish-linux-x86-64-universal /usr/local/bin/stockfish \
    && chmod +x /usr/local/bin/stockfish \
    && printf "uci\nquit\n" | /usr/local/bin/stockfish | grep -q "uciok" \
    && curl -fsSL "https://raw.githubusercontent.com/official-stockfish/Stockfish/sf_19/Copying.txt" \
       -o /usr/share/licenses/stockfish/COPYING.txt \
    && rm -rf /tmp/stockfish.tar.gz /tmp/sf /var/lib/apt/lists/*

RUN useradd --create-home --shell /bin/bash appuser
USER appuser

COPY --from=build /app/target/cip-backend-*.jar /app/app.jar

ENV STOCKFISH_PATH=/usr/local/bin/stockfish
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
