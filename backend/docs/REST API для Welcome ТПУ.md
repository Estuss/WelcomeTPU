# REST API для Welcome ТПУ

## Список эндпоинтов

| Метод    | Путь                                             | Доступ    | Назначение                          |
| -------- | ------------------------------------------------ | --------- | ----------------------------------- |
| `GET`    | `/api/v1/auth/login`                             | Публичный | URL OAuth-редиректа                 |
| `GET`    | `/api/v1/auth/callback`                          | Публичный | OAuth callback (устанавливает куки) |
| `GET`    | `/api/v1/auth/me`                                | Админ     | Текущий пользователь                |
| `GET`    | `/api/v1/auth/csrf`                              | Публичный | CSRF-токен (см. 1.4)                |
| `POST`   | `/api/v1/auth/logout`                            | Админ     | Выход                               |
| `GET`    | `/api/v1/schools`                                | Публичный | Список школ                         |
| `GET`    | `/api/v1/schools/{id}`                           | Публичный | Данные школы                        |
| `GET`    | `/api/v1/cards`                                  | Публичный | Подборка карточек                   |
| `GET`    | `/api/v1/cards/types`                            | Публичный | Типы карточек и отображаемые названия |
| `GET`    | `/api/v1/cards/{id}`                             | Публичный | Данные карточки                     |
| `GET`    | `/api/v1/tags`                                   | Публичный | Список тегов (`?is_collection=`)    |
| `GET`    | `/api/v1/quizzes`                                | Публичный | Список опросников                   |
| `GET`    | `/api/v1/quizzes/{id}`                           | Публичный | Опросник (вопросы)                  |
| `POST`   | `/api/v1/quizzes/{id}/submit`                    | Публичный | Ответы на опросник -> рейтинг школ  |
| `POST`   | `/api/v1/assistant/ask`                          | Публичный | Вопрос ассистенту (RAG, см. 3.5)    |
| `GET`    | `/api/v1/admin/schools`                          | Админ     | Список школ                         |
| `POST`   | `/api/v1/admin/schools`                          | Админ     | Создать школу                       |
| `PUT`    | `/api/v1/admin/schools/{id}`                     | Админ     | Обновить данные школы               |
| `DELETE` | `/api/v1/admin/schools/{id}`                     | Админ     | Удалить школу (каскад)              |
| `GET`    | `/api/v1/admin/cards`                            | Админ     | Список карточек                     |
| `POST`   | `/api/v1/admin/cards`                            | Админ     | Создать новую карточку              |
| `PUT`    | `/api/v1/admin/cards/{id}`                       | Админ     | Обновить данные карточки            |
| `DELETE` | `/api/v1/admin/cards/{id}`                       | Админ     | Удалить карточку                    |
| `GET`    | `/api/v1/admin/cards/{id}/history`               | Админ     | История изменений карточки          |
| `POST`   | `/api/v1/admin/cards/{id}/images`                | Админ     | Добавить картинку для карточки      |
| `DELETE` | `/api/v1/admin/cards/{id}/images/{asset_id}`     | Админ     | Отвязать картинку карточки          |
| `GET`    | `/api/v1/admin/tags`                             | Админ     | Список тегов с card_count           |
| `PATCH`  | `/api/v1/admin/tags/{id}`                        | Админ     | Пометка тега подборкой              |
| `GET`    | `/api/v1/admin/admins`                           | Админ     | Список администраторов              |
| `POST`   | `/api/v1/admin/admins`                           | Админ     | Добавить администратора             |
| `DELETE` | `/api/v1/admin/admins/{user_id}`                 | Админ     | Удалить администратора              |
| `GET`    | `/api/v1/admin/backup`                           | Админ     | Резервная копия БД (.sql)           |
| `POST`   | `/api/v1/admin/assistant/reindex`                | Админ     | Переиндексация базы знаний (3.5)    |
| `POST`   | `/api/v1/admin/ai/generate`                      | Админ     | Поставить AI-генерацию (см. 4.10)   |
| `GET`    | `/api/v1/admin/ai/generate/{jobId}`              | Админ     | Статус/результат генерации (4.10)   |
| `GET`    | `/api/v1/admin/backup/images`                    | Админ     | Резервная копия картинок (.zip)     |
| `POST`   | `/api/v1/admin/assets/backfill-thumbnails`       | Админ     | Догенерировать миниатюры            |
| `DELETE` | `/api/v1/admin/assets/{asset_id}`                | Админ     | Удалить ничей ассет                 |
| `GET`    | `/api/v1/admin/quizzes`                          | Админ     | Список опросников                   |
| `POST`   | `/api/v1/admin/quizzes`                          | Админ     | Создать опросник                    |
| `PUT`    | `/api/v1/admin/quizzes/{id}`                     | Админ     | Обновить опросник                   |
| `DELETE` | `/api/v1/admin/quizzes/{id}`                     | Админ     | Удалить опросник                    |

## 1. Общие сведения

### 1.1. Коды ответов

| Код                     | Назначение                               |
| ----------------------- | ---------------------------------------- |
| `200 OK`                | Успех                                    |
| `201 Created`           | Создание сущности                        |
| `204 No Content`        | Успех без тела (удаление, logout)        |
| `302 Found`             | Редирект (только OAuth callback)         |
| `400 Bad Request`       | Ошибка валидации                         |
| `401 Unauthorized`      | Нет/просрочен токен                      |
| `403 Forbidden`         | Не админ                                 |
| `404 Not Found`         | Ресурс не найден                         |
| `409 Conflict`          | Дубликат (`unique_hash`, `schools.name`), ассет ещё используется |
| `413 Payload Too Large` | Файл > 10 МБ                                                     |
| `429 Too Many Requests` | Превышен rate limit (см. 1.3)                                    |
| `503 Service Unavailable` | Ассистент выключен (`ai.enabled=false`)          |

### 1.2. Формат ошибок

Spring Boot ProblemDetail (RFC 7807)



**Пример:**

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Поле 'title' не может быть пустым",
  "instance": "/api/v1/admin/cards",
  "errors": [
    { "field": "title", "message": "must not be blank" },
    { "field": "event_details.start_date", "message": "must be a future date" }
  ]
}
```

Поле `errors[]` присутствует только для `400`.

---

### 1.3. Rate limiting (публичные эндпоинты)

- Действует на публичные пути: `/api/v1/**` (кроме `/api/v1/admin/**`) и `/api/system/**`.
- Лимит на IP: фиксированное окно 1 минута, по умолчанию **120 запросов**
  (`RATE_LIMIT_REQUESTS_PER_MINUTE`, выключается `RATE_LIMIT_ENABLED=false`).
- Превышение: `429 Too Many Requests` + заголовок `Retry-After: 60`.
- IP берётся из `X-Forwarded-For` (первый адрес), иначе remote address — nginx на фронте
  проксирует его в бэк (`proxy_set_header X-Forwarded-For $remote_addr`).
- Админ-эндпоинты и `/assets/**` не лимитируются.

### 1.4. CSRF-защита (выключена по умолчанию)

Double-submit cookie с серверной HMAC-валидацией токена. Пока фронт не обновлён,
выключена (`CSRF_ENABLED=false`) — это дефолт.

После включения (`CSRF_ENABLED=true`) фронт обязан:

1. `GET /api/v1/auth/csrf` — устанавливает cookie `csrf_token` и возвращает `{"token": "..."}`;
2. в каждый мутирующий запрос к `/api/v1/admin/**` добавлять заголовок `X-CSRF-Token: <token>`.

Без/с неверным заголовком мутирующие админ-запросы получают `403`.
Токен — детерминированный HMAC от JWT-секрета, поэтому случайная пара
cookie+заголовок от атакующего сервером отвергается.

### 1.5. Structured logging

- Один access-log на запрос: метод, путь, статус, длительность, ip, пользователь,
  плюс `requestId` в MDC (попадает в каждую строку лога).
- В docker включён JSON-формат (`LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash` в docker-compose.yml),
  локально — читаемый текст. Уровень ошибок: `>=500` → ERROR, `>=400` → WARN, остальное INFO.

---

## 2. Аутентификация и авторизация

### 2.1. Модель доступа

В MVP две роли:

- **Пользователь**  — доступ к публичным эндпоинтам без авторизации.
- **Администратор** — доступ к админским эндпоинтам после OAuth-входа.

**Правила:**

- Все пути `/api/v1/admin/**` — только для администраторов.
- Все остальные пути (`/api/v1/schools/**`, `/api/v1/cards/**`, `/api/v1/auth/**`, `/assets/**`, `/swagger-ui/**`, `/v3/api-docs/**`) — публичные.
- Токен передаётся в **`HttpOnly` cookie** `access_token`. На клиенте не хранится и не читается JS.
- Схема токена — **JWT**, подпись **HMAC-SHA256**, срок жизни **1 час**, без `refresh` (при истечении — повторный OAuth-вход).

### 2.2. OAuth-флоу через `oauth.tpu.ru`

```
┌────────┐   1. GET /auth/login   ┌────────┐
│Frontend│ ─────────────────────► │Backend │
│        │ ◄───────────────────── │        │
└────────┘   authorization_url    └────────┘
    │ 2. window.location.href = authorization_url
    ▼
┌────────────────┐
│oauth.tpu.ru    │  пользователь вводит корпоративные данные
└────────────────┘
    │ 3. 302 → /auth/callback?code=...&state=...
    ▼
┌────────┐  4. GET /auth/callback ┌────────┐
│Frontend│ ◄──────────────────────│Backend │
└────────┘  302 + Set-Cookie JWT  └────────┘
                                     │
                                     │ 5. POST access_token, GET user
                                     ▼
                                  oauth.tpu.ru
```

**Шаги:**

1. Фронт вызывает `GET /auth/login` и получает `authorization_url`.
2. Фронт переходит на `oauth.tpu.ru` с помощью `authorization_url`.
3. Пользователь вводит корпоративные данные, OAuth редиректит на `/auth/callback`.
4. Бэкенд обменивает `code` на `access_token`, получает `user_id`, проверяет, что он в `admin_users`.
5. Ставит cookie `access_token` (JWT) и редиректит на админ панель.

### 2.3. JWT

**Структура:**

```json
{
  "sub": "12345", // user_id
  "username": "ivanov",
  "is_admin": true,
  "iat": 1717000000,
  "exp": 1717003600
}
```

**Передача:** cookie `access_token`:

```
Set-Cookie: access_token=<jwt>; HttpOnly; Secure; SameSite=Lax; Path=/; Max-Age=3600
```

**Параметры безопасности:**

- `HttpOnly` — недоступно из JS.
- `Secure` — только по HTTPS.
- `SameSite=Lax` — защита от CSRF на GET-запросах; для state-changing методов (`POST`/`PUT`/`DELETE`) фронт добавляет заголовок `X-Requested-With: XMLHttpRequest`, который проверяется на бэке (или используем `SameSite=Strict` — решим при реализации).
- `Max-Age=3600` — час.

### 2.6. Эндпоинты аутентификации

#### `GET /api/v1/auth/login`

**Доступ:** публичный. 
**Ответ `200 OK`:**

```json
{
  "authorization_url": "https://oauth.tpu.ru/authorize?client_id=welcome-tpu&redirect_uri=https%3A%2F%2Fwelcome.tpu.ru%2Fapi%2Fv1%2Fauth%2Fcallback&response_type=code&state=abc123&scope=openid%20profile%20email"
}
```

---

#### `GET /api/v1/auth/callback?code={code}&state={state}`

**Доступ:** публичный. 
**Ответ `302 Found`:**

```
Location: https://welcome.tpu.ru/admin
Set-Cookie: access_token=<jwt>; HttpOnly; Secure; SameSite=Lax; Path=/; Max-Age=3600
```

**Ошибки:** `403 Forbidden` невалидный `state` или `user_id` не в `admin_users`.  

---

#### `GET /api/v1/auth/me`

**Доступ:** админ. 
**Ответ `200 OK`:**

```json
{
  "user_id": 12345,
  "username": "ivanov",
  "email": "ivanov@tpu.ru",
  "is_admin": true
}
```

**Ошибки:** `401` — нет/просрочена cookie. 

---

#### `POST /api/v1/auth/logout`

**Доступ:** админ. 
**Назначение:** сброс cookie `access_token`. **Ответ `204 No Content`.**

---

#### `GET /api/v1/auth/csrf`

**Доступ:** публичный. 
**Назначение:** выдать CSRF-токен для мутирующих админ-запросов.
Используется только при включённой `CSRF_ENABLED=true` (см. 1.4).

**Ответ `200 OK`:** устанавливает cookie `csrf_token` (не httpOnly) и возвращает:

```json
{ "token": "<hex>" }
```

---

## 3. Публичные эндпоинты

> Все эндпоинты этого раздела доступны без авторизации.

### 3.1. Школы

#### `GET /api/v1/schools`

**Доступ:** публичный. 
**Назначение:** список школ для главной страницы.

**Query-параметры (Spring `Pageable`):**

| Параметр | Тип    | По умолчанию | Описание                               |
| -------- | ------ | ------------ | -------------------------------------- |
| `page`   | int    | `0`          | Номер страницы                         |
| `size`   | int    | `20`         | Размер страницы (макс. 100)            |
| `sort`   | string | `name,asc`   | Поле сортировки (`name`, `created_at`) |

**Ответ `200 OK`:**

```json
{
  "content": [
    {
      "id": 1,
      "name": "Инженерная школа информационных технологий и робототехники",
      "short_description": "Готовит специалистов в области ИТ и робототехники",
      "official_site_url": "https://it.tpu.ru",
      "icon": { "id": "sha256abc", "url": "/assets/sha256abc.png", "alt_text": "Логотип школы" }
    }
  ],
  "pageable": { "pageNumber": 0, "pageSize": 20, "sort": { "sorted": true, "unsorted": false, "empty": false } },
  "totalElements": 10,
  "totalPages": 1,
  "first": true,
  "last": true,
  "size": 20,
  "number": 0,
  "numberOfElements": 10,
  "empty": false
}
```

---

#### `GET /api/v1/schools/{id}`

**Доступ:** публичный. 
**Ответ `200 OK`:**

```json
{
  "id": 1,
  "name": "...",
  "short_description": "...",
  "full_description": "...",
  "official_site_url": "https://it.tpu.ru",
  "icon": { "id": "sha256abc", "url": "/assets/sha256abc.png", "alt_text": "Логотип школы" },
  "created_at": "2025-01-01T10:00:00Z",
  "updated_at": "2025-01-01T10:00:00Z"
}
```

**Ошибки:** `404 Not Found`. 

---

### 3.2. Карточки

#### `GET /api/v1/cards/types`

**Доступ:** публичный.
**Назначение:** получить актуальный список типов карточек и названия для интерфейса.

**Ответ `200 OK`:**

```json
[
  { "code": "FACT", "label": "Факт" },
  { "code": "CUSTOM", "label": "Кастом" }
]
```

#### `GET /api/v1/cards`

**Доступ:** публичный. 
**Назначение:** подборка карточек для пользователя.

**Query-параметры:**

| Параметр    | Тип  | Обязательно | Описание                                                                                                 |
| ----------- | ---- | ----------- | -------------------------------------------------------------------------------------------------------- |
| `school_id` | long | нет         | Не передан -> карточки "ТПУ в целом" (`school_id IS NULL`). Передан -> карточки школы                    |
| `type`      | enum | нет         | `FACT`, `STORY`, `EVENT`, `STATISTIC`, `PERSON`, `MEDIA`, `QR`, `CUSTOM`. Без фильтра — все                                                    |
| `tag`       | text | нет         | Фильтр по тегу (подборке), без учёта регистра. Список тегов: `GET /api/v1/tags`                          |
| `seed`      | UUID | нет         | Seed для перемешивания сортировки (см. ниже). Не передан -> бэк генерирует `UUID.randomUUID()` только для этого запроса и возвращает его в заголовке ответа `X-Seed` |

**Сортировка подборки:** не случайная (`random()` PostgreSQL не используется). Порядок строк задаётся детерминированным выражением `md5(id::text || '-' || seed)` — фактически псевдослучайное, но воспроизводимое перемешивание: один и тот же `seed` всегда возвращает одинаковую выборку в одинаковом порядке. Это позволяет клиенту передавать `seed` для стабильной последовательности при пагинации.

**Видимость карточек:** публикуются только карточки с заполненным `published_at` И наступившим временем публикации (`publish_at` <= now) — так работает отложенная публикация (см. 4.2).
| `page`      | int  | нет         | По умолчанию `0`                                                                                         |
| `size`      | int  | нет         | По умолчанию `50`, макс. `1000`                                                                          |

**Ответ `200 OK`** — `Page<CardDto>`:

```json
{
  "content": [
    {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "type": "FACT",
      "school_id": 1,
      "title": "Первый в Сибири",
      "content": "ТПУ — первый технический вуз за Уралом...",
      "content_format": "PLAIN",
      "published_at": "2025-01-15T10:00:00Z",
      "sources": [ { "id": 1, "title": "Официальный сайт", "url": "https://tpu.ru/history" } ],
      "images": [ { "id": "sha256abc", "url": "/assets/sha256abc.jpg", "thumb_url": "/assets/sha256abc_thumb.jpg", "alt_text": "Фото корпуса" } ],
      "tags": ["#наука", "День открытых дверей"],
      "event_details": null,
      "statistic_details": null,
      "person_details": null,
      "media_details": null,
      "qr_details": null,
      "custom_details": null
    },
    {
      "id": "550e8400-e29b-41d4-a716-446655440001",
      "type": "EVENT",
      "school_id": null,
      "title": "День открытых дверей",
      "content": "Приглашаем абитуриентов...",
      "content_format": "MARKDOWN",
      "published_at": "2025-02-01T09:00:00Z",
      "sources": [],
      "images": [],
      "event_details": {
        "start_date": "2025-06-15",
        "end_date": null,
        "start_time": "10:00:00",
        "end_time": "14:00:00",
        "location": "г. Томск, пр. Ленина, 30",
        "details_url": "https://tpu.ru/events/123"
      },
      "statistic_details": null
    },
    {
      "id": "550e8400-e29b-41d4-a716-446655440002",
      "type": "STATISTIC",
      "school_id": null,
      "title": "Студентов в ТПУ",
      "content": "Общее число студентов",
      "content_format": "PLAIN",
      "published_at": "2025-03-01T12:00:00Z",
      "sources": [],
      "images": [],
      "event_details": null,
      "statistic_details": { "value": 13500.0000, "unit": "человек", "period": "2024/2025", "source": "Отчёт ТПУ" }
    }
  ],
  "pageable": { "pageNumber": 0, "pageSize": 50, "sort": { "sorted": true, "unsorted": false, "empty": false } },
  "totalElements": 42,
  "totalPages": 1,
  "first": true,
  "last": true,
  "size": 50,
  "number": 0,
  "numberOfElements": 42,
  "empty": false
}
```

---

#### `GET /api/v1/cards/{id}`

**Доступ:** публичный. 
**Ответ `200 OK`** одна карточка в том же формате. 
**Ошибки:** `404` не существует, не опубликована или не наступило `publish_at`. 

---

### 3.3. Теги

#### `GET /api/v1/tags`

**Доступ:** публичный. 
**Назначение:** список тегов. Теги бывают двух видов: обычные хэштеги (показываются на карточке)
и подборки (`is_collection: true` — группы карточек, для навигации фронта).
Фильтр по тегу: `GET /api/v1/cards?tag=<имя>` (без учёта регистра).

**Query-параметры:** `is_collection` (bool, нет) — `true` только подборки, `false` — только хэштеги.

**Ответ `200 OK`:**

```json
[
  { "id": 4, "name": "День открытых дверей", "is_collection": true },
  { "id": 5, "name": "#наука", "is_collection": false }
]
```

### 3.4. Опросник

Опросник «по очкам»: админ задаёт вопросы и варианты; каждый вариант начисляет очки школам.
Бэк считает сумму и возвращает рейтинг школ по убыванию очков.

#### `GET /api/v1/quizzes`

**Доступ:** публичный. **Ответ `200 OK`:** `[{ "id": 1, "title": "Куда поступать?" }]`

#### `GET /api/v1/quizzes/{id}`

**Доступ:** публичный. **Ответ `200 OK`:**

```json
{
  "id": 1,
  "title": "Куда поступать?",
  "payload": {
    "questions": [
      {
        "id": "q1",
        "text": "Что вам интереснее?",
        "options": [
          { "id": "o1", "text": "Робототехника", "scores": { "5": 3 } },
          { "id": "o2", "text": "Ядерная физика", "scores": { "3": 3 } }
        ]
      }
    ]
  }
}
```

**Ошибки:** `404`.

#### `POST /api/v1/quizzes/{id}/submit`

**Доступ:** публичный. **Назначение:** отправить ответы, получить рейтинг школ.

**Тело:**

```json
{ "answers": [ { "question_id": "q1", "option_id": "o1" } ] }
```

Неизвестные пары question/option игнорируются. Школы, удалённые после создания
опросника, из результата исключаются.

**Ответ `200 OK`:**

```json
{ "results": [ { "school_id": 5, "name": "ИШИР", "score": 3 }, { "school_id": 3, "name": "ИШЯТ", "score": 0 } ] }
```

---

### 3.5. Ассистент (RAG)

Вопрос-ответ по контенту портала: опубликованные карточки + описания школ векторизуются
(pgvector, таблица `ai_knowledge`), вопрос векторизуется той же моделью, похожие записи
(косинусная близость, top-K = `ai.top-k`) уходят в чат-модель как контекст.

Фича целиком управляется флагом `ai.enabled` (по умолчанию выключена — эндпоинты отвечают `503`).
Провайдер — OpenAI-совместимый API (`ai.base-url`, `ai.api-key`): OpenAI, YandexGPT, GigaChat (compat), Ollama, vLLM.

Видимость соблюдается на уровне поискового запроса: черновики и незапланированные
(`publish_at` в будущем) карточки не участвуют, даже если запись индекса осталась.

Если близость лучшего результата ниже `ai.min-score` (по умолчанию 0.30) — возвращается
честный ответ «в базе нет информации» без вызова LLM.

#### `POST /api/v1/assistant/ask`

**Доступ:** публичный, свой строгий лимит `security.rate-limit.assistant-per-minute` (по умолчанию 10/мин/IP).

**Запрос:**

```json
{ "question": "где в ТПУ занимаются робототехникой?" }
```

**Ответ `200 OK`:**

```json
{
  "answer": "В ТПУ есть лаборатория робототехники... [S1]",
  "sources": [
    { "type": "CARD", "card_id": "...", "school_id": null, "title": "Робототехника ТПУ", "score": 0.62 },
    { "type": "SCHOOL", "card_id": null, "school_id": 1, "title": "Инженерная школа ...", "score": 0.41 }
  ]
}
```

Модель в промпте проинструктирована ссылаться на источники `[S1]`, `[S2]` только там,
где это уместно (цифры, даты, спорные утверждения). Список `sources` возвращается всегда
(все найденные до порога/лимита контекста), фронт решает сам, показывать ли его.

**Ошибки:**

| Код    | Ситуация                                            |
| ------ | --------------------------------------------------- |
| `400`  | Пустой/длинный вопрос (> 1000 символов)             |
| `429`  | Превышен лимит запросов                             |
| `503`  | `ai.enabled=false` или провайдер недоступен          |

#### Обновление индекса

- публикация карточки / сохранение школы — эмбеддинг сразу после коммита транзакции
  (сбой не валит сохранение: ночной джоб доиндексирует, см. раздел 5);
- перевод в черновики / удаление — запись индекса удаляется;
- `POST /api/v1/admin/assistant/reindex` — полная переиндексация (после смены модели
  эмбеддингов или по желанию): `{ "cards": N, "schools": M, "errors": K }`.

Важно: размерность вектора зафиксирована в миграции V16 (`vector(1536)`), она должна
совпадать с `ai.embedding-dimensions`. При смене модели эмбеддингов с другой размерностью
нужна новая миграция + `reindex`.

## 4. Административные эндпоинты

> **Все эндпоинты раздела требуют JWT администратора**. В заголовке каждого эндпоинта указано «Доступ: админ». 
> Отдельные эндпоинты от публичных — потому что админу нужны черновики, прошедшие события, `unique_hash`, `created_by_user_id`, `publish_at`, расширенный поиск и фильтры.

### 4.1. Школы

#### `GET /api/v1/admin/schools`

**Доступ:** админ. 
Аналогично `GET /schools`, но отдаёт все поля (`full_description`, `created_at`, `updated_at`). Поддерживает `Pageable`.

---

#### `POST /api/v1/admin/schools`

**Доступ:** админ. 


**Тело:**

```json
{
  "name": "Новая школа",
  "short_description": "Краткое описание",
  "full_description": "Полное описание",
  "official_site_url": "https://new.tpu.ru"
}
```

**Ответ `201 Created`** объект с `id`, `created_at`, `updated_at`. 


**Ошибки:**

- `400` не заполнено `name` или `full_description`.
- `409` школа с таким `name` уже есть (уникальный индекс `schools.name`). 

---

#### `PUT /api/v1/admin/schools/{id}`

**Доступ:** админ. 
Полное обновление. Тело как у `POST`. 
**Ответ `200 OK`**. **`404`** если школы нет.

---

#### `DELETE /api/v1/admin/schools/{id}`

**Доступ:** админ. 
**Ответ `204 No Content`.** 

---

### 4.2. Карточки

#### `GET /api/v1/admin/cards`

**Доступ:** админ.

**Query-параметры:**

| Параметр               | Тип               | Описание                                                                                            |
| ---------------------- | ----------------- | --------------------------------------------------------------------------------------------------- |
| `page`, `size`, `sort` | Spring `Pageable` | По умолчанию `sort=created_at,desc`. Разрешено: `created_at`, `updated_at`, `title`, `published_at` |
| `type`                 | enum              | Фильтр по типу                                                                                      |
| `school_id`            | long              | Фильтр по школе                                                                                     |
| `published`            | bool              | `true` — только опубликованные; `false` — черновики; не передан — все                               |
| `search`               | string            | Поиск по `title` и `content` (`ILIKE %...%`)                                                        |
| `tag`                  | string            | Фильтр по тегу (без учёта регистра)                                                                 |

**Ответ `200 OK`**:

```json
{
  "content": [
    {
      "id": "550e8400-...",
      "type": "FACT",
      "school_id": 1,
      "title": "...",
      "content": "...",
      "content_format": "PLAIN",
      "published_at": "2025-01-15T10:00:00Z",
      "publish_at": null,
      "unique_hash": "a1b2c3...",
      "created_by_user_id": 12345,
      "created_by_username": "ivanov",
      "updated_by_user_id": 12345,
      "updated_by_username": "ivanov",
      "created_at": "2025-01-15T10:00:00Z",
      "updated_at": "2025-01-15T10:00:00Z",
      "sources": [...],
      "images": [...],
      "tags": ["#наука"],
      "event_details": null,
      "statistic_details": null
    }
  ],
  "pageable": { ... },
  "totalElements": 42,
  "totalPages": 5
}
```

---

#### `POST /api/v1/admin/cards`

**Доступ:** админ. 


**Тело (пример `EVENT`):**

```json
{
  "type": "EVENT",
  "school_id": null,
  "title": "День открытых дверей",
  "content": "Приглашаем абитуриентов...",
  "content_format": "MARKDOWN",
  "event_details": {
    "start_date": "2025-06-15",
    "end_date": null,
    "start_time": "10:00:00",
    "end_time": "14:00:00",
    "location": "г. Томск, пр. Ленина, 30",
    "details_url": "https://tpu.ru/events/123"
  },
  "sources": [ { "title": "Регистрация", "url": "https://tpu.ru/reg" } ],
  "image_ids": ["sha256abc"],
  "tags": ["#дни открытых дверей"],
  "published_at": "2025-02-01T09:00:00Z",
  "publish_at": null
}
```

**Поля планирования и тегов:**

| Поле           | Тип        | Описание                                                                                  |
| -------------- | ---------- | ----------------------------------------------------------------------------------------- |
| `published_at` | datetime   | `null` — черновик; заполнено — опубликована (возвращается/снимается через `PUT`)           |
| `publish_at`   | datetime   | Отложенная публикация: публично не видна до этого момента. `null` — видна сразу            |
| `tags`         | string[]   | Теги карточки (<=20, каждый <=100 символов); при сохранении заменяются целиком             |

Возврат в черновики: `PUT` с `published_at: null` (публикация снимается).
Каждое сохранение/публикация/снятие публикации/привязка картинки пишется в историю (см. `GET .../history`).

**Тело (пример `STATISTIC`):**

```json
{
  "type": "STATISTIC",
  "school_id": null,
  "title": "Студентов в ТПУ",
  "content": "Общее число студентов",
  "content_format": "PLAIN",
  "statistic_details": { "value": 13500.0000, "unit": "человек", "period": "2024/2025", "source": "Отчёт ТПУ" },
  "sources": [],
  "image_ids": []
}
```

**Тело (пример `QR`):**

```json
{
  "type": "QR",
  "school_id": null,
  "title": "Расписание занятий",
  "content": "Отсканируйте QR-код, чтобы открыть расписание",
  "content_format": "PLAIN",
  "qr_details": {
    "target_url": "https://tpu.ru/schedule",
    "caption": "Расписание занятий ТПУ",
    "source": "ТПУ"
  },
  "sources": [],
  "image_ids": []
}
```

**Тело (пример `STORY`):**

История о событии из прошлого ТПУ. Отдельной таблицы деталей нет:
заголовок — `title`, текст истории — `content`, изображение — `image_ids`,
ссылка на источник — `sources`.

```json
{
  "type": "STORY",
  "school_id": null,
  "title": "Первая в мире дорога на магнитной подвеске",
  "content": "В 1912–1914 годах профессор ТТИ Борис Вейнберг создал первую в мире действующую экспериментальную установку дороги на магнитной подвеске...",
  "content_format": "MARKDOWN",
  "sources": [ { "title": "Музей истории ТПУ", "url": "https://museum.tpu.ru" } ],
  "image_ids": ["sha256abc"]
}
```

**Тело (пример `CUSTOM`):**

Произвольная карточка: `custom_details.payload` — doc-JSON (TipTap-схема редактора:
`doc` -> paragraph/heading/blockquote/bulletList/orderedList/listItem -> text с метками
bold/italic/underline/strike/link; link требует http(s) href). Рекомендуется
`content_format: "JSON"`, а `content` — plain-текстовая выжимка документа (её же возвращает
gенерация `custom_doc`, см. 4.10). Сервер проверяет и JSON, и схему документа зеркально
правилам фронтенд-редактора (`400` при нарушении), так что невалидный payload не пройдёт
даже в обход UI.

```json
{
  "type": "CUSTOM",
  "school_id": null,
  "title": "Интерактивный таймлайн",
  "content": "Произвольная WYSIWYG-карточка",
  "content_format": "JSON",
  "custom_details": {
    "payload": "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"ТПУ - 120 лет истории\"}]}]}"
  },
  "sources": [],
  "image_ids": []
}
```

**Ответ `201 Created`**. 


**Ошибки:**

- `400` — валидация (ProblemDetail с `errors[]`).
- `409` — дубликат `unique_hash`:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Карточка с таким содержимым уже существует (id=550e8400-...)",
  "instance": "/api/v1/admin/cards"
}
```

---

#### `PUT /api/v1/admin/cards/{id}`

**Доступ:** админ. 
Полное обновление. Тело как у `POST`. 
**Ответ `200 OK`**. **`404`** если карточки нет. 

---

#### `DELETE /api/v1/admin/cards/{id}`

**Доступ:** админ. 
**Ответ `204 No Content`.** **`404`** если карточки нет. 

---

#### `GET /api/v1/admin/cards/{id}/history`

**Доступ:** админ. 
**Назначение:** история изменений карточки, новые сверху. Запись создаётся на каждое
действие админа: `CREATE`, `UPDATE`, `PUBLISH`, `UNPUBLISH`, `ATTACH_IMAGE`,
`DETACH_IMAGE`, `DELETE` (для удалённой карточки история тоже сохраняется).

**Ответ `200 OK`:**

```json
[
  {
    "id": 12,
    "action": "UPDATE",
    "changed_by_user_id": 12345,
    "changed_by_username": "ivanov",
    "created_at": "2025-06-01T12:00:00Z",
    "snapshot": { "id": "550e8400-...", "title": "...", "images": [...], "...": "полное состояние карточки после действия" }
  }
]
```

- `snapshot` — полный JSON карточки на момент изменения (встраивается как объект, не строка).
- Хранится не более `HISTORY_MAX_REVISIONS` (по умолчанию 1000) записей суммарно;
  самые старые удаляются (ночным джобом и после каждой записи).
- **История не блокирует удаление ассетов**: снимки хранят копию состояния «как было»
  и не считаются живыми ссылками (картинка из старого снимка может оказаться уже удалённой).

**Ошибки:** `404` карточки нет.

---

### 4.3. Резервные копии

#### `GET /api/v1/admin/backup`

**Доступ:** админ. 
**Назначение:** скачать резервную копию базы данных в виде SQL-скрипта.

**Ответ `200 OK`:**

- `Content-Type: application/sql`
- `Content-Disposition: attachment; filename="welcomtpu-backup-YYYYMMDD-HHMMSS.sql"`
- Тело: дата-дамп всех таблиц схемы `public` (чистый JDBC, без `pg_dump`):
  `BEGIN TRANSACTION;` → `TRUNCATE TABLE ... RESTART IDENTITY CASCADE;` →
  `INSERT`-ы по всем таблицам (упорядочены по FK-зависимостям) → `COMMIT TRANSACTION;`

**Восстановление:** накатить схему (миграции Flyway), затем:

```bash
psql -d welcomtpu -f welcomtpu-backup.sql
```

**Пример `curl`:**

```bash
curl -OJ 'https://welcome.tpu.ru/api/v1/admin/backup' -H 'Cookie: access_token=<jwt>'
```

**Ошибки:** `401` / `403` — нет токена / не админ; `500` — ошибка формирования дампа.

---

#### `GET /api/v1/admin/backup/images`

**Доступ:** админ. 
**Назначение:** резервная копия всех загруженных картинок — zip-архив каталога `uploads`
(включая миниатюры `*_thumb.*`, они регенерируемые). Аналог бэкапа БД.

**Ответ `200 OK`:**

- `Content-Type: application/octet-stream`
- `Content-Disposition: attachment; filename="welcomtpu-images-YYYYMMDD-HHMMSS.zip"`
- Тело: zip-поток (формируется на лету, без буферизации в памяти).

```bash
curl -OJ 'https://welcome.tpu.ru/api/v1/admin/backup/images' -H 'Cookie: access_token=<jwt>'
```

Восстановление: распаковать архив в каталог `uploads` (том `uploads` в docker-compose).

---

### 4.4. Изображения

#### `POST /api/v1/admin/cards/{cardId}/images`

**Доступ:** админ. 


**Заголовки:**

```
Cookie: access_token=<jwt>
Content-Type: multipart/form-data
```

**Тело (`multipart/form-data`):**

| Имя части  | Тип    | Обязательность | Описание                              |
| ---------- | ------ | -------------- | ------------------------------------- |
| `file`     | binary | да             | Файл изображения                      |
| `alt_text` | text   | нет            | Альтернативный текст (<=512 символов) |

**Пример `curl`:**

```bash
curl -X POST 'https://welcome.tpu.ru/api/v1/admin/cards/550e8400-e29b-41d4-a716-446655440000/images' \
  -H 'Cookie: access_token=<jwt>' \
  -F 'file=@/path/to/photo.jpg;type=image/jpeg' \
  -F 'alt_text=Главный корпус ТПУ'
```

**Ответ `201 Created`** (повторная загрузка того же файла — не ошибка, а починка: `200`, ассет и привязка как есть):

```json
{
  "id": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "url": "/assets/e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855.jpg",
  "thumb_url": "/assets/e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855_thumb.jpg",
  "mime_type": "image/jpeg",
  "size_bytes": 123456,
  "width": 1200,
  "height": 800,
  "alt_text": "Главный корпус ТПУ",
  "created_at": "2025-06-01T12:00:00Z"
}
```

**Ошибки:**

| Код           | Ситуация                                         |
| ------------- | ------------------------------------------------ |
| `400`         | Не image / пустой `file` / невалидный `alt_text` |
| `401` / `403` | Нет токена / не админ                            |
| `404`         | Карточки нет                                     |
| `413`         | Файл > 10 МБ                                     |

---

#### `DELETE /api/v1/admin/cards/{cardId}/images/{assetId}`

**Доступ:** админ. **Назначение:** отвязать картинку от карточки (сам ассет не удаляется,
удаление — `DELETE /api/v1/admin/assets/{id}` или ночной джоб). 
**Ответ `204 No Content`.** **`404`** если картинка не привязана к карточке. 

---

### 4.5. Отдача файлов

- Файлы лежат в `./uploads/{assetId}.{ext}`, миниатюры — `./uploads/{assetId}_thumb.{ext}`.
- Отдаются через `WebMvcConfigurer.addResourceHandlers("/assets/**").addResourceLocations("file:./uploads/")`.
- В `assets.url` — относительный путь `/assets/{assetId}.{ext}`, в `assets.thumb_url` — `/assets/{assetId}_thumb.{ext}`.

---

### 4.6. Ассеты и миниатюры

Картинки контент-адресные: `id` = sha256 содержимого, повторная загрузка того же файла
не создаёт дубликат, а чинит потерянные файлы и догенерирует миниатюру.

**Миниатюры:** при каждой загрузке генерируется low-res версия (макс. сторона 640,
JPEG; для картинок с прозрачностью — PNG). В ответах API у изображений есть
`thumb_url` (может быть `null` у старых ассетов до догенерации) — фронт грузит
сначала миниатюру, затем оригинал. WebP декодируется плагином TwelveMonkeys.

#### `POST /api/v1/admin/assets/backfill-thumbnails`

**Доступ:** админ. **Назначение:** догенерировать миниатюры для ассетов без них
(идемпотентно; дублирует ночной джоб — нужен для разового прогона после миграции).

**Ответ `200 OK`:** `{ "updated": 12, "failed": 0 }` — `failed` = файл ассета потерян/битый.

#### `DELETE /api/v1/admin/assets/{assetId}`

**Доступ:** админ. **Назначение:** удалить ассет навсегда.

| Код   | Ситуация                                                                                    |
| ----- | ------------------------------------------------------------------------------------------- |
| `204` | Удалён (строка + файл + миниатюра)                                                          |
| `404` | Не найден                                                                                   |
| `409` | Ещё используется (карточки/персоны/медиа/иконка и фото школ) — сначала отвяжите везде       |

Снимки истории карточек удаление не блокируют (см. 4.2 `history`).

Также осиротевшие ассеты (без привязок) автоматически удаляются ночным джобом
спустя `CLEANUP_ASSET_ORPHAN_TTL_DAYS` (по умолчанию 7, см. раздел 5).

---

### 4.7. Теги (админ)

#### `GET /api/v1/admin/tags`

**Доступ:** админ. **Ответ `200 OK`:**

```json
[ { "id": 4, "name": "День открытых дверей", "is_collection": true, "card_count": 12 } ]
```

#### `PATCH /api/v1/admin/tags/{id}`

**Доступ:** админ. **Назначение:** пометить тег подборкой / снять пометку.

**Тело:** `{ "is_collection": true }` (оба поля опциональны, передавайте нужное).

**Ответ `200 OK`** — обновлённый тег. **Ошибки:** `404`.

Теги создаются автоматически при сохранении карточки (поле `tags` в POST/PUT).
Обычные хэштеги без карточек удаляются ночным джобом; подборки не удаляются никогда.

---

### 4.8. Администраторы

Помимо стартового списка из конфига (`AUTH_ADMIN_USER_IDS`, `AUTH_ADMIN_USERNAMES`),
администраторы хранятся в таблице `admins`. Проверка при входе — по env-спискам и таблице;
дальше доступ определяется клеймом JWT (токен живёт не более часа), поэтому отзыв прав
из таблицы действует со следующего входа.

Добавить админа можно по `user_id` ТПУ: человек заходит через OAuth, получает
`403` с редиректом `/admin/login?error=forbidden&user_id=<его id>` — этот id
передаёт действующему админу.

#### `GET /api/v1/admin/admins`

**Ответ `200 OK`:**

```json
[ { "user_id": 12345, "username": "ivanov", "added_by_user_id": 67890, "created_at": "2025-06-01T12:00:00Z" } ]
```

> Стартовые админы из env-конфига в списке не отображаются, но доступ имеют всегда.

#### `POST /api/v1/admin/admins`

**Тело:** `{ "user_id": 12345, "username": "ivanov" }` (username необязателен —
доподнится при первом входе этого пользователя).

**Ответы:** `201 Created`; `409` — уже админ; `400` — некорректный `user_id`.

#### `DELETE /api/v1/admin/admins/{userId}`

**Ответы:** `204`; `400` — нельзя удалить самого себя; `404` — не найден.

---

### 4.9. Опросники (админ)

CRUD опросников. Тело создания/обновления:

```json
{
  "title": "Куда поступать?",
  "payload": {
    "questions": [
      {
        "id": "q1",
        "text": "Что вам интереснее?",
        "options": [
          { "id": "o1", "text": "Робототехника", "scores": { "5": 3 } }
        ]
      }
    ]
  }
}
```

Правила валидации payload (иначе `400`):

- `questions` — непустой массив; у каждого вопроса уникальные `id`, текст и непустой `options`;
- у варианта уникальный `id`, текст и объект `scores`;
- ключи `scores` — id существующих школ, значения — числа (очки).

`payload` передаётся JSON-объектом. Ответы — те же структуры, что в публичном
`GET /api/v1/quizzes/{id}` (плюс `created_at`, `updated_at`).

**Эндпоинты:**

| Метод     | Путь                       | Ответы                          |
| -------- | --------------------------- | ------------------------------- |
| `GET`    | `/api/v1/admin/quizzes`     | `200`                           |
| `POST`   | `/api/v1/admin/quizzes`     | `201`, `400` (валидация)        |
| `PUT`    | `/api/v1/admin/quizzes/{id}`| `200`, `404`, `400`             |
| `DELETE` | `/api/v1/admin/quizzes/{id}`| `204`, `404`                    |

---

### 4.10. AI-генерации (админ)

Фоновые генерации для админки поверх того же провайдера, что и ассистент (раздел 3.5).
Работают только при `ai.enabled=true`, иначе `503`. Схема без вебсокетов: POST ставит
джобу и сразу возвращает `job_id`, фронт опрашивает GET раз в секунду.

#### `POST /api/v1/admin/ai/generate`

**Доступ:** админ. **Ответ `202 Accepted`:** `{ "job_id": "...", "kind": "...", "status": "RUNNING" }`.
Генерация уходит в фоновый пул — POST возвращается мгновенно.

Общие поля запроса: `kind` (обязателен) + параметры вида (ниже).
Виды `card_content`, `custom_doc` и `quiz` заземляются на базу знаний (векторный поиск по брифу,
как в 3.5) — факты из опубликованных карточек и описаний школ попадают в промпт.

| `kind`           | Параметры                                        | Результат (`result`)              |
| ---------------- | ------------------------------------------------ | --------------------------------- |
| `card_content`   | `brief` (тема), `school_id?`, `content_format?` (`PLAIN`/`MARKDOWN`, по умолчанию `PLAIN`) | `{title, content, content_format}` |
| `custom_doc`     | `brief`, `school_id?`                            | `{payload, content}` — doc-JSON кастомной карточки и его plain-текст (готово к сохранению: `content_format=JSON` у CUSTOM-карточек — это тот же JSON, `content` = выжимка) |
| `card_polish`    | `content` (текущий текст), `title?`, `instruction?` (по умолчанию «улучшить текст») | `{title, content, content_format}` |
| `suggest_tags`   | `content`                                        | `{tags: [...]}` (до 10, нормализованы) |
| `quiz`           | `brief`                                          | `{payload}` — payload опросника    |

**Ограничения и валидация результата:**

- `custom_doc`: генерируются только текстовые блоки (paragraph/heading/blockquote/списки,
  метки bold/italic/underline/strike/link) — **картинки запрещены** (ассеты нейронка создать не может);
  структура проверяется на сервере зеркально правилам фронтенд-редактора, при нарушении джоба FAILED;
- `quiz`: payload валидируется теми же правилами, что и ручное создание (см. 4.9),
  включая существование id школ;
- `suggest_tags`: нормализация как у тегов карточек (обрезка, без дубликатов, ≤ 100 символов);
- `card_content`: заголовок обрезается до 1024 символов, пустой content → FAILED.

**Лимиты:** максимум `AI_GENERATION_MAX_RUNNING` (по умолчанию 4) параллельных джоб,
иначе `429`; джобы живут в памяти `AI_GENERATION_TTL_MINUTES` минут (по умолчанию 60),
потом 404. При рестарте бэкенда незавершённые джобы теряются (фронт получит 404 — считать ошибкой).

#### `GET /api/v1/admin/ai/generate/{jobId}`

**Доступ:** админ. **Ответ `200 OK`:**

```json
{
  "job_id": "...", "kind": "card_content", "status": "DONE",
  "created_at": "2026-01-01T10:00:00Z",
  "result": { "title": "...", "content": "...", "content_format": "PLAIN" },
  "error": null
}
```

`status`: `RUNNING` → `DONE` (есть `result`) или `FAILED` (есть `error` — человекочитаемая причина).
`404` — джоба неизвестна или протухла.

Ошибки POST: `400` (неизвестный kind/нет обязательных полей), `429` (лимит параллельных), `503` (фича выключена).

Примечание: идея генерации произвольного дизайна (html+css) — отдельная будущая работа:
нужен новый тип карточки и санкционированный рендер HTML на фронте, сейчас кастомная
карточка ограничена doc-JSON схемой выше.

## 5. Фоновые задачи и обслуживание

Ночной джоб (`MaintenanceJob`), по умолчанию в 03:00 (`CLEANUP_CRON`, Spring cron
из 6 полей). Шаги (все идемпотентные, суммарная статистика в логе):

1. **История карточек** — срез до `HISTORY_MAX_REVISIONS` суммарных записей (самые старые удаляются).
2. **Хэштеги-сироты** — удаляются теги без карточек без пометки `is_collection`.
3. **Осиротевшие ассеты** — ассеты без привязок (карточки/персоны/медиа/школы) помечаются
   `orphan_since`; метка снимается при повторной привязке; спустя
   `CLEANUP_ASSET_ORPHAN_TTL_DAYS` (по умолчанию 7, `0` = выключено) ассет удаляется
   вместе с файлами автоматически, без запроса.
4. **Миниатюры** — догенерация для ассетов без `thumb_url`.
5. **Осиротевшие файлы** — файлы в `uploads`, на которые не ссылается ни одна запись
   `assets`, удаляются, если старше 24 часов (защита от гонки с загрузкой).
6. **RAG-индекс** — доиндексация карточек/школ, чей эмбеддинг упал при сохранении
   (только при `ai.enabled=true`), и удаление «висящих» записей `ai_knowledge`
   (сущность удалена или карточка ушла в черновики).

Ассеты намеренно не удаляются агрессивно: админ мог временно отвязать картинку
в процессе редактирования. Ручное удаление — `DELETE /api/v1/admin/assets/{id}`.

**Переменные окружения (новые):**

| Переменная                       | По умолчанию | Описание                                              |
| -------------------------------- | ------------ | ----------------------------------------------------- |
| `RATE_LIMIT_ENABLED`             | `true`       | Rate limit публичных эндпоинтов                       |
| `RATE_LIMIT_REQUESTS_PER_MINUTE`| `120`        | Лимит запросов на IP в минуту                         |
| `RATE_LIMIT_ASSISTANT_PER_MINUTE`| `10`         | Отдельный строгий лимит для `/assistant/ask`          |
| `CSRF_ENABLED`                   | `false`      | CSRF для админ-эндпоинтов (см. 1.4)                   |
| `HISTORY_MAX_REVISIONS`          | `1000`       | Максимум записей истории карточек суммарно            |
| `CLEANUP_CRON`                   | `0 0 3 * * *`| Расписание ночного джоба                              |
| `CLEANUP_ASSET_ORPHAN_TTL_DAYS`  | `7`          | Через сколько дней удалять осиротевшие ассеты         |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | — (не задан) | `logstash` в docker-compose: JSON-логи             |
| `AI_ENABLED`                     | `false`      | RAG-ассистент (см. 3.5)                               |
| `AI_PROVIDER`                    | `openai-compat` | Реализация провайдера (новый провайдер = новый класс) |
| `AI_BASE_URL`                    | OpenAI `/v1` | OpenAI-совместимый API (YandexGPT, GigaChat, Ollama…) |
| `AI_API_KEY`                     | —            | Ключ провайдера                                       |
| `AI_CHAT_MODEL`                  | `gpt-4o-mini`| Модель генерации ответа                               |
| `AI_EMBEDDING_MODEL`             | `text-embedding-3-small` | Модель эмбеддингов                        |
| `AI_EMBEDDING_DIMENSIONS`        | `1536`       | Размерность вектора (должна совпадать с миграцией V16)|
| `AI_TOP_K`                       | `6`          | Сколько фрагментов подтягивать в контекст             |
| `AI_MIN_SCORE`                   | `0.30`       | Порог косинусной близости («в базе нет» ниже)         |
| `AI_MAX_CONTEXT_CHARS`           | `8000`       | Лимит контекста в промпте (символы)                   |
| `AI_TIMEOUT_SECONDS`             | `120`        | Таймаут ответа провайдера (генерации бывают долгими)  |
| `AI_GENERATION_MAX_RUNNING`      | `4`          | Максимум параллельных AI-генераций (см. 4.10)         |
| `AI_GENERATION_TTL_MINUTES`      | `60`         | Сколько минут хранится результат джобы генерации      |
