import hashlib
import time
from unittest import TestCase
from unittest.mock import patch
from uuid import uuid4
from pathlib import Path
from tempfile import TemporaryDirectory
from fastapi.testclient import TestClient

import app
import group_calls
import media


class GroupCallTests(TestCase):
    def setUp(self):
        self._folder = TemporaryDirectory()
        self._patcher = [
            patch.object(app, "DB", Path(self._folder.name) / "calls.db"),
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
        gid = self.client.post("/groups", headers=self.h[0], json={"title": "Звонок", "description": ""}).json()["id"]
        for index in (1, 2):
            self.client.post(f"/groups/{gid}/members", headers=self.h[0], json={"profile_id": self.profiles[index][0]})
        self.gid = gid

    def tearDown(self):
        self.client.close()
        for p in reversed(self._patcher):
            p.stop()
        self._folder.cleanup()

    def test_start_join_signal_leave(self):
        self.assertIsNone(self.client.get(f"/groups/{self.gid}/call", headers=self.h[1]).json()["call"])
        started = self.client.post(f"/groups/{self.gid}/call", headers=self.h[0])
        self.assertEqual(started.status_code, 200, started.text)
        call_id = started.json()["id"]
        joined = self.client.post(f"/groups/{self.gid}/call", headers=self.h[1]).json()
        self.assertEqual(joined["id"], call_id, "второй входит в тот же звонок")
        self.assertEqual([p["id"] for p in joined["participants"]], [self.profiles[0][0], self.profiles[1][0]])

        # сигнал только участнику звонка; не участник звонка (но участник группы) не может слать
        ok = self.client.post(f"/group-calls/{call_id}/signal", headers=self.h[1],
                              json={"to": self.profiles[0][0], "kind": "offer", "payload": {"sdp": "x"}})
        self.assertEqual(ok.status_code, 200, ok.text)
        absent = self.client.post(f"/group-calls/{call_id}/signal", headers=self.h[1],
                                  json={"to": self.profiles[2][0], "kind": "offer", "payload": {"sdp": "x"}})
        self.assertEqual(absent.status_code, 404)
        outsider = self.client.post(f"/group-calls/{call_id}/signal", headers=self.h[2],
                                    json={"to": self.profiles[0][0], "kind": "offer", "payload": {"sdp": "x"}})
        self.assertEqual(outsider.status_code, 409)

        beat = self.client.post(f"/group-calls/{call_id}/heartbeat", headers=self.h[1], json={"muted": True}).json()
        self.assertTrue([p for p in beat["participants"] if p["id"] == self.profiles[1][0]][0]["muted"])

        self.client.post(f"/group-calls/{call_id}/leave", headers=self.h[0])
        status = self.client.get(f"/groups/{self.gid}/call", headers=self.h[2]).json()["call"]
        self.assertEqual([p["id"] for p in status["participants"]], [self.profiles[1][0]])
        left = self.client.post(f"/group-calls/{call_id}/leave", headers=self.h[1]).json()
        self.assertEqual(left["participants"], 0)
        self.assertIsNone(self.client.get(f"/groups/{self.gid}/call", headers=self.h[2]).json()["call"])
        # после завершения новый вход начинает новый звонок
        again = self.client.post(f"/groups/{self.gid}/call", headers=self.h[2]).json()
        self.assertNotEqual(again["id"], call_id)

    def test_non_member_and_stale_participants(self):
        self.assertEqual(self.client.post(f"/groups/{self.gid}/call", headers=self.h[3]).status_code, 403)
        self.assertEqual(self.client.get(f"/groups/{self.gid}/call", headers=self.h[3]).status_code, 403)
        call_id = self.client.post(f"/groups/{self.gid}/call", headers=self.h[0]).json()["id"]
        self.client.post(f"/groups/{self.gid}/call", headers=self.h[1])
        with app.connect() as db:
            db.execute("UPDATE group_call_members SET seen=? WHERE profile_id=?",
                       (time.time() - group_calls.STALE_SECONDS - 5, self.profiles[0][0]))
        beat = self.client.post(f"/group-calls/{call_id}/heartbeat", headers=self.h[1], json={}).json()
        self.assertEqual([p["id"] for p in beat["participants"]], [self.profiles[1][0]], "пропавший участник убран")

    def test_participant_limit(self):
        call_id = self.client.post(f"/groups/{self.gid}/call", headers=self.h[0]).json()["id"]
        with app.connect() as db:
            for index in range(group_calls.MAX_PARTICIPANTS - 1):
                fake = str(uuid4())
                db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                           (fake, uuid4().hex, "QA", time.time(), time.time()))
                db.execute("INSERT INTO group_call_members(call_id,profile_id,joined,seen) VALUES(?,?,?,?)",
                           (call_id, fake, time.time(), time.time()))
        full = self.client.post(f"/groups/{self.gid}/call", headers=self.h[1])
        self.assertEqual(full.status_code, 409)
