# Салом / Salom

Нативный мессенджер с насыщенным жёлтым акцентом для **Android** и **Windows**. Репозиторий исторически называется `Salom-Messenger` (ранее `chatter`).

Публичный сайт загрузок: `https://mukimov.site/salom/` — там лежат актуальные APK, Windows-установщики и `version.json` для встроенного автообновления.

---

## Текущая версия — 0.16.8 (2026-11-27)

Что нового в 0.16.8:
- Скачанные фото, документы и голосовые повторно открываются из локальной копии.
- Android загружает несколько вложений одновременно и открывает историю из локальной базы.
- Windows уменьшает размер фото из буфера обмена перед отправкой.

Сборки: `salom-0.16.8.apk` (universal), `salom-0.16.8-arm64-v8a.apk`, `salom-0.16.8-armeabi-v7a.apk`, `SALOM-0.16.8-Release-Setup.exe`.

---

## Возможности клиента

### Аккаунт и безопасность
- Вход только через **Google sign-in** (единая кнопка). Первый вход — выбор свободного имени пользователя; возвращающиеся пользователи восстанавливают профиль и переписки.
- Учётная запись привязывается к Firebase UID; email и UID хранятся на сервере приватно и не участвуют в публичном поиске.
- Сессии устройств **отзываемые**: защищают обновление профиля и сообщения. Токены сессий хранятся хешированными.
- Смена/восстановление через SMS, email-коды или пароли не поддерживаются (убраны в 0.9.0).

### Контакты и каталог пользователей
- Доступ к реальным контактам устройства (с runtime-разрешением, фоновая загрузка). Адресная книга остаётся только на устройстве.
- Каталог пользователей сервера: поиск по префиксу `@username` (регистронезависимо), профили, карточки.
- Устройства не помечают контакты как «подтверждённых пользователей Salom» без проверки.

### Сообщения
- Текстовые сообщения между устройствами через сервер (HTTPS), лимит 4 000 символов.
- **Реальное время через WebSocket** (когда приложение в фоне): мгновенная доставка, индикаторы «печатает…» и присутствия, синхронизация. При обрыве — автоматическое переподключение с экспоненциальным backoff.
- **Квитанции** (доставлено/прочитано) и события сообщений.
- Редактирование сообщений, удаление «для себя» / «для всех», ответы (reply), пер-пользовательская очистка истории, скрытие сообщений.
- Офлайн-синхронизация: HTTP-история по возрастающим ID сообщений, локальная SQLite-кэш, надёжная исходящая очередь с идемпотентными `client_id`.

### Вложения и медиа
- Фото, видео и файлы. Лимит: **25 МБ** на файл, **200 МБ** на аккаунт.
- Альбомы: до 11 фото в одном сообщении.
- MIME проверяется на сервере по содержимому (sniffing); файлы хранятся приватно, читать их могут только отправитель и получатель диалога.
- Повторное открытие скачанных медиа из локальной копии; Android грузит несколько вложений параллельно.

### Голосовые сообщения
- Явная запись, предпросмотр черновика, встроенный аудиоплеер в чате, форма волны (waveform).

### Звонки (CallCookie)
- Аудиозвонки один-на-один через **WebRTC**; голос не записывается и не хранится сервером.
- Создание/приём/отклонение/отмена/завершение, ретрансляция SDP/ICE-сигналинга, срок действия звонка, счётчик пропущенных.
- Высокоприоритетные push через Firebase для входящего звонка, отдельное «пропущенный звонок» уведомление.
- На Android: полноэкранный UI входящего звонка, рингтон, микрофон, mute/speaker, foreground-сервис микрофона во время звонка.
- TURN: короткоживущие учётные данные от **Cloudflare TURN** (`turn.cloudflare.com`, UDP/TCP/TLS). Без TURN звонок может не пройти через строгий NAT.

### Геолокация
- Отправка точки «один раз» (`/locations/once`).
- **Живая геолокация**: шеринг с обновлениями, foreground-сервис, контроль срока действия.

### Уведомления
- Firebase Cloud Messaging: привязка токена устройства, серверная исходящая очередь с повторами (1-day TTL, высокий приоритет, стабильный тег на сообщение).
- Тап по уведомлению открывает нужный чат. Заданный звук уведомления для foreground/background.

### Обновления
- Серверная проверка версии (`version.json`: версия, SHA-256, размер, ссылки).
- Загрузка APK с прогрессом, проверка целостности/подписи, установка из приложения.
- Windows-клиент также проверяет обновления.

### Персонализация
- Профиль: имя, `@username`, аватар; светлая/тёмная тема; обои чата; компактный интерфейс.
- «Сохранённые сообщения» (приватное пространство), умный поиск.

---

## Серверная часть

### Стек
- **FastAPI / Uvicorn** (один worker, loopback `127.0.0.1:18731`).
- **PostgreSQL** — боевая БД (`salom_prod`); SQLite остаётся для локальной разработки и тестов.
- **Redis** — общие лимиты скорости в минуту, кэш публичных профилей, присутствие (TTL 45 c), Pub/Sub-раздача WebSocket-событий.
- **Nginx** — TLS-прокси, WebSocket upgrade (`location = /salom/api/ws`), раздача файлов загрузок.
- **Firebase Admin SDK** — FCM-пуши (креды `/etc/salom-api/firebase-admin.json`, никогда не попадают в APK/Git).

### API (префикс `/salom/api`)
| Endpoint | Что делает |
| --- | --- |
| `POST /attachments`, `GET /attachments/{id}`, `DELETE /messages` | загрузка/скачивание/удаление вложений |
| `PUT /profile` | enrollment/обновление профиля |
| `GET /search?q=` | поиск пользователей по префиксу |
| `POST /messages`, `GET /messages?peer_id=`, `GET /conversations` | отправка/история/список диалогов |
| `PUT /messages/{id}`, `DELETE /messages/{id}?scope=me\|everyone` | редактирование/удаление |
| `PUT /push-token` | привязка/отключение FCM-токена |
| `GET /profiles/{id}` | резолв профиля для ссылки из уведомления |
| `POST /presence`, `POST /typing`, `GET /typing` | присутствие и «печатает…» |
| `POST /locations/once`, `POST /locations`, `PUT/GET/DELETE /locations/{share_id}` | геолокация |
| `GET /calls/config`, `POST /calls`, `POST /calls/{id}/state`, `POST /calls/{id}/signal`, `GET /calls/missed` | звонки |
| `GET /health` | готовность БД (для healthcheck) |
| WebSocket `/ws` | realtime-события (подписка на собеседника, typing, presence, push событий) |

### Схема базы (PostgreSQL, ~20 таблиц)
- **profiles** — публичный профиль (id, username, name, is_active, avatar_url, online_at, typing_*).
- **accounts / sessions** — привязка Google (Firebase UID, email) и отзываемые сессии устройств.
- **messages** — сообщения (sender/recipient, client_id, text, reply_to_id, attachment_id, location_id, edited_at, delivered_at, read_at).
- **message_events** — события сообщений (квитанции, правки, скрытия).
- **attachments** — файлы (kind: file/voice, mime, size, duration_ms, waveform, sha256, ready).
- **message_album_photos** — альбомы (до 11 фото на сообщение).
- **live_locations** — живые геолокации (координаты, expires, active).
- **call_sessions / call_push_jobs** — звонки и очередь их пушей.
- **push_tokens / push_jobs** — FCM-токены и исходящая очередь уведомлений.
- **conversation_clears**, **message_hides**, **profile_avatars**, **auth_limits / registrations / email_challenges / email_identities** — вспомогательные/легаси-таблицы.

### Операции и мониторинг
- `ops/salom-healthcheck.py` — проверка `/health`; системные таймеры `salom-resource-check`, `salom-backup`.
- Бэкапы БД и медиа — на диск `/srv/salom-data/backups` (отдельный том `/dev/vdb1`).
- `monitoring.py` — раз в минуту в журнал Uvicorn: классы HTTP-статусов, латентность, CPU, RSS, число дескрипторов и WebSocket-подключений (без PII).
- Лимиты: rate-limit через Redis (180 req/мин), WebSocket-хаб ограничен (24 сокета всего, 5 на аккаунт), лимит открытых дескрипторов `LimitNOFILE=8192:524288`.
- Развёртывание через `ops/deploy.sh` (сборка релиза из Git-архива, смена симлинка, рестарт, проверка `/health`).

### Безопасность
- Все трафик клиент↔сервер — HTTPS. Шифрование **не end-to-end**: сообщения хранятся на сервере (являются частью сервиса).
- Пароль/ключи SSH запрещены, вход только по ключу; UFW открыты только 22/80/443.
- PostgreSQL и Redis слушают только loopback; API наружу отдаётся только через Nginx.

---

## Структура репозитория

```
android/      Android-клиент (Kotlin + Jetpack Compose), Gradle, build-install.ps1
windows/      Windows-клиент (WPF, .NET 10, Salom.Desktop)
backend/      FastAPI-сервер, модули auth/database/media/push/realtime/monitoring, тесты
docs/         Описания версий v0.1…v0.11, calls-callcookie.md, v0.15.0-rollout.md
ops/          deploy.sh, salom-healthcheck.py
download-page/ Лендинг загрузок (deploy.py, index.html)
marketing/    Маркетинговые материалы
diagnostics/  Смоук-приложение для проверки окружения
tools/        Сборочные скрипты
SAS/         Модель-файл (Modelfile, локальный LLM)
```

---

## Сборка и установка

### Android (из корня репозитория, PowerShell)
```powershell
.\tools\build-install.ps1
```
- Флаги: `-DeviceSerial` (несколько устройств), `-Offline` (после загрузки зависимостей). Скрипт останавливается при ошибке, генерирует игнорируемый `local.properties`.
- Базовый набор: Kotlin 2.4.21, Jetpack Compose, AGP 8.13.2, Gradle 8.13, JDK 21. Release-сборка R8-оптимизирована, при отсутствии ключа подписи Gradle падает (fail closed).

### Windows
```powershell
dotnet restore windows/Salom.Desktop/Salom.Desktop.csproj
dotnet publish windows/Salom.Desktop/Salom.Desktop.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true
```
- Требует переменные окружения: `SALOM_API_BASE_URL`, `SALOM_GOOGLE_CLIENT_ID`, `SALOM_GOOGLE_CLIENT_SECRET`, `SALOM_FIREBASE_WEB_API_KEY`.

---

## Документация по версиям

- `docs/salom-v0.1.md` … `docs/salom-v0.11.md` — история фич.
- `docs/calls-callcookie.md` — аудиозвонки, TURN, поведение Android.
- `docs/v0.15.0-rollout.md` — WebSocket realtime: подготовка Nginx, состояние хаба, нагрузочные тесты, релизные гейты.
- `docs/server-readiness.md` — аудит VPS (read-only).
- `docs/release-signing.md`, `docs/new-vps-production-runbook.md`, `docs/download-page-redesign.md` — сопутствующие.

---

## Примечания и ограничения

- Сообщения **не шифруются end-to-end**; звонки передают голос через WebRTC без записи на сервере.
- WebSocket-хаб процесс-локальный → **один Uvicorn worker**; увеличение воркеров требует Redis Pub/Sub (уже настроен, но требует валидации).
- Релизные заметки в `docs/` официально закрывают версии до 0.11; новейшие изменения (0.15/0.16) описаны в `calls-callcookie.md` и `v0.15.0-rollout.md`, а также в `version.json` на сайте загрузок.
- Задеплоенный релиз в `/opt/salom-api/current` может отличаться от исходников в этом репозитории (репозиторий — источник, деплой — снапшот релиза).
- Windows-клиент пока не реализует вложения, голосовые, звонки, нативные уведомления, WebSocket-доставку и установщик; исполняемый файл не подписан кодом.
