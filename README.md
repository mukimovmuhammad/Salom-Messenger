# SALOM Messenger

Салом — мессенджер для Android и Windows. Вход через Google или код на email, поиск по @username, личные чаты, группы и каналы. Поддерживает реакции, голосовые сообщения, видеокружки, фотоальбомы, документы и аудио- и видеозвонки.

**Текущая версия — 0.20.0 ThinkMe** (Android `versionCode 66`). Доступна на [сайте SALOM](https://mukimov.site/#install) и через [встроенное обновление](https://mukimov.site/salom/version.json).

| Платформа | Файлы | Требования |
| --- | --- | --- |
| Android | [Universal](https://mukimov.site/salom/salom-0.20.0.apk), [ARM32](https://mukimov.site/salom/salom-0.20.0-armeabi-v7a.apk), [ARM64](https://mukimov.site/salom/salom-0.20.0-arm64-v8a.apk) | Android 7.0 и новее |
| Windows | [Setup.exe](https://mukimov.site/salom/SALOM-0.19.0-Release-Setup.exe) | Windows 11 x64, WebView2 для звонков |

[Размеры и SHA-256 опубликованных файлов](https://mukimov.site/salom/site-release-0.20.0.json). Android APK подписаны действующим ключом релиза. У Windows-установщика нет подписи Authenticode.

## Что вошло в 0.20.0

- Реакции повторяются автоматически после восстановления связи; исправлена ошибка сервера «временно недоступен (500)».
- В списке чатов вложения показываются по типу: Фото, Видео, Голосовое сообщение, Документ.
- Пустые пузыри убраны; медиа после обрыва сети отправляется повторно без дублей.
- Добавлены настройки приватности (статус «в сети», видимость профиля, контакты).
- Улучшены шапка переписки и читаемость времени/галочек на фото; исправлены иконки вложений; убран стеклянный стиль панелей.

## Структура репозитория

| Каталог | Назначение |
| --- | --- |
| [android](android/) | Android-клиент на Kotlin и Jetpack Compose |
| [windows](windows/) | WPF-клиент, Setup.exe и тесты |
| [backend](backend/) | FastAPI, PostgreSQL, Redis, WebSocket, Firebase и интеграция TURN |
| [download-page](download-page/) | Страница загрузки, правовые страницы и публикация файлов |
| [ops](ops/) | Конфигурация Nginx и systemd, развёртывание и резервное копирование |
| [tools](tools/) · [docs](docs/) | Сценарии сборки, проверки и документация |

## Локальная сборка и тесты

**Android.** Установи JDK 21 и Android SDK с платформой `android-36.1`. Используй Gradle Wrapper из репозитория. Для установки debug-сборки на подключённый телефон есть `tools/build-install.ps1`.

```powershell
Set-Location android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Подписанный APK собирает `tools/build-android-release.ps1` из защищённого профиля владельца. См. [подпись Android](docs/release-signing.md).

**Windows.** Установи .NET 10 SDK. Команды ниже запускаются из корня репозитория.

```powershell
dotnet build windows/Salom.Desktop/Salom.Desktop.csproj
dotnet run --project windows/Salom.Policy.Tests/Salom.Policy.Tests.csproj
dotnet run --project windows/Salom.Photo.Tests/Salom.Photo.Tests.csproj
node --test windows/Salom.Policy.Tests/call-web.test.cjs
```

Для Setup используй [windows/build-installer.ps1](windows/build-installer.ps1) и локальную конфигурацию Google OAuth. См. [настройку Windows](windows/README.md).

**Backend.** Создай виртуальное окружение Python, установи зависимости из `backend/requirements.lock`, затем из каталога `backend` запусти `python -m unittest discover -p 'test_*.py'`. Тесты используют изолированные данные. Скрипты `qa_*_live.py` предназначены для отдельно согласованной проверки рабочего API. См. [backend](backend/README.md) и [развёртывание](docs/new-vps-production-runbook.md).

## Восстановление проекта

```console
git clone https://github.com/mukimovmuhammad/Salom-Messenger.git
cd Salom-Messenger
```

Git хранит исходники, тесты, ресурсы, миграции и сценарии сборки. Для полного восстановления отдельно нужны резервные копии PostgreSQL и вложений, настройки сервера и доступ к ключу подписи Android. Храни рабочие токены, сервисные ключи, ключи подписи и пользовательские данные в защищённом хранилище владельца. См. [резервное копирование и восстановление](docs/backup-and-restore.md).

Каждый публичный релиз требует явного согласия владельца. Правило зафиксировано в [AGENTS.md](AGENTS.md).
