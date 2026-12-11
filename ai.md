# SALOM Messenger — onboarding для ИИ-агента

Этот файл — краткое введение в проект для другого ИИ (или разработчика), чтобы он мог продолжить развитие с минимальным погружением.

## 1. Что это за проект

**SALOM (Салом)** — мессенджер с собственным сервером. Федерация из четырёх частей:

| Часть | Технологии | Где |
|---|---|---|
| Android-клиент | Kotlin, Jetpack Compose, Gradle | `android/` |
| Windows-клиент | WPF, .NET 10 | `windows/` |
| Backend | Python FastAPI, PostgreSQL, Redis, WebSocket | `backend/` |
| Сайт загрузки | HTML/CSS/JS, Nginx | `download-page/` |

Основные функции: вход через Google/код на email, поиск по `@username`, личные чаты, группы, каналы, реакции, голосовые сообщения, видеокружки, фотоальбомы, документы, геопозиция, аудио/видеозвонки, push-уведомления (Firebase FCM), встроенное обновление.

Текущая публичная версия: **0.20.21 LOgined** (Android versionCode 87, опубликована 2026-12-11, бэкап сайта `/var/backups/salom-20261211T161202Z`; сайт синий, `site-164.css`, данные страницы из `/salom/version.json`). Локальная версия в разработке: **0.20.22** (versionCode 88, не опубликована; 0.20.22 — истории, группа 2: синее кольцо вокруг аватарки, если есть истории (серое — всё просмотрено; `Avatar(..., ring)`, состояние `data/Stories.kt` → `StoryFeed`), полоска историй сверху в «Чатах» (`chats/StoriesRow.kt`, своя аватарка с «+»); просмотр и добавление историй ещё не сделаны. Сервер историй — `backend/stories.py`, выложен 2026-12-11). История изменений: (0.20.21 — SVG-стикеры реакций и в каналах (капсулы под постом, меню из 6 стикеров) и в группах; ошибки связи больше не показываются красным текстом (`visibleError()` в `data/Connection.kt`); новый экран входа: кубики `drawable-nodpi/login_cubes.webp`, «Войти с Google», «Войти через почту», карточки «Чаты/Звонки/Кружки» (`auth/AuthWelcome.kt`)). Изменения после 0.20.15 (все вошли в 0.20.20): 0.20.20 — реакции рисуются SVG-стикерами (`ui/components/ReactionStickers.kt`), а не системными эмодзи; 0.20.19 — реакции в чате: капсулы со смайликом и числом под сообщением, моя реакция в синем кольце, меню с крупными смайликами; появление «с пружинкой» (`conversation/Reactions.kt`, ); 0.20.18 — «Выйти из профиля»: красная рамка-пилюля (полностью круглые края), иконка без кружка, красный текст (`LogoutButton` в `profile/ProfileUi.kt`); 0.20.16 — SVG-иконки владельца: «Чаты» и «Настройки» в нижнем меню, видеокружок на кнопке записи (`ui/components/SvgIcons.kt`, цвет = tint по фону). История изменений: (0.20.15 — email в профиле друга только с разрешения владельца (таблица `profile_privacy`, `GET/PUT /profile/privacy`, по умолчанию скрыт; переключатель «Показывать email в профиле» — `profile/EmailPrivacy.kt`); 0.20.14 — главный канал: один на аккаунт (таблица `profile_main_channels`, первый канал становится главным, `PUT /channels/{id}/main`, `GET /profiles/{id}/main-channel`), карточка в своём профиле и в профиле друга (`channels/MainChannel.kt`); 0.20.13 — каналы в спокойном стиле: баннер и фото канала (сервер: `PUT /channels/{id}/image?kind=avatar|banner`, таблица `channel_images`), лайк ❤ одним нажатием (долгое — другие реакции), комментарии, «поделиться» и «скачать» с SVG-иконками (`channels/ChannelParts.kt`); 0.20.12 — «Поделиться профилем» в спокойном стиле: карточка с QR, «Поделиться ссылкой», «Скопировать», «Сохранить» (картинка 9:16, `profile/ProfileShareCard.kt`). Стиль приложения — минимализм и профессионализм: без градиентов и эмодзи-украшений; 0.20.10 — профиль друга в стиле своего (`profile/PeerProfileScreen.kt`), красная «Выйти из профиля» только в профиле, в настройках её нет; 0.20.9 — группы внутри «Чатов» с иконкой двух людей (`ui/components/GroupIcon.kt`), раздела «Группы» больше нет; 0.20.8 — нижнее меню-капсула (`ui/components/BottomBar.kt`); 0.20.6 — профиль и темы, 0.20.7 — индикатор «Соединение…» вместо красных ошибок связи, `data/Connection.kt`). Фирменный цвет — синий (`SalomPalette.Blue`). Последняя опубликованная Windows-версия: 0.19.0 (не обновлялась после перехода).

## 2. Backend

- **FastAPI** (Python 3.14, uvicorn) — единый API: auth, профили, сообщения, группы, каналы, медиа, каталог.
- **PostgreSQL** (основная БД, `SALOM_REQUIRE_POSTGRES=1`) + **Redis** (очереди/брокер).
- **WebSocket** `/ws` — realtime: сообщения, печатает, presence, события каналов/групп, сигнализация звонков.
- **Firebase**: FCM (push) + Google вход (Firebase Auth); серверные ключи в `/etc/salom-api/firebase-admin.json` (вне git).
- **TURN/ICE** — для звонков (файл `cloudflare_turn.py`).
- Ключевые файлы: `app.py` (роуты/логика), `push.py` (FCM-отправка), `database.py` (соединения), `groups.py`, `channels.py`, `media.py`, `auth.py`.
- Запуск: systemd-служба `salom-api` (Python venv в `/opt/salom-api/.venv`), порт 127.0.0.1:18731, за Nginx.

## 3. Сервер (production)

- Хост: **81.27.101.160** (домен `mukimov.site` указывает на него). Доступ по SSH (root, публичный ключ).
- ОС: Ubuntu; Nginx обслуживает сайт (`/var/www/salom-site`) и `/salom/` загрузки (`/var/www/salom`).
- Публичные файлы: APK (universal + ARM64 + ARM32), `Setup.exe`, `version.json`, страница `index.html`.
- Публикация релиза: скрипт `download-page/deploy.py` (запускается на сервере в `/tmp/salom-deploy`), делает бэкап в `/var/backups/`, проверяет SHA-256 и неизменность опубликованных файлов.
- Серверная часть 0.20.15 (фото/баннер каналов, главный канал, `profile_privacy`) выложена 2026-12-11: заменены только `app.py` и `channels.py` в `/opt/salom-api/current/backend`; бэкап кода и `pg_dump` — `/var/backups/salom-api-20261211T070125Z`.
- Деплой backend: официально через `ops/deploy.sh` (commit-based, wrapper `/usr/local/sbin/salom-deploy`), но на текущем хосте wrapper отсутствует — обновление файлов выполняется вручную с бэкапом и перезапуском службы.

## 4. Структура репозитория (кратко)

```
android/          Android-клиент (Kotlin/Compose), gradlew, app/
windows/          WPF-клиент, Setup, тесты
backend/          FastAPI + тесты (pytest)
download-page/    index.html, deploy.py, публикация
ops/              Nginx/systemd, deploy.sh, healthcheck
tools/            build-android-release.ps1, build-install.ps1
docs/             runbook'ы и история версий
marketing/        логотипы
outputs/          (вне git) только последние сборки: APK 0.20.5 (и предыдущие 0.20.0) и Setup 0.19.0
ai.md             этот файл
AGENTS.md         правила работы агента (обязательно к прочтению)
```

## 5. Android-разработка

- Сборка без Android Studio: Gradle Wrapper 8.13, AGP 8.13.2, Kotlin.
- Юнит-тесты: `gradlew :app:testDebugUnitTest`.
- Release-сборка + подпись: `tools/build-android-release.ps1` (ключ подписи хранится в защищённом профиле, НЕ в git).
- Сборка/установка на телефон по USB: `tools/build-install.ps1`.
- Телефон для проверок: Itel (itel_C671L) и Tecno Spark 40 Pro, Android 14+.
- Эмулятор: AVD `ME_Phone` (Android 17) — медленный на этом ПК.

## 6. Практические команды

```powershell
# Android: тесты + подписанный APK
powershell -ExecutionPolicy Bypass -File .\tools\build-android-release.ps1

# Установить на подключённый телефон (debug/release)
.\tools\build-install.ps1 -Variant release

# Windows: сборка клиента и Setup.exe (нужен .NET 10 + OAuth-конфиг владельца)
.\windows\build-installer.ps1

# Backend-тесты (локально, из каталога backend)
python -m unittest discover -p 'test_*.py'
```

## 7. Git и правила

- Приватный репозиторий: `https://github.com/mukimovmuhammad/Salom-Messenger.git` (ветка `main`).
- Все изменения сохраняются в git. Секреты и ключи — вне git: ключ подписи Android и `salom.oauth.json` для Windows лежат в `%LOCALAPPDATA%\SALOM\`. `android/app/google-services.json` в git есть: это клиентская конфигурация Firebase, а не секрет сервера.
- Правила (в `AGENTS.md`): каждое обновление +0.0.1 (Android versionCode +1); сборку и публикацию делать только с явного согласия владельца; публикация только после отчёта готовности и явного «Публикуем эту версию?». Не публиковать, если не сказано.

## 8. Что уже сделано (статус)

Все **14 пар** плана улучшений закрыты:
1. Клавиатура и жест записи
2. Панель записи и голосовой плеер
3. Новый экран настроек
4. Оформление и обои
5. Список чатов и нижнее меню
6. Поле ввода и меню вложений
7. Видеокружок + панель записи
8. Пустые сообщения + повторная отправка медиа
9. Фото + шапка переписки
10. Нижнее меню + новый диалог
11. Профиль + каналы (email с копированием, иконка каналов)
12. Тема + приватность (локальные настройки видимости)
13. Подписи/превью чатов (типы вложений)
14. Синхронизация + переподключение (автоповтор реакций)

Также: новые иконки SVG (скрепка, микрофон, видеокружок), убран стеклянный стиль, исправлена серверная ошибка 500.

## 8.1. Стиль Android (0.20.1)

- Вся тема в `android/app/src/main/java/com/mukimov/salom/ui/theme/SalomTheme.kt`. Правила — в `AGENTS.md`, раздел «Стиль Android-интерфейса».
- Скриншоты: `.\gradlew.bat :app:recordRoborazziDebug` → `android/app/src/test/screenshots/`. Образцы экранов — `ui/preview/UiSamples.kt`. Структура папок — в `AGENTS.md`, раздел «Структура Android-кода».

## 9. Известные ограничения и направления развития

- Windows-клиент требует свежей публикации (сейчас 0.19.0).
- Настройки приватности пока локальные (серверная синхронизация не реализована).
- Скрепка в предыдущих версиях была мелкой/смещённой — исправлена в 0.19.9+.
- Возможные следующие шаги: серверная синхронизация приватности, обновление Windows, нагрузочное тестирование, E2EE (Signal-протокол — ждёт согласия), аудит зависимостей.
