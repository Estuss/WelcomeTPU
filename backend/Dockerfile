# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace

# IP-пулы раннеров GitHub троттлятся CDN Maven Central (HTTP 429).
# Поэтому: снижаем параллелизм загрузки, ретраим с паузой,
# а если Central так и не отвечает — переключаемся на официальное
# зеркало Central от Google (GCS), которое не лимитирует.
# Кэш BuildKit для ~/.m2 ускоряет повторные сборки на постоянных машинах
# (сервер деплоя) — они перестают качать зависимости заново.

# Настройки Maven с зеркалом Central -> Google GCS (используется как фолбэк)
RUN printf '%s\n' \
      '<settings>' \
      '  <mirrors>' \
      '    <mirror>' \
      '      <id>google-maven-central</id>' \
      '      <url>https://maven-central.storage-download.googleapis.com/maven2</url>' \
      '      <mirrorOf>central</mirrorOf>' \
      '    </mirror>' \
      '  </mirrors>' \
      '</settings>' \
      > /tmp/settings-mirror.xml

COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -q -Dmaven.artifact.threads=2 dependency:go-offline || \
    (sleep 30 && mvn -B -q -Dmaven.artifact.threads=2 dependency:go-offline) || \
    (sleep 60 && mvn -B -q -Dmaven.artifact.threads=2 -s /tmp/settings-mirror.xml dependency:go-offline) || \
    (sleep 120 && mvn -B -q -Dmaven.artifact.threads=2 -s /tmp/settings-mirror.xml dependency:go-offline)

COPY src ./src
RUN --mount=type=cache,target=/root/.m2/repository \
    mvn -B -DskipTests -Dmaven.artifact.threads=2 package || \
    (sleep 30 && mvn -B -DskipTests -Dmaven.artifact.threads=2 -s /tmp/settings-mirror.xml package)

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

RUN apk add --no-cache wget

COPY --from=build /workspace/target/*-SNAPSHOT.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
