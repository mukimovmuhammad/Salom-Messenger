# SALOM Desktop client

The WPF client targets Windows x64 with .NET 10. It supports Google or email-code sign-in, people search, direct chats, groups and channels, and local SQLite history. Sessions are protected with per-user Windows DPAPI. The client uses authenticated WebSocket events and catches up after reconnecting. The notification process handles incoming messages and calls while the main window is closed. Calls use WebRTC in WebView2.

## Configuration

Set these values in the Windows user's environment before starting the client:

- `SALOM_API_BASE_URL` — HTTPS base ending in `/salom/api/`; defaults to `https://mukimov.site/salom/api/`.
- `SALOM_GOOGLE_CLIENT_ID` — Google OAuth desktop client ID.
- `SALOM_GOOGLE_CLIENT_SECRET` — OAuth desktop client secret used only for the authorization-code exchange. Desktop OAuth clients are public clients; this value is not a server secret and must not be treated as one.
- `SALOM_FIREBASE_WEB_API_KEY` — Firebase Identity Toolkit API key for the same Firebase project.

The desktop OAuth client must belong to the Firebase project and Google provider configuration used by SALOM. The Android `google-services.json` does not contain the desktop OAuth client settings. A real account sign-in still needs owner-side Google/Firebase setup and live-backend verification. The desktop WebSocket path is derived from `SALOM_API_BASE_URL` and expects the reverse proxy to expose the `/ws` endpoint under that base.

## Build

```powershell
dotnet restore windows/Salom.Desktop/Salom.Desktop.csproj
dotnet publish windows/Salom.Desktop/Salom.Desktop.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true
```

The installer build script is `windows/build-installer.ps1`. It creates an unsigned, self-contained, per-user installer under `outputs/`. It installs into LocalAppData and adds Start menu and desktop shortcuts. For Google sign-in, the script reads `%LOCALAPPDATA%\SALOM\salom.oauth.json` by default; you can instead supply `-OAuthConfigPath` with the owner's local client configuration or `-GoogleOAuthJsonPath` with the Google Desktop OAuth JSON. Keep both files outside Git.

Photos, voice messages and video notes can be opened or played from the chat. The built-in updater verifies the installer SHA-256 before starting it. See [the project README](../README.md) for current download links and validation status.
