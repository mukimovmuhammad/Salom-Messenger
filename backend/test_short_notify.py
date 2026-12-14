import hashlib
import time
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import MagicMock, patch
from uuid import uuid4

from fastapi.testclient import TestClient

import app
import media
import short_notify
from test_shorts import JPEG, MP4


class ShortNotifyTests(TestCase):
    def setUp(self):
        self._folder = TemporaryDirectory()
        self._patcher = [patch.object(app, "DB", Path(self._folder.name) / "notify.db"),
                         patch.object(media, "ROOT", Path(self._folder.name) / "media"), patch("app.PushDispatcher"),
                         patch.object(short_notify, "announce_later")]
        for item in self._patcher:
            item.start()
        app.initialize()
        self.profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(4)]
        with app.connect() as db:
            for index, (profile, token) in enumerate(self.profiles):
                username = ["author", "fan", "quiet", short_notify.MODERATOR][index]
                db.execute("""INSERT INTO profiles(id,token_hash,name,username,username_key,created,updated)
                    VALUES(?,?,?,?,?,?,?)""", (profile, hashlib.sha256(token.encode()).hexdigest(), "QA",
                                               username, username, time.time(), time.time()))
        app.app.state.push = MagicMock()
        self.client = TestClient(app.app)
        self.h = [{"Authorization": f"Bearer {token}"} for _, token in self.profiles]
        self.channel = self.client.post("/channels", headers=self.h[0], json={"title": "Горы"}).json()["id"]
        for who in (1, 2):
            self.client.put(f"/channels/{self.channel}/subscription?enabled=true", headers=self.h[who])
        self.client.put(f"/channels/{self.channel}/notify?enabled=false", headers=self.h[2])
        self.short = str(uuid4())
        made = self.client.post(f"/channels/{self.channel}/shorts?short_id={self.short}&duration_ms=15000",
                                headers={**self.h[0], "X-Salom-Description": "%D0%9F%D0%BE%D1%85%D0%BE%D0%B4"},
                                content=MP4)
        self.assertEqual(made.status_code, 201)

    def tearDown(self):
        self.client.close()
        for item in reversed(self._patcher):
            item.stop()
        self._folder.cleanup()

    def test_push_waits_for_poster_and_skips_muted_and_author(self):
        short_notify.announce_later.assert_called_once()
        self.client.put(f"/shorts/{self.short}/poster", headers=self.h[0], content=JPEG)
        push = MagicMock(configured=True)
        short_notify.announce(app.connect, push, self.short, wait=0)
        subs, title, body, channel, extra = push.notify_channels.call_args.args
        self.assertEqual(subs, [self.profiles[1][0]])
        self.assertEqual((title, body, channel), ("Горы", "Поход", self.channel))
        self.assertEqual((extra["short_id"], extra["image"], extra["username"]), (self.short, "1", "author"))
        self.assertEqual(push.notify_channels.call_args.kwargs, {"kind": "short"})

    def test_push_without_poster_after_timeout(self):
        push = MagicMock(configured=True)
        short_notify.announce(app.connect, push, self.short, wait=0)
        self.assertEqual(push.notify_channels.call_args.args[4]["image"], "0")

    def test_report_goes_to_moderator_chat_once(self):
        url = f"/shorts/{self.short}/report"
        self.assertEqual(self.client.post(url, headers=self.h[1], json={"reason": "bad"}).status_code, 422)
        self.assertEqual(self.client.post(url, headers=self.h[0], json={"reason": "spam"}).status_code, 400)
        for _ in range(2):
            self.assertEqual(self.client.post(url, headers=self.h[1], json={"reason": "spam"}).json(), {"reported": True})
        with app.connect() as db:
            rows = db.execute("SELECT sender_id,recipient_id,text FROM messages").fetchall()
        self.assertEqual(len(rows), 1)
        self.assertEqual((rows[0]["sender_id"], rows[0]["recipient_id"]), (self.profiles[1][0], self.profiles[3][0]))
        self.assertIn("Спам или реклама", rows[0]["text"])
        self.assertIn(f"https://mukimov.site/r/{self.short}", rows[0]["text"])
        self.assertEqual(self.client.delete(f"/shorts/{self.short}", headers=self.h[0]).status_code, 200)
        self.assertEqual(self.client.post(url, headers=self.h[2], json={"reason": "spam"}).status_code, 404)
