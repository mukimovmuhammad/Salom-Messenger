import hashlib
import time
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import patch
from urllib.parse import quote
from uuid import uuid4

from fastapi.testclient import TestClient

import app
import media
import shorts

MP4 = b"\x00\x00\x00\x18ftypisom" + b"\x00" * 64
JPEG = b"\xff\xd8\xff\xe0" + b"\x00" * 32 + b"\xff\xd9"


class ShortsTests(TestCase):
    def setUp(self):
        self._folder = TemporaryDirectory()
        self._patcher = [patch.object(app, "DB", Path(self._folder.name) / "shorts.db"),
                         patch.object(media, "ROOT", Path(self._folder.name) / "media"), patch("app.PushDispatcher")]
        for item in self._patcher:
            item.start()
        app.initialize()
        self.profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(3)]
        with app.connect() as db:
            for profile, token in self.profiles:
                db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                           (profile, hashlib.sha256(token.encode()).hexdigest(), "QA", time.time(), time.time()))
        self.client = TestClient(app.app)
        self.h = [{"Authorization": f"Bearer {token}"} for _, token in self.profiles]

    def tearDown(self):
        self.client.close()
        for item in reversed(self._patcher):
            item.stop()
        self._folder.cleanup()

    def channel(self, who, title):
        return self.client.post("/channels", headers=self.h[who], json={"title": title}).json()["id"]

    def upload(self, who, channel, description="", short_id=None, body=MP4):
        short_id = short_id or str(uuid4())
        return self.client.post(f"/channels/{channel}/shorts?short_id={short_id}&duration_ms=15000&width=720&height=1280",
                                headers={**self.h[who], "X-Salom-Description": quote(description)}, content=body)

    def test_upload_only_by_owner_and_mp4(self):
        channel = self.channel(0, "Видео")
        self.assertEqual(self.upload(1, channel).status_code, 403, "чужой канал")
        self.assertEqual(self.upload(0, channel, body=JPEG).status_code, 415)
        self.assertEqual(self.upload(0, channel, "x" * 2001).status_code, 422)
        made = self.upload(0, channel, "Горы #Travel и #кофе #travel")
        self.assertEqual(made.status_code, 201, made.text)
        item = self.client.get(f"/shorts/{made.json()['id']}", headers=self.h[1]).json()
        self.assertEqual(item["tags"], ["travel", "кофе"])
        self.assertEqual(item["channel"]["title"], "Видео")
        self.assertEqual(self.client.get(f"/shorts/{item['id']}/file", headers=self.h[1]).content, MP4)
        self.assertEqual(len(self.client.get("/shorts/tags/%23Travel", headers=self.h[2]).json()["shorts"]), 1)
        self.assertEqual(len(self.client.get(f"/channels/{channel}/shorts", headers=self.h[2]).json()["shorts"]), 1)

    def test_feed_order_subscriptions_popular_new_viewed(self):
        mine, other = self.channel(0, "Подписка"), self.channel(1, "Другой")
        subscribed = self.upload(0, mine).json()["id"]
        time.sleep(0.01)
        popular = self.upload(1, other).json()["id"]
        time.sleep(0.01)
        fresh = self.upload(1, other).json()["id"]
        time.sleep(0.01)
        seen = self.upload(1, other).json()["id"]
        self.assertEqual(self.client.put(f"/channels/{mine}/subscription?enabled=true", headers=self.h[2]).status_code, 200)
        self.client.put(f"/shorts/{popular}/like", headers=self.h[0], json={"liked": True})
        self.client.post(f"/shorts/{seen}/view", headers=self.h[2])
        order = [item["id"] for item in self.client.get("/shorts/feed", headers=self.h[2]).json()["shorts"]]
        self.assertEqual(order, [subscribed, popular, fresh, seen])

    def test_like_view_comment_delete(self):
        channel = self.channel(0, "Канал")
        short = self.upload(0, channel).json()["id"]
        self.assertEqual(self.client.put(f"/shorts/{short}/like", headers=self.h[1], json={"liked": True}).json()["likes"], 1)
        self.assertEqual(self.client.put(f"/shorts/{short}/like", headers=self.h[1], json={"liked": True}).json()["likes"], 1)
        for _ in range(2):
            views = self.client.post(f"/shorts/{short}/view", headers=self.h[1]).json()["views"]
        self.assertEqual(views, 1, "просмотр считается один раз")
        made = self.client.post(f"/shorts/{short}/comments", headers=self.h[1], json={"body": "Класс"})
        self.assertEqual(made.status_code, 201)
        comment = made.json()["id"]
        self.assertEqual(self.client.put(f"/short-comments/{comment}", headers=self.h[2], json={"body": "x"}).status_code, 403)
        listed = self.client.get(f"/shorts/{short}/comments", headers=self.h[1]).json()["comments"]
        self.assertTrue(listed[0]["mine"])
        # автор видео может удалить чужой комментарий
        self.assertEqual(self.client.delete(f"/short-comments/{comment}", headers=self.h[0]).status_code, 200)
        item = self.client.get(f"/shorts/{short}", headers=self.h[1]).json()
        self.assertEqual((item["likes"], item["views"], item["comments"], item["liked"]), (1, 1, 0, True))
        self.assertEqual(self.client.put(f"/shorts/{short}/poster", headers=self.h[1], content=JPEG).status_code, 403)
        self.assertEqual(self.client.put(f"/shorts/{short}/poster", headers=self.h[0], content=JPEG).status_code, 200)
        self.assertEqual(self.client.get(f"/shorts/{short}/poster", headers=self.h[2]).content, JPEG)
        self.assertEqual(self.client.delete(f"/shorts/{short}", headers=self.h[1]).status_code, 403)
        self.assertEqual(self.client.delete(f"/shorts/{short}", headers=self.h[0]).status_code, 200)
        self.assertEqual(self.client.get(f"/shorts/{short}", headers=self.h[1]).status_code, 404)
        self.assertFalse((shorts.folder() / short).exists())

    def test_search_by_tag_description_and_channel(self):
        mountains = self.channel(0, "Горные тропы")
        cooking = self.channel(1, "Кухня")
        tagged = self.upload(0, mountains, "Рассвет #Горы").json()["id"]
        worded = self.upload(1, cooking, "Плов на огне, горы вдали").json()["id"]
        self.upload(1, cooking, "Лагман")
        found = lambda q: [item["id"] for item in self.client.get("/shorts/search", params={"q": q}, headers=self.h[2]).json()["shorts"]]
        self.assertEqual(found("#горы")[0], tagged)
        self.assertEqual(set(found("горы")), {tagged, worded})
        self.assertEqual(found("тропы"), [tagged])
        self.assertEqual(found("100%"), [])
        self.assertEqual(self.client.get("/shorts/search", params={"q": " "}, headers=self.h[2]).json()["shorts"], [])
