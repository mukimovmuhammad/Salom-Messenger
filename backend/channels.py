"""Authenticated public channels. Private chat history and attachments stay separate."""
import hashlib
import shutil
import threading
import time

import base64
import re

import media
from uuid import UUID, uuid4

from fastapi import Header, HTTPException, Query, Request
from fastapi.responses import FileResponse, Response
from pydantic import BaseModel, ConfigDict, Field
from typing import Literal

PostFilter = Literal["all", "media", "files", "links"]
Category = Literal["news", "music", "movies", "games", "other"]
ImageKind = Literal["avatar", "banner"]
IMAGE_LIMITS = {"avatar": 512 * 1024, "banner": 1024 * 1024}
IMAGE_BASE = "https://mukimov.site/salom/api/channel-images/"
REACTIONS = (
    "👍", "❤️", "🔥", "😂", "😍", "👏", "🎉", "😮", "😢", "🤔",
    "🙌", "💯", "🤩", "😎", "🥰", "🤣", "😁", "😊", "🙂", "😉",
    "🙏", "💜", "💙", "💚", "✨", "⭐", "⚡", "🚀", "🏆", "🎵",
    "👀", "💪", "🤝", "🫶", "🥳", "😴", "😅", "🫡", "💡", "👌",
)


class ChannelCreate(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    title: str = Field(min_length=2, max_length=60)
    description: str = Field(default="", max_length=700)
    category: Category = "other"


class ChannelText(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    text: str = Field(min_length=1, max_length=4000)


class Reaction(BaseModel):
    model_config = ConfigDict(extra="forbid")
    emoji: str | None = Field(max_length=8)


DDL = """
CREATE TABLE IF NOT EXISTS channels (
    id TEXT PRIMARY KEY, owner_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    title TEXT NOT NULL, title_key TEXT NOT NULL, description TEXT NOT NULL, category TEXT NOT NULL,
    created DOUBLE PRECISION NOT NULL
);
CREATE INDEX IF NOT EXISTS channels_owner ON channels(owner_id);
CREATE TABLE IF NOT EXISTS channel_subscriptions (
    channel_id TEXT NOT NULL REFERENCES channels(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    PRIMARY KEY(channel_id, profile_id)
);
CREATE TABLE IF NOT EXISTS channel_posts (
    id TEXT PRIMARY KEY, channel_id TEXT NOT NULL REFERENCES channels(id) ON DELETE CASCADE,
    body TEXT NOT NULL, created DOUBLE PRECISION NOT NULL
);
CREATE TABLE IF NOT EXISTS channel_files (
    post_id TEXT PRIMARY KEY REFERENCES channel_posts(id) ON DELETE CASCADE,
    name TEXT NOT NULL, mime TEXT NOT NULL, size BIGINT NOT NULL, sha256 TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS channel_posts_feed ON channel_posts(channel_id, created DESC, id DESC);
CREATE TABLE IF NOT EXISTS channel_comments (
    id TEXT PRIMARY KEY, post_id TEXT NOT NULL REFERENCES channel_posts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    body TEXT NOT NULL, created DOUBLE PRECISION NOT NULL
);
CREATE INDEX IF NOT EXISTS channel_comments_feed ON channel_comments(post_id, created DESC, id DESC);
CREATE TABLE IF NOT EXISTS channel_reactions (
    post_id TEXT NOT NULL REFERENCES channel_posts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    emoji TEXT NOT NULL, PRIMARY KEY(post_id, profile_id)
);
CREATE TABLE IF NOT EXISTS channel_post_views (
    post_id TEXT NOT NULL REFERENCES channel_posts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    PRIMARY KEY(post_id, profile_id)
);
CREATE TABLE IF NOT EXISTS channel_images (
    channel_id TEXT NOT NULL REFERENCES channels(id) ON DELETE CASCADE,
    kind TEXT NOT NULL, revision TEXT NOT NULL, jpeg_base64 TEXT NOT NULL,
    PRIMARY KEY(channel_id, kind)
);
CREATE TABLE IF NOT EXISTS profile_main_channels (
    profile_id TEXT PRIMARY KEY REFERENCES profiles(id) ON DELETE CASCADE,
    channel_id TEXT NOT NULL UNIQUE REFERENCES channels(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS channel_notify_prefs (
    channel_id TEXT NOT NULL REFERENCES channels(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    enabled INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY(channel_id, profile_id)
);
"""


def install_routes(app, connect, current_profile, throttle, push=None):
    def fanout(channel_id, body, post_id="", image=False):
        """Push подписчикам с включённым колокольчиком: название канала, @username автора, текст, фото."""
        if push is None:
            return
        try:
            with connect() as db:
                owner = db.execute("""SELECT c.owner_id,p.username FROM channels c JOIN profiles p ON p.id=c.owner_id
                    WHERE c.id=?""", (channel_id,)).fetchone()
                subs = [row["profile_id"] for row in db.execute(
                    "SELECT profile_id FROM channel_subscriptions WHERE channel_id=?", (channel_id,)).fetchall()
                    if not owner or row["profile_id"] != owner["owner_id"]]
                if subs:
                    placeholders = ",".join("?" for _ in subs)
                    disabled = {row["profile_id"] for row in db.execute(
                        "SELECT profile_id FROM channel_notify_prefs WHERE channel_id=? AND enabled=0 AND profile_id IN ("
                        + placeholders + ")", (channel_id, *subs)).fetchall()}
                    subs = [profile for profile in subs if profile not in disabled]
                title_row = db.execute("SELECT title FROM channels WHERE id=?", (channel_id,)).fetchone()
                title = title_row["title"] if title_row else "Канал"
            if subs:
                extra = {"post_id": post_id, "username": (owner["username"] or "") if owner else "",
                         "created": str(time.time()), "image": "1" if image else "0"}
                threading.Thread(target=push.notify_channels, args=(subs, title, body, channel_id, extra),
                                 daemon=True).start()
        except Exception:
            pass
    info = """SELECT c.id,c.owner_id,c.title,c.description,c.category,c.created,
        (SELECT COUNT(*) FROM channel_subscriptions WHERE channel_id=c.id) AS subscribers,
        CASE WHEN EXISTS(SELECT 1 FROM channel_subscriptions WHERE channel_id=c.id AND profile_id=?)
             THEN 1 ELSE 0 END AS subscribed,
        COALESCE((SELECT enabled FROM channel_notify_prefs WHERE channel_id=c.id AND profile_id=?), 1) AS notify_enabled,
        (SELECT revision FROM channel_images WHERE channel_id=c.id AND kind='avatar') AS avatar_revision,
        (SELECT revision FROM channel_images WHERE channel_id=c.id AND kind='banner') AS banner_revision,
        CASE WHEN EXISTS(SELECT 1 FROM profile_main_channels m WHERE m.channel_id=c.id)
             OR (NOT EXISTS(SELECT 1 FROM profile_main_channels m WHERE m.profile_id=c.owner_id)
                 AND c.id=(SELECT f.id FROM channels f WHERE f.owner_id=c.owner_id ORDER BY f.created,f.id LIMIT 1))
             THEN 1 ELSE 0 END AS is_main
        FROM channels c JOIN profiles owner ON owner.id=c.owner_id AND owner.is_active=1"""

    def public(row):
        data = dict(row)
        for kind in ("avatar", "banner"):
            revision = data.pop(kind + "_revision", None)
            data[kind + "_url"] = f"{IMAGE_BASE}{data['id']}/{kind}/{revision}.jpg" if revision else ""
        return data

    def get_info(db, actor, channel_id):
        row = db.execute(info + " WHERE c.id=?", (actor, actor, channel_id)).fetchone()
        if row is None:
            raise HTTPException(404, "Канал недоступен")
        return public(row)

    def check_post(db, post_id):
        row = db.execute("""SELECT p.id FROM channel_posts p JOIN channels c ON c.id=p.channel_id
            JOIN profiles owner ON owner.id=c.owner_id AND owner.is_active=1 WHERE p.id=?""",
            (post_id,)).fetchone()
        if row is None:
            raise HTTPException(404, "Публикация недоступна")

    @app.get("/channels")
    def list_channels(q: str = Query(default="", max_length=60), category: Category | None = None,
                      mine: bool = False, offset: int = Query(default=0, ge=0, le=10000),
                      authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        query = q.strip().casefold().replace("!", "!!").replace("%", "!%").replace("_", "!_")
        with connect() as db:
            rows = db.execute(info + """ WHERE (?=0 OR c.owner_id=?) AND (?='' OR c.category=?)
                AND c.title_key LIKE ? ESCAPE '!'
                ORDER BY subscribers DESC,c.created DESC,c.id DESC LIMIT 31 OFFSET ?""",
                (actor, actor, int(mine), actor, category or "", category or "", f"%{query}%", offset)).fetchall()
        return {"channels": [public(row) for row in rows[:30]], "has_more": len(rows) > 30}

    @app.post("/channels", status_code=201)
    def create_channel(body: ChannelCreate, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-create:" + actor, limit=4)
        channel_id = str(uuid4())
        with connect() as db:
            db.execute("INSERT INTO channels VALUES(?,?,?,?,?,?,?)",
                       (channel_id, actor, body.title, body.title.casefold(), body.description, body.category, time.time()))
            # Первый канал аккаунта сразу становится главным.
            db.execute("""INSERT INTO profile_main_channels(profile_id,channel_id) VALUES(?,?)
                ON CONFLICT(profile_id) DO NOTHING""", (actor, channel_id))
            return get_info(db, actor, channel_id)

    @app.get("/channels/{channel_id}")
    def detail(channel_id: UUID, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        with connect() as db:
            return get_info(db, actor, str(channel_id))

    @app.put("/channels/{channel_id}/main")
    def make_main(channel_id: UUID, authorization: str | None = Header(default=None)):
        """У аккаунта один главный канал: он показывается в профиле."""
        actor = current_profile(authorization)["id"]
        throttle("channel-main:" + actor, limit=30)
        with connect() as db:
            if get_info(db, actor, str(channel_id))["owner_id"] != actor:
                raise HTTPException(403, "Главный канал выбирает владелец")
            db.execute("""INSERT INTO profile_main_channels(profile_id,channel_id) VALUES(?,?)
                ON CONFLICT(profile_id) DO UPDATE SET channel_id=excluded.channel_id""", (actor, str(channel_id)))
            return get_info(db, actor, str(channel_id))

    @app.get("/profiles/{profile_id}/main-channel")
    def main_channel(profile_id: UUID, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        with connect() as db:
            row = db.execute(info + " WHERE c.owner_id=? ORDER BY is_main DESC,c.created,c.id LIMIT 1",
                             (actor, actor, str(profile_id))).fetchone()
            posts = db.execute("SELECT COUNT(*) AS n FROM channel_posts WHERE channel_id=?",
                               (row["id"],)).fetchone()["n"] if row else 0
            # Сколько каналов читает человек — только про себя: чужие подписки не раскрываем.
            subscriptions = db.execute("SELECT COUNT(*) AS n FROM channel_subscriptions WHERE profile_id=?",
                                       (actor,)).fetchone()["n"] if str(profile_id) == actor else None
        return {"channel": public(row) if row else None, "posts": posts, "subscriptions": subscriptions}

    @app.put("/channels/{channel_id}/image")
    async def put_image(channel_id: UUID, request: Request, kind: ImageKind,
                        authorization: str | None = Header(default=None)):
        """Фото или баннер канала: только JPEG, только владелец."""
        actor = current_profile(authorization)["id"]
        throttle("channel-image:" + actor, limit=12)
        with connect() as db:
            if get_info(db, actor, str(channel_id))["owner_id"] != actor:
                raise HTTPException(403, "Менять оформление может владелец канала")
        data = bytearray()
        async for chunk in request.stream():
            if len(data) + len(chunk) > IMAGE_LIMITS[kind]:
                raise HTTPException(413, "Картинка слишком большая")
            data.extend(chunk)
        if len(data) < 12 or not data.startswith(b"\xff\xd8\xff") or not data.endswith(b"\xff\xd9"):
            raise HTTPException(400, "Выбери фотографию JPEG")
        revision = hashlib.sha256(data).hexdigest()
        with connect() as db:
            db.execute("""INSERT INTO channel_images(channel_id,kind,revision,jpeg_base64) VALUES(?,?,?,?)
                ON CONFLICT(channel_id,kind) DO UPDATE SET revision=excluded.revision,jpeg_base64=excluded.jpeg_base64""",
                (str(channel_id), kind, revision, base64.b64encode(data).decode("ascii")))
            return get_info(db, actor, str(channel_id))

    @app.get("/channel-images/{channel_id}/{kind}/{revision}.jpg")
    def get_image(channel_id: UUID, kind: ImageKind, revision: str):
        if not re.fullmatch("[0-9a-f]{64}", revision):
            raise HTTPException(404, "Картинка недоступна")
        with connect() as db:
            row = db.execute("""SELECT i.jpeg_base64 FROM channel_images i JOIN channels c ON c.id=i.channel_id
                JOIN profiles owner ON owner.id=c.owner_id AND owner.is_active=1
                WHERE i.channel_id=? AND i.kind=? AND i.revision=?""", (str(channel_id), kind, revision)).fetchone()
        if row is None:
            raise HTTPException(404, "Картинка недоступна")
        return Response(base64.b64decode(row["jpeg_base64"]), media_type="image/jpeg",
                        headers={"X-Content-Type-Options": "nosniff", "Cache-Control": "public, max-age=86400, immutable"})

    @app.put("/channels/{channel_id}/subscription")
    def subscribe(channel_id: UUID, enabled: bool, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-subscribe:" + actor, limit=60)
        channel = str(channel_id)
        with connect() as db:
            get_info(db, actor, channel)
            if enabled:
                db.execute("INSERT INTO channel_subscriptions VALUES(?,?) ON CONFLICT DO NOTHING", (channel, actor))
            else:
                db.execute("DELETE FROM channel_subscriptions WHERE channel_id=? AND profile_id=?", (channel, actor))
            return get_info(db, actor, channel)

    @app.put("/channels/{channel_id}/notify")
    def set_notify(channel_id: UUID, enabled: bool, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-notify:" + actor, limit=60)
        channel = str(channel_id)
        with connect() as db:
            info = get_info(db, actor, channel)
            if not info["subscribed"]:
                raise HTTPException(403, "Подпишись на канал, чтобы управлять уведомлениями")
            db.execute("""INSERT INTO channel_notify_prefs(channel_id,profile_id,enabled) VALUES(?,?,?)
                ON CONFLICT(channel_id,profile_id) DO UPDATE SET enabled=excluded.enabled""",
                (channel, actor, 1 if enabled else 0))
            return get_info(db, actor, channel)

    @app.get("/channels/{channel_id}/posts")
    def posts(channel_id: UUID, offset: int = Query(default=0, ge=0, le=10000), kind: PostFilter = "all",
              authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        with connect() as db:
            get_info(db, actor, str(channel_id))
            media_filter = "substr(f.mime,1,6) IN ('image/','audio/','video/')"
            filters = {
                "all": "TRUE", "media": media_filter, "files": "NOT " + media_filter,
                "links": "(LOWER(p.body) LIKE ? OR LOWER(p.body) LIKE ? OR LOWER(p.body) LIKE ?)",
            }
            patterns = ("%https://%", "%http://%", "%www.%") if kind == "links" else ()
            rows = db.execute("""SELECT p.id,p.body,p.created,f.name AS file_name,f.mime AS file_mime,f.size AS file_size,
                (SELECT count(*) FROM channel_comments WHERE post_id=p.id) AS comments,
                (SELECT count(*) FROM channel_reactions WHERE post_id=p.id) AS reactions,
                (SELECT count(*) FROM channel_post_views WHERE post_id=p.id) +
                  CASE WHEN NOT EXISTS(SELECT 1 FROM channel_post_views WHERE post_id=p.id AND profile_id=?)
                       THEN 1 ELSE 0 END AS views,
                (SELECT emoji FROM channel_reactions WHERE post_id=p.id AND profile_id=?) AS my_reaction
                FROM channel_posts p LEFT JOIN channel_files f ON f.post_id=p.id WHERE p.channel_id=? AND """ + filters[kind] + " ORDER BY p.created DESC,p.id DESC LIMIT 31 OFFSET ?",
                (actor, actor, str(channel_id), *patterns, offset)).fetchall()
            posts = [dict(row) for row in rows[:30]]
            if posts:
                ids = [p["id"] for p in posts]
                placeholders = ",".join("?" for _ in ids)
                counts = {post_id: {} for post_id in ids}
                for row in db.execute(f"""SELECT post_id,emoji,count(*) AS total FROM channel_reactions
                    WHERE post_id IN ({placeholders}) GROUP BY post_id,emoji""", ids):
                    counts[row["post_id"]][row["emoji"]] = row["total"]
                for post in posts:
                    post["reaction_counts"] = counts[post["id"]]
                db.execute(f"""INSERT INTO channel_post_views(post_id,profile_id)
                    SELECT v.id, ? FROM channel_posts v WHERE v.id IN ({placeholders})
                    AND NOT EXISTS(SELECT 1 FROM channel_post_views w WHERE w.post_id=v.id AND w.profile_id=?)""",
                    (actor, *ids, actor))
            return {"posts": posts, "has_more": len(rows) > 30, "reaction_choices": REACTIONS}

    @app.post("/channels/{channel_id}/posts", status_code=201)
    def publish(channel_id: UUID, body: ChannelText, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-post:" + actor, limit=20)
        with connect() as db:
            channel = get_info(db, actor, str(channel_id))
            if channel["owner_id"] != actor:
                raise HTTPException(403, "Публиковать может владелец канала")
            post_id = str(uuid4())
            db.execute("INSERT INTO channel_posts VALUES(?,?,?,?)", (post_id, str(channel_id), body.text, time.time()))
        fanout(str(channel_id), body.text, post_id)
        return {"id": post_id}

    @app.post("/channels/{channel_id}/media-posts/{post_id}", status_code=201)
    async def media_post(channel_id: UUID, post_id: UUID, request: Request,
                         name: str = Query(min_length=1, max_length=180),
                         caption: str = Header(default="", alias="X-Salom-Caption", max_length=3800),
                         authorization: str | None = Header(default=None)):
        from urllib.parse import unquote

        actor = current_profile(authorization)["id"]
        channel, post = str(channel_id), str(post_id)
        throttle("channel-upload:" + actor, limit=12)
        title = ''.join(char for char in name.replace(chr(92), "/").split("/")[-1] if char.isprintable()).strip() or "Файл"
        text = unquote(caption).strip()
        if len(text) > 400:
            raise HTTPException(422, "Подпись слишком длинная")
        with connect() as db:
            if get_info(db, actor, channel)["owner_id"] != actor:
                raise HTTPException(403, "Публиковать может владелец канала")
        root = media.ROOT / "channel"
        root.mkdir(parents=True, exist_ok=True, mode=0o700)
        if shutil.disk_usage(root).free < 512 * 1024 * 1024 + media.MAX_FILE:
            raise HTTPException(503, "Хранилище временно недоступно")
        stored = root / post
        temporary = root / f"{uuid4()}.part"
        size, head, digest = 0, bytearray(), hashlib.sha256()
        moved = False
        try:
            with temporary.open("xb") as stream:
                async for chunk in request.stream():
                    size += len(chunk)
                    if size > media.MAX_FILE:
                        raise HTTPException(413, "Максимальный размер файла — 25 МБ")
                    head.extend(chunk[:max(0, 4096 - len(head))])
                    digest.update(chunk)
                    stream.write(chunk)
            if size == 0:
                raise HTTPException(400, "Файл пустой")
            mime = media.sniff_mime(bytes(head))
            # Unknown documents are downloadable only; executable or active text never opens in the site.
            if not mime.startswith(("image/", "audio/", "video/")) and mime != "application/pdf":
                mime = "application/octet-stream"
            with connect() as db:
                db.execute("BEGIN IMMEDIATE")
                media.lock_sender(db, actor)
                if get_info(db, actor, channel)["owner_id"] != actor:
                    raise HTTPException(403, "Публиковать может владелец канала")
                existing = db.execute("""SELECT p.channel_id,p.body,f.name,f.sha256 FROM channel_posts p
                    LEFT JOIN channel_files f ON f.post_id=p.id WHERE p.id=?""", (post,)).fetchone()
                if existing:
                    if (existing["channel_id"], existing["body"], existing["name"], existing["sha256"]) != (channel, text, title, digest.hexdigest()):
                        raise HTTPException(409, "Идентификатор публикации уже используется")
                    return {"id": post}
                used = db.execute("""SELECT COALESCE(SUM(f.size),0) FROM channel_files f
                    JOIN channel_posts p ON p.id=f.post_id JOIN channels c ON c.id=p.channel_id
                    WHERE c.owner_id=?""", (actor,)).fetchone()[0]
                if used + size > media.MAX_ACCOUNT:
                    raise HTTPException(413, "Лимит вложений каналов — 200 МБ")
                db.execute("INSERT INTO channel_posts VALUES(?,?,?,?)", (post, channel, text, time.time()))
                db.execute("INSERT INTO channel_files VALUES(?,?,?,?,?)", (post, title, mime, size, digest.hexdigest()))
                temporary.replace(stored)
                moved = True
                fanout(channel, text or ("Новое фото" if mime.startswith("image/") else "Новая публикация с вложением"),
                       post, mime.startswith("image/"))
        except BaseException:
            if moved:
                stored.unlink(missing_ok=True)
            raise
        finally:
            temporary.unlink(missing_ok=True)
        return {"id": post}

    @app.get("/channel-posts/{post_id}/file")
    def download(post_id: UUID, authorization: str | None = Header(default=None)):
        current_profile(authorization)
        post = str(post_id)
        with connect() as db:
            check_post(db, post)
            row = db.execute("SELECT name,mime,sha256 FROM channel_files WHERE post_id=?", (post,)).fetchone()
        path = media.ROOT / "channel" / post
        if row is None or not path.is_file():
            raise HTTPException(404, "Файл недоступен")
        return FileResponse(path, media_type=row["mime"], filename=row["name"],
                            headers={"Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff",
                                     "X-Content-SHA256": row["sha256"]})

    @app.put("/channel-posts/{post_id}/reaction")
    def react(post_id: UUID, body: Reaction, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-reaction:" + actor, limit=60)
        if body.emoji is not None and body.emoji not in REACTIONS:
            raise HTTPException(422, "Реакция недоступна")
        with connect() as db:
            check_post(db, str(post_id))
            if body.emoji is None:
                db.execute("DELETE FROM channel_reactions WHERE post_id=? AND profile_id=?", (str(post_id), actor))
            else:
                db.execute("""INSERT INTO channel_reactions VALUES(?,?,?) ON CONFLICT(post_id,profile_id)
                    DO UPDATE SET emoji=excluded.emoji""", (str(post_id), actor, body.emoji))
            counts = {row["emoji"]: row["total"] for row in db.execute(
                "SELECT emoji,count(*) AS total FROM channel_reactions WHERE post_id=? GROUP BY emoji",
                (str(post_id),))}
        return {"emoji": body.emoji, "reaction_counts": counts, "reactions": sum(counts.values())}

    @app.get("/channel-posts/{post_id}/comments")
    def comments(post_id: UUID, offset: int = Query(default=0, ge=0, le=10000),
                 authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        with connect() as db:
            check_post(db, str(post_id))
            rows = db.execute("""SELECT comment.id,comment.body,comment.created,comment.edited,profile.name AS author,
                CASE WHEN comment.profile_id=? THEN 1 ELSE 0 END AS mine
                FROM channel_comments comment JOIN profiles profile ON profile.id=comment.profile_id
                WHERE comment.post_id=? AND profile.is_active=1
                ORDER BY comment.created DESC,comment.id DESC LIMIT 31 OFFSET ?""", (actor, str(post_id), offset)).fetchall()
            return {"comments": [dict(row) for row in rows[:30]], "has_more": len(rows) > 30}

    def own_comment(db, comment_id: str, actor: str):
        """Комментарий меняет и удаляет только его автор (владелец канала — нет)."""
        row = db.execute("SELECT profile_id,post_id FROM channel_comments WHERE id=?", (comment_id,)).fetchone()
        if row is None:
            raise HTTPException(404, "Комментарий не найден")
        if row["profile_id"] != actor:
            raise HTTPException(403, "Можно менять только свои комментарии")
        check_post(db, row["post_id"])

    @app.put("/channel-comments/{comment_id}")
    def edit_comment(comment_id: UUID, body: ChannelText, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-comment-edit:" + actor, limit=30)
        with connect() as db:
            own_comment(db, str(comment_id), actor)
            edited = time.time()
            db.execute("UPDATE channel_comments SET body=?,edited=? WHERE id=?", (body.text, edited, str(comment_id)))
        return {"id": str(comment_id), "body": body.text, "edited": edited}

    @app.delete("/channel-comments/{comment_id}")
    def delete_comment(comment_id: UUID, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        with connect() as db:
            own_comment(db, str(comment_id), actor)
            db.execute("DELETE FROM channel_comments WHERE id=?", (str(comment_id),))
        return {"ok": True}

    @app.post("/channel-posts/{post_id}/comments", status_code=201)
    def comment(post_id: UUID, body: ChannelText, authorization: str | None = Header(default=None)):
        actor = current_profile(authorization)["id"]
        throttle("channel-comment:" + actor, limit=15)
        with connect() as db:
            check_post(db, str(post_id))
            comment_id = str(uuid4())
            db.execute("INSERT INTO channel_comments(id,post_id,profile_id,body,created) VALUES(?,?,?,?,?)",
                       (comment_id, str(post_id), actor, body.text, time.time()))
        return {"id": comment_id}
