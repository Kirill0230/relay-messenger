# Relay Messenger backend

Backend мессенджера на Kotlin, Spring Boot, PostgreSQL, gRPC и Kafka. В Compose запускаются три независимых deployment unit:

- `user-service` — REST API пользователей, своя PostgreSQL, gRPC `UserDirectory`;
- `chat-service` — REST API чатов, своя PostgreSQL, gRPC-клиент и Kafka producer;
- `audit-service` — Kafka consumer, фиксирующий бизнес-события.

REST — только внешняя граница. Межсервисная проверка пользователей идёт по gRPC. БД сервисов изолированы, в таблицах чатов нет FK на пользователей.

Каждый сервис находится в одноимённом Gradle-модуле со своей точкой входа, конфигурацией и исполняемым JAR. Сервисы подключают только библиотеки `contracts` (gRPC и формат Kafka-события) и, для REST-сервисов, `common` (общие ошибки и инфраструктурные утилиты). Модуль `integration-tests` объединяет сервисы только в тестах.

```bash
./gradlew :user-service:bootJar :chat-service:bootJar :audit-service:bootJar
```

## Запуск

```bash
test -f .relay-auth.env || (umask 077; printf 'RELAY_SESSION_SECRET=%s\n' "$(openssl rand -hex 32)" > .relay-auth.env)
docker compose up --build
```

`user-service`: `http://localhost:8081`, `chat-service`: `http://localhost:8080`. Compose также поднимает две PostgreSQL и Kafka в KRaft-режиме. Пароль БД, порты и logging level можно задать в `.env`.

`docker compose down` даёт сервисам 30 секунд. Spring graceful shutdown завершает HTTP/gRPC-запросы, Kafka listener и connection pools.

## REST API

После регистрации или входа API возвращает токен на 24 часа. Запросы к чатам и поиск пользователей используют `Authorization: Bearer <token>`. Ошибки имеют формат RFC 9457 `ProblemDetail`.

| Service | Method | Path | Action |
|---|---|---|---|
| users | POST | `/api/auth/register` | регистрация с `name`, `username`, `password` и `confirmation` |
| users | POST | `/api/auth/login` | вход по никнейму и паролю |
| users | GET | `/api/users/search?query=alice` | поиск по имени или никнейму |
| users | GET | `/api/users/{id}` | получить пользователя |
| users | GET | `/api/users?username=alice` | поиск по username |
| users | PATCH | `/api/users/me/username` | сменить username |
| chats | GET | `/api/chats`, `/api/chats/{id}` | чаты пользователя |
| chats | POST | `/api/chats/groups` | создать группу |
| chats | POST | `/api/chats/direct` | открыть личный чат |
| chats | PATCH | `/api/chats/{id}/title` | переименовать группу |
| chats | POST/DELETE | `/api/chats/{id}/members[/{userId}]` | добавить/удалить участника |
| chats | PUT | `/api/chats/{id}/members/{userId}/role` | изменить роль |
| chats | POST | `/api/chats/{id}/owner`, `/leave` | передать владение / выйти |

## Надёжность

- owner и members проверяются параллельно Kotlin-корутинами на `Dispatchers.IO`;
- gRPC deadline — 800 ms; `UNAVAILABLE` и `DEADLINE_EXCEEDED` повторяются до трёх раз с backoff;
- `NOT_FOUND` преобразуется в HTTP 404, исчерпание retry — в 503;
- Kafka producer использует `acks=all`, idempotence, retry и timeout. Ошибка публикации откатывает транзакцию создания чата;
- Kafka отделяет chat request от audit processing, consumer может временно не работать без потери событий.

Настройки: `USER_SERVICE_TIMEOUT`, `USER_SERVICE_MAX_ATTEMPTS`, `USER_SERVICE_RETRY_DELAY`, `KAFKA_SEND_TIMEOUT`.

## Проверки

```bash
./gradlew test ktlintCheck
docker compose config
```

Тесты покрывают domain/use cases, JDBC, REST и сквозной сценарий `user-service -> gRPC -> chat-service`: успех, неизвестный member и недоступная зависимость. Testcontainers-тесты пропускаются, если Docker недоступен.

## Мобильный клиент

Во время сетевого запроса под шапкой появляется индикатор загрузки. На главном экране нижняя панель переключает чаты, поиск людей и создание группы.

Клиент Relay для Android и iOS лежит в `client/`. В `commonMain` находятся экраны Compose Multiplatform, состояние форм, валидация и REST-клиент. Платформенный код запускает общий интерфейс, а HTTP-запросы выполняют OkHttp на Android и Darwin на iOS.

Оставьте backend запущенным через `docker compose up --build`.

### Android

1. Установите JDK 21, Android Studio и Android SDK Platform 35.
2. Откройте каталог `client/` в Android Studio.
3. Запустите конфигурацию `app` на эмуляторе или устройстве. Для сборки APK из корня репозитория выполните `./client/gradlew -p client :app:assembleDebug`.

### iOS

1. Установите JDK 21, Xcode с iOS Simulator (проверено на Xcode 27.3) и XcodeGen (`brew install xcodegen`). [Совместимость Kotlin и Xcode](https://kotlinlang.org/docs/multiplatform-compatibility-guide.html)
2. Из корня репозитория выполните `xcodegen generate --spec client/iosApp/project.yml` и откройте `client/iosApp/Relay.xcodeproj`.
3. Выберите схему `Relay` и симулятор iOS, затем нажмите Run. Для физического iPhone выберите свою команду в Signing & Capabilities. Если Xcode не находит Java, задайте путь к JDK 21 через `JAVA_HOME` в окружении Xcode.

### Подключение и аккаунты

Эмуляторы подключаются к локальному backend автоматически. Для сборки на физический телефон задайте адреса сервисов при сборке. Используйте адрес Mac в той же сети для локальной демонстрации или HTTPS-адреса облачного backend.

- Android Gradle: `-PrelayUsersUrl=http://192.168.1.10:8081 -PrelayChatsUrl=http://192.168.1.10:8080`.
- Xcode: параметры сборки `RELAY_USERS_URL` и `RELAY_CHATS_URL` (в XcodeGen они указаны в `client/iosApp/project.yml`).

На экране входа нажмите «Зарегистрироваться», укажите имя, свободный никнейм и дважды введите пароль. Для входа используйте никнейм и пароль. Пользователи, созданные до добавления паролей, сохраняются в базе, но для демонстрации входа нужен новый аккаунт с паролем. Сценарии описаны в [USE_CASES.md](USE_CASES.md).

## Облачное развёртывание

В [инструкции развёртывания](deploy/README.md) описан запуск HTTP API на Render, PostgreSQL на Neon и Kafka с аудитом на Oracle Cloud. Локальный запуск через `compose.yml` также доступен.
