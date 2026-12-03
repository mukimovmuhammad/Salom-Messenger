# SALOM legacy source backup — 2026-12-03

This is a source-code snapshot only, not a production database or a deployment.

- `server-source/`: source folder `/root/Salom-Messenger` (no Git metadata on the server).
- `active-backend/`: source currently deployed in `/opt/salom-api/current/backend`, preserved separately because it differs from the source folder.
- `active-site/`: current download site from `/var/www/salom-site`.

The original GitHub repository is `Salom-Messenger`; its `main` was at `bffcc2ed169c447003a743700240fb1f5bc04b52` and `release/0.17.0` at `78963f405f2c3a305f559832d5c0756a0fa4d52a` when checked. Their existing history stays in that repository and is not duplicated here.

Excluded: credentials/configuration with keys, environment files, caches, compiled releases, databases, stored messages and user uploads, screenshots, and obsolete local copies. Support contact details on the download site have been replaced by placeholders. Restore required secrets separately from a secure store; never commit them.

All 198 copied source files matched SHA-256 checksums taken from the server before contact redaction. No files on the server were changed.
