# Облачный запуск Relay

Render запускает HTTP API пользователей и чатов. Neon хранит две базы PostgreSQL. В Oracle Cloud Compute работают Kafka и сервис аудита. Мобильное приложение обращается к двум HTTPS-адресам API.

## Neon

Создайте базы `users` и `chats` и отдельную роль с правами владельца для каждой. Для каждого сервиса используйте параметры прямого подключения из Neon. В Render заполните `DB_USER` и `DB_PASSWORD` для своей роли и укажите JDBC-адрес в `DB_URL`:

```text
jdbc:postgresql://<neon-host>:5432/users?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
jdbc:postgresql://<neon-host>:5432/chats?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
```

Liquibase применит миграции при старте сервисов. [Подключение к Neon](https://neon.com/docs/connect/connect-from-any-app)

## Oracle Cloud

1. На Compute VM с Docker Compose разместите исходники Relay. Назначьте VM публичный IP. Укажите его в DNS-записи типа A для `kafka.example.com` у своего DNS-провайдера.
2. Выпустите сертификат для `kafka.example.com` у публичного центра сертификации. Соберите PKCS#12 из приватного ключа и полной цепочки сертификатов. Храните его вне репозитория в каталоге, доступном на чтение пользователю Kafka в контейнере.
3. В Oracle Cloud NSG и в межсетевом экране VM разрешите входящий TCP 9094 только с исходящих IP-диапазонов сервиса чатов Render. [Исходящие IP Render](https://render.com/docs/outbound-ip-addresses)
4. Подготовьте закрытый файл окружения вне репозитория и запустите Compose.

```bash
openssl pkcs12 -export -in fullchain.pem -inkey privkey.pem -out kafka.p12
docker compose --env-file /etc/relay/oracle.env -f deploy/compose.oracle.yml up -d --build
```

Формат файла окружения:

```dotenv
KAFKA_HOST=kafka.example.com
KAFKA_TLS_DIR=/etc/relay/tls
KAFKA_KEYSTORE_PASSWORD=<пароль файла kafka.p12>
KAFKA_PASSWORD=<случайный пароль Kafka в hex>
```

Поместите `kafka.p12` в `KAFKA_TLS_DIR`. Сервис аудита подключается к Kafka внутри Docker. Для подключения Render используется SASL/PLAIN поверх TLS. После обновления сертификата пересоберите `kafka.p12` и перезапустите контейнер Kafka.

## Render

1. Создайте Blueprint из `render.yaml` в репозитории. Оба сервиса размещаются в одном workspace и регионе. Платный план Starter позволяет сервису пользователей принимать входящий gRPC-трафик по внутренней сети. [Приватная сеть Render](https://render.com/docs/private-network)
2. Заполните параметры Neon отдельно для каждого сервиса. Blueprint автоматически передаёт внутреннее имя сервиса пользователей в `USER_SERVICE_GRPC_HOST`. Сервис чатов подключается к этому имени по gRPC на порту 9091.
3. В `KAFKA_BOOTSTRAP_SERVERS` укажите `kafka.example.com:9094`. В `SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG` укажите строку ниже, заменив пароль на значение `KAFKA_PASSWORD` из Oracle Cloud.

```text
org.apache.kafka.common.security.plain.PlainLoginModule required username="relay" password="<пароль Kafka>";
```

## Подключение телефона

Возьмите два HTTPS-адреса `onrender.com` из Render Dashboard. Передайте адреса как параметры сборки мобильного приложения по инструкции в [README](../README.md). Группа окружения `relay-session` задаёт общий ключ подписи токенов для обоих сервисов Render.

Проверьте `/actuator/health/readiness` по обоим HTTPS-адресам, затем зарегистрируйте двух тестовых пользователей и создайте чат в приложении. На Oracle VM проверьте появление записи `AUDIT` в выводе `docker compose --env-file /etc/relay/oracle.env -f deploy/compose.oracle.yml logs audit-service`.
