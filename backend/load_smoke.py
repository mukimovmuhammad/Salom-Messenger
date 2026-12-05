"""Isolated local load smoke: creates users, groups, messages and reactions through the public API.

Supports SQLite (default) or PostgreSQL when SALOM_PG_TEST_DSN points to a disposable test DB.
Run from the backend directory:
    .venv/Scripts/python.exe load_smoke.py
"""
import hashlib
import os
import time
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
from uuid import uuid4
from fastapi.testclient import TestClient

import app
import media


def main():
    users = 30
    messages = 240
    groups = 20
    reactions = 80

    dsn = os.environ.get("SALOM_PG_TEST_DSN", "").strip()
    with TemporaryDirectory() as folder:
        if dsn:
            db_patch = patch.object(app, "PG_DSN", dsn)
        else:
            db_patch = patch.object(app, "DB", Path(folder) / "load.db")
        with db_patch:
            if dsn:
                from migrate_sqlite_to_postgres import DDL as PG_DDL
                with app.connect() as db:
                    db.execute("DROP SCHEMA IF EXISTS public CASCADE")
                    db.execute("CREATE SCHEMA public")
                    db.executescript(PG_DDL)
            with patch.object(media, "ROOT", Path(folder) / "media"), patch("app.PushDispatcher"), TestClient(app.app) as client:
                profiles = []
                for i in range(users):
                    token = uuid4().hex + uuid4().hex
                    pid = str(uuid4())
                    with app.connect() as db:
                        db.execute("INSERT INTO profiles(id,token_hash,name,username,username_key,created,updated) VALUES(?,?,?,?,?,?,?)",
                                   (pid, hashlib.sha256(token.encode()).hexdigest(), f"U{i}", f"u{i}", f"u{i}", time.time(), time.time()))
                    profiles.append((pid, {"Authorization": f"Bearer {token}"}))

                t0 = time.perf_counter()

                # private messages
                sent = 0
                for i in range(users):
                    peer = profiles[(i + 1) % users][0]
                    for _ in range(messages // users):
                        r = client.post("/messages", headers=profiles[i][1],
                                        json={"recipient_id": peer, "client_id": str(uuid4()), "text": f"нагрузка {i}"})
                        if r.status_code == 200:
                            sent += 1

                # groups + reactions + chat
                gids = []
                for i in range(groups):
                    r = client.post("/groups", headers=profiles[i % users][1], json={"title": f"Группа {i}"})
                    if r.status_code == 201:
                        gids.append((r.json()["id"], profiles[i % users][1]))
                group_msgs = 0
                for gid, auth in gids:
                    for _ in range(3):
                        r = client.post(f"/groups/{gid}/messages", headers=auth,
                                        json={"text": "сообщение группы", "client_id": str(uuid4())})
                        if r.status_code == 201:
                            group_msgs += 1
                            mid = r.json()["id"]
                            if reactions > 0:
                                client.put(f"/groups/{gid}/messages/{mid}/reaction", headers=auth, json={"emoji": "🔥"})
                                reactions -= 1
                elapsed = time.perf_counter() - t0
                print(f"mode={'postgres' if dsn else 'sqlite'} messages_sent={sent} groups={len(gids)} group_messages={group_msgs} elapsed_s={elapsed:.2f}")
                print(f"throughput_ops_s={(sent + len(gids) + group_msgs) / elapsed:.1f}")


if __name__ == "__main__":
    main()
