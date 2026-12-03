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
docker compose up --build
```

`user-service`: `http://localhost:8081`, `chat-service`: `http://localhost:8080`. Compose также поднимает две PostgreSQL и Kafka в KRaft-режиме. Пароль БД, порты и logging level можно задать в `.env`.

`docker compose down` даёт сервисам 30 секунд. Spring graceful shutdown завершает HTTP/gRPC-запросы, Kafka listener и connection pools.

## REST API

Текущий пользователь передаётся в `X-User-Id`. Ошибки имеют формат RFC 9457 `ProblemDetail`.

| Service | Method | Path | Action |
|---|---|---|---|
| users | POST | `/api/users` | регистрация `{"username":"alice"}` |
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
