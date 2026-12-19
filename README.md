# Backend CoGoal

Backend включает CoGoal-main, CoGoal-auth, CoGoal-eureka и CoGoal-gateway. Все внешние API-запросы идут через gateway на порту 8080. Auth поддерживает регистрацию, вход по email или username, refresh/logout, сброс пароля и подтверждение нового email.

## Запуск

Frontend — отдельный Git-репозиторий. Для совместного запуска клонируйте его в `Frontend` внутри этой папки, если его ещё нет:

```powershell
git clone https://github.com/CoGoal/Frontend.git Frontend
```

Если фронт уже находится в другой папке, задайте `FRONTEND_CONTEXT` в `.env` — путь к папке с его `Dockerfile`. Папка `Frontend` исключена из Git backend; изменения фронта сохраняются в его собственном репозитории.

Из этой папки:

```powershell
docker compose up -d --build
```

Для новой копии репозитория сначала скопируйте `.env.example` в `.env` и задайте собственный случайный `JWT_SECRET` (не менее 32 символов). `.env` исключён из Git. Для синхронизации профилей используется Kafka.

| Адрес | Назначение |
| --- | --- |
| http://localhost:5173 | Фронт: вход, регистрация, профиль и настройки аккаунта |
| http://localhost:8080/swagger-ui.html | Swagger UI, выбор main или auth |
| http://localhost:8080/auth/v3/api-docs | Реализованный OpenAPI auth |
| http://localhost:8080/main/v3/api-docs | Реализованный OpenAPI main |
| http://localhost:8080/api/v1/HelloWorld | Сохранённый тестовый эндпоинт main |
| http://localhost:8761 | Eureka |
| http://localhost:8025 | Локальные письма в Mailpit |

В локальном режиме main использует базу CoGoal, auth — cg-auth. Сервис auth-db-init создаёт cg-auth, если её ещё нет; он работает и с существующим томом PostgreSQL. Main и auth не публикуют HTTP-порты наружу. Для остановки используйте `docker compose stop`.

Frontend собирается через Node.js и раздаётся Nginx. Запросы `/api/v1/**` проксируются в gateway внутри Compose; браузеру не нужен адрес контейнера. Ссылки `/reset-password?token=...` и `/email-confirm?token=...` открывают соответствующие формы даже после перезагрузки страницы. `FRONTEND_URL` в auth должен совпадать с внешним адресом фронта; по умолчанию это `http://localhost:5173`. При смене порта задайте и `FRONTEND_PORT`, и `FRONTEND_URL`.

Чтобы поднять только бэк без клона фронта:

```powershell
docker compose up -d --build kafka mailpit eureka auth cogoal-main gateway
```

## Базы Neon

Настройте два подключения в игнорируемом файле `.env`. Сервис main использует `MAIN_DB_URL`, `MAIN_DB_USERNAME`, `MAIN_DB_PASSWORD`. Для auth задайте `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD`. Используйте разные базы, например `main_db` и `auth_db`. Передавайте пароли отдельно от JDBC URL. Пример для Docker с проверкой сертификата приведён в `.env.example`.

Задайте два разных случайных секрета длиной от 32 символов. `JWT_SECRET` используется для локального запуска, `NEON_JWT_SECRET` для Neon. Это обязательная настройка и для существующих установок. При смене ключа потребуется повторный вход. В Neon используются отдельные топики Kafka для профилей и залогов, так как в разных базах у разных людей может оказаться один и тот же ID.

Для стандартного запуска с Neon добавьте в `.env`

```dotenv
COMPOSE_PATH_SEPARATOR=:
COMPOSE_FILE=docker-compose.yml:docker-compose.neon.yml
```

Запустите `docker compose up -d --build --wait`. Локальные PostgreSQL и auth-db-init доступны только с профилем `local-db`. Пул каждого сервиса по умолчанию содержит до пяти соединений. Настроить лимиты можно через `DB_POOL_SIZE` и `DB_POOL_MIN_IDLE`.

### Тестовый стенд с Neon

При соседних клонах укажите `FRONTEND_CONTEXT=../Frontend` в `.env`. В Windows выполните `Start-CoGoal.cmd neon` для Neon или `Start-CoGoal.cmd local` для локального PostgreSQL. Без аргумента скрипт выберет Neon, если в `COMPOSE_FILE` указан `docker-compose.neon.yml`. В остальных случаях он выберет локальный режим.

На других платформах для запуска с Neon выполните

```sh
docker compose -p cogoal-local --env-file .env -f docker-compose.yml -f compose.cogoal-local.yaml -f docker-compose.neon.yml up --build -d --wait gateway frontend
```

Порядок файлов важен. Последний файл переопределяет локальные подключения. Открывайте [фронт](http://localhost:5173), [Swagger](http://localhost:8088/swagger-ui.html) и [Mailpit](http://localhost:8026). На тестовом стенде залоги меняют записи в выбранной базе без списания денег. Письма, включая сброс пароля, остаются в Mailpit. Используйте этот режим только с тестовыми данными.

### Перенос данных и проверка

Liquibase при старте обновляет схему выбранной базы. Переключение Compose не копирует и не синхронизирует записи. Перед объединением существующих баз сохраните резервные копии и проверьте перенос на отдельном стенде. Сохраните ID и хеши паролей облачных пользователей. При совпадениях ID назначьте импортируемым аккаунтам новые номера и обновите ссылки в обеих базах. Разрешите конфликты логинов и email до импорта. Сверьте профили, членство в пактах, сообщения и следующие значения счётчиков ID. Дампы и таблицы соответствия ID храните вне Git.

Таблицы доступны в схеме `public` через [консоль Neon](https://console.neon.tech) или DBeaver. Проверить оба варианта Compose без подключения к базам можно командой `python tests/test_compose_modes.py`.

## Авторизация

Регистрация:

```http
POST /api/v1/auth/register
Content-Type: application/json

{"email":"ivan@example.com","username":"ivan_dev","name":"Иван","password":"secret123"}
```

Вход:

```http
POST /api/v1/auth/login
Content-Type: application/json

{"login":"ivan_dev","password":"secret123"}
```

В login также можно передать email. Регистр идентификатора не учитывается, пробелы по краям удаляются. Username допускает латинские буквы, цифры и `_`, длина от 3 до 32. Пароль регистрации и сброса — минимум 8 символов и максимум 72 байта UTF-8.

Ответ содержит accessToken, refreshToken, expiresIn и user с данными учётной записи. ID пользователей и профилей — числа BIGINT (`Long`), в JWT `sub` — десятичная строка этого ID. Для закрытых запросов передавайте `Authorization: Bearer <accessToken>`. После пяти неверных паролей аккаунт блокируется на 30 минут; дальнейший вход отвечает 423 ACCOUNT_LOCKED. Счётчик общий для email и username. Logout требует access-токен; refresh использует только refresh-токен в теле. Уже выпущенные access-токены действуют до своего истечения после logout, смены пароля или email.

При необходимости первого администратора задайте BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD и BOOTSTRAP_ADMIN_USERNAME в `.env`; он создаётся при запуске auth. По умолчанию создание администратора отключено.

Auth владеет логином, email, паролем, ролями и токенами. `GET /api/v1/auth/me` возвращает данные аккаунта без имени и аватара. Имя и аватар хранятся и изменяются только в main: `PATCH /api/v1/users/me` возвращает полный профиль. Явное `avatarUrl: null` удаляет аватар; пропущенное поле сохраняет его. Передача username в этот PATCH отклоняется с 400. Смена логина выполняется отдельно: `PATCH /api/v1/auth/me/username` с телом `{"username":"new_login"}`. Gateway направляет этот запрос сразу в auth.

Профиль main создаётся асинхронно через Kafka. Сразу после регистрации GET /api/v1/users/me может ответить 404 PROFILE_PENDING; повторите запрос спустя несколько секунд. Начальные монеты задаются INITIAL_COINS (по умолчанию 100) и начисляются один раз. Начальное имя из запроса регистрации передаётся событием, в таблице аккаунтов auth оно не хранится.

## События профиля

```text
auth: аккаунт + outbox в одной транзакции
    → kafka/producer/ProfileOutboxPublisher
    → Kafka: cogoal.user-profiles.v1
    → main: kafka/consumer/UserProfileListener
    → Hibernate / user_profiles
```

Издатели, слушатель, конфигурация и модели событий находятся в отдельных пакетах `kafka` каждого сервиса. После регистрации публикуется UserRegistered; после смены username, подтверждения email или изменения роли — UserProfileUpdated. Новые события используют schemaVersion=2. Снимок аккаунта содержит ID, email, username, роль и монотонную версию аккаунта. Имя передаётся только при регистрации. Имя и аватар существующего профиля не изменяются событиями auth. Старую схему 1 main принимает для недоставленных событий и миграционных снимков.

Если событие обновления аккаунта пришло раньше регистрации, main сохраняет актуальные данные аккаунта и позднее принимает начальное имя отдельно. Изменения имени и аватара, сделанные пользователем в main, имеют приоритет над поздней регистрацией. Профиль и обработка событий используют одну блокировку Hibernate, чтобы параллельные изменения не затирали друг друга. ID пользователя — BIGINT, ключ Kafka — его десятичная строка. Пароли и токены в события не включаются. Имя топика задаёт KAFKA_PROFILE_TOPIC; consumer group main — KAFKA_PROFILE_GROUP.

Auth отмечает outbox DONE только после подтверждения Kafka. При недоступном брокере задача остаётся в базе и повторяется. DONE означает публикацию в брокер; обработка main происходит независимо. Main подтверждает запись после фиксации транзакции Hibernate. Повторная и старая доставка сохраняет баланс, дату создания и более новую версию профиля. При первом переходе на Kafka Liquibase повторно ставит ранее доставленные HTTP-задачи в очередь.

Ошибочные JSON, неподдерживаемая схема и конфликты данных сохраняются в `cogoal.user-profiles.v1.DLT`. Для прочих ошибок есть две повторные попытки перед DLT. Offset ошибочного сообщения подтверждается после успешной записи в DLT; при недоступном брокере сообщение остаётся необработанным. Для восстановления из DLT нужно устранить причину ошибки и повторить доставку. Kafka в compose доступна приложениям на kafka:29092, локальным инструментам — localhost:9092. Топики имеют три раздела; локальный брокер один.

## Письма

POST /api/v1/auth/password/forgot принимает email и отвечает 202, включая неизвестный адрес. POST /api/v1/auth/password/reset принимает token и newPassword. POST /api/v1/users/me/email-change требует JWT, newEmail и текущий password; POST /api/v1/auth/email/confirm принимает token из письма.

Ссылки одноразовые и действуют 30 минут. Токены хранятся как хеши; текст ожидающих писем зашифрован. При недоступном SMTP доставка повторяется до истечения ссылки. В локальном compose SMTP направлен в Mailpit. Для внешней доставки задайте SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD, SMTP_AUTH, SMTP_STARTTLS и MAIL_FROM. FRONTEND_URL определяет адрес ссылок `/reset-password?token=...` и `/email-confirm?token=...`; соответствующие страницы должны быть реализованы во фронте.

## Проверки

Для сборки и тестов нужен JDK 17 или новее и Maven. Если в PATH стоит Java 8, задайте JAVA_HOME на установленный JDK.

```powershell
mvn test
python tests/smoke_auth.py
python tests/smoke_kafka.py
```

Первая команда запускает тесты всех четырёх модулей. Тесты auth используют PostgreSQL в Testcontainers при доступном Docker. smoke_auth проверяет compose через gateway и Mailpit. smoke_kafka временно останавливает main и Kafka, всегда запускает их обратно и проверяет доставку после восстановления, повторные/старые события и DLT. Обе проверки создают отдельные тестовые аккаунты; используется стандартное INITIAL_COINS=100.

## Контракт и дальнейшая работа

Main работает через Hibernate: сущности и репозитории находятся в `db/entity` и `db/repo`, транзакционная синхронизация — в `ProfileService`. Обработчики `GlobalExceptionHandler` находятся в `web/controllers` обоих сервисов. Схему создаёт Liquibase; Hibernate проверяет её через `ddl-auto=validate`.

Auth использует приложенную схему `src/main/resources/db/changelog/001-auth-schema.sql`: users и общую таблицу auth_tokens с BIGINT ID. XML master находится в `resources/db/db.changelog-master.xml` обоих сервисов. Старые changeset сохранены; новые миграции переводят существующие UUID-аккаунты и токены на BIGINT. Миграции 010–011 удаляют архивные legacy-таблицы auth после проверки переноса данных. В main пока сохраняется legacy_user_profiles для переноса старого баланса и даты создания. Outbox доставляет профили асинхронно. Старый access-токен с UUID после перехода требует refresh или нового входа. UUID остаются у внутренних задач очередей, семейств токенов и миграционных ссылок.

[Целевой OpenAPI](docs/api/openapi.yaml), [реализованная авторизация и ограничения](docs/api/auth-api-audit.md), [сопоставление со старым проектом](docs/api/endpoint-comparison.md).

В main работают профили, справочники, цели и этапы, приглашения и отклики, групповые пакты, статусы залогов, отчёты, чат и награды. [API целей и пактов](docs/api/goals-and-pacts.md) описывает сценарий для двух пользователей, переходы состояний, предложенный формат Kafka и тесты.

### Локальный запуск с тестовыми залогами

Положите клоны Backend и Frontend рядом. Для тестового стенда создайте в Backend файл `.env` из `.env.example` с отдельным случайным `JWT_SECRET`, `FRONTEND_CONTEXT=../Frontend` и `PACT_PAYMENT_EVENTS=false`. Для клона внутри Backend оставьте `FRONTEND_CONTEXT=./Frontend`.

В Windows запустите `Start-CoGoal.cmd local` из Backend. На любой платформе можно выполнить из той же папки

```sh
docker compose -p cogoal-local --env-file .env -f docker-compose.yml -f compose.cogoal-local.yaml up --build -d --wait gateway frontend
```

Локальный стенд использует собственные тома PostgreSQL и Kafka. [Фронтенд](http://localhost:5173), [Swagger](http://localhost:8088/swagger-ui.html) и [Mailpit](http://localhost:8026) доступны только на этом компьютере. В стандартной конфигурации без дополнительного файла Compose тестовый маршрут отключён.

Для активации нужны подтверждения всех залогов. На изолированном локальном стенде профиль `demo-deposits` позволяет каждому участнику внести тестовый залог без списаний. Адаптер Kafka выключен по умолчанию. Отдельного платёжного сервиса, рассылки о пактах и загрузки файлов пока нет. Целевой YAML включает будущие функции. Реализованные маршруты доступны в Swagger каждого сервиса.

## Перенос полей профиля

Новые Liquibase changeset: main `003-profile-ownership.xml`, auth `009-profile-ownership.xml`. Старые changeset и их checksums сохранены. Перед обновлением существующей среды нужно дождаться доставки актуальных имён и аватаров в main, затем обновить main, auth и gateway. В этой локальной среде перед переносом сверены все существующие аккаунты; баланс и дата создания сохраняются.

Auth больше не содержит name/avatar_url в текущей таблице users. Outbox временно хранит начальное имя для надёжной доставки регистрации и недоставленные профильные данные старых миграций; после подтверждения Kafka они очищаются. Архивные таблицы auth удалены миграциями 010–011; резервные копии сохранены отдельно. Main становится единственным владельцем редактируемых имени и аватара.
