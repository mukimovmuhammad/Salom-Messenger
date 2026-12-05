# SALOM Messenger

Салом — мессенджер для Android и Windows. Вход через Google или код на email, поиск по @username, личные чаты, группы и каналы. Поддерживает реакции, голосовые сообщения, видеокружки, фотоальбомы, документы и аудио- и видеозвонки.

**Текущая версия — 0.18.5** (Android `versionCode 50`). Доступна на [сайте SALOM](https://mukimov.site/#install) и через [встроенное обновление](https://mukimov.site/salom/version.json).

| Платформа | Файлы | Требования |
| --- | --- | --- |
| Android | [Universal](https://mukimov.site/salom/salom-0.18.5.apk), [ARM32](https://mukimov.site/salom/salom-0.18.5-armeabi-v7a.apk), [ARM64](https://mukimov.site/salom/salom-0.18.5-arm64-v8a.apk) | Android 7.0 и новее |
| Windows | [Setup.exe](https://mukimov.site/salom/SALOM-0.18.5-Release-Setup.exe) | Windows 11 x64, WebView2 для звонков |

[Размеры и SHA-256 опубликованных файлов](https://mukimov.site/salom/site-release-0.18.5.json). Android APK подписаны действующим ключом релиза. У Windows-установщика нет подписи Authenticode.

## Что вошло в 0.18.5

- Группы на Windows и фоновая доставка уведомлений о сообщениях и звонках после закрытия окна.
- Видеокружки в чате Windows, крупнее предпросмотр записи на Android и просмотр без рамки. Карточки медиа показывают ход скачивания.
- Время последнего сообщения в списке чатов на обеих платформах. Android проверяет новые версии в фоне.
- Векторные иконки категорий каналов, короткие анимации реакций и компактное меню сообщений на Android.

Загрузка через Windows-клиент и установка 0.18.5 поверх 0.18.4 проверены. Подпись APK совпадает с 0.18.3. Установку с 0.18.3 и доставку фонового уведомления о релизе на телефоне ещё предстоит проверить.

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
