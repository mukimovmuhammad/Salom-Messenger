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


class ChannelTests(TestCase):
    def test_public_catalog_subscription_and_owner_post(self):
        with TemporaryDirectory() as folder, patch.object(app, "DB", Path(folder) / "channels.db"), \
                patch.object(media, "ROOT", Path(folder) / "media"), patch("app.PushDispatcher"), TestClient(app.app) as client:
            profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(2)]
            with app.connect() as db:
                for profile, token in profiles:
                    db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                               (profile, hashlib.sha256(token.encode()).hexdigest(), "QA", time.time(), time.time()))
            owner, reader = [{"Authorization": f"Bearer {token}"} for _, token in profiles]
            self.assertEqual(client.get("/channels").status_code, 401)
            made = client.post("/channels", headers=owner, json={"title": "Новости SALOM", "category": "news"})
            self.assertEqual(made.status_code, 201, made.text)
            channel = "/channels/" + made.json()["id"]
            self.assertEqual(len(client.get("/channels?q=НОВОСТИ", headers=reader).json()["channels"]), 1)
            self.assertEqual(client.get("/channels?q=%25", headers=reader).json()["channels"], [])
            self.assertEqual(client.get("/channels?mine=true", headers=reader).json()["channels"], [])
            for _ in range(2):
                result = client.put(channel + "/subscription?enabled=true", headers=reader).json()
                self.assertEqual(result["subscribers"], 1)
            self.assertEqual(client.post(channel + "/posts", headers=reader, json={"text": "Нет доступа"}).status_code, 403)
            sent = client.post(channel + "/posts", headers=owner, json={"text": "Первый пост"})
            self.assertEqual(sent.status_code, 201, sent.text)
            post = "/channel-posts/" + sent.json()["id"]
            for emoji in ("❤️", "🔥"):
                self.assertEqual(client.put(post + "/reaction", headers=reader, json={"emoji": emoji}).status_code, 200)
            self.assertEqual(client.post(post + "/comments", headers=reader, json={"text": "Салом"}).status_code, 201)
            listed = client.get(post + "/comments", headers=reader).json()["comments"][0]
            self.assertEqual((listed["body"], listed["mine"], listed["edited"]), ("Салом", 1, None))
            self.assertEqual(client.get(post + "/comments", headers=owner).json()["comments"][0]["mine"], 0)
            comment = "/channel-comments/" + listed["id"]
            # Владелец канала не может менять и удалять чужие комментарии.
            self.assertEqual(client.put(comment, headers=owner, json={"text": "Чужой"}).status_code, 403)
            self.assertEqual(client.delete(comment, headers=owner).status_code, 403)
            changed = client.put(comment, headers=reader, json={"text": "Салом!"})
            self.assertEqual(changed.status_code, 200, changed.text)
            listed = client.get(post + "/comments", headers=reader).json()["comments"][0]
            self.assertEqual(listed["body"], "Салом!")
            self.assertIsNotNone(listed["edited"])
            extra = client.post(post + "/comments", headers=reader, json={"text": "Удалю"}).json()["id"]
            self.assertEqual(client.delete("/channel-comments/" + extra, headers=reader).status_code, 200)
            self.assertEqual(client.delete("/channel-comments/" + extra, headers=reader).status_code, 404)
            item = client.get(channel + "/posts", headers=reader).json()["posts"][0]
            self.assertEqual((item["body"], item["reactions"], item["comments"], item["my_reaction"]),
                             ("Первый пост", 1, 1, "🔥"))
            self.assertGreaterEqual(item["views"], 1)
            notify = client.put(channel + "/notify?enabled=false", headers=reader).json()
            self.assertEqual(notify["notify_enabled"], 0)
            self.assertEqual(client.put(channel + "/notify?enabled=true", headers=reader).json()["notify_enabled"], 1)
            self.assertEqual(client.put(channel + "/notify?enabled=false", headers=reader).json()["notify_enabled"], 0)
            feed = client.get(channel + "/posts", headers=reader).json()
            self.assertEqual(len(set(feed["reaction_choices"])), 40)
            self.assertEqual(feed["posts"][0]["reaction_counts"], {"🔥": 1})
            self.assertEqual(client.put(post + "/reaction", headers=reader, json={"emoji": "x"}).status_code, 422)
            self.assertEqual(client.put(post + "/reaction", headers=reader, json={"emoji": None}).status_code, 200)
            self.assertEqual(client.put(channel + "/subscription?enabled=false", headers=reader).json()["subscribers"], 0)
            file_post = str(uuid4())
            endpoint = channel + "/media-posts/" + file_post + "?name=sample.png"
            png = b"\x89PNG\r\n\x1a\n" + b"fixture"
            self.assertEqual(client.post(endpoint, headers=reader, content=png).status_code, 403)
            for _ in range(2):
                upload = client.post(endpoint, headers=owner, content=png)
                self.assertEqual(upload.status_code, 201, upload.text)
            self.assertEqual(client.post(endpoint, headers=owner, content=b"other").status_code, 409)
            public_file = "/channel-posts/" + file_post + "/file"
            self.assertEqual(client.get(public_file).status_code, 401)
            self.assertEqual(client.get(public_file, headers=reader).content, png)
            self.assertEqual(client.get("/attachments/" + file_post, headers=reader).status_code, 404)
            item = client.get(channel + "/posts", headers=reader).json()["posts"][0]
            self.assertEqual((item["id"], item["file_mime"], item["file_size"]), (file_post, "image/png", len(png)))
            self.assertEqual(len(client.get(channel + "/posts?kind=media", headers=reader).json()["posts"]), 1)
            self.assertEqual(client.get(channel + "/posts?kind=files", headers=reader).json()["posts"], [])
            self.assertEqual(client.get(channel + "/posts?kind=links", headers=reader).json()["posts"], [])
            # Фото и баннер канала: только владелец, только JPEG, адрес меняется с картинкой.
            jpeg = b"\xff\xd8\xff\xe0" + b"salom" * 10 + b"\xff\xd9"
            self.assertEqual(client.get(channel, headers=reader).json()["avatar_url"], "")
            self.assertEqual(client.put(channel + "/image?kind=avatar", headers=reader, content=jpeg).status_code, 403)
            self.assertEqual(client.put(channel + "/image?kind=banner", headers=owner, content=png).status_code, 400)
            self.assertEqual(client.put(channel + "/image?kind=logo", headers=owner, content=jpeg).status_code, 422)
            self.assertEqual(client.put(channel + "/image?kind=banner", headers=owner,
                                        content=b"\xff\xd8\xff" + b"0" * (1024 * 1024)).status_code, 413)
            for kind in ("avatar", "banner"):
                saved = client.put(channel + "/image?kind=" + kind, headers=owner, content=jpeg)
                self.assertEqual(saved.status_code, 200, saved.text)
                url = saved.json()[kind + "_url"]
                self.assertTrue(url.startswith("https://mukimov.site/salom/api/channel-images/"))
                image = client.get(url.removeprefix("https://mukimov.site/salom/api"))
                self.assertEqual((image.status_code, image.content), (200, jpeg))
            listed = client.get("/channels?q=новости", headers=reader).json()["channels"][0]
            self.assertTrue(listed["avatar_url"] and listed["banner_url"])
            self.assertEqual(client.get("/channel-images/" + made.json()["id"] + "/avatar/" + "0" * 64 + ".jpg").status_code, 404)

    def test_one_main_channel_per_account(self):
        with TemporaryDirectory() as folder, patch.object(app, "DB", Path(folder) / "main.db"), \
                patch.object(media, "ROOT", Path(folder) / "media"), patch("app.PushDispatcher"), TestClient(app.app) as client:
            profiles = [(str(uuid4()), uuid4().hex + uuid4().hex) for _ in range(2)]
            with app.connect() as db:
                for profile, token in profiles:
                    db.execute("INSERT INTO profiles(id,token_hash,name,created,updated) VALUES(?,?,?,?,?)",
                               (profile, hashlib.sha256(token.encode()).hexdigest(), "QA", time.time(), time.time()))
            owner, reader = [{"Authorization": f"Bearer {token}"} for _, token in profiles]
            owner_id = profiles[0][0]
            self.assertIsNone(client.get(f"/profiles/{owner_id}/main-channel", headers=reader).json()["channel"])
            first = client.post("/channels", headers=owner, json={"title": "Первый"}).json()
            second = client.post("/channels", headers=owner, json={"title": "Второй"}).json()
            self.assertEqual((first["is_main"], second["is_main"]), (1, 0))
            shown = client.get(f"/profiles/{owner_id}/main-channel", headers=reader).json()["channel"]
            self.assertEqual(shown["id"], first["id"])
            self.assertEqual(client.put(f"/channels/{second['id']}/main", headers=reader).status_code, 403)
            switched = client.put(f"/channels/{second['id']}/main", headers=owner)
            self.assertEqual((switched.status_code, switched.json()["is_main"]), (200, 1))
            mine = client.get("/channels?mine=true", headers=owner).json()["channels"]
            self.assertEqual(sorted(c["is_main"] for c in mine), [0, 1])
            shown = client.get(f"/profiles/{owner_id}/main-channel", headers=reader).json()["channel"]
            self.assertEqual(shown["id"], second["id"])
            self.assertEqual(client.get(f"/profiles/{owner_id}/main-channel").status_code, 401)
            # Счётчики профиля: публикации главного канала и подписки — только свои.
            with app.connect() as db:
                db.execute("INSERT INTO channel_posts(id,channel_id,body,created) VALUES(?,?,?,?)",
                           (str(uuid4()), second["id"], "пост", time.time()))
                db.execute("INSERT INTO channel_subscriptions(channel_id,profile_id) VALUES(?,?)", (first["id"], profiles[1][0]))
            counts = client.get(f"/profiles/{owner_id}/main-channel", headers=reader).json()
            self.assertEqual((counts["posts"], counts["subscriptions"]), (1, None))
            own = client.get(f"/profiles/{profiles[1][0]}/main-channel", headers=reader).json()
            self.assertEqual((own["channel"], own["posts"], own["subscriptions"]), (None, 0, 1))
