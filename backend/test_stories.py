import hashlib
import time
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import patch
from uuid import uuid4

from fastapi.testclient import TestClient

import app
import media
import stories

JPEG = b"\xff\xd8\xff\xe0" + b"\x00" * 64
MP4 = b"\x00\x00\x00\x18ftypisom" + b"\x00" * 64


class StoryTests(TestCase):
    def setUp(self):
        self.folder = TemporaryDirectory()
        root = Path(self.folder.name)
        self.patches = [patch.object(app, "DB", root / "stories.db"), patch.object(media, "ROOT", root / "media"),
                        patch("app.PushDispatcher")]
        for item in self.patches:
            item.start()
        self.client = TestClient(app.app).__enter__()
        self.ids, self.headers = [], []
        for name in ("Автор", "Друг", "Чужой"):
            profile, token = str(uuid4()), uuid4().hex + uuid4().hex
            with app.connect() as db:
                db.execute("INSERT INTO profiles(id,token_hash,name,username,created,updated) VALUES(?,?,?,?,?,?)",
                           (profile, hashlib.sha256(token.encode()).hexdigest(), name, "u" + profile[:8],
                            time.time(), time.time()))
            self.ids.append(profile)
            self.headers.append({"Authorization": f"Bearer {token}"})
        with app.connect() as db:  # автор и друг переписывались
            db.execute("INSERT INTO messages(sender_id,recipient_id,client_id,text,created) VALUES(?,?,?,?,?)",
                       (self.ids[1], self.ids[0], str(uuid4()), "Салом", time.time()))

    def tearDown(self):
        self.client.__exit__(None, None, None)
        for item in reversed(self.patches):
            item.stop()
        self.folder.cleanup()

    def post(self, kind, body, duration=0, who=0, story=None):
        return self.client.post(f"/stories?story_id={story or uuid4()}&kind={kind}&duration_ms={duration}",
                                headers=self.headers[who], content=body)

    def test_upload_feed_views_likes_and_viewers(self):
        author, friend, stranger = self.headers
        photo = self.post("photo", JPEG)
        self.assertEqual(photo.status_code, 201, photo.text)
        video = self.post("video", MP4, duration=45_000)
        self.assertEqual(video.status_code, 201, video.text)
        photo_id, video_id = photo.json()["id"], video.json()["id"]

        # Неверные загрузки.
        self.assertEqual(self.post("video", MP4, duration=120_001).status_code, 422)
        self.assertEqual(self.post("video", MP4, duration=0).status_code, 400)
        self.assertEqual(self.post("photo", MP4).status_code, 415)
        self.assertEqual(self.post("photo", b"").status_code, 400)
        self.assertEqual(self.client.get("/stories").status_code, 401)

        # Лента: у друга есть история автора, у чужого — нет, но по профилю видно всем.
        people = self.client.get("/stories", headers=friend).json()["people"]
        self.assertEqual([p["owner"]["id"] for p in people], [self.ids[0]])
        items = people[0]["stories"]
        self.assertEqual([(i["kind"], i["duration_ms"]) for i in items], [("photo", 3000), ("video", 45000)])
        self.assertNotIn("views", items[0])
        self.assertEqual(self.client.get("/stories", headers=stranger).json()["people"], [])
        public = self.client.get(f"/profiles/{self.ids[0]}/stories", headers=stranger).json()
        self.assertEqual(len(public["stories"]), 2)
        self.assertEqual(self.client.get(f"/stories/{photo_id}", headers=stranger).json()["owner"]["name"], "Автор")
        file = self.client.get(f"/stories/{photo_id}/file", headers=stranger)
        self.assertEqual((file.status_code, file.headers["content-type"], file.content), (200, "image/jpeg", JPEG))

        # Просмотры и лайки.
        for _ in range(2):
            self.assertEqual(self.client.post(f"/stories/{photo_id}/view", headers=friend).status_code, 200)
        self.client.post(f"/stories/{photo_id}/view", headers=stranger)
        self.client.post(f"/stories/{photo_id}/view", headers=author)  # свой просмотр не считается
        self.assertEqual(self.client.put(f"/stories/{photo_id}/like", headers=friend, json={"liked": True}).status_code, 200)
        self.assertEqual(self.client.put(f"/stories/{photo_id}/like", headers=author, json={"liked": True}).status_code, 400)
        mine = self.client.get("/stories", headers=friend).json()["people"][0]
        self.assertEqual((mine["stories"][0]["viewed"], mine["stories"][0]["liked"], mine["all_viewed"]), (True, True, False))

        # Кто посмотрел — только автору.
        self.assertEqual(self.client.get(f"/stories/{photo_id}/viewers", headers=friend).status_code, 403)
        seen = self.client.get(f"/stories/{photo_id}/viewers", headers=author).json()
        self.assertEqual((seen["views"], seen["likes"]), (2, 1))
        self.assertEqual([(v["name"], v["liked"]) for v in seen["viewers"]], [("Друг", True), ("Чужой", False)])
        own = self.client.get("/stories", headers=author).json()["people"][0]["stories"]
        self.assertEqual((own[0]["views"], own[0]["likes"], own[1]["views"]), (2, 1, 0))

        # Автор удаляет раньше срока.
        self.assertEqual(self.client.delete(f"/stories/{video_id}", headers=friend).status_code, 404)
        self.assertEqual(self.client.delete(f"/stories/{video_id}", headers=author).status_code, 200)
        self.assertFalse((stories.folder() / video_id).exists())

    def test_story_disappears_after_24_hours_and_is_purged(self):
        story = self.post("photo", JPEG).json()["id"]
        self.client.post(f"/stories/{story}/view", headers=self.headers[1])
        self.assertTrue((stories.folder() / story).is_file())
        later = time.time() + stories.LIFETIME + 1
        with patch("stories.time.time", return_value=later):
            # Сразу после 24 часов история не видна, даже если очистка ещё не прошла.
            self.assertEqual(self.client.get("/stories", headers=self.headers[1]).json()["people"], [])
            self.assertEqual(self.client.get(f"/stories/{story}/file", headers=self.headers[1]).status_code, 404)
            self.assertEqual(stories.purge_expired(app.connect), 1)
        with app.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM stories").fetchone()[0], 0)
            self.assertEqual(db.execute("SELECT COUNT(*) FROM story_views").fetchone()[0], 0)
        self.assertFalse((stories.folder() / story).exists())
        self.assertEqual(stories.purge_expired(app.connect), 0)

    def test_retry_with_same_id_is_idempotent(self):
        story = uuid4()
        self.assertEqual(self.post("photo", JPEG, story=story).status_code, 201)
        self.assertEqual(self.post("photo", JPEG, story=story).status_code, 201)
        self.assertEqual(self.post("photo", JPEG + b"x", story=story).status_code, 409)
        self.assertEqual(self.post("photo", JPEG, story=story, who=1).status_code, 409)
