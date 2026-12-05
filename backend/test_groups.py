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


class GroupTests(TestCase):
    def setUp(self):
        self._folder = TemporaryDirectory()
        self._patcher = [
            patch.object(app, "DB", Path(self._folder.name) / "groups.db"),
            patch.object(media, "ROOT", Path(self._folder.name) / "media"),
            patch("app.PushDispatcher"),
        ]
        for p in self._patcher:
            p.start()
        app.initialize()
        self.profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(4)]
        with app.connect() as db:
            for profile, token in self.profiles:
                db.execute("INSERT INTO profiles(id,token_hash,name,username,username_key,created,updated) VALUES(?,?,?,?,?,?,?)",
                           (profile, hashlib.sha256(token.encode()).hexdigest(), "QA", "u" + profile[:8], ("u" + profile[:8]).lower(), time.time(), time.time()))
        self.client = TestClient(app.app)
        self.h = [{"Authorization": f"Bearer {token}"} for _, token in self.profiles]

    def tearDown(self):
        self.client.close()
        for p in reversed(self._patcher):
            p.stop()
        self._folder.cleanup()

    def test_full_group_lifecycle(self):
        # create
        r = self.client.post("/groups", headers=self.h[0], json={"title": "Семья", "description": "Близкие"})
        self.assertEqual(r.status_code, 201, r.text)
        gid = r.json()["id"]
        self.assertEqual(r.json()["my_role"], "owner")
        self.assertEqual(r.json()["members"], 1)

        # add by profile_id
        r = self.client.post(f"/groups/{gid}/members", headers=self.h[0], json={"profile_id": self.profiles[1][0]})
        self.assertEqual(r.status_code, 201, r.text)
        self.assertEqual(r.json()["members"], 2)

        # add by username
        r = self.client.post(f"/groups/{gid}/members", headers=self.h[0], json={"username": "u" + self.profiles[2][0][:8]})
        self.assertEqual(r.status_code, 201, r.text)

        # member cannot add
        r = self.client.post(f"/groups/{gid}/members", headers=self.h[1], json={"profile_id": self.profiles[3][0]})
        self.assertEqual(r.status_code, 403, r.text)

        # outsider cannot view
        r = self.client.get(f"/groups/{gid}", headers=self.h[3])
        self.assertEqual(r.status_code, 403, r.text)

        # promote member1 to admin by owner
        r = self.client.put(f"/groups/{gid}/members/{self.profiles[1][0]}/role", headers=self.h[0], json={"role": "admin"})
        self.assertEqual(r.status_code, 200, r.text)

        # admin can add now
        r = self.client.post(f"/groups/{gid}/members", headers=self.h[1], json={"profile_id": self.profiles[3][0]})
        self.assertEqual(r.status_code, 201, r.text)

        # message by member
        r = self.client.post(f"/groups/{gid}/messages", headers=self.h[2], json={"text": "Привет всем", "client_id": str(uuid4())})
        self.assertEqual(r.status_code, 201, r.text)
        mid = r.json()["id"]
        self.assertEqual(r.json()["sender_name"], "QA")

        # reply
        r = self.client.post(f"/groups/{gid}/messages", headers=self.h[1], json={"text": "Согласен", "client_id": str(uuid4()), "reply_to_id": mid})
        self.assertEqual(r.status_code, 201, r.text)

        # reaction by member
        r = self.client.put(f"/groups/{gid}/messages/{mid}/reaction", headers=self.h[3], json={"emoji": "🔥"})
        self.assertEqual(r.status_code, 200, r.text)
        self.assertEqual(r.json()["reactions"], 1)

        # edit by author
        r = self.client.put(f"/groups/{gid}/messages/{mid}", headers=self.h[2], json={"text": "Привет всем!"})
        self.assertEqual(r.status_code, 200, r.text)
        self.assertIsNotNone(r.json()["edited_at"])

        # other member cannot edit
        r = self.client.put(f"/groups/{gid}/messages/{mid}", headers=self.h[1], json={"text": "Взлом"})
        self.assertEqual(r.status_code, 403, r.text)

        # delete everyone by admin
        r = self.client.delete(f"/groups/{gid}/messages/{mid}?scope=everyone", headers=self.h[1])
        self.assertEqual(r.status_code, 200, r.text)

        # pin by admin
        r = self.client.put(f"/groups/{gid}/pin", headers=self.h[1], json={"message_id": mid + 1})
        self.assertEqual(r.status_code, 200, r.text)

        # member cannot unpin
        r = self.client.delete(f"/groups/{gid}/pin", headers=self.h[2])
        self.assertEqual(r.status_code, 403, r.text)

        # admin can unpin
        r = self.client.delete(f"/groups/{gid}/pin", headers=self.h[1])
        self.assertEqual(r.status_code, 200, r.text)

        # mark read
        r = self.client.put(f"/groups/{gid}/read", headers=self.h[3], json={"message_id": mid + 2})
        self.assertEqual(r.status_code, 200, r.text)

        # transfer ownership to member3
        r = self.client.put(f"/groups/{gid}/owner", headers=self.h[0], json={"profile_id": self.profiles[3][0]})
        self.assertEqual(r.status_code, 200, r.text)

        # old owner is now admin, new owner can demote
        r = self.client.put(f"/groups/{gid}/members/{self.profiles[1][0]}/role", headers=self.h[3], json={"role": "member"})
        self.assertEqual(r.status_code, 200, r.text)

        # leave group by member2
        r = self.client.delete(f"/groups/{gid}/members/{self.profiles[2][0]}", headers=self.h[2])
        self.assertEqual(r.status_code, 200, r.text)
        r = self.client.get(f"/groups/{gid}", headers=self.h[2])
        self.assertEqual(r.status_code, 403, r.text)

        # my groups list
        r = self.client.get("/groups", headers=self.h[3])
        self.assertEqual(r.status_code, 200, r.text)
        self.assertEqual(len(r.json()["groups"]), 1)

    def test_group_realtime_event_delivered(self):
        from pathlib import Path as P
        from tempfile import TemporaryDirectory as TD
        with TD() as folder, patch.object(app, "DB", P(folder) / "rt.db"), \
                patch.object(media, "ROOT", P(folder) / "media"), patch("app.PushDispatcher"), TestClient(app.app) as client:
            profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(2)]
            with app.connect() as db:
                for profile, token in profiles:
                    db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                               (profile, hashlib.sha256(token.encode()).hexdigest(), "QA", time.time(), time.time()))
            h = [{"Authorization": f"Bearer {token}"} for _, token in profiles]
            r = client.post("/groups", headers=h[0], json={"title": "Realtime", "description": ""})
            gid = r.json()["id"]
            client.post(f"/groups/{gid}/members", headers=h[0], json={"profile_id": profiles[1][0]})

            with client.websocket_connect("/ws", headers={"authorization": "Bearer " + profiles[1][1]}) as ws:
                ws.receive_json()  # ready
                ws.send_json({"type": "subscribe", "peer_id": "*"})
                ws.receive_json()  # subscribed

                r = client.post(f"/groups/{gid}/messages", headers=h[0],
                                json={"text": "realtime", "client_id": str(uuid4())})
                self.assertEqual(r.status_code, 201, r.text)

                event = ws.receive_json()
                self.assertEqual(event.get("type"), "group_event")
                self.assertEqual(event.get("group_id"), gid)
                self.assertEqual(event.get("kind"), "message")

    def test_group_media_upload_download(self):
        r = self.client.post("/groups", headers=self.h[0], json={"title": "Медиа", "description": ""})
        gid = r.json()["id"]
        self.client.post(f"/groups/{gid}/members", headers=self.h[0], json={"profile_id": self.profiles[1][0]})
        # send a caption message, then attach media
        m = self.client.post(f"/groups/{gid}/messages", headers=self.h[0], json={"text": "Фото", "client_id": str(uuid4())})
        self.assertEqual(m.status_code, 201, m.text)
        mid = m.json()["id"]
        png = b"\x89PNG\r\n\x1a\n" + b"fixture"
        r = self.client.post(f"/groups/{gid}/messages/{mid}/media?name=photo.png", headers=self.h[0], content=png)
        self.assertEqual(r.status_code, 201, r.text)
        # member can download
        r = self.client.get(f"/group-messages/{mid}/file", headers=self.h[1])
        self.assertEqual(r.status_code, 200, r.text)
        self.assertEqual(r.content, png)
        # outsider cannot
        r = self.client.get(f"/group-messages/{mid}/file", headers=self.h[3])
        self.assertEqual(r.status_code, 404, r.text)
