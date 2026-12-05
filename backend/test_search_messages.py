import hashlib
import time
from unittest import TestCase
from unittest.mock import patch
from uuid import uuid4
from pathlib import Path
from tempfile import TemporaryDirectory
from fastapi.testclient import TestClient

import app
import media


class SearchMessagesTests(TestCase):
    def _client(self, folder):
        return TestClient(app.app)

    def test_search_messages_only_own_pairs(self):
        with TemporaryDirectory() as folder, patch.object(app, "DB", Path(folder) / "search.db"), \
                patch.object(media, "ROOT", Path(folder) / "media"), patch("app.PushDispatcher"), TestClient(app.app) as client:
            profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(3)]
            with app.connect() as db:
                for profile, token in profiles:
                    db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                               (profile, hashlib.sha256(token.encode()).hexdigest(), "QA", time.time(), time.time()))
            a, b, c = [{"Authorization": f"Bearer {token}"} for _, token in profiles]
            # two messages between A and B
            for text in ("Привет Салом", "Секретное слово для B"):
                r = client.post("/messages", headers=a, json={"recipient_id": profiles[1][0], "client_id": str(uuid4()), "text": text})
                self.assertEqual(r.status_code, 200, r.text)
            # A also writes something to C
            r = client.post("/messages", headers=a, json={"recipient_id": profiles[2][0], "client_id": str(uuid4()), "text": "Другое слово"})
            self.assertEqual(r.status_code, 200, r.text)

            # B can search own pair
            with app.connect() as db:
                count = db.execute("SELECT count(*) AS n FROM messages WHERE text LIKE '%Секретное%'").fetchone()["n"]
                allcount = db.execute("SELECT count(*) AS n FROM messages").fetchone()["n"]
            found = client.get("/search/messages?q=секрет", headers=b).json()["messages"]
            self.assertEqual((allcount, count), (3, 1), "messages should exist")
            self.assertEqual(len(found), 1)
            self.assertEqual(found[0]["text"], "Секретное слово для B")
            # C must not see B's messages
            not_found = client.get("/search/messages?q=секрет", headers=c).json()["messages"]
            self.assertEqual(not_found, [])
            # wildcard style search
            any_hit = client.get("/search/messages?q=слово", headers=b).json()["messages"]
            self.assertTrue(any_hit)
            # escape LIKE wildcards
            safe = client.get("/search/messages?q=%25", headers=b).json()["messages"]
            self.assertEqual(safe, [])

    def test_channel_upload_body_limit_allows_large_files(self):
        with TemporaryDirectory() as folder, patch.object(app, "DB", Path(folder) / "chan.db"), \
                patch.object(media, "ROOT", Path(folder) / "media"), patch("app.PushDispatcher"), TestClient(app.app) as client:
            owner = (str(uuid4()), uuid4().hex + uuid4().hex)
            with app.connect() as db:
                db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                           (owner[0], hashlib.sha256(owner[1].encode()).hexdigest(), "Owner", time.time(), time.time()))
            auth = {"Authorization": f"Bearer {owner[1]}"}
            made = client.post("/channels", headers=auth, json={"title": "Канал", "category": "news"})
            self.assertEqual(made.status_code, 201, made.text)
            channel = "/channels/" + made.json()["id"]
            post = str(uuid4())
            # 200KB payload — under MAX_FILE (25MB) but far above the generic 64KB body middleware limit
            payload = b"0" * 200_000
            r = client.post(channel + "/media-posts/" + post + "?name=big.bin",
                            headers=auth, content=payload)
            self.assertEqual(r.status_code, 201, r.text)
